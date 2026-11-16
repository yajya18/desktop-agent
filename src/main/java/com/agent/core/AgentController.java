package com.agent.core;

import com.agent.config.AppConfig;
import com.agent.executor.OsExecutionEngine;
import com.agent.llm.ActionRequest;
import com.agent.llm.PromptTemplates;
import com.agent.llm.RateLimiter;
import com.agent.llm.VisionLlmClient;
import com.agent.vision.AnnotatedFrame;
import com.agent.vision.ScreenCapturer;
import com.agent.vision.SetOfMarksAnnotator;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class AgentController {
    private final AppConfig config;
    private final SafetyGuard safetyGuard;
    private final OsExecutionEngine executionEngine;
    private final ScreenCapturer screenCapturer;
    private SetOfMarksAnnotator annotator;
    private com.agent.llm.LlmClient llmClient;
    private final Scanner scanner;
    private final List<AgentListener> listeners = new ArrayList<>();
    private static final java.util.concurrent.atomic.AtomicBoolean isRunning = new java.util.concurrent.atomic.AtomicBoolean(false);
    private final com.agent.llm.UsageTracker usageTracker;
    private com.agent.llm.Provider currentProvider;
    private String currentModel;
    private final java.util.Set<String> exhaustedLocalModels = new java.util.HashSet<>();

    @FunctionalInterface
    public interface ApprovalProvider {
        boolean requestApproval(String actionDesc, String labelText);
    }

    @FunctionalInterface
    public interface LlmClientSupplier {
        com.agent.llm.LlmClient create(
                com.agent.llm.Provider provider,
                String model,
                AgentListener listener,
                java.util.function.BooleanSupplier stopChecker
        );
    }

    private final ApprovalProvider approvalProvider;
    private final LlmClientSupplier clientSupplier;

    public AgentController(AppConfig config, SafetyGuard safetyGuard, OsExecutionEngine executionEngine, AgentListener listener) {
        this(config, safetyGuard, executionEngine, new ScreenCapturer(), listener, null, null);
    }

    public AgentController(AppConfig config, SafetyGuard safetyGuard, OsExecutionEngine executionEngine,
                           ScreenCapturer screenCapturer, AgentListener listener,
                           ApprovalProvider approvalProvider, LlmClientSupplier clientSupplier) {
        this.config = config;
        this.safetyGuard = safetyGuard;
        this.executionEngine = executionEngine;
        this.screenCapturer = screenCapturer != null ? screenCapturer : new ScreenCapturer();
        this.approvalProvider = approvalProvider;
        this.clientSupplier = clientSupplier;
        this.currentProvider = config.provider();
        int maxWidth = (currentProvider == com.agent.llm.Provider.OLLAMA) ? config.ollamaMaxImageWidth() : config.maxImageWidth();
        this.annotator = new SetOfMarksAnnotator(config.grid(), maxWidth);
        if (listener != null) this.listeners.add(listener);
        this.usageTracker = new com.agent.llm.UsageTracker();
        this.currentModel = (currentProvider == com.agent.llm.Provider.OLLAMA) ? config.ollamaModel() : config.model();
        
        setupLlmClient();
        this.scanner = new Scanner(System.in);
    }
    
    private void setupLlmClient() {
        AgentListener l = listeners.isEmpty() ? null : listeners.get(0);
        if (clientSupplier != null) {
            this.llmClient = clientSupplier.create(
                    currentProvider,
                    currentModel,
                    l,
                    safetyGuard::isStopRequested
            );
        } else {
            this.llmClient = com.agent.llm.LlmClientFactory.create(
                    config,
                    currentProvider,
                    currentModel,
                    l,
                    safetyGuard::isStopRequested
            );
        }
    }

    public AgentResult runTask(String task) {
        if (!isRunning.compareAndSet(false, true)) {
            return AgentResult.ERROR; // Only one task at a time
        }
        for (AgentListener l : listeners) l.onTaskStarted(task);
        safetyGuard.startTask();
        
        String history = "";
        String lastFingerprint = null;
        ActionRequest lastResponse = null;
        int stuckCount = 0;
        int focusLostCount = 0;
        boolean lastActionWasClick = false;
        
        try {
            for (int i = 1; i <= config.maxIterations(); i++) {
                safetyGuard.incrementIterations();
                safetyGuard.checkOrThrow();
                
                for (AgentListener l : listeners) l.onIteration(i);
                
                // 1. OBSERVE
                BufferedImage capture = screenCapturer.capture();
                AnnotatedFrame frame = annotator.annotate(capture);
                
                if (config.saveDebugFrames()) {
                    try {
                        File runsDir = new File("runs");
                        if (!runsDir.exists()) runsDir.mkdirs();
                        File out = new File(runsDir, "step-" + i + "-" + System.currentTimeMillis() + ".png");
                        Files.write(out.toPath(), frame.toPng());
                        System.out.println("Saved debug frame to " + out.getName());
                    } catch (java.io.IOException e) {
                        System.err.println("Failed to save debug frame: " + e.getMessage());
                    }
                }
                
                // Post-click check: if identical fingerprint after a click, inject a hint
                if (lastActionWasClick && lastFingerprint != null && lastFingerprint.equals(frame.fingerprint())) {
                    for (AgentListener l : listeners) l.onWarning("Notice: Screen fingerprint unchanged after click.");
                    history += "Note: The last click had no visible effect. Adjust offsets if aiming at a thin target.\n";
                }
                
                // Stuck check
                if (lastFingerprint != null && lastFingerprint.equals(frame.fingerprint()) && lastResponse != null) {
                    stuckCount++;
                    if (stuckCount >= 2) {
                        for (AgentListener l : listeners) l.onWarning("Agent is stuck (screen unchanged and actions repeated).");
                        return AgentResult.STUCK;
                    }
                } else {
                    stuckCount = 0;
                }
                lastFingerprint = frame.fingerprint();
                lastActionWasClick = false;
                
                // 2. THINK
                String sysPrompt;
                if (currentProvider == com.agent.llm.Provider.OLLAMA) {
                    sysPrompt = PromptTemplates.forLocalModel(frame.cols(), frame.rows(), config.appAllowlist(), config.maxActionsPerResponse());
                } else {
                    sysPrompt = PromptTemplates.buildSystemPrompt(frame.cols(), frame.rows(), config.appAllowlist(), config.maxActionsPerResponse());
                }
                String taskPrompt = PromptTemplates.buildTaskPrompt(task, history);
                
                ActionRequest response = null;
                try {
                    if (currentProvider == com.agent.llm.Provider.GEMINI) {
                        if (usageTracker.isExhausted(currentModel) || usageTracker.callsToday(currentModel) >= config.dailyQuotaSoftLimit()) {
                            throw new RuntimeException("API daily quota exhausted");
                        }
                    }
                    String imagePayload = (currentProvider == com.agent.llm.Provider.OLLAMA) ? frame.toBase64Jpeg(0.85f) : frame.toBase64Png();
                    response = llmClient.generateContent(sysPrompt, taskPrompt, imagePayload);
                    safetyGuard.checkOrThrow();
                    if (currentProvider == com.agent.llm.Provider.GEMINI) {
                        usageTracker.recordCall(currentModel);
                    }
                } catch (Exception e) {
                    if (safetyGuard.isStopRequested() || (e.getMessage() != null && e.getMessage().contains("AgentAbortedException"))) {
                        throw new RuntimeException("AgentAbortedException: Stop requested.");
                    }
                    String userMsg = com.agent.llm.UserMessages.mapError(currentProvider, currentModel, e);
                    for (AgentListener l : listeners) l.onWarning(userMsg);
                    
                    if (currentProvider == com.agent.llm.Provider.GEMINI) {
                        if (userMsg.contains("used up") && config.fallbackModels() != null) {
                            usageTracker.markExhausted(currentModel);
                            String nextModel = null;
                            for (String fb : config.fallbackModels()) {
                                if (!usageTracker.isExhausted(fb) && usageTracker.callsToday(fb) < config.dailyQuotaSoftLimit()) {
                                    nextModel = fb;
                                    break;
                                }
                            }
                            if (nextModel != null) {
                                for (AgentListener l : listeners) l.onWarning("Switching to fallback model: " + nextModel);
                                currentModel = nextModel;
                                setupLlmClient();
                                i--; // retry this iteration
                                continue;
                            } else {
                                for (AgentListener l : listeners) {
                                    l.onWarning("No available fallback models.");
                                    l.onError(userMsg, e);
                                }
                                return AgentResult.ERROR;
                            }
                        }
                        for (AgentListener l : listeners) l.onError(userMsg, e);
                        return AgentResult.ERROR;
                    } else if (currentProvider == com.agent.llm.Provider.OLLAMA) {
                        // User item 1: Only model not installed or memory/load errors may trigger fallback
                        if (com.agent.llm.UserMessages.isOllamaFallbackEligible(e)) {
                            exhaustedLocalModels.add(currentModel);
                            String nextLocalModel = null;
                            if (config.fallbackModels() != null) {
                                for (String fb : config.fallbackModels()) {
                                    if (!exhaustedLocalModels.contains(fb)) {
                                        nextLocalModel = fb;
                                        break;
                                    }
                                }
                            }
                            if (nextLocalModel != null) {
                                for (AgentListener l : listeners) l.onWarning("Switching to local fallback model: " + nextLocalModel);
                                currentModel = nextLocalModel;
                                setupLlmClient();
                                i--; // retry iteration
                                continue;
                            }

                            // Local fallbacks exhausted, check cloud fallback
                            if (config.allowCloudFallback()) {
                                if (config.apiKey() == null || config.apiKey().trim().isEmpty()) {
                                    for (AgentListener l : listeners) {
                                        l.onWarning("Cloud fallback unavailable: No Gemini API key configured.");
                                        l.onError(userMsg, e);
                                    }
                                    return AgentResult.ERROR;
                                }

                                // Needs explicit approval BEFORE any screenshot is encoded or sent to Google!
                                boolean approved = requestApproval(
                                        "Ollama failed (" + userMsg + "). Allow fallback to Google Gemini? Screenshots will be sent to Google.",
                                        "Allow fallback to Google Gemini? Screenshots will be sent to Google."
                                );

                                if (approved) {
                                    for (AgentListener l : listeners) l.onWarning("Switching provider from OLLAMA to GEMINI (model: " + config.model() + ")");
                                    currentProvider = com.agent.llm.Provider.GEMINI;
                                    currentModel = config.model();
                                    annotator = new SetOfMarksAnnotator(config.grid(), config.maxImageWidth());
                                    setupLlmClient();
                                    i--; // retry iteration with Gemini
                                    continue;
                                } else {
                                    for (AgentListener l : listeners) l.onWarning("Cloud fallback refused by user.");
                                    return AgentResult.ABORTED;
                                }
                            } else {
                                for (AgentListener l : listeners) {
                                    l.onWarning("No available local fallback models.");
                                    l.onError(userMsg, e);
                                }
                                return AgentResult.ERROR;
                            }
                        } else {
                            // Connection refused, timeouts, truncated output, invalid JSON must NEVER fallback
                            for (AgentListener l : listeners) l.onError(userMsg, e);
                            return AgentResult.ERROR;
                        }
                    }
                    for (AgentListener l : listeners) l.onError(userMsg, e);
                    return AgentResult.ERROR;
                }
                
                response.validate(config.maxActionsPerResponse());
                lastResponse = response;
                
                String reason = response.reason != null ? response.reason : "";
                if (reason.length() > 120) {
                    reason = reason.substring(0, 120) + "...";
                }
                for (AgentListener l : listeners) l.onReason(reason);
                
                // Append thought to history
                history += "Model thought: " + reason + "\n";
                
                if (response.actions.isEmpty()) {
                    for (AgentListener l : listeners) l.onWarning("No actions returned.");
                    history += "Executed: No actions.\n";
                    continue;
                }
                
                // 3. ACT
                for (ActionRequest.ActionItem item : response.actions) {
                    safetyGuard.checkOrThrow();
                    
                    StringBuilder actionDesc = new StringBuilder(item.type.name());
                    if (item.mark != null) actionDesc.append(" mark=").append(item.mark);
                    if (item.offsetX != null) actionDesc.append(" offsetX=").append(item.offsetX);
                    if (item.offsetY != null) actionDesc.append(" offsetY=").append(item.offsetY);
                    if (item.text != null) actionDesc.append(" text='").append(item.text).append("'");
                    if (item.key != null) actionDesc.append(" key=").append(item.key);
                    if (item.keys != null) actionDesc.append(" keys=").append(item.keys);
                    if (item.app != null) actionDesc.append(" app=").append(item.app);
                    if (item.amount != null) actionDesc.append(" amount=").append(item.amount);
                    if (item.seconds != null) actionDesc.append(" seconds=").append(item.seconds);
                    if (item.message != null) actionDesc.append(" message='").append(item.message).append("'");
                    if (item.risky != null) actionDesc.append(" risky=").append(item.risky);
                    
                    for (AgentListener l : listeners) l.onAction(actionDesc.toString());
                    
                    boolean isRisky = item.risky != null && item.risky;
                    if (isRisky || config.confirmAll()) {
                        boolean approved = requestApproval(actionDesc.toString(), "Allow action?");
                        if (!approved) {
                            System.out.println("Action refused by user (or timed out).");
                            return AgentResult.ABORTED;
                        }
                    }
                    
                    try {
                        switch (item.type) {
                            case CLICK_MARK:
                                Point p = frame.resolve(item.mark, item.offsetX != null ? item.offsetX : 0, item.offsetY != null ? item.offsetY : 0);
                                executionEngine.click(p.x, p.y);
                                lastActionWasClick = true;
                                break;
                            case DOUBLE_CLICK_MARK:
                                p = frame.resolve(item.mark, item.offsetX != null ? item.offsetX : 0, item.offsetY != null ? item.offsetY : 0);
                                executionEngine.doubleClick(p.x, p.y);
                                lastActionWasClick = true;
                                break;
                            case RIGHT_CLICK_MARK:
                                p = frame.resolve(item.mark, item.offsetX != null ? item.offsetX : 0, item.offsetY != null ? item.offsetY : 0);
                                executionEngine.rightClick(p.x, p.y);
                                lastActionWasClick = true;
                                break;
                            case TYPE_TEXT:
                                executionEngine.typeText(item.text);
                                break;
                            case PRESS_KEY:
                                executionEngine.pressKey(item.key);
                                break;
                            case HOTKEY:
                                executionEngine.hotkey(item.keys);
                                break;
                            case SCROLL:
                                executionEngine.scroll(item.amount != null ? item.amount : 0);
                                break;
                            case LAUNCH_APP:
                                executionEngine.launchApp(item.app);
                                break;
                            case WAIT:
                                executionEngine.waitSeconds(item.seconds != null ? item.seconds : 1.0);
                                break;
                            case DONE:
                                for (AgentListener l : listeners) l.onFinished(AgentResult.DONE);
                                return AgentResult.DONE;
                            case FAIL:
                                for (AgentListener l : listeners) l.onFinished(AgentResult.FAILED);
                                return AgentResult.FAILED;
                        }
                        history += "Executed: " + actionDesc.toString() + "\n";
                        safetyGuard.incrementActions();
                        
                    } catch (Exception e) {
                        System.err.println("Action execution failed: " + e.getMessage());
                        if (e.getMessage() != null && e.getMessage().contains("FOCUS_LOST")) {
                            focusLostCount++;
                            if (focusLostCount > 2) {
                                for (AgentListener l : listeners) l.onWarning("Action blocked by Focus Checker 3 times. Task aborted.");
                                return AgentResult.ERROR;
                            } else {
                                for (AgentListener l : listeners) l.onWarning("Action blocked by Focus Checker. Retrying...");
                                history += "Failed: " + e.getMessage() + ". I must check the screen again.\n";
                                break;
                            }
                        }
                        history += "Failed to execute " + item.type + ": " + e.getMessage() + "\n";
                        break; // Stop executing further actions in this response
                    }
                }
                
                // Wait for UI to settle
                if (!config.dryRun()) {
                    executionEngine.waitSeconds(0.7);
                } else {
                    for (AgentListener l : listeners) l.onFinished(AgentResult.DRY_RUN_COMPLETE);
                    return AgentResult.DRY_RUN_COMPLETE;
                }
            }
            
            for (AgentListener l : listeners) l.onFinished(AgentResult.MAX_ITERATIONS);
            return AgentResult.MAX_ITERATIONS;
            
        } catch (RuntimeException e) {
            if (e.getMessage() != null && e.getMessage().contains("AgentAbortedException")) {
                for (AgentListener l : listeners) l.onFinished(AgentResult.ABORTED);
                return AgentResult.ABORTED;
            }
            for (AgentListener l : listeners) l.onFinished(AgentResult.ERROR);
            e.printStackTrace();
            return AgentResult.ERROR;
        } finally {
            safetyGuard.endTask();
            isRunning.set(false);
        }
    }

    private boolean requestApproval(String actionDesc, String labelText) {
        if (approvalProvider != null) {
            for (AgentListener l : listeners) l.onApprovalRequested(actionDesc);
            return approvalProvider.requestApproval(actionDesc, labelText);
        }
        if (config.dryRun()) {
            for (AgentListener l : listeners) l.onApprovalRequested(actionDesc + " [y/N]");
            System.out.print(actionDesc + " [y/N]: ");
            String ans = scanner.nextLine().trim().toLowerCase();
            return ans.equals("y") || ans.equals("yes");
        } else {
            for (AgentListener l : listeners) l.onApprovalRequested(actionDesc);
            java.awt.Toolkit.getDefaultToolkit().beep();
            javax.swing.JFrame approvalFrame = new javax.swing.JFrame("Agent Action Approval");
            approvalFrame.setUndecorated(true);
            approvalFrame.setAlwaysOnTop(true);
            approvalFrame.setFocusableWindowState(false);
            javax.swing.JLabel label = new javax.swing.JLabel("<html><div style='padding:10px; font-size:14pt; border:2px solid red; background:black; color:white; text-align:center;'>"
                    + "<b>" + labelText + "</b><br>"
                    + (labelText.equals(actionDesc) ? "" : actionDesc + "<br>") + "<br>"
                    + "Ctrl+Alt+Shift+Y = allow<br>"
                    + "Ctrl+Alt+Shift+N = deny (auto-deny in 30s)</div></html>");
            approvalFrame.add(label);
            approvalFrame.pack();
            java.awt.Dimension screenSize = java.awt.Toolkit.getDefaultToolkit().getScreenSize();
            approvalFrame.setLocation((screenSize.width - approvalFrame.getWidth()) / 2, 0);
            approvalFrame.setVisible(true);

            boolean approved = safetyGuard.waitForApproval(30000);
            approvalFrame.dispose();

            if (approved) {
                long waitStart = System.currentTimeMillis();
                while (safetyGuard.areModifiersPressed() && System.currentTimeMillis() - waitStart < 3000) {
                    try { Thread.sleep(50); } catch (InterruptedException ignored) {}
                }
                try { Thread.sleep(150); } catch (InterruptedException ignored) {}
            }
            return approved;
        }
    }
}

package com.agent.core;

import com.agent.config.AppConfig;
import com.agent.executor.OsExecutionEngine;
import com.agent.llm.ActionRequest;
import com.agent.llm.ActionRequest.ActionItem;
import com.agent.llm.ActionRequest.ActionType;
import com.agent.llm.LlmClient;
import com.agent.llm.Provider;
import com.agent.vision.ScreenCapturer;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

public class CloudFallbackTest {

    static class FakeApprovalProvider implements AgentController.ApprovalProvider {
        private final boolean response;
        private boolean wasCalled = false;
        private String lastActionDesc;
        private String lastLabelText;

        public FakeApprovalProvider(boolean response) {
            this.response = response;
        }

        @Override
        public boolean requestApproval(String actionDesc, String labelText) {
            this.wasCalled = true;
            this.lastActionDesc = actionDesc;
            this.lastLabelText = labelText;
            return response;
        }

        public boolean wasCalled() {
            return wasCalled;
        }

        public String getLastActionDesc() {
            return lastActionDesc;
        }

        public String getLastLabelText() {
            return lastLabelText;
        }
    }

    static class FakeGeminiClient implements LlmClient {
        int callCount = 0;
        final List<String> receivedImages = new ArrayList<>();
        final List<String> receivedSysPrompts = new ArrayList<>();
        final List<String> receivedTaskPrompts = new ArrayList<>();

        @Override
        public ActionRequest generateContent(String systemPrompt, String taskPrompt, String imagePayload) {
            callCount++;
            receivedSysPrompts.add(systemPrompt);
            receivedTaskPrompts.add(taskPrompt);
            receivedImages.add(imagePayload);

            ActionRequest response = new ActionRequest();
            response.reason = "Gemini fallback succeeded";
            ActionItem waitAction = new ActionItem();
            waitAction.type = ActionType.WAIT;
            waitAction.seconds = 0.1;
            response.actions = List.of(waitAction);
            return response;
        }
    }

    static class FakeOllamaFailingClient implements LlmClient {
        int callCount = 0;
        private final String errorMessage;

        public FakeOllamaFailingClient(String errorMessage) {
            this.errorMessage = errorMessage;
        }

        @Override
        public ActionRequest generateContent(String systemPrompt, String taskPrompt, String imagePayload) {
            callCount++;
            throw new RuntimeException(errorMessage);
        }
    }

    private AppConfig createConfig(String apiKey, boolean allowCloudFallback, List<String> fallbackModels) {
        return new AppConfig(
                apiKey,
                "gemini-3.5-flash",
                fallbackModels,
                null, // mockLlmFile
                20,   // dailyQuotaSoftLimit
                3,    // maxIterations
                5,    // maxActionsPerResponse
                15,   // maxTotalActions
                60,   // timeoutSeconds
                0,    // minCallInterval
                "16x9",
                1280, // maxImageWidth (Gemini)
                0,    // countdown
                true, // dryRun
                false,// confirmAll
                false,// saveDebugFrames
                Collections.emptyList(), // appAllowlist
                "low",// thinkingLevel
                Provider.OLLAMA,
                "http://localhost:11434",
                "llama3.2-vision",
                4096,
                "5m",
                300,
                1024, // ollamaMaxImageWidth
                0.2,
                allowCloudFallback
        );
    }

    @Test
    public void testApprovalDeniedOrTimeout_GeminiNeverCalled_NoImageEncoded() {
        AppConfig config = createConfig("valid-gemini-key", true, Collections.emptyList());
        SafetyGuard guard = new SafetyGuard(5, 10, 60);
        OsExecutionEngine engine = new OsExecutionEngine(guard, Collections.emptyList(), true);
        ScreenCapturer fakeCapturer = new ScreenCapturer(new Rectangle(0, 0, 400, 300));

        FakeApprovalProvider approvalProvider = new FakeApprovalProvider(false); // User denies or 30s timeout
        FakeOllamaFailingClient ollamaClient = new FakeOllamaFailingClient("model 'llama3.2-vision' not found, try pulling it first");
        FakeGeminiClient geminiClient = new FakeGeminiClient();

        AgentController.LlmClientSupplier supplier = (provider, model, listener, stopChecker) -> {
            if (provider == Provider.OLLAMA) {
                return ollamaClient;
            } else {
                return geminiClient;
            }
        };

        AgentController controller = new AgentController(
                config, guard, engine, fakeCapturer, null, approvalProvider, supplier
        );

        AgentResult result = controller.runTask("Test fallback denied");

        // Verify task was aborted
        assertEquals(AgentResult.ABORTED, result);

        // Verify approval was asked
        assertTrue(approvalProvider.wasCalled(), "Approval provider must be asked for confirmation");
        assertTrue(approvalProvider.getLastActionDesc().contains("Allow fallback to Google Gemini"));

        // Prove (a): Gemini client was NEVER called and NO image was encoded for it
        assertEquals(0, geminiClient.callCount, "Gemini client must never be called when approval is denied");
        assertTrue(geminiClient.receivedImages.isEmpty(), "No image must be encoded or passed to Gemini");
        assertEquals(1, ollamaClient.callCount, "Ollama must have been attempted once before failing");
    }

    @Test
    public void testAllowCloudFallbackFalse_NeverConsidered() {
        // allowCloudFallback = false
        AppConfig config = createConfig("valid-gemini-key", false, Collections.emptyList());
        SafetyGuard guard = new SafetyGuard(5, 10, 60);
        OsExecutionEngine engine = new OsExecutionEngine(guard, Collections.emptyList(), true);
        ScreenCapturer fakeCapturer = new ScreenCapturer(new Rectangle(0, 0, 400, 300));

        FakeApprovalProvider approvalProvider = new FakeApprovalProvider(true);
        FakeOllamaFailingClient ollamaClient = new FakeOllamaFailingClient("model 'llama3.2-vision' not found, try pulling it first");
        FakeGeminiClient geminiClient = new FakeGeminiClient();

        AgentController.LlmClientSupplier supplier = (provider, model, listener, stopChecker) -> {
            if (provider == Provider.OLLAMA) {
                return ollamaClient;
            } else {
                return geminiClient;
            }
        };

        AgentController controller = new AgentController(
                config, guard, engine, fakeCapturer, null, approvalProvider, supplier
        );

        AgentResult result = controller.runTask("Test cloud fallback disabled");

        // Verify task ended with ERROR
        assertEquals(AgentResult.ERROR, result);

        // Prove (b): Approval was never even asked and Gemini was never considered
        assertFalse(approvalProvider.wasCalled(), "Approval must never be asked when allowCloudFallback=false");
        assertEquals(0, geminiClient.callCount, "Gemini must never be called when allowCloudFallback=false");
    }

    @Test
    public void testNoGeminiKey_CloudFallbackUnavailable() {
        // allowCloudFallback = true, but apiKey is empty / null
        AppConfig config = createConfig("", true, Collections.emptyList());
        SafetyGuard guard = new SafetyGuard(5, 10, 60);
        OsExecutionEngine engine = new OsExecutionEngine(guard, Collections.emptyList(), true);
        ScreenCapturer fakeCapturer = new ScreenCapturer(new Rectangle(0, 0, 400, 300));

        FakeApprovalProvider approvalProvider = new FakeApprovalProvider(true);
        FakeOllamaFailingClient ollamaClient = new FakeOllamaFailingClient("model 'llama3.2-vision' not found, try pulling it first");
        FakeGeminiClient geminiClient = new FakeGeminiClient();

        AgentController.LlmClientSupplier supplier = (provider, model, listener, stopChecker) -> {
            if (provider == Provider.OLLAMA) {
                return ollamaClient;
            } else {
                return geminiClient;
            }
        };

        AgentController controller = new AgentController(
                config, guard, engine, fakeCapturer, null, approvalProvider, supplier
        );

        AgentResult result = controller.runTask("Test missing Gemini key");

        // Verify task ended with ERROR
        assertEquals(AgentResult.ERROR, result);

        // Prove (c): Cloud fallback is unavailable when no Gemini key is configured
        assertFalse(approvalProvider.wasCalled(), "Approval must not be asked when Gemini key is missing");
        assertEquals(0, geminiClient.callCount, "Gemini must not be called when Gemini key is missing");
    }

    @Test
    public void testApprovalGranted_GeminiInvokedWithImage() {
        AppConfig config = createConfig("valid-gemini-key", true, Collections.emptyList());
        SafetyGuard guard = new SafetyGuard(5, 10, 60);
        OsExecutionEngine engine = new OsExecutionEngine(guard, Collections.emptyList(), true);
        ScreenCapturer fakeCapturer = new ScreenCapturer(new Rectangle(0, 0, 400, 300));

        FakeApprovalProvider approvalProvider = new FakeApprovalProvider(true); // User approves
        FakeOllamaFailingClient ollamaClient = new FakeOllamaFailingClient("model 'llama3.2-vision' not found, try pulling it first");
        FakeGeminiClient geminiClient = new FakeGeminiClient();

        AgentController.LlmClientSupplier supplier = (provider, model, listener, stopChecker) -> {
            if (provider == Provider.OLLAMA) {
                return ollamaClient;
            } else {
                return geminiClient;
            }
        };

        AgentController controller = new AgentController(
                config, guard, engine, fakeCapturer, null, approvalProvider, supplier
        );

        AgentResult result = controller.runTask("Test approved fallback");

        // In dryRun mode, after executing actions, it completes with DRY_RUN_COMPLETE
        assertEquals(AgentResult.DRY_RUN_COMPLETE, result);

        assertTrue(approvalProvider.wasCalled(), "Approval should have been requested");
        assertEquals(1, geminiClient.callCount, "Gemini should be invoked after approval");
        assertEquals(1, geminiClient.receivedImages.size(), "Gemini should receive encoded image");
        assertNotNull(geminiClient.receivedImages.get(0));
        assertFalse(geminiClient.receivedImages.get(0).isEmpty());
    }
}

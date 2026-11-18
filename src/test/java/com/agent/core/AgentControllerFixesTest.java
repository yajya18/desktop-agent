package com.agent.core;

import com.agent.config.AppConfig;
import com.agent.executor.OsExecutionEngine;
import com.agent.llm.ActionRequest;
import com.agent.llm.ActionRequest.ActionItem;
import com.agent.llm.ActionRequest.ActionType;
import com.agent.llm.Provider;
import com.agent.vision.ScreenCapturer;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Regression tests for the controller fixes from the code review. */
public class AgentControllerFixesTest {

    /** Records onFinished calls. */
    static class RecordingListener implements AgentListener {
        final List<AgentResult> finished = new ArrayList<>();
        @Override public void onTaskStarted(String task) {}
        @Override public void onIteration(int n) {}
        @Override public void onReason(String reason) {}
        @Override public void onAction(String description) {}
        @Override public void onApprovalRequested(String description) {}
        @Override public void onWarning(String warning) {}
        @Override public void onFinished(AgentResult result) { finished.add(result); }
    }

    private static AppConfig config(boolean confirmRiskyActions) {
        return new AppConfig(
                null, "gemini-3.5-flash", Collections.emptyList(), null, 20,
                3, 3, 15, 60, 0, "16x9", 1280, 0,
                true,  // dryRun
                false, // confirmAll
                false, // saveDebugFrames
                List.of("notepad"), "low", Provider.OLLAMA,
                "http://localhost:11434", "fake-vision", 8192, "10m", 30, 1024, 0.2, false,
                confirmRiskyActions, Collections.emptyList()
        );
    }

    private static ActionRequest responseWith(ActionItem item) {
        ActionRequest r = new ActionRequest();
        r.reason = "test";
        r.actions = item == null ? new ArrayList<>() : new ArrayList<>(List.of(item));
        return r;
    }

    private static AgentController controller(AppConfig cfg, ActionRequest response, RecordingListener listener,
                                              AgentController.ApprovalProvider approval) {
        SafetyGuard guard = new SafetyGuard(cfg.maxIterations(), cfg.maxTotalActions(), cfg.timeoutSeconds());
        OsExecutionEngine engine = new OsExecutionEngine(guard, cfg.appAllowlist(), true);
        ScreenCapturer capturer = new ScreenCapturer(new Rectangle(0, 0, 320, 240));
        return new AgentController(cfg, guard, engine, capturer, listener, approval,
                (provider, model, l, stop) -> (sys, task, img) -> response);
    }

    @Test
    public void windowsKeyHotkeyAlwaysNeedsApproval() {
        ActionItem winR = new ActionItem();
        winR.type = ActionType.HOTKEY;
        winR.keys = List.of("WIN", "R");
        winR.risky = false; // model claims it's harmless

        AtomicInteger asked = new AtomicInteger();
        RecordingListener listener = new RecordingListener();
        AgentResult result = controller(config(true), responseWith(winR), listener, (desc, label) -> {
            asked.incrementAndGet();
            return false;
        }).runTask("open run box");

        assertEquals(1, asked.get(), "WIN+R must ask for approval even with risky=false");
        assertEquals(AgentResult.ABORTED, result);
        assertEquals(List.of(AgentResult.ABORTED), listener.finished, "Refused action must still report onFinished once");
    }

    @Test
    public void confirmRiskyActionsSettingIsHonoured() {
        ActionItem risky = new ActionItem();
        risky.type = ActionType.PRESS_KEY;
        risky.key = "ENTER";
        risky.risky = true;

        AtomicInteger asked = new AtomicInteger();
        AgentResult off = controller(config(false), responseWith(risky), new RecordingListener(), (d, l) -> {
            asked.incrementAndGet();
            return true;
        }).runTask("press enter");
        assertEquals(0, asked.get(), "With confirmRiskyActions=false a risky action runs without asking");
        assertEquals(AgentResult.DRY_RUN_COMPLETE, off);

        AgentResult on = controller(config(true), responseWith(risky), new RecordingListener(), (d, l) -> {
            asked.incrementAndGet();
            return true;
        }).runTask("press enter");
        assertEquals(1, asked.get(), "With confirmRiskyActions=true a risky action asks first");
        assertEquals(AgentResult.DRY_RUN_COMPLETE, on);
    }

    @Test
    public void stuckResultReportsOnFinishedOnce() {
        // Empty action lists on an unchanging screen end as STUCK
        RecordingListener listener = new RecordingListener();
        AgentResult result = controller(config(true), responseWith(null), listener, (d, l) -> true).runTask("do nothing");

        assertEquals(AgentResult.STUCK, result);
        assertEquals(List.of(AgentResult.STUCK), listener.finished);
    }

    @Test
    public void escapeHtmlNeutralisesMarkup() {
        String hostile = "TYPE_TEXT text='<font size=0>hidden</font>' & <b>Allow</b>";
        String escaped = AgentController.escapeHtml(hostile);
        assertFalse(escaped.contains("<"), escaped);
        assertFalse(escaped.contains(">"), escaped);
        assertTrue(escaped.contains("&lt;font size=0&gt;"));
        assertTrue(escaped.contains("&amp;"));
    }

    @Test
    public void exitCodes() {
        assertEquals(0, Main.exitCodeFor(AgentResult.DONE));
        assertEquals(0, Main.exitCodeFor(AgentResult.DRY_RUN_COMPLETE));
        assertEquals(1, Main.exitCodeFor(AgentResult.FAILED));
        assertEquals(1, Main.exitCodeFor(AgentResult.ERROR));
        assertEquals(1, Main.exitCodeFor(AgentResult.ABORTED));
    }
}

package com.agent.gui;

import com.agent.core.AgentController.ApprovalKind;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Builds each custom UI piece without opening windows, so construction-time
 * crashes (like a missing accessible context) fail the build instead of the app.
 */
public class WidgetSmokeTest {

    private static void onEdt(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
    }

    @Test
    public void countdownRingHasAccessibleName() throws Exception {
        onEdt(() -> {
            Widgets.Ring ring = new Widgets.Ring(100);
            ring.set(0.5, "2");
            assertNotNull(ring.getAccessibleContext());
            assertEquals("2 seconds", ring.getAccessibleContext().getAccessibleName());
        });
    }

    @Test
    public void customWidgetsConstruct() throws Exception {
        onEdt(() -> {
            assertNotNull(new Widgets.Meter(Theme.LINE_SOFT, Theme.INK, 4));
            assertNotNull(new Widgets.Keycap("Ctrl"));
            assertNotNull(Widgets.Keycap.safety("Q"));
            assertNotNull(Widgets.Keycap.dark("Y"));
            assertNotNull(Widgets.panicKeys());
            assertNotNull(Widgets.chip("notepad"));
            assertNotNull(new Widgets.Tag("RISKY", Theme.INK, Theme.WHITE, Theme.LINE));
            assertNotNull(new SafetyRail());
        });
    }

    @Test
    public void approvalOverlayContentBuildsForEveryKind() throws Exception {
        onEdt(() -> {
            for (ApprovalKind kind : ApprovalKind.values()) {
                JPanel p = new ApprovalOverlay().buildContent(new ApprovalOverlay.Request(
                        kind, "Allow action?", "PRESS_KEY key=ENTER risky=true", "reason", "Step 1 of 8", 30));
                assertTrue(p.getPreferredSize().width > 0, kind.name());
            }
        });
    }

    @Test
    public void timelineHandlesAFullStep() throws Exception {
        onEdt(() -> {
            RunTimeline t = new RunTimeline();
            t.startStep(1);
            t.setFrame(1, RunTimeline.thumbnail(new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB)), 16, 9);
            t.setReason("Opening Notepad");
            t.addAction("LAUNCH_APP app=notepad");
            t.actionResult(true, 1200, null);
            t.addAction("PRESS_KEY key=ENTER risky=true");
            assertTrue(t.markWaiting(30));
            t.actionResult(false, 0, "Denied");
            t.startStep(1); // same step retried
            t.addNotice("Switching to fallback model", true);
            t.finish();
            assertEquals(1, t.stepCount());
        });
    }
}

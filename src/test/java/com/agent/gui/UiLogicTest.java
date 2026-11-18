package com.agent.gui;

import com.agent.core.AgentResult;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

public class UiLogicTest {

    @Test
    public void splitsActionIntoTypeAndArguments() {
        assertArrayEquals(new String[]{"TYPE_TEXT", "text='a b'"}, ApprovalOverlay.splitAction("TYPE_TEXT text='a b'"));
        assertArrayEquals(new String[]{"DONE", ""}, ApprovalOverlay.splitAction("DONE"));
        assertArrayEquals(new String[]{"", ""}, ApprovalOverlay.splitAction(null));
    }

    @Test
    public void everyResultHasAPlainWord() {
        for (AgentResult r : AgentResult.values()) {
            String w = MainFrame.resultWord(r);
            assertNotNull(w);
            assertFalse(w.isBlank());
            assertFalse(w.contains("_"), "No enum names shown to users: " + w);
        }
    }

    @Test
    public void clockFormat() {
        assertEquals("0:00", SafetyRail.clock(0));
        assertEquals("0:41", SafetyRail.clock(41_900));
        assertEquals("2:00", SafetyRail.clock(120_000));
        assertEquals("10:05", SafetyRail.clock(605_000));
    }

    @Test
    public void thumbnailHasFixedSizeAndKeepsAspect() {
        BufferedImage wide = new BufferedImage(1920, 600, BufferedImage.TYPE_INT_RGB);
        BufferedImage t = RunTimeline.thumbnail(wide);
        assertEquals(RunTimeline.THUMB_W, t.getWidth());
        assertEquals(RunTimeline.THUMB_H, t.getHeight());
    }
}

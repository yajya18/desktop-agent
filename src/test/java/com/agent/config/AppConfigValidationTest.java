package com.agent.config;

import com.agent.vision.SetOfMarksAnnotator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class AppConfigValidationTest {

    @Test
    public void badNumberIsRejectedNotZero() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> AppConfig.load(new String[]{"--timeout-seconds", "2m", "--dry-run"}));
        assertTrue(e.getMessage().contains("--timeout-seconds"), e.getMessage());
    }

    @Test
    public void zeroTimeoutIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> AppConfig.load(new String[]{"--timeout-seconds", "0", "--dry-run"}));
    }

    @Test
    public void negativeCountdownIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> AppConfig.load(new String[]{"--countdown", "-1", "--dry-run"}));
    }

    @Test
    public void validTimeoutFlagIsUsed() {
        AppConfig c = AppConfig.load(new String[]{"--provider", "gemini", "--timeout-seconds", "45"});
        assertEquals(45, c.timeoutSeconds());
    }

    @Test
    public void ollamaFallbacksAreSeparateFromGemini() {
        AppConfig c = AppConfig.load(new String[]{
                "--fallback-models", "gemini-a,gemini-b",
                "--ollama-fallback-models", " llava , moondream ,"
        });
        assertEquals(java.util.List.of("gemini-a", "gemini-b"), c.fallbackModels());
        assertEquals(java.util.List.of("llava", "moondream"), c.ollamaFallbackModels());
    }

    @Test
    public void gridParsing() {
        assertArrayEquals(new int[]{16, 9}, SetOfMarksAnnotator.parseGrid("16X9"));
        assertThrows(IllegalArgumentException.class, () -> SetOfMarksAnnotator.parseGrid("0x0"));
        assertThrows(IllegalArgumentException.class, () -> SetOfMarksAnnotator.parseGrid("abcx9"));
        assertThrows(IllegalArgumentException.class, () -> SetOfMarksAnnotator.parseGrid("100x9"));
        assertThrows(IllegalArgumentException.class,
                () -> AppConfig.load(new String[]{"--grid", "0x0", "--dry-run"}));
        assertEquals("16x9", AppConfig.load(new String[]{"--grid", "16X9"}).grid());
    }

    @Test
    public void parseIntArgNamesTheOption() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> AppConfig.parseIntArg("abc", "--countdown"));
        assertTrue(e.getMessage().contains("--countdown"));
        assertEquals(7, AppConfig.parseIntArg(" 7 ", "--x"));
    }
}

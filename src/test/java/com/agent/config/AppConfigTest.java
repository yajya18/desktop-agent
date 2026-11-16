package com.agent.config;

import com.agent.llm.Provider;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class AppConfigTest {

    @Test
    public void testToStringMasksKey() {
        AppConfig config = new AppConfig(
                "secret-api-key-123", "model", null, null, 20, 8, 3, 25, 120, 6, "16x9", 1280, 5,
                false, false, false, null, "low", Provider.GEMINI, "http://localhost:11434",
                "", 8192, "10m", 300, 1024, 0.2, false
        );
        String str = config.toString();
        assertFalse(str.contains("secret-api-key-123"));
        assertTrue(str.contains("***MASKED***"));
    }

    @Test
    public void testOllamaFlagsAndDefaults() {
        String[] args = new String[] {
                "--provider", "ollama",
                "--ollama-url", "http://localhost:11434",
                "--ollama-model", "llama3.2-vision",
                "--num-ctx", "4096",
                "--ollama-timeout", "180"
        };

        AppConfig config = AppConfig.load(args);
        assertEquals(Provider.OLLAMA, config.provider());
        assertEquals("http://localhost:11434", config.ollamaUrl());
        assertEquals("llama3.2-vision", config.ollamaModel());
        assertEquals(4096, config.ollamaNumCtx());
        assertEquals(180, config.ollamaRequestTimeoutSeconds());
        // For OLLAMA, default timeout is 600s, default min interval is 0s
        assertEquals(600, config.timeoutSeconds());
        assertEquals(0, config.minCallInterval());
    }

    @Test
    public void testGeminiDefaultTimeoutAndInterval() {
        String[] args = new String[] {
                "--provider", "gemini"
        };
        AppConfig config = AppConfig.load(args);
        assertEquals(Provider.GEMINI, config.provider());
        assertEquals(120, config.timeoutSeconds());
        assertEquals(6, config.minCallInterval());
    }
}

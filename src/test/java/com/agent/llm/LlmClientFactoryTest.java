package com.agent.llm;

import com.agent.config.AppConfig;
import com.agent.config.Settings;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class LlmClientFactoryTest {

    @Test
    public void testFactoryReturnsMockLlmClient() {
        AppConfig config = new AppConfig(
                "key", "model", List.of(), "samples/mock-notepad.json", 20, 8, 3, 25, 120, 6, "16x9", 1280, 5,
                false, false, false, List.of("notepad"), "low", Provider.GEMINI, "http://localhost:11434",
                "llama3.2-vision", 8192, "10m", 300, 1024, 0.2, false
        );

        LlmClient client = LlmClientFactory.create(config, "model", null, () -> false);
        assertTrue(client instanceof MockLlmClient);
    }

    @Test
    public void testFactoryReturnsOllamaLlmClient() {
        AppConfig config = new AppConfig(
                "key", "model", List.of(), null, 20, 8, 3, 25, 600, 0, "16x9", 1280, 5,
                false, false, false, List.of("notepad"), "low", Provider.OLLAMA, "http://localhost:11434",
                "llama3.2-vision", 8192, "10m", 300, 1024, 0.2, false
        );

        LlmClient client = LlmClientFactory.create(config, "llama3.2-vision", null, () -> false);
        assertTrue(client instanceof OllamaLlmClient);
    }

    @Test
    public void testFactoryReturnsVisionLlmClient() {
        AppConfig config = new AppConfig(
                "test-key", "gemini-3.5-flash", List.of(), null, 20, 8, 3, 25, 120, 6, "16x9", 1280, 5,
                false, false, false, List.of("notepad"), "low", Provider.GEMINI, "http://localhost:11434",
                "", 8192, "10m", 300, 1024, 0.2, false
        );

        LlmClient client = LlmClientFactory.create(config, "gemini-3.5-flash", null, () -> false);
        assertTrue(client instanceof VisionLlmClient);
    }

    @Test
    public void testOldSettingsDefaultToGemini() {
        Settings s = new Settings();
        assertEquals("gemini", s.provider);
        assertEquals(Provider.GEMINI, Provider.fromString(s.provider));
        assertFalse(s.allowCloudFallback);
        assertEquals("http://localhost:11434", s.ollamaUrl);
    }
}

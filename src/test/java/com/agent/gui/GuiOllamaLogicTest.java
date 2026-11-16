package com.agent.gui;

import com.agent.llm.OllamaApi;
import com.agent.llm.Provider;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class GuiOllamaLogicTest {

    @Test
    public void testModelDisplayFormattingAndExtraction() {
        OllamaApi.ModelInfo vision = new OllamaApi.ModelInfo("fake-vision:latest", OllamaApi.VisionSupport.YES, 1000L);
        OllamaApi.ModelInfo noVision = new OllamaApi.ModelInfo("llama3.2:latest", OllamaApi.VisionSupport.NO, 1000L);
        OllamaApi.ModelInfo unknown = new OllamaApi.ModelInfo("custom:latest", OllamaApi.VisionSupport.UNKNOWN, 1000L);

        assertEquals("fake-vision:latest (vision)", OllamaGuiHelper.formatModelDisplay(vision));
        assertEquals("llama3.2:latest (no vision)", OllamaGuiHelper.formatModelDisplay(noVision));
        assertEquals("custom:latest (vision unknown)", OllamaGuiHelper.formatModelDisplay(unknown));

        assertEquals("fake-vision:latest", OllamaGuiHelper.extractModelName("fake-vision:latest (vision)"));
        assertEquals("llama3.2:latest", OllamaGuiHelper.extractModelName("llama3.2:latest (no vision)"));
        assertEquals("custom:latest", OllamaGuiHelper.extractModelName("custom:latest (vision unknown)"));
        assertEquals("plain-model", OllamaGuiHelper.extractModelName("  plain-model  "));
    }

    @Test
    public void testFirstRunOllamaReadinessAndRemoteConfirmation() {
        // Loopback URL allowed once privacy checked and model non-empty
        assertTrue(FirstRunDialog.isOllamaReadyToSave("http://localhost:11434", "fake-vision:latest", true, false));
        assertTrue(FirstRunDialog.isOllamaReadyToSave("http://127.0.0.1:11434", "fake-vision:latest", true, false));

        // Missing privacy or model -> false
        assertFalse(FirstRunDialog.isOllamaReadyToSave("http://localhost:11434", "fake-vision:latest", false, false));
        assertFalse(FirstRunDialog.isOllamaReadyToSave("http://localhost:11434", "", true, false));
        assertFalse(FirstRunDialog.isOllamaReadyToSave("ftp://localhost:11434", "fake-vision:latest", true, false));

        // Remote URL requires explicit remote confirmation
        assertFalse(FirstRunDialog.isOllamaReadyToSave("http://192.168.1.50:11434", "fake-vision:latest", true, false));
        assertTrue(FirstRunDialog.isOllamaReadyToSave("http://192.168.1.50:11434", "fake-vision:latest", true, true));
    }

    @Test
    public void testSettingsDialogInputValidation() {
        assertNull(SettingsDialog.validateInputs(
                Provider.OLLAMA, "16x9", "gemini-3.5-flash", "http://localhost:11434",
                "fake-vision:latest", 8192, 300, 1024, 0.2
        ));

        assertNotNull(SettingsDialog.validateInputs(
                Provider.OLLAMA, "invalid", "gemini-3.5-flash", "http://localhost:11434",
                "fake-vision:latest", 8192, 300, 1024, 0.2
        ));

        assertNotNull(SettingsDialog.validateInputs(
                Provider.OLLAMA, "16x9", "gemini-3.5-flash", "http://localhost:11434",
                "", 8192, 300, 1024, 0.2
        ));

        assertNotNull(SettingsDialog.validateInputs(
                Provider.OLLAMA, "16x9", "gemini-3.5-flash", "not a url",
                "fake-vision:latest", 8192, 300, 1024, 0.2
        ));

        assertNotNull(SettingsDialog.validateInputs(
                Provider.OLLAMA, "16x9", "gemini-3.5-flash", "http://localhost:11434",
                "fake-vision:latest", 0, 300, 1024, 0.2
        ));

        assertNotNull(SettingsDialog.validateInputs(
                Provider.OLLAMA, "16x9", "gemini-3.5-flash", "http://localhost:11434",
                "fake-vision:latest", 8192, 300, 1024, 2.5
        ));

        // Gemini provider does not require Ollama model
        assertNull(SettingsDialog.validateInputs(
                Provider.GEMINI, "16x9", "gemini-3.5-flash", "http://localhost:11434",
                "", 8192, 300, 1024, 0.2
        ));
    }

    @Test
    public void testSanitizeErrorMessageMasksSecretsAndImageData() {
        String apiKey = "AIzaSyTestSecretKey123";
        String fakeBase64 = "A".repeat(250);
        String raw = "Failed with key=" + apiKey + " and data:image/jpeg;base64," + fakeBase64 + " and payload=" + fakeBase64;

        String sanitized = GuiStarter.sanitizeErrorMessage(raw, apiKey);
        assertFalse(sanitized.contains(apiKey));
        assertFalse(sanitized.contains(fakeBase64));
        assertTrue(sanitized.contains("***MASKED***"));
        assertTrue(sanitized.contains("[IMAGE_DATA_REDACTED]"));
    }
}

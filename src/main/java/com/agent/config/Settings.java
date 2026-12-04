package com.agent.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

public class Settings {
    private static final File FILE = AppPaths.file("settings.json");
    private static final ObjectMapper mapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public String model = "gemini-3.5-flash";
    public List<String> fallbackModels = Arrays.asList();
    public String grid = "16x9";
    public int maxIterations = 8;
    public int timeoutSeconds = 300; // a slow Gemini reply can take a minute per step
    public int minCallInterval = 6;
    public int dailyQuotaSoftLimit = 20;
    public boolean confirmRiskyActions = true;
    public boolean confirmAll = false;
    public boolean saveDebugFrames = false;
    public String thinkingLevel = "low";

    // Phase 7 Ollama additions
    public String provider = "gemini";
    public String ollamaUrl = "http://localhost:11434";
    public String ollamaModel = "";
    public int ollamaNumCtx = 8192;
    public String ollamaKeepAlive = "10m";
    public int ollamaRequestTimeoutSeconds = 300;
    public int ollamaMaxImageWidth = 1024;
    public double ollamaTemperature = 0.2;
    public boolean allowCloudFallback = false;
    public boolean ollamaRemoteConfirmed = false;
    /** Local models to try when the Ollama model is missing or too big (separate from the Gemini fallbacks). */
    public List<String> ollamaFallbackModels = Arrays.asList();

    public static Settings load() {
        if (FILE.exists()) {
            try {
                Settings s = mapper.readValue(FILE, Settings.class);
                // Validate
                s.maxIterations = Math.max(1, Math.min(10, s.maxIterations));
                if (s.model == null || s.model.isEmpty()) s.model = "gemini-3.5-flash";
                try {
                    com.agent.vision.SetOfMarksAnnotator.parseGrid(s.grid);
                } catch (IllegalArgumentException badGrid) {
                    System.err.println("Warning: invalid grid in settings.json, using 16x9.");
                    s.grid = "16x9";
                }
                if (s.thinkingLevel == null || s.thinkingLevel.isEmpty()) s.thinkingLevel = "low";
                if (s.provider == null || s.provider.isEmpty()) s.provider = "gemini";
                if (s.ollamaUrl == null || s.ollamaUrl.isEmpty()) s.ollamaUrl = "http://localhost:11434";
                if (s.ollamaModel == null) s.ollamaModel = "";
                if (s.ollamaNumCtx <= 0) s.ollamaNumCtx = 8192;
                if (s.ollamaKeepAlive == null || s.ollamaKeepAlive.isEmpty()) s.ollamaKeepAlive = "10m";
                if (s.ollamaRequestTimeoutSeconds <= 0) s.ollamaRequestTimeoutSeconds = 300;
                if (s.ollamaMaxImageWidth <= 0) s.ollamaMaxImageWidth = 1024;
                if (s.ollamaTemperature < 0) s.ollamaTemperature = 0.2;
                if (s.fallbackModels == null) s.fallbackModels = Arrays.asList();
                if (s.ollamaFallbackModels == null) s.ollamaFallbackModels = Arrays.asList();
                return s;
            } catch (IOException e) {
                System.err.println("Warning: failed to load settings.json. Using defaults.");
            }
        }
        return new Settings();
    }

    public void save() {
        try {
            FILE.getParentFile().mkdirs();
            mapper.writerWithDefaultPrettyPrinter().writeValue(FILE, this);
        } catch (IOException e) {
            System.err.println("Warning: failed to save settings.json.");
        }
    }
}

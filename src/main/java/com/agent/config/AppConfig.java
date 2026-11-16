package com.agent.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

import com.agent.llm.Provider;

/**
 * Immutable configuration for the agent.
 */
public record AppConfig(
        String apiKey,
        String model,
        List<String> fallbackModels,
        String mockLlmFile,
        int dailyQuotaSoftLimit,
        int maxIterations,
        int maxActionsPerResponse,
        int maxTotalActions,
        int timeoutSeconds,
        int minCallInterval,
        String grid,
        int maxImageWidth,
        int countdown,
        boolean dryRun,
        boolean confirmAll,
        boolean saveDebugFrames,
        List<String> appAllowlist,
        String thinkingLevel,
        Provider provider,
        String ollamaUrl,
        String ollamaModel,
        int ollamaNumCtx,
        String ollamaKeepAlive,
        int ollamaRequestTimeoutSeconds,
        int ollamaMaxImageWidth,
        double ollamaTemperature,
        boolean allowCloudFallback
) {

    @Override
    public String toString() {
        return "AppConfig{" +
                "apiKey='***MASKED***'" +
                ", model='" + model + '\'' +
                ", provider=" + provider +
                ", ollamaUrl='" + ollamaUrl + '\'' +
                ", ollamaModel='" + ollamaModel + '\'' +
                ", fallbackModels=" + fallbackModels +
                ", mockLlmFile='" + mockLlmFile + '\'' +
                ", dailyQuotaSoftLimit=" + dailyQuotaSoftLimit +
                ", maxIterations=" + maxIterations +
                ", timeoutSeconds=" + timeoutSeconds +
                ", grid='" + grid + '\'' +
                ", dryRun=" + dryRun +
                ", confirmAll=" + confirmAll +
                ", thinkingLevel='" + thinkingLevel + '\'' +
                '}';
    }

    public static AppConfig load(String[] args) {
        Properties localProps = new Properties();
        try (FileInputStream fis = new FileInputStream("config.local.properties")) {
            localProps.load(fis);
        } catch (IOException e) {
            // Ignore if file doesn't exist
        }

        KeyStore keyStore = new KeyStore();
        String storedKey = keyStore.load().orElse(null);
        String apiKey = storedKey != null ? storedKey : getFlagOrEnvOrProp(args, null, "GEMINI_API_KEY", localProps, "gemini.api.key", null);

        Settings settings = Settings.load();

        String providerStr = getFlagOrEnvOrProp(args, "--provider", "AGENT_PROVIDER", localProps, "agent.provider", settings.provider);
        Provider provider = Provider.fromString(providerStr);

        String rawOllamaUrl = getFlagOrEnvOrProp(args, "--ollama-url", "OLLAMA_URL", localProps, "ollama.url", settings.ollamaUrl);
        OllamaUrl ollamaUrlObj = OllamaUrl.parse(rawOllamaUrl);
        String ollamaUrl = ollamaUrlObj.getNormalizedUrl();
        if (provider == Provider.OLLAMA && ollamaUrlObj.isRemote()) {
            System.err.println("WARNING: Ollama URL (" + ollamaUrl + ") is remote. Screenshots will travel over the network.");
        }

        String ollamaModel = getFlagOrEnvOrProp(args, "--ollama-model", "OLLAMA_MODEL", localProps, "ollama.model", settings.ollamaModel);
        int ollamaNumCtx = parseInt(getFlagOrEnvOrProp(args, "--num-ctx", null, localProps, "ollama.num.ctx", String.valueOf(settings.ollamaNumCtx)));
        if (ollamaNumCtx <= 0) ollamaNumCtx = 8192;

        int ollamaRequestTimeoutSeconds = parseInt(getFlagOrEnvOrProp(args, "--ollama-timeout", null, localProps, "ollama.timeout", String.valueOf(settings.ollamaRequestTimeoutSeconds)));
        if (ollamaRequestTimeoutSeconds <= 0) ollamaRequestTimeoutSeconds = 300;

        String ollamaKeepAlive = settings.ollamaKeepAlive != null && !settings.ollamaKeepAlive.isEmpty() ? settings.ollamaKeepAlive : "10m";
        int ollamaMaxImageWidth = settings.ollamaMaxImageWidth > 0 ? settings.ollamaMaxImageWidth : 1024;
        double ollamaTemperature = settings.ollamaTemperature >= 0 ? settings.ollamaTemperature : 0.2;
        boolean allowCloudFallback = settings.allowCloudFallback;

        String model = getFlagOrEnvOrProp(args, "--model", "GEMINI_MODEL", localProps, "gemini.model", settings.model);
        if (model.contains(" ")) {
            throw new IllegalArgumentException("Model ID cannot contain spaces. Use --list-models to find the exact ID.");
        }

        int maxIterations = parseInt(getFlagOrEnvOrProp(args, "--max-iterations", null, localProps, "max.iterations", String.valueOf(settings.maxIterations)));
        maxIterations = Math.max(1, Math.min(10, maxIterations));

        int defaultTimeout = (provider == Provider.OLLAMA) ? 600 : settings.timeoutSeconds;
        int timeoutSeconds;
        if (hasFlagWithValue(args, "--timeout-seconds")) {
            timeoutSeconds = parseInt(getFlagOrEnvOrProp(args, "--timeout-seconds", null, localProps, "timeout.seconds", String.valueOf(defaultTimeout)));
        } else {
            timeoutSeconds = defaultTimeout;
        }

        int defaultMinInterval = (provider == Provider.OLLAMA) ? 0 : settings.minCallInterval;
        int minCallInterval;
        if (hasFlagWithValue(args, "--min-call-interval")) {
            minCallInterval = parseInt(getFlagOrEnvOrProp(args, "--min-call-interval", null, localProps, "min.call.interval", String.valueOf(defaultMinInterval)));
        } else {
            minCallInterval = defaultMinInterval;
        }

        String grid = getFlagOrEnvOrProp(args, "--grid", null, localProps, "grid", settings.grid);
        int countdown = parseInt(getFlagOrEnvOrProp(args, "--countdown", null, localProps, "countdown", "5"));

        boolean dryRun = hasFlag(args, "--dry-run") || Boolean.parseBoolean(getFlagOrEnvOrProp(null, null, null, localProps, "dry.run", "false"));
        boolean confirmAll = hasFlag(args, "--confirm-all") || Boolean.parseBoolean(getFlagOrEnvOrProp(null, null, null, localProps, "confirm.all", String.valueOf(settings.confirmAll)));
        boolean saveDebugFrames = !hasFlag(args, "--no-debug-frames") && Boolean.parseBoolean(getFlagOrEnvOrProp(null, null, null, localProps, "save.debug.frames", String.valueOf(settings.saveDebugFrames)));
        String thinkingLevel = getFlagOrEnvOrProp(args, "--thinking-level", null, localProps, "thinking.level", settings.thinkingLevel);

        String fallbackModelsStr = getFlagOrEnvOrProp(args, "--fallback-models", null, localProps, "fallback.models", String.join(",", settings.fallbackModels));
        List<String> fallbackModels = Arrays.stream(fallbackModelsStr.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
                
        String mockLlmFile = getFlagOrEnvOrProp(args, "--mock-llm", null, null, null, null);

        String allowlistStr = localProps.getProperty("app.allowlist", "notepad,calc,mspaint,chrome,msedge,explorer");
        List<String> appAllowlist = Arrays.stream(allowlistStr.split(","))
                .map(String::trim)
                .collect(Collectors.toList());

        return new AppConfig(
                apiKey,
                model,
                fallbackModels,
                mockLlmFile,
                settings.dailyQuotaSoftLimit,
                maxIterations,
                3, // max actions per model response
                25, // max total actions per task
                timeoutSeconds,
                minCallInterval,
                grid,
                1280, // max image width sent to Gemini model
                countdown,
                dryRun,
                confirmAll,
                saveDebugFrames,
                appAllowlist,
                thinkingLevel,
                provider,
                ollamaUrl,
                ollamaModel,
                ollamaNumCtx,
                ollamaKeepAlive,
                ollamaRequestTimeoutSeconds,
                ollamaMaxImageWidth,
                ollamaTemperature,
                allowCloudFallback
        );
    }

    private static String getFlagOrEnvOrProp(String[] args, String flag, String envVar, Properties props, String propKey, String defaultValue) {
        if (args != null && flag != null) {
            for (int i = 0; i < args.length - 1; i++) {
                if (args[i].equals(flag)) {
                    return args[i + 1];
                }
            }
        }
        if (envVar != null) {
            String envValue = System.getenv(envVar);
            if (envValue != null && !envValue.isEmpty()) {
                return envValue;
            }
        }
        if (props != null && propKey != null) {
            String propValue = props.getProperty(propKey);
            if (propValue != null && !propValue.isEmpty()) {
                return propValue;
            }
        }
        return defaultValue;
    }

    private static boolean hasFlag(String[] args, String flag) {
        if (args == null) return false;
        for (String arg : args) {
            if (arg.equals(flag)) return true;
        }
        return false;
    }

    private static boolean hasFlagWithValue(String[] args, String flag) {
        if (args == null || flag == null) return false;
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals(flag)) return true;
        }
        return false;
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}

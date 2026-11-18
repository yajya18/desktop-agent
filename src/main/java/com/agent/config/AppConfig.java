package com.agent.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

import com.agent.llm.Provider;
import com.agent.vision.SetOfMarksAnnotator;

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
        boolean allowCloudFallback,
        boolean confirmRiskyActions,
        List<String> ollamaFallbackModels
) {

    /** Compatibility constructor: risky actions confirmed, no Ollama fallback models. */
    public AppConfig(String apiKey, String model, List<String> fallbackModels, String mockLlmFile,
                     int dailyQuotaSoftLimit, int maxIterations, int maxActionsPerResponse, int maxTotalActions,
                     int timeoutSeconds, int minCallInterval, String grid, int maxImageWidth, int countdown,
                     boolean dryRun, boolean confirmAll, boolean saveDebugFrames, List<String> appAllowlist,
                     String thinkingLevel, Provider provider, String ollamaUrl, String ollamaModel,
                     int ollamaNumCtx, String ollamaKeepAlive, int ollamaRequestTimeoutSeconds,
                     int ollamaMaxImageWidth, double ollamaTemperature, boolean allowCloudFallback) {
        this(apiKey, model, fallbackModels, mockLlmFile, dailyQuotaSoftLimit, maxIterations, maxActionsPerResponse,
                maxTotalActions, timeoutSeconds, minCallInterval, grid, maxImageWidth, countdown, dryRun, confirmAll,
                saveDebugFrames, appAllowlist, thinkingLevel, provider, ollamaUrl, ollamaModel, ollamaNumCtx,
                ollamaKeepAlive, ollamaRequestTimeoutSeconds, ollamaMaxImageWidth, ollamaTemperature,
                allowCloudFallback, true, List.of());
    }

    /** Same config with dry run switched on or off (the GUI's Dry run checkbox). */
    public AppConfig withDryRun(boolean dry) {
        return new AppConfig(apiKey, model, fallbackModels, mockLlmFile, dailyQuotaSoftLimit, maxIterations,
                maxActionsPerResponse, maxTotalActions, timeoutSeconds, minCallInterval, grid, maxImageWidth,
                countdown, dry, confirmAll, saveDebugFrames, appAllowlist, thinkingLevel, provider, ollamaUrl,
                ollamaModel, ollamaNumCtx, ollamaKeepAlive, ollamaRequestTimeoutSeconds, ollamaMaxImageWidth,
                ollamaTemperature, allowCloudFallback, confirmRiskyActions, ollamaFallbackModels);
    }

    @Override
    public String toString() {
        return "AppConfig{" +
                "apiKey='***MASKED***'" +
                ", model='" + model + '\'' +
                ", provider=" + provider +
                ", ollamaUrl='" + ollamaUrl + '\'' +
                ", ollamaModel='" + ollamaModel + '\'' +
                ", fallbackModels=" + fallbackModels +
                ", ollamaFallbackModels=" + ollamaFallbackModels +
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
        if (apiKey != null) {
            apiKey = apiKey.trim();
            if (apiKey.isEmpty()) apiKey = null;
        }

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
        int ollamaNumCtx = parseIntArg(getFlagOrEnvOrProp(args, "--num-ctx", null, localProps, "ollama.num.ctx", String.valueOf(settings.ollamaNumCtx)), "--num-ctx");
        if (ollamaNumCtx <= 0) ollamaNumCtx = 8192;

        int ollamaRequestTimeoutSeconds = parseIntArg(getFlagOrEnvOrProp(args, "--ollama-timeout", null, localProps, "ollama.timeout", String.valueOf(settings.ollamaRequestTimeoutSeconds)), "--ollama-timeout");
        if (ollamaRequestTimeoutSeconds <= 0) ollamaRequestTimeoutSeconds = 300;

        String ollamaKeepAlive = settings.ollamaKeepAlive != null && !settings.ollamaKeepAlive.isEmpty() ? settings.ollamaKeepAlive : "10m";
        int ollamaMaxImageWidth = settings.ollamaMaxImageWidth > 0 ? settings.ollamaMaxImageWidth : 1024;
        double ollamaTemperature = settings.ollamaTemperature >= 0 ? settings.ollamaTemperature : 0.2;
        boolean allowCloudFallback = settings.allowCloudFallback;

        String model = getFlagOrEnvOrProp(args, "--model", "GEMINI_MODEL", localProps, "gemini.model", settings.model);
        if (model.contains(" ")) {
            throw new IllegalArgumentException("Model ID cannot contain spaces. Use --list-models to find the exact ID.");
        }

        int maxIterations = parseIntArg(getFlagOrEnvOrProp(args, "--max-iterations", null, localProps, "max.iterations", String.valueOf(settings.maxIterations)), "--max-iterations");
        maxIterations = Math.max(1, Math.min(10, maxIterations));

        int defaultTimeout = (provider == Provider.OLLAMA) ? 600 : settings.timeoutSeconds;
        int timeoutSeconds = parseIntArg(getFlagOrEnvOrProp(args, "--timeout-seconds", null, localProps, "timeout.seconds", String.valueOf(defaultTimeout)), "--timeout-seconds");
        if (timeoutSeconds <= 0) {
            throw new IllegalArgumentException("--timeout-seconds must be greater than 0, got: " + timeoutSeconds);
        }

        int defaultMinInterval = (provider == Provider.OLLAMA) ? 0 : settings.minCallInterval;
        int minCallInterval = parseIntArg(getFlagOrEnvOrProp(args, "--min-call-interval", null, localProps, "min.call.interval", String.valueOf(defaultMinInterval)), "--min-call-interval");
        if (minCallInterval < 0) {
            throw new IllegalArgumentException("--min-call-interval cannot be negative, got: " + minCallInterval);
        }

        String grid = getFlagOrEnvOrProp(args, "--grid", null, localProps, "grid", settings.grid);
        SetOfMarksAnnotator.parseGrid(grid); // fail fast with a clear message
        grid = grid.trim().toLowerCase();
        int countdown = parseIntArg(getFlagOrEnvOrProp(args, "--countdown", null, localProps, "countdown", "5"), "--countdown");
        if (countdown < 0) {
            throw new IllegalArgumentException("--countdown cannot be negative, got: " + countdown);
        }

        boolean dryRun = hasFlag(args, "--dry-run") || Boolean.parseBoolean(getFlagOrEnvOrProp(null, null, null, localProps, "dry.run", "false"));
        boolean confirmAll = hasFlag(args, "--confirm-all") || Boolean.parseBoolean(getFlagOrEnvOrProp(null, null, null, localProps, "confirm.all", String.valueOf(settings.confirmAll)));
        boolean saveDebugFrames = !hasFlag(args, "--no-debug-frames") && Boolean.parseBoolean(getFlagOrEnvOrProp(null, null, null, localProps, "save.debug.frames", String.valueOf(settings.saveDebugFrames)));
        String thinkingLevel = getFlagOrEnvOrProp(args, "--thinking-level", null, localProps, "thinking.level", settings.thinkingLevel);

        String fallbackModelsStr = getFlagOrEnvOrProp(args, "--fallback-models", null, localProps, "fallback.models", String.join(",", settings.fallbackModels));
        List<String> fallbackModels = splitList(fallbackModelsStr, false);

        List<String> ollamaFallbackDefaults = settings.ollamaFallbackModels != null ? settings.ollamaFallbackModels : List.of();
        String ollamaFallbackStr = getFlagOrEnvOrProp(args, "--ollama-fallback-models", null, localProps, "ollama.fallback.models", String.join(",", ollamaFallbackDefaults));
        List<String> ollamaFallbackModels = splitList(ollamaFallbackStr, false);
                
        String mockLlmFile = getFlagOrEnvOrProp(args, "--mock-llm", null, null, null, null);

        String allowlistStr = localProps.getProperty("app.allowlist", "notepad,calc,mspaint,chrome,msedge,explorer");
        List<String> appAllowlist = splitList(allowlistStr, true);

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
                allowCloudFallback,
                settings.confirmRiskyActions,
                ollamaFallbackModels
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

    /** Splits a comma-separated list, trimming and dropping empty entries. */
    private static List<String> splitList(String value, boolean lowerCase) {
        if (value == null) return List.of();
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .map(v -> lowerCase ? v.toLowerCase() : v)
                .filter(v -> !v.isEmpty())
                .collect(Collectors.toList());
    }

    /**
     * Parses a whole number from a flag, env var or config value.
     *
     * @throws IllegalArgumentException naming the option when the value is not a number
     */
    static int parseIntArg(String value, String optionName) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException | NullPointerException e) {
            throw new IllegalArgumentException(optionName + " must be a whole number, got: '" + value + "'");
        }
    }
}

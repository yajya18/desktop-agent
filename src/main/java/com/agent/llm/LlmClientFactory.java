package com.agent.llm;

import com.agent.config.AppConfig;
import com.agent.core.AgentListener;
import java.util.function.BooleanSupplier;

public class LlmClientFactory {

    public static LlmClient create(AppConfig config, Provider provider, String model, AgentListener listener, BooleanSupplier stopChecker) {
        if (config.mockLlmFile() != null && !config.mockLlmFile().isEmpty()) {
            return new MockLlmClient(config.mockLlmFile());
        }

        Provider effectiveProvider = provider != null ? provider : config.provider();
        if (effectiveProvider == Provider.OLLAMA) {
            String ollamaModel = (model != null && !model.isEmpty()) ? model : config.ollamaModel();
            return new OllamaLlmClient(
                    config.ollamaUrl(),
                    ollamaModel,
                    config.ollamaNumCtx(),
                    config.ollamaKeepAlive(),
                    config.ollamaRequestTimeoutSeconds(),
                    config.ollamaTemperature(),
                    stopChecker,
                    listener
            );
        } else {
            RateLimiter limiter = new RateLimiter(config.minCallInterval());
            String geminiModel = (model != null && !model.isEmpty()) ? model : config.model();
            return new VisionLlmClient(config.apiKey(), geminiModel, limiter, config.thinkingLevel(), stopChecker);
        }
    }

    public static LlmClient create(AppConfig config, String model, AgentListener listener, BooleanSupplier stopChecker) {
        return create(config, config.provider(), model, listener, stopChecker);
    }

    public static LlmClient create(AppConfig config, String model, AgentListener listener) {
        return create(config, model, listener, () -> false);
    }

    public static LlmClient create(AppConfig config) {
        String defaultModel = (config.provider() == Provider.OLLAMA) ? config.ollamaModel() : config.model();
        return create(config, defaultModel, null, () -> false);
    }
}

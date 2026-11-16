package com.agent.llm;

public enum Provider {
    GEMINI,
    OLLAMA;

    public static Provider fromString(String value) {
        if (value == null || value.trim().isEmpty()) {
            return GEMINI;
        }
        String clean = value.trim().toUpperCase();
        if ("OLLAMA".equals(clean)) {
            return OLLAMA;
        }
        if ("GEMINI".equals(clean)) {
            return GEMINI;
        }
        throw new IllegalArgumentException("Unknown provider '" + value + "'. Valid options: gemini, ollama");
    }
}

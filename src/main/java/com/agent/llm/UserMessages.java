package com.agent.llm;

public class UserMessages {

    public static String mapError(String model, Exception e) {
        return mapError(Provider.GEMINI, model, e);
    }

    public static String mapError(Provider provider, String model, Exception e) {
        String msg = e.getMessage() != null ? e.getMessage().toLowerCase() : "";

        if (provider == Provider.OLLAMA) {
            if (e instanceof java.net.ConnectException || msg.contains("connection refused") || msg.contains("connect timed out") || msg.contains("failed to connect") || msg.contains("isn't running")) {
                return "Ollama isn't running. Start the Ollama app and try again.";
            }
            if (msg.contains("404") || msg.contains("not found") || msg.contains("isn't installed")) {
                return "Model '" + model + "' isn't installed. Run: ollama pull " + model;
            }
            if (msg.contains("out of memory") || msg.contains("too large") || msg.contains("failed to load") || msg.contains("memory")) {
                return "This model is too large for this PC. Choose a smaller model.";
            }
            if (e instanceof java.net.http.HttpTimeoutException || msg.contains("timeout") || msg.contains("timed out")) {
                return "The local model took too long. Try a smaller model, a smaller image width, or raise the timeout.";
            }
            if (msg.contains("truncated") || msg.contains("done_reason: length")) {
                return "Ollama model output was truncated. Try a simpler task or smaller prompt.";
            }
            return "An unexpected error occurred with Ollama: " + e.getMessage();
        }

        // Only the daily limit counts as "used up". Per-minute 429s also mention "quota"
        // in Google's message, so matching on "quota" alone would wrongly retire the model.
        if (msg.contains("api daily quota exhausted")) {
            return "Your free quota for " + model + " is used up for today. Pick another model in Settings or try again tomorrow.";
        }
        if (msg.contains("429") || msg.contains("too many requests")) {
            return "Too many requests. Waiting a moment.";
        }
        if (msg.contains("503") || msg.contains("overloaded")) {
            return "Google's servers are busy. Retrying...";
        }
        if (msg.contains("400") || msg.contains("401") || msg.contains("403") || msg.contains("api key not valid") || msg.contains("api_key_invalid")) {
            return "Your API key or model isn't accepted. Check Settings.";
        }
        if (e instanceof java.io.IOException || e instanceof InterruptedException || msg.contains("timeout") || msg.contains("network")) {
            return "Can't reach Google. Check your internet connection.";
        }
        return "An unexpected error occurred: " + e.getMessage();
    }

    public static boolean isOllamaFallbackEligible(Exception e) {
        String msg = e.getMessage() != null ? e.getMessage().toLowerCase() : "";
        // Connection refused, timeouts, truncated output, invalid JSON must NEVER fallback
        if (e instanceof java.net.ConnectException || msg.contains("connection refused") || msg.contains("connect timed out")) {
            return false;
        }
        if (e instanceof java.net.http.HttpTimeoutException || msg.contains("timeout") || msg.contains("timed out")) {
            return false;
        }
        if (msg.contains("truncated") || msg.contains("invalid json") || msg.contains("failed to parse")) {
            return false;
        }
        // Model not installed or model load / out of memory CAN fallback
        if (msg.contains("404") || msg.contains("not found") || msg.contains("isn't installed")) {
            return true;
        }
        if (msg.contains("out of memory") || msg.contains("too large") || msg.contains("failed to load") || msg.contains("memory")) {
            return true;
        }
        return false;
    }
}

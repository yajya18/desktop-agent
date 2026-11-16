package com.agent.llm;

import com.agent.core.AgentListener;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

public class OllamaLlmClient implements LlmClient {
    private final String baseUrl;
    private final String model;
    private final int numCtx;
    private final String keepAlive;
    private final int requestTimeoutSeconds;
    private final double temperature;
    private final BooleanSupplier stopChecker;
    private final AgentListener listener;
    private final HttpClient httpClient;
    private final ObjectMapper mapper = new ObjectMapper();

    private boolean firstCall = true;

    public OllamaLlmClient(
            String baseUrl,
            String model,
            int numCtx,
            String keepAlive,
            int requestTimeoutSeconds,
            double temperature,
            BooleanSupplier stopChecker,
            AgentListener listener
    ) {
        String clean = baseUrl != null ? baseUrl.trim() : "http://localhost:11434";
        while (clean.endsWith("/")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        this.baseUrl = clean;
        this.model = model != null ? model.trim() : "";
        this.numCtx = numCtx > 0 ? numCtx : 8192;
        this.keepAlive = keepAlive != null && !keepAlive.isEmpty() ? keepAlive : "10m";
        this.requestTimeoutSeconds = requestTimeoutSeconds > 0 ? requestTimeoutSeconds : 300;
        this.temperature = temperature >= 0 ? temperature : 0.2;
        this.stopChecker = stopChecker != null ? stopChecker : () -> false;
        this.listener = listener;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public OllamaLlmClient(String baseUrl, String model, int requestTimeoutSeconds, BooleanSupplier stopChecker) {
        this(baseUrl, model, 8192, "10m", requestTimeoutSeconds, 0.2, stopChecker, null);
    }

    @Override
    public ActionRequest generateContent(String systemPrompt, String taskPrompt, String base64Image) {
        if (stopChecker.getAsBoolean()) {
            throw new RuntimeException("AgentAbortedException: Stop requested.");
        }

        int timeoutSec = requestTimeoutSeconds;
        if (firstCall) {
            timeoutSec = requestTimeoutSeconds * 2;
            if (listener != null) {
                listener.onWarning("Loading the model, the first step can take a while.");
            }
            firstCall = false;
        }

        return executeWithRetry(systemPrompt, taskPrompt, base64Image, timeoutSec, false);
    }

    private ActionRequest executeWithRetry(String systemPrompt, String taskPrompt, String base64Image, int timeoutSec, boolean isRetry) {
        if (stopChecker.getAsBoolean()) {
            throw new RuntimeException("AgentAbortedException: Stop requested.");
        }

        String requestBody = buildRequestBody(systemPrompt, taskPrompt, base64Image);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/chat"))
                .timeout(Duration.ofSeconds(timeoutSec))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        HttpResponse<String> response;
        try {
            response = sendWithCancellation(request, timeoutSec);
        } catch (ConnectException e) {
            // Connection refused: fail fast immediately, never retry in a loop
            throw new RuntimeException("Ollama isn't running. Start the Ollama app and try again.", e);
        } catch (HttpTimeoutException | TimeoutException e) {
            throw new RuntimeException("The local model took too long. Try a smaller model, a smaller image width, or raise the timeout.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("AgentAbortedException: Interrupted during Ollama call.");
        } catch (Exception e) {
            if (stopChecker.getAsBoolean() || (e.getMessage() != null && e.getMessage().contains("AgentAbortedException"))) {
                throw new RuntimeException("AgentAbortedException: Stop requested.");
            }
            if (e.getCause() instanceof ConnectException) {
                throw new RuntimeException("Ollama isn't running. Start the Ollama app and try again.", e.getCause());
            }
            if (e.getCause() instanceof HttpTimeoutException) {
                throw new RuntimeException("The local model took too long. Try a smaller model, a smaller image width, or raise the timeout.", e.getCause());
            }
            throw new RuntimeException("Failed to call Ollama: " + e.getMessage(), e);
        }

        if (stopChecker.getAsBoolean()) {
            throw new RuntimeException("AgentAbortedException: Stop requested.");
        }

        int status = response.statusCode();

        if (status == 200) {
            try {
                JsonNode root = mapper.readTree(response.body());

                // Check truncation
                String doneReason = root.has("done_reason") ? root.get("done_reason").asText() : "";
                if ("length".equalsIgnoreCase(doneReason)) {
                    if (!isRetry) {
                        if (listener != null) listener.onWarning("Warning: Ollama output truncated (done_reason: length). Retrying once...");
                        return executeWithRetry(systemPrompt, taskPrompt, base64Image, timeoutSec, true);
                    } else {
                        throw new RuntimeException("Ollama response truncated (hit num_predict limit)");
                    }
                }

                if (!root.has("message") || !root.get("message").has("content")) {
                    throw new RuntimeException("Invalid Ollama response structure: missing message.content");
                }

                String content = root.get("message").get("content").asText();
                try {
                    ActionRequest parsed = mapper.readValue(content, ActionRequest.class);
                    if (stopChecker.getAsBoolean()) {
                        throw new RuntimeException("AgentAbortedException: Stop requested.");
                    }
                    return parsed;
                } catch (Exception parseEx) {
                    if (stopChecker.getAsBoolean() || (parseEx.getMessage() != null && parseEx.getMessage().contains("AgentAbortedException"))) {
                        throw new RuntimeException("AgentAbortedException: Stop requested.");
                    }
                    if (!isRetry) {
                        if (listener != null) listener.onWarning("Warning: Invalid JSON returned from Ollama. Retrying once...");
                        return executeWithRetry(systemPrompt, taskPrompt, base64Image, timeoutSec, true);
                    } else {
                        String rawSnippet = content.length() > 500 ? content.substring(0, 500) + "..." : content;
                        throw new RuntimeException("Failed to parse Ollama model output after retry. Raw: " + rawSnippet, parseEx);
                    }
                }
            } catch (IOException jsonEx) {
                if (!isRetry) {
                    if (listener != null) listener.onWarning("Warning: Could not parse Ollama response body. Retrying once...");
                    return executeWithRetry(systemPrompt, taskPrompt, base64Image, timeoutSec, true);
                }
                throw new RuntimeException("Failed to parse Ollama response: " + jsonEx.getMessage(), jsonEx);
            }
        } else if (status == 404) {
            throw new RuntimeException("Model '" + model + "' isn't installed. Run: ollama pull " + model);
        } else if (status >= 500) {
            String body = response.body().toLowerCase();
            if (body.contains("out of memory") || body.contains("too large") || body.contains("memory") || body.contains("failed to load")) {
                throw new RuntimeException("This model is too large for this PC. Choose a smaller model.");
            }
            if (!isRetry) {
                if (listener != null) listener.onWarning("Ollama returned HTTP " + status + ". Retrying once...");
                return executeWithRetry(systemPrompt, taskPrompt, base64Image, timeoutSec, true);
            } else {
                throw new RuntimeException("Ollama server error (HTTP " + status + "): " + response.body());
            }
        } else {
            throw new RuntimeException("Ollama API failed with status " + status + ": " + response.body());
        }
    }

    private HttpResponse<String> sendWithCancellation(HttpRequest request, int timeoutSec) throws Exception {
        CompletableFuture<HttpResponse<String>> future = httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString());

        long start = System.currentTimeMillis();
        long maxWait = timeoutSec * 1000L;
        long lastReportedSec = -1;

        while (!future.isDone()) {
            if (stopChecker.getAsBoolean()) {
                future.cancel(true);
                throw new RuntimeException("AgentAbortedException: Stop requested.");
            }

            long elapsedMs = System.currentTimeMillis() - start;
            if (elapsedMs > maxWait) {
                future.cancel(true);
                throw new HttpTimeoutException("Request timed out after " + timeoutSec + "s");
            }

            long elapsedSec = elapsedMs / 1000L;
            if (elapsedSec != lastReportedSec) {
                lastReportedSec = elapsedSec;
                if (listener != null) {
                    listener.onWaitingForModel((int) elapsedSec);
                }
            }

            try {
                HttpResponse<String> res = future.get(200, TimeUnit.MILLISECONDS);
                if (stopChecker.getAsBoolean()) {
                    throw new RuntimeException("AgentAbortedException: Stop requested.");
                }
                return res;
            } catch (TimeoutException te) {
                // Poll check continues
            } catch (ExecutionException ee) {
                if (stopChecker.getAsBoolean()) {
                    throw new RuntimeException("AgentAbortedException: Stop requested.");
                }
                Throwable cause = ee.getCause();
                if (cause instanceof Exception) throw (Exception) cause;
                throw new RuntimeException(cause);
            }
        }

        if (stopChecker.getAsBoolean() || future.isCancelled()) {
            throw new RuntimeException("AgentAbortedException: Stop requested.");
        }

        try {
            HttpResponse<String> res = future.get();
            if (stopChecker.getAsBoolean()) {
                throw new RuntimeException("AgentAbortedException: Stop requested.");
            }
            return res;
        } catch (ExecutionException ee) {
            if (stopChecker.getAsBoolean()) {
                throw new RuntimeException("AgentAbortedException: Stop requested.");
            }
            Throwable cause = ee.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw new RuntimeException(cause);
        }
    }

    private String buildRequestBody(String systemPrompt, String taskPrompt, String base64Image) {
        ObjectNode root = mapper.createObjectNode();
        root.put("model", model);
        root.put("stream", false);

        ArrayNode messages = root.putArray("messages");

        ObjectNode sysMsg = messages.addObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", systemPrompt);

        ObjectNode userMsg = messages.addObject();
        userMsg.put("role", "user");
        userMsg.put("content", taskPrompt);
        if (base64Image != null && !base64Image.isEmpty()) {
            ArrayNode images = userMsg.putArray("images");
            images.add(base64Image); // raw base64 without data: prefix
        }

        root.set("format", OllamaSchema.buildSchema());
        root.put("keep_alive", keepAlive);

        ObjectNode options = root.putObject("options");
        options.put("temperature", temperature);
        options.put("num_ctx", numCtx);
        options.put("num_predict", 768);

        try {
            return mapper.writeValueAsString(root);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize Ollama request body", e);
        }
    }
}

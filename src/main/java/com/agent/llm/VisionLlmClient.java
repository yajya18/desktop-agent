package com.agent.llm;

import com.agent.config.AppPaths;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

public class VisionLlmClient implements LlmClient {
    /** Output budget without thinking; JSON actions are small. */
    static final int MAX_OUTPUT_TOKENS = 768;
    /** Thinking tokens count against maxOutputTokens, so allow more room when thinking is on. */
    static final int MAX_OUTPUT_TOKENS_WITH_THINKING = 4096;
    /** Raw request/response dumps kept in logs/api; older ones are deleted. */
    static final int MAX_DEBUG_LOG_FILES = 200;
    private static final long REQUEST_TIMEOUT_MS = 60_000;

    private final String apiKey;
    private final String model;
    private final RateLimiter rateLimiter;
    private final String thinkingLevel;
    private final BooleanSupplier stopChecker;
    private final HttpClient httpClient;
    private final ObjectMapper mapper;
    private final Random random = new Random();
    String baseUrl = "https://generativelanguage.googleapis.com"; // Package-private for testing
    File debugLogDir = AppPaths.apiLogsDir(); // Package-private for testing

    public VisionLlmClient(String apiKey, String model, RateLimiter rateLimiter, String thinkingLevel) {
        this(apiKey, model, rateLimiter, thinkingLevel, () -> false);
    }

    public VisionLlmClient(String apiKey, String model, RateLimiter rateLimiter, String thinkingLevel, BooleanSupplier stopChecker) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new IllegalArgumentException("GEMINI_API_KEY is not set. Please set the environment variable or config property.");
        }
        this.apiKey = apiKey.trim();
        this.model = model;
        this.rateLimiter = rateLimiter;
        this.thinkingLevel = thinkingLevel;
        this.stopChecker = stopChecker != null ? stopChecker : () -> false;
        this.mapper = new ObjectMapper();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public ActionRequest generateContent(String systemPrompt, String taskPrompt, String base64Image) {
        rateLimiter.awaitTurn(stopChecker);

        ObjectNode requestBody = mapper.createObjectNode();

        ArrayNode contents = requestBody.putArray("contents");
        ObjectNode content = contents.addObject();
        ArrayNode parts = content.putArray("parts");

        parts.addObject().put("text", taskPrompt);

        ObjectNode imagePart = parts.addObject();
        ObjectNode inlineData = imagePart.putObject("inline_data");
        inlineData.put("mime_type", "image/png");
        inlineData.put("data", base64Image);

        ObjectNode sysInst = requestBody.putObject("system_instruction");
        sysInst.putArray("parts").addObject().put("text", systemPrompt);

        boolean thinking = thinkingLevel != null && !thinkingLevel.isEmpty();
        ObjectNode genConfig = requestBody.putObject("generationConfig");
        genConfig.put("maxOutputTokens", thinking ? MAX_OUTPUT_TOKENS_WITH_THINKING : MAX_OUTPUT_TOKENS);
        genConfig.put("responseMimeType", "application/json");
        genConfig.set("responseSchema", ActionSchema.buildSchema());

        if (thinking) {
            ObjectNode thinkingConfig = genConfig.putObject("thinkingConfig");
            thinkingConfig.put("thinkingLevel", thinkingLevel.toUpperCase());
        }

        String url = this.baseUrl + "/v1beta/models/" + model + ":generateContent";

        int retries = 0;
        int parseRetries = 0;

        while (true) {
            checkStop();
            try {
                String jsonBody = mapper.writeValueAsString(requestBody);

                // Debug log request (strip base64)
                ObjectNode debugBody = requestBody.deepCopy();
                debugBody.withArray("contents").get(0).withArray("parts").get(1).withObject("inline_data").put("data", "<BASE64_OMITTED>");
                logDebug("generateContent_req", mapper.writerWithDefaultPrettyPrinter().writeValueAsString(debugBody));

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("x-goog-api-key", apiKey)
                        .header("Content-Type", "application/json")
                        .timeout(Duration.ofMillis(REQUEST_TIMEOUT_MS))
                        .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                        .build();

                HttpResponse<String> response = sendWithStop(request);

                logDebug("generateContent_res_" + response.statusCode(), response.body());

                if (response.statusCode() == 200) {
                    String text = extractText(response.body());
                    try {
                        return mapper.readValue(text, ActionRequest.class);
                    } catch (Exception e) {
                        if (parseRetries == 0) {
                            parseRetries++;
                            System.err.println("Warning: Invalid JSON returned by the model. Retrying once...");
                            continue; // Retry the whole request
                        }
                        String rawText = text.length() > 500 ? text.substring(0, 500) + "..." : text;
                        throw new RuntimeException("Failed to parse model output after retry. Raw: " + rawText, e);
                    }

                } else if (response.statusCode() == 429 || response.statusCode() >= 500) {
                    JsonNode errorNode;
                    try {
                        errorNode = mapper.readTree(response.body());
                    } catch (Exception e) {
                        errorNode = mapper.createObjectNode();
                    }

                    if (response.statusCode() == 429 && isDailyQuotaError(errorNode)) {
                        throw new RuntimeException("API daily quota exhausted: " + response.body());
                    }

                    int maxRetriesForCode = (response.statusCode() == 503) ? 5 : 3;
                    if (retries >= maxRetriesForCode) {
                        throw new RuntimeException("Max retries exceeded for status " + response.statusCode() + ". Response: " + response.body());
                    }

                    retries++;
                    long delay = (long) Math.pow(2, retries) * 1000 + random.nextInt(1000);
                    long serverDelay = retryDelayMillis(errorNode);
                    if (serverDelay > 0) delay = Math.max(delay, serverDelay);
                    delay = Math.min(delay, 60000);
                    System.err.println("API call failed with " + response.statusCode() + ". Retrying in " + delay + "ms...");
                    sleepWithStop(delay);
                } else {
                    throw new RuntimeException("API failed immediately with status " + response.statusCode() + ": " + response.body());
                }
            } catch (IOException e) {
                if (retries >= 3) {
                    throw new RuntimeException("Max retries exceeded", e);
                }
                retries++;
                long delay = Math.min((long) Math.pow(2, retries) * 1000 + random.nextInt(1000), 30000);
                System.err.println("Network error: " + e.getMessage() + ". Retrying in " + delay + "ms...");
                sleepWithStop(delay);
            }
        }
    }

    /**
     * Pulls the model's JSON text out of a 200 response, skipping "thought" parts.
     * Throws a readable error when the response has no usable text (blocked, empty, cut off).
     */
    String extractText(String body) throws IOException {
        JsonNode root = mapper.readTree(body);
        JsonNode blockReason = root.path("promptFeedback").path("blockReason");
        if (!blockReason.isMissingNode() && !blockReason.isNull()) {
            throw new RuntimeException("Prompt blocked: " + blockReason.asText());
        }
        JsonNode candidates = root.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            throw new RuntimeException("No candidates returned.");
        }
        JsonNode candidate = candidates.get(0);
        String finishReason = candidate.path("finishReason").asText("");
        if ("MAX_TOKENS".equals(finishReason)) {
            throw new RuntimeException("Model hit max tokens limit (finishReason: MAX_TOKENS).");
        }
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (part.path("thought").asBoolean(false)) continue;
            JsonNode text = part.get("text");
            if (text != null && text.isTextual() && !text.asText().trim().isEmpty()) {
                return text.asText();
            }
        }
        throw new RuntimeException("Model returned no text (finishReason: " + (finishReason.isEmpty() ? "unknown" : finishReason) + ").");
    }

    /**
     * True only when Google says a per-day quota ran out. Per-minute limits also return 429
     * with "quota" in the message; those are retried instead of retiring the model for the day.
     */
    static boolean isDailyQuotaError(JsonNode errorNode) {
        for (JsonNode detail : errorNode.path("error").path("details")) {
            for (JsonNode violation : detail.path("violations")) {
                String quotaId = violation.path("quotaId").asText("") + " " + violation.path("quotaMetric").asText("");
                if (quotaId.toLowerCase().contains("perday")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Reads Google's RetryInfo.retryDelay (e.g. "37s"), or 0 if absent. */
    static long retryDelayMillis(JsonNode errorNode) {
        for (JsonNode detail : errorNode.path("error").path("details")) {
            String delay = detail.path("retryDelay").asText("");
            if (delay.endsWith("s")) {
                try {
                    return (long) (Double.parseDouble(delay.substring(0, delay.length() - 1)) * 1000);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return 0;
    }

    private void checkStop() {
        if (stopChecker.getAsBoolean()) {
            throw new RuntimeException("AgentAbortedException: Stop requested.");
        }
    }

    private void sleepWithStop(long millis) {
        long end = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < end) {
            checkStop();
            try {
                Thread.sleep(Math.max(1, Math.min(100, end - System.currentTimeMillis())));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("AgentAbortedException: Interrupted.");
            }
        }
        checkStop();
    }

    /** Sends the request but returns early (cancelling it) if Stop is pressed. */
    private HttpResponse<String> sendWithStop(HttpRequest request) throws IOException {
        CompletableFuture<HttpResponse<String>> future = httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        while (true) {
            if (stopChecker.getAsBoolean()) {
                future.cancel(true);
                throw new RuntimeException("AgentAbortedException: Stop requested.");
            }
            try {
                return future.get(200, TimeUnit.MILLISECONDS);
            } catch (TimeoutException ignored) {
                // keep polling
            } catch (InterruptedException e) {
                future.cancel(true);
                Thread.currentThread().interrupt();
                throw new RuntimeException("AgentAbortedException: Interrupted.");
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                if (cause instanceof IOException) throw (IOException) cause;
                if (cause instanceof RuntimeException) throw (RuntimeException) cause;
                throw new IOException(cause);
            }
        }
    }

    public java.util.List<String> listModelsGui() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/v1beta/models"))
                    .header("x-goog-api-key", apiKey)
                    .timeout(Duration.ofSeconds(30))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                throw new RuntimeException("HTTP " + response.statusCode());
            }

            JsonNode root = mapper.readTree(response.body());
            JsonNode models = root.get("models");
            java.util.List<String> list = new java.util.ArrayList<>();
            if (models != null && models.isArray()) {
                for (JsonNode modelNode : models) {
                    JsonNode methods = modelNode.get("supportedGenerationMethods");
                    boolean hasGenerateContent = false;
                    if (methods != null && methods.isArray()) {
                        for (JsonNode method : methods) {
                            if ("generateContent".equals(method.asText())) {
                                hasGenerateContent = true;
                                break;
                            }
                        }
                    }
                    if (hasGenerateContent) {
                        String name = modelNode.path("name").asText("");
                        if (!name.isEmpty()) list.add(name.replace("models/", ""));
                    }
                }
            }
            return list;
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    public void listModels() {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/v1beta/models"))
                .header("x-goog-api-key", apiKey)
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                JsonNode root = mapper.readTree(response.body());
                for (JsonNode modelNode : root.path("models")) {
                    System.out.println(modelNode.path("name").asText("") + " - " + modelNode.path("displayName").asText(""));
                }
            } else {
                System.err.println("Failed to list models: " + response.statusCode() + " " + response.body());
            }
        } catch (IOException | InterruptedException e) {
            System.err.println("Error listing models: " + e.getMessage());
        }
    }

    private void logDebug(String prefix, String content) {
        try {
            Path dir = debugLogDir.toPath();
            Files.createDirectories(dir);
            Path logFile = dir.resolve(prefix + "_" + System.currentTimeMillis() + ".json");
            Files.writeString(logFile, content);
            pruneDebugLogs(dir.toFile());
        } catch (IOException e) {
            System.err.println("Failed to write debug log: " + e.getMessage());
        }
    }

    /** Keeps only the newest {@link #MAX_DEBUG_LOG_FILES} dumps so the folder doesn't grow forever. */
    static void pruneDebugLogs(File dir) {
        File[] files = dir.listFiles((d, name) -> name.endsWith(".json"));
        if (files == null || files.length <= MAX_DEBUG_LOG_FILES) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).thenComparing(File::getName));
        for (int i = 0; i < files.length - MAX_DEBUG_LOG_FILES; i++) {
            files[i].delete();
        }
    }
}

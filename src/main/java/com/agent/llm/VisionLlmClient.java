package com.agent.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Random;

public class VisionLlmClient implements LlmClient {
    private final String apiKey;
    private final String model;
    private final RateLimiter rateLimiter;
    private final String thinkingLevel;
    private final HttpClient httpClient;
    private final ObjectMapper mapper;
    private final Random random = new Random();
    String baseUrl = "https://generativelanguage.googleapis.com"; // Package-private for testing

    public VisionLlmClient(String apiKey, String model, RateLimiter rateLimiter, String thinkingLevel) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new IllegalArgumentException("GEMINI_API_KEY is not set. Please set the environment variable or config property.");
        }
        this.apiKey = apiKey;
        this.model = model;
        this.rateLimiter = rateLimiter;
        this.thinkingLevel = thinkingLevel;
        this.mapper = new ObjectMapper();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public ActionRequest generateContent(String systemPrompt, String taskPrompt, String base64Image) {
        rateLimiter.awaitTurn();
        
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
        
        ObjectNode genConfig = requestBody.putObject("generationConfig");
        genConfig.put("maxOutputTokens", 768);
        genConfig.put("responseMimeType", "application/json");
        genConfig.set("responseSchema", ActionSchema.buildSchema());
        
        if (thinkingLevel != null && !thinkingLevel.isEmpty()) {
            ObjectNode thinkingConfig = genConfig.putObject("thinkingConfig");
            thinkingConfig.put("thinkingLevel", thinkingLevel.toUpperCase()); // or "low", depending on API spec. Usually it might just be the raw value.
        }
        
        String url = this.baseUrl + "/v1beta/models/" + model + ":generateContent";
        
        int retries = 0;
        int parseRetries = 0;
        
        while (true) {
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
                        .timeout(Duration.ofSeconds(60))
                        .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                
                logDebug("generateContent_res_" + response.statusCode(), response.body());
                
                if (response.statusCode() == 200) {
                    JsonNode root = mapper.readTree(response.body());
                    if (root.has("promptFeedback") && root.get("promptFeedback").has("blockReason")) {
                        throw new RuntimeException("Prompt blocked: " + root.get("promptFeedback").get("blockReason").asText());
                    }
                    if (!root.has("candidates") || root.get("candidates").isEmpty()) {
                        throw new RuntimeException("No candidates returned.");
                    }
                    
                    JsonNode candidate = root.get("candidates").get(0);
                    String finishReason = candidate.has("finishReason") ? candidate.get("finishReason").asText() : "";
                    
                    String text = candidate.get("content").get("parts").get(0).get("text").asText();
                    if (text == null || text.trim().isEmpty()) {
                        throw new RuntimeException("Empty text returned from model.");
                    }
                    
                    try {
                        if ("MAX_TOKENS".equals(finishReason)) {
                            throw new RuntimeException("Model hit max tokens limit.");
                        }
                        return mapper.readValue(text, ActionRequest.class);
                    } catch (Exception e) {
                        if (parseRetries == 0) {
                            parseRetries++;
                            System.err.println("Warning: Incomplete or invalid JSON returned (finishReason: " + finishReason + "). Retrying once...");
                            continue; // Retry the whole request
                        } else {
                            String rawText = text;
                            if (rawText.length() > 500) rawText = rawText.substring(0, 500) + "...";
                            throw new RuntimeException("Failed to parse model output after retry. Raw: " + rawText, e);
                        }
                    }
                    
                } else if (response.statusCode() == 429 || response.statusCode() >= 500) {
                    JsonNode errorNode;
                    try {
                        errorNode = mapper.readTree(response.body());
                    } catch (Exception e) {
                        errorNode = mapper.createObjectNode();
                    }
                    
                    if (response.statusCode() == 429 && errorNode.has("error") && 
                        errorNode.get("error").has("message") &&
                        errorNode.get("error").get("message").asText().toLowerCase().contains("quota")) {
                        throw new RuntimeException("API daily quota exhausted: " + response.body());
                    }
                    
                    int maxRetriesForCode = (response.statusCode() == 503) ? 5 : 3;
                    
                    if (retries >= maxRetriesForCode) {
                        throw new RuntimeException("Max retries exceeded for status " + response.statusCode() + ". Response: " + response.body());
                    }
                    
                    retries++;
                    long delay = (long) Math.pow(2, retries) * 1000 + random.nextInt(1000);
                    delay = Math.min(delay, 30000);
                    System.err.println("API call failed with " + response.statusCode() + ". Retrying in " + delay + "ms...");
                    Thread.sleep(delay);
                } else {
                    throw new RuntimeException("API failed immediately with status " + response.statusCode() + ": " + response.body());
                }
            } catch (IOException | InterruptedException e) {
                if (retries >= 3) {
                    throw new RuntimeException("Max retries exceeded", e);
                }
                retries++;
                long delay = (long) Math.pow(2, retries) * 1000 + random.nextInt(1000);
                delay = Math.min(delay, 30000);
                System.err.println("Network error: " + e.getMessage() + ". Retrying in " + delay + "ms...");
                try { Thread.sleep(delay); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
            }
        }
    }

    public java.util.List<String> listModelsGui() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models"))
                    .header("x-goog-api-key", apiKey)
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
                        String name = modelNode.get("name").asText();
                        list.add(name.replace("models/", ""));
                    }
                }
            }
            return list;
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    public void listModels() {
        String url = "https://generativelanguage.googleapis.com/v1beta/models";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("x-goog-api-key", apiKey)
                .GET()
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                JsonNode root = mapper.readTree(response.body());
                if (root.has("models")) {
                    for (JsonNode modelNode : root.get("models")) {
                        System.out.println(modelNode.get("name").asText() + " - " + modelNode.get("displayName").asText());
                    }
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
            Path runsDir = Paths.get("logs");
            if (!Files.exists(runsDir)) {
                Files.createDirectories(runsDir);
            }
            Path logFile = runsDir.resolve(prefix + "_" + System.currentTimeMillis() + ".json");
            Files.writeString(logFile, content);
        } catch (IOException e) {
            System.err.println("Failed to write debug log: " + e.getMessage());
        }
    }
}

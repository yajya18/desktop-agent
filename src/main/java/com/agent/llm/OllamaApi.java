package com.agent.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class OllamaApi {
    private final String baseUrl;
    private final HttpClient httpClient;
    private final ObjectMapper mapper = new ObjectMapper();

    public enum VisionSupport {
        YES,
        NO,
        UNKNOWN
    }

    public record ModelInfo(String name, VisionSupport visionSupport, long size) {
        public boolean visionCapable() {
            return visionSupport == VisionSupport.YES;
        }
    }

    public OllamaApi(String baseUrl) {
        String clean = baseUrl != null ? baseUrl.trim() : "http://localhost:11434";
        while (clean.endsWith("/")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        this.baseUrl = clean;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public String checkConnection() throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/version"))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new RuntimeException("Ollama version check failed with HTTP " + res.statusCode() + ": " + res.body());
        }
        JsonNode node = mapper.readTree(res.body());
        String version = node.has("version") ? node.get("version").asText() : "unknown";
        if (isBelow050(version)) {
            System.err.println("WARNING: Ollama version (" + version + ") is below 0.5.0. Structured outputs may not work properly.");
        }
        return version;
    }

    public List<ModelInfo> listModels() throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/tags"))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new RuntimeException("Failed to list models with HTTP " + res.statusCode() + ": " + res.body());
        }
        JsonNode root = mapper.readTree(res.body());
        List<ModelInfo> result = new ArrayList<>();
        if (root.has("models") && root.get("models").isArray()) {
            for (JsonNode m : root.get("models")) {
                String name = m.has("name") ? m.get("name").asText() : m.has("model") ? m.get("model").asText() : "";
                if (name.isEmpty()) continue;
                long size = m.has("size") ? m.get("size").asLong() : 0L;
                VisionSupport vision = checkVisionCapability(name);
                result.add(new ModelInfo(name, vision, size));
            }
        }
        return result;
    }

    public boolean isModelInstalled(String modelName) {
        if (modelName == null || modelName.trim().isEmpty()) return false;
        try {
            List<ModelInfo> models = listModels();
            String target = modelName.trim().toLowerCase();
            for (ModelInfo m : models) {
                String n = m.name().toLowerCase();
                if (n.equals(target) || n.equals(target + ":latest") || (target + ":latest").equals(n)) {
                    return true;
                }
            }
        } catch (Exception e) {
            return false;
        }
        return false;
    }

    public VisionSupport checkVisionCapability(String modelName) {
        try {
            String body = mapper.writeValueAsString(mapper.createObjectNode().put("model", modelName));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/show"))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) {
                JsonNode node = mapper.readTree(res.body());
                if (node.has("capabilities") && node.get("capabilities").isArray()) {
                    for (JsonNode cap : node.get("capabilities")) {
                        if ("vision".equalsIgnoreCase(cap.asText())) {
                            return VisionSupport.YES;
                        }
                    }
                    return VisionSupport.NO;
                }
                // Capabilities field is missing: check family or known vision model name
                if (node.has("details") && node.get("details").has("family")) {
                    String fam = node.get("details").get("family").asText().toLowerCase();
                    if (fam.contains("clip") || fam.contains("mllama") || fam.contains("qwen2vl") || fam.contains("vision")) {
                        return VisionSupport.YES;
                    }
                }
                String lower = modelName.toLowerCase();
                if (lower.contains("vision") || lower.contains("vl") || lower.contains("llava") || lower.contains("moondream") || lower.contains("minicpm-v")) {
                    return VisionSupport.YES;
                }
                return VisionSupport.UNKNOWN;
            }
        } catch (Exception ignored) {
        }
        String lower = modelName.toLowerCase();
        if (lower.contains("vision") || lower.contains("vl") || lower.contains("llava") || lower.contains("moondream") || lower.contains("minicpm-v")) {
            return VisionSupport.YES;
        }
        return VisionSupport.UNKNOWN;
    }

    private static boolean isBelow050(String version) {
        if (version == null || version.isEmpty() || version.equalsIgnoreCase("unknown")) return false;
        try {
            String[] parts = version.split("\\.");
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return major == 0 && minor < 5;
        } catch (Exception e) {
            return false;
        }
    }
}

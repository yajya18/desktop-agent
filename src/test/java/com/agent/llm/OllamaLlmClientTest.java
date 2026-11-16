package com.agent.llm;

import com.agent.core.AgentListener;
import com.agent.core.AgentResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

public class OllamaLlmClientTest {

    private HttpServer server;
    private int port;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    public void setup() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.setExecutor(null);
        server.start();
        port = server.getAddress().getPort();
    }

    @AfterEach
    public void teardown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    public void testSuccessfulChatAndPayloadInspection() {
        AtomicReference<String> capturedBody = new AtomicReference<>();

        server.createContext("/api/chat", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            capturedBody.set(body);

            String responseJson = """
            {
              "model": "test-model",
              "done": true,
              "done_reason": "stop",
              "message": {
                "role": "assistant",
                "content": "{\\"actions\\": [{\\"type\\": \\"LAUNCH_APP\\", \\"app\\": \\"notepad\\"}], \\"reason\\": \\"open notepad\\"}"
              }
            }
            """;
            byte[] bytes = responseJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        OllamaLlmClient client = new OllamaLlmClient("http://localhost:" + port, "test-model", 30, () -> false);
        ActionRequest response = client.generateContent("sys", "task", "RAW_BASE64_DATA");

        assertNotNull(response);
        assertEquals("open notepad", response.reason);
        assertEquals(1, response.actions.size());
        assertEquals(ActionRequest.ActionType.LAUNCH_APP, response.actions.get(0).type);

        // Verify request payload
        assertNotNull(capturedBody.get());
        try {
            JsonNode root = mapper.readTree(capturedBody.get());
            assertEquals("test-model", root.get("model").asText());
            assertFalse(root.get("stream").asBoolean());
            assertTrue(root.has("format"));
            assertEquals("object", root.get("format").get("type").asText());

            JsonNode userMsg = root.get("messages").get(1);
            assertEquals("RAW_BASE64_DATA", userMsg.get("images").get(0).asText());
            assertFalse(userMsg.get("images").get(0).asText().startsWith("data:"));

            JsonNode options = root.get("options");
            assertEquals(8192, options.get("num_ctx").asInt());
            assertEquals(768, options.get("num_predict").asInt());

            // Must NOT have Gemini fields
            assertFalse(root.has("generationConfig"));
            assertFalse(root.has("thinkingConfig"));
            assertFalse(root.has("maxOutputTokens"));
        } catch (Exception e) {
            fail("Failed to parse request JSON: " + e.getMessage());
        }
    }

    @Test
    public void testTruncatedResponseRetriedOnceThenError() {
        AtomicInteger attempts = new AtomicInteger(0);

        server.createContext("/api/chat", exchange -> {
            attempts.incrementAndGet();
            String responseJson = """
            {
              "model": "test-model",
              "done": true,
              "done_reason": "length",
              "message": {
                "role": "assistant",
                "content": "{\\"actions\\": [{\\"type\\": \\"WAIT\\""
              }
            }
            """;
            byte[] bytes = responseJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        OllamaLlmClient client = new OllamaLlmClient("http://localhost:" + port, "test-model", 30, () -> false);
        RuntimeException ex = assertThrows(RuntimeException.class, () -> {
            client.generateContent("sys", "task", "img");
        });

        // 1 initial attempt + 1 retry = 2 attempts
        assertEquals(2, attempts.get());
        assertTrue(ex.getMessage().contains("truncated"));
    }

    @Test
    public void testInvalidJsonRetriedOnceThenError() {
        AtomicInteger attempts = new AtomicInteger(0);

        server.createContext("/api/chat", exchange -> {
            attempts.incrementAndGet();
            String responseJson = """
            {
              "model": "test-model",
              "done": true,
              "done_reason": "stop",
              "message": {
                "role": "assistant",
                "content": "Not valid JSON at all!"
              }
            }
            """;
            byte[] bytes = responseJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        OllamaLlmClient client = new OllamaLlmClient("http://localhost:" + port, "test-model", 30, () -> false);
        RuntimeException ex = assertThrows(RuntimeException.class, () -> {
            client.generateContent("sys", "task", "img");
        });

        assertEquals(2, attempts.get());
        assertTrue(ex.getMessage().contains("Failed to parse Ollama model output after retry"));
    }

    @Test
    public void testModelNotFound404() {
        server.createContext("/api/chat", exchange -> {
            String errorJson = "{\"error\": \"model 'nonexistent-model' not found\"}";
            byte[] bytes = errorJson.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(404, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        OllamaLlmClient client = new OllamaLlmClient("http://localhost:" + port, "nonexistent-model", 30, () -> false);
        RuntimeException ex = assertThrows(RuntimeException.class, () -> {
            client.generateContent("sys", "task", "img");
        });

        assertTrue(ex.getMessage().contains("Model 'nonexistent-model' isn't installed. Run: ollama pull nonexistent-model"));
    }

    @Test
    public void testConnectionRefusedFailsFast() {
        // Stop server immediately to simulate Ollama not running
        server.stop(0);

        long start = System.currentTimeMillis();
        OllamaLlmClient client = new OllamaLlmClient("http://localhost:" + port, "test-model", 30, () -> false);
        RuntimeException ex = assertThrows(RuntimeException.class, () -> {
            client.generateContent("sys", "task", "img");
        });

        long elapsed = System.currentTimeMillis() - start;
        // Fast fail: should not retry in a loop
        assertTrue(elapsed < 6000, "Should fail fast on connection refused, took: " + elapsed + "ms");
        assertTrue(ex.getMessage().contains("Ollama isn't running. Start the Ollama app and try again."));
    }

    @Test
    public void testRequestTimeout() {
        server.createContext("/api/chat", exchange -> {
            try {
                // Sleep longer than request timeout
                Thread.sleep(3000);
            } catch (InterruptedException ignored) {}
            exchange.sendResponseHeaders(200, 0);
            exchange.close();
        });

        // Timeout of 1s (cold start 2s, but here firstCall is handled)
        OllamaLlmClient client = new OllamaLlmClient("http://localhost:" + port, "test-model", 8192, "10m", 1, 0.2, () -> false, null);
        RuntimeException ex = assertThrows(RuntimeException.class, () -> {
            client.generateContent("sys", "task", "img");
        });

        assertTrue(ex.getMessage().contains("The local model took too long"));
    }

    @Test
    public void testInFlightCancellation() throws Exception {
        AtomicBoolean stopRequested = new AtomicBoolean(false);

        server.createContext("/api/chat", exchange -> {
            try {
                Thread.sleep(2000);
            } catch (InterruptedException ignored) {}
            String responseJson = "{\"message\": {\"content\": \"{\\\"actions\\\": []}\"}}";
            byte[] bytes = responseJson.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        OllamaLlmClient client = new OllamaLlmClient("http://localhost:" + port, "test-model", 8192, "10m", 10, 0.2, stopRequested::get, null);

        // Schedule stop flag activation after 400ms
        new Thread(() -> {
            try {
                Thread.sleep(400);
                stopRequested.set(true);
            } catch (InterruptedException ignored) {}
        }).start();

        long start = System.currentTimeMillis();
        RuntimeException ex = assertThrows(RuntimeException.class, () -> {
            client.generateContent("sys", "task", "img");
        });

        long elapsed = System.currentTimeMillis() - start;
        assertTrue(elapsed < 1800, "Should abort quickly when stop flag is set, took: " + elapsed + "ms");
        assertTrue(ex.getMessage().contains("AgentAbortedException"));
    }
}

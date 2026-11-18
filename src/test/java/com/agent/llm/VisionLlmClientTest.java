package com.agent.llm;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class VisionLlmClientTest {

    private HttpServer server;
    private VisionLlmClient client;
    private AtomicInteger requestCount;

    @BeforeEach
    public void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        requestCount = new AtomicInteger(0);
        
        client = new VisionLlmClient("test-key", "test-model", new RateLimiter(0), "low");
        client.baseUrl = "http://localhost:" + server.getAddress().getPort();
        client.debugLogDir = java.nio.file.Files.createTempDirectory("gemini-logs").toFile();
    }

    @AfterEach
    public void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    public void testRetryOn503() throws Exception {
        server.createContext("/v1beta/models/test-model:generateContent", exchange -> {
            int count = requestCount.incrementAndGet();
            if (count < 3) {
                exchange.sendResponseHeaders(503, -1);
            } else {
                String resp = "{\"candidates\": [{\"finishReason\": \"STOP\", \"content\": {\"parts\": [{\"text\": \"{\\\"actions\\\":[{\\\"type\\\":\\\"DONE\\\"}]}\"}]}}]}";
                exchange.sendResponseHeaders(200, resp.length());
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(resp.getBytes());
                }
            }
        });
        server.start();

        ActionRequest req = client.generateContent("sys", "task", "b64");
        assertNotNull(req);
        assertEquals(3, requestCount.get()); // Failed twice, succeeded third time
    }
    
    @Test
    public void testNoRetryOn400() throws Exception {
        server.createContext("/v1beta/models/test-model:generateContent", exchange -> {
            requestCount.incrementAndGet();
            String resp = "{\"error\": {\"message\": \"Bad Request\"}}";
            exchange.sendResponseHeaders(400, resp.length());
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp.getBytes());
            }
        });
        server.start();

        assertThrows(RuntimeException.class, () -> client.generateContent("sys", "task", "b64"));
        assertEquals(1, requestCount.get()); // Should not retry on 400
    }
}

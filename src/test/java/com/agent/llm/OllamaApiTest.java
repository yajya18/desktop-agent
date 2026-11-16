package com.agent.llm;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class OllamaApiTest {

    private static HttpServer server;
    private static int port;
    private static volatile String showResponseJson = "";

    @BeforeAll
    public static void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        port = server.getAddress().getPort();

        server.createContext("/api/version", exchange -> {
            byte[] b = "{\"version\":\"0.5.4\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, b.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(b);
            }
        });

        server.createContext("/api/tags", exchange -> {
            String tagsJson = """
            {
              "models": [
                {"name": "test-model:latest", "size": 1000}
              ]
            }
            """;
            byte[] b = tagsJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, b.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(b);
            }
        });

        server.createContext("/api/show", exchange -> {
            byte[] b = showResponseJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, b.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(b);
            }
        });

        server.start();
    }

    @AfterAll
    public static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    public void testOfficialVisionCapabilityPresent() {
        OllamaApi api = new OllamaApi("http://127.0.0.1:" + port);
        // Matches official Ollama /api/show response shape
        showResponseJson = """
        {
          "capabilities": ["completion", "vision"],
          "details": {
            "family": "llama",
            "parameter_size": "8B"
          }
        }
        """;

        OllamaApi.VisionSupport support = api.checkVisionCapability("custom-model:latest");
        assertEquals(OllamaApi.VisionSupport.YES, support);
        assertTrue(support == OllamaApi.VisionSupport.YES);
    }

    @Test
    public void testOfficialTextOnlyCapability() {
        OllamaApi api = new OllamaApi("http://127.0.0.1:" + port);
        // capabilities array is present but does not contain vision
        showResponseJson = """
        {
          "capabilities": ["completion"],
          "details": {
            "family": "llama",
            "parameter_size": "8B"
          }
        }
        """;

        OllamaApi.VisionSupport support = api.checkVisionCapability("custom-text-model:latest");
        assertEquals(OllamaApi.VisionSupport.NO, support);
    }

    @Test
    public void testMissingCapabilitiesFieldReturnsUnknown() {
        OllamaApi api = new OllamaApi("http://127.0.0.1:" + port);
        // /api/show response has NO capabilities field and no vision family/keywords
        showResponseJson = """
        {
          "modelfile": "FROM custom",
          "details": {
            "family": "unknown_arch",
            "parameter_size": "7B"
          }
        }
        """;

        OllamaApi.VisionSupport support = api.checkVisionCapability("custom-mystery-model:latest");
        // Must be marked UNKNOWN when field is missing
        assertEquals(OllamaApi.VisionSupport.UNKNOWN, support);

        List<OllamaApi.ModelInfo> models = assertDoesNotThrow(api::listModels);
        assertEquals(1, models.size());
        assertEquals(OllamaApi.VisionSupport.UNKNOWN, models.get(0).visionSupport());
        assertFalse(models.get(0).visionCapable(), "Unknown capability model should not be considered visionCapable");
    }

    @Test
    public void testMissingCapabilitiesFieldWithVisionFamily() {
        OllamaApi api = new OllamaApi("http://127.0.0.1:" + port);
        // capabilities field missing, but details.family has clip
        showResponseJson = """
        {
          "details": {
            "family": "clip",
            "parameter_size": "7B"
          }
        }
        """;

        OllamaApi.VisionSupport support = api.checkVisionCapability("clip-encoder");
        assertEquals(OllamaApi.VisionSupport.YES, support);
    }

    @Test
    public void testServerUnreachableReturnsUnknownForGenericName() {
        // Port where no server is running
        OllamaApi api = new OllamaApi("http://127.0.0.1:59999");
        OllamaApi.VisionSupport support = api.checkVisionCapability("generic-model:latest");
        assertEquals(OllamaApi.VisionSupport.UNKNOWN, support);
    }
}

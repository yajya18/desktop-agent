import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dev-only fake Ollama server for testing DesktopAgent without running Ollama or downloading models.
 * Start directly with: java tools/FakeOllamaServer.java [options]
 */
public class FakeOllamaServer {

    private static int port = 11434;
    private static double delaySeconds = 0.0;
    private static String mode = "ok"; // ok, truncated, invalid-json, not-found, oom
    private static String script = "default"; // default, launch-notepad
    private static final AtomicInteger chatCallCount = new AtomicInteger(0);

    public static void main(String[] args) throws IOException {
        chatCallCount.set(0);
        parseArgs(args);

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);

        server.createContext("/api/version", new VersionHandler());
        server.createContext("/api/tags", new TagsHandler());
        server.createContext("/api/show", new ShowHandler());
        server.createContext("/api/chat", new ChatHandler());

        server.setExecutor(Executors.newCachedThreadPool());
        server.start();

        System.out.println("=================================================");
        System.out.println(" Fake Ollama Server (Dev / Test tool)");
        System.out.println("=================================================");
        System.out.printf("Listening on:  http://127.0.0.1:%d%n", port);
        System.out.printf("Active mode:   %s%n", mode);
        System.out.printf("Active script: %s%n", script);
        System.out.printf("Delay:         %.2f s%n", delaySeconds);
        System.out.println("Fake model:    fake-vision:latest (vision supported)");
        System.out.println("Press Ctrl+C to stop.");
        System.out.println("-------------------------------------------------");
    }

    private static void parseArgs(String[] args) {
        if (args == null) return;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (arg.equals("--help") || arg.equals("-h")) {
                printHelp();
                System.exit(0);
            } else if ((arg.equals("--port") || arg.equals("-p")) && i + 1 < args.length) {
                port = Integer.parseInt(args[++i]);
            } else if ((arg.equals("--delay") || arg.equals("-d")) && i + 1 < args.length) {
                delaySeconds = Double.parseDouble(args[++i]);
            } else if ((arg.equals("--mode") || arg.equals("-m")) && i + 1 < args.length) {
                mode = args[++i].toLowerCase().trim();
            } else if ((arg.equals("--script") || arg.equals("-s")) && i + 1 < args.length) {
                script = args[++i].toLowerCase().trim();
                if (!script.equals("default") && !script.equals("launch-notepad")) {
                    System.err.println("Unknown script: " + script);
                    printHelp();
                    System.exit(1);
                }
            } else if (arg.matches("\\d+")) {
                port = Integer.parseInt(arg);
            }
        }
    }

    private static void printHelp() {
        System.out.println("Usage: java tools/FakeOllamaServer.java [port] [options]");
        System.out.println();
        System.out.println("Options:");
        System.out.println("  --port, -p <port>         Port to listen on (default: 11434)");
        System.out.println("  --delay, -d <seconds>     Artificial delay before responding (default: 0)");
        System.out.println("  --mode, -m <mode>         Response mode for /api/chat (default: ok)");
        System.out.println("                            Modes:");
        System.out.println("                              ok           - Normal structured ActionRequest response");
        System.out.println("                              truncated    - Cut off response (done_reason: length)");
        System.out.println("                              invalid-json - Malformed non-JSON output");
        System.out.println("                              not-found    - HTTP 404 model not found");
        System.out.println("                              oom          - HTTP 500 out of memory error");
        System.out.println("  --script, -s <script>     Stateful action sequence when mode=ok (default: default)");
        System.out.println("                            Scripts:");
        System.out.println("                              default        - Call 1: WAIT 1s; Call 2+: DONE (\"Fake task done\")");
        System.out.println("                              launch-notepad - Call 1: LAUNCH_APP notepad; Call 2: WAIT 1s; Call 3+: DONE");
        System.out.println("  --help, -h                Show this help");
    }

    static class VersionHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            System.out.printf("[GET  %s] Client connected for version check%n", exchange.getRequestURI());
            String response = "{\"version\":\"0.5.4\"}";
            sendJsonResponse(exchange, 200, response);
        }
    }

    static class TagsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            System.out.printf("[GET  %s] Client listing models%n", exchange.getRequestURI());
            String response = """
            {
              "models": [
                {
                  "name": "fake-vision:latest",
                  "model": "fake-vision:latest",
                  "modified_at": "2026-10-15T10:00:00Z",
                  "size": 4200000000,
                  "digest": "sha256:1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef",
                  "details": {
                    "parent_model": "",
                    "format": "gguf",
                    "family": "llama",
                    "families": ["llama", "clip"],
                    "parameter_size": "8B",
                    "quantization_level": "Q4_K_M"
                  }
                }
              ]
            }
            """;
            sendJsonResponse(exchange, 200, response);
        }
    }

    static class ShowHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String body = readBody(exchange);
            String model = extractModel(body);
            System.out.printf("[POST %s] Model capability check: %s%n", exchange.getRequestURI(), model);
            String response = """
            {
              "license": "MIT",
              "modelfile": "FROM fake-vision:latest",
              "parameters": "temperature 0.2",
              "template": "{{ .Prompt }}",
              "capabilities": [
                "completion",
                "vision"
              ],
              "details": {
                "parent_model": "",
                "format": "gguf",
                "family": "llama",
                "families": ["llama", "clip"],
                "parameter_size": "8B",
                "quantization_level": "Q4_K_M"
              },
              "model_info": {
                "general.architecture": "llama",
                "llama.vision.block_count": 16
              }
            }
            """;
            sendJsonResponse(exchange, 200, response);
        }
    }

    static class ChatHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            int callNumber = chatCallCount.incrementAndGet();
            String rawBody = readBody(exchange);
            logChatRequest(callNumber, rawBody);

            if (delaySeconds > 0) {
                try {
                    Thread.sleep((long) (delaySeconds * 1000));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }

            switch (mode) {
                case "truncated": {
                    String resp = """
                    {
                      "model": "fake-vision:latest",
                      "created_at": "2026-10-15T10:00:00Z",
                      "done": true,
                      "done_reason": "length",
                      "message": {
                        "role": "assistant",
                        "content": "{\\"actions\\": [{\\"type\\": \\"WAIT\\""
                      }
                    }
                    """;
                    sendJsonResponse(exchange, 200, resp);
                    break;
                }
                case "invalid-json": {
                    String resp = """
                    {
                      "model": "fake-vision:latest",
                      "created_at": "2026-10-15T10:00:00Z",
                      "done": true,
                      "done_reason": "stop",
                      "message": {
                        "role": "assistant",
                        "content": "Sorry, I cannot produce valid JSON according to your instructions."
                      }
                    }
                    """;
                    sendJsonResponse(exchange, 200, resp);
                    break;
                }
                case "not-found": {
                    String resp = """
                    {
                      "error": "model 'fake-vision:latest' not found, try pulling it first"
                    }
                    """;
                    sendJsonResponse(exchange, 404, resp);
                    break;
                }
                case "oom": {
                    String resp = """
                    {
                      "error": "failed to load model: out of memory (requires 16GB, available 8GB)"
                    }
                    """;
                    sendJsonResponse(exchange, 500, resp);
                    break;
                }
                case "ok":
                default: {
                    String escapedContent = buildOkActionContent(callNumber);
                    String resp = String.format("""
                    {
                      "model": "fake-vision:latest",
                      "created_at": "2026-10-15T10:00:00Z",
                      "done": true,
                      "done_reason": "stop",
                      "message": {
                        "role": "assistant",
                        "content": "%s"
                      }
                    }
                    """, escapedContent);
                    sendJsonResponse(exchange, 200, resp);
                    break;
                }
            }
        }
    }

    private static String buildOkActionContent(int callNumber) {
        if ("launch-notepad".equals(script)) {
            if (callNumber == 1) {
                return "{\\\"actions\\\": [{\\\"type\\\": \\\"LAUNCH_APP\\\", \\\"app\\\": \\\"notepad\\\"}], \\\"reason\\\": \\\"Launch Notepad\\\"}";
            } else if (callNumber == 2) {
                return "{\\\"actions\\\": [{\\\"type\\\": \\\"WAIT\\\", \\\"seconds\\\": 1.0}], \\\"reason\\\": \\\"Wait for Notepad\\\"}";
            } else {
                return "{\\\"actions\\\": [{\\\"type\\\": \\\"DONE\\\", \\\"message\\\": \\\"Fake task done\\\"}], \\\"reason\\\": \\\"Fake task done\\\"}";
            }
        }
        // Default stateful sequence: call 1 -> WAIT 1s, call 2+ -> DONE
        if (callNumber == 1) {
            return "{\\\"actions\\\": [{\\\"type\\\": \\\"WAIT\\\", \\\"seconds\\\": 1.0}], \\\"reason\\\": \\\"Waiting one step\\\"}";
        }
        return "{\\\"actions\\\": [{\\\"type\\\": \\\"DONE\\\", \\\"message\\\": \\\"Fake task done\\\"}], \\\"reason\\\": \\\"Fake task done\\\"}";
    }

    private static String extractModel(String body) {
        if (body == null) return "unknown";
        Pattern modelPattern = Pattern.compile("\"model\"\\s*:\\s*\"([^\"]+)\"");
        Matcher modelMatcher = modelPattern.matcher(body);
        return modelMatcher.find() ? modelMatcher.group(1) : "unknown";
    }

    private static void logChatRequest(int callNumber, String body) {
        String model = extractModel(body);

        Pattern imgPattern = Pattern.compile("\"images\"\\s*:\\s*\\[\\s*\"([^\"]+)\"");
        Matcher imgMatcher = imgPattern.matcher(body);
        int imageLen = 0;
        if (imgMatcher.find()) {
            imageLen = imgMatcher.group(1).length();
        }

        double approxKb = (imageLen * 3.0 / 4.0) / 1024.0;
        System.out.printf("[POST /api/chat] Call #%d | Model: %s | Image size: %d chars (~%.1f KB) | Mode: %s | Script: %s%n",
                callNumber, model, imageLen, approxKb, mode, script);
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void sendJsonResponse(HttpExchange exchange, int statusCode, String responseJson) throws IOException {
        byte[] bytes = responseJson.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        try {
            exchange.sendResponseHeaders(statusCode, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } catch (IOException e) {
            System.out.println("[FakeOllama] Client closed connection before response could be sent: " + e.getMessage());
        }
    }
}

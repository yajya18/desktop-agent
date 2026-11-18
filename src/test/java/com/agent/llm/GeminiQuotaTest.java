package com.agent.llm;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class GeminiQuotaTest {

    private static final String OK = "{\"candidates\": [{\"finishReason\": \"STOP\", \"content\": {\"parts\": [{\"text\": \"{\\\"actions\\\":[{\\\"type\\\":\\\"DONE\\\"}]}\"}]}}]}";
    private static final String PER_MINUTE = "{\"error\":{\"code\":429,\"message\":\"You exceeded your current quota, please check your plan and billing details.\","
            + "\"status\":\"RESOURCE_EXHAUSTED\",\"details\":[{\"@type\":\"type.googleapis.com/google.rpc.QuotaFailure\","
            + "\"violations\":[{\"quotaId\":\"GenerateRequestsPerMinutePerProjectPerModel-FreeTier\"}]}]}}";
    private static final String PER_DAY = "{\"error\":{\"code\":429,\"message\":\"You exceeded your current quota, please check your plan and billing details.\","
            + "\"status\":\"RESOURCE_EXHAUSTED\",\"details\":[{\"@type\":\"type.googleapis.com/google.rpc.QuotaFailure\","
            + "\"violations\":[{\"quotaId\":\"GenerateRequestsPerDayPerProjectPerModel-FreeTier\"}]}]}}";

    @TempDir
    Path logDir;

    private HttpServer server;
    private final AtomicInteger requests = new AtomicInteger();

    @BeforeEach
    public void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
    }

    @AfterEach
    public void tearDown() {
        server.stop(0);
    }

    private VisionLlmClient client(java.util.function.BooleanSupplier stop) {
        VisionLlmClient c = new VisionLlmClient("test-key", "test-model", new RateLimiter(0), "low", stop);
        c.baseUrl = "http://localhost:" + server.getAddress().getPort();
        c.debugLogDir = logDir.toFile();
        return c;
    }

    private void respond(com.sun.net.httpserver.HttpExchange ex, int code, String body) throws java.io.IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(code, b.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(b); }
    }

    @Test
    public void perMinuteLimitIsRetriedNotTreatedAsDaily() {
        server.createContext("/v1beta/models/test-model:generateContent", ex -> {
            if (requests.incrementAndGet() == 1) respond(ex, 429, PER_MINUTE);
            else respond(ex, 200, OK);
        });
        server.start();

        ActionRequest r = client(() -> false).generateContent("sys", "task", "b64");
        assertEquals(ActionRequest.ActionType.DONE, r.actions.get(0).type);
        assertEquals(2, requests.get(), "Per-minute 429 must be retried");
    }

    @Test
    public void perDayLimitStopsImmediately() {
        server.createContext("/v1beta/models/test-model:generateContent", ex -> {
            requests.incrementAndGet();
            respond(ex, 429, PER_DAY);
        });
        server.start();

        RuntimeException e = assertThrows(RuntimeException.class, () -> client(() -> false).generateContent("sys", "task", "b64"));
        assertTrue(e.getMessage().startsWith("API daily quota exhausted"), e.getMessage());
        assertEquals(1, requests.get());
    }

    @Test
    public void stopDuringRetryBackoffAbortsQuickly() {
        AtomicBoolean stop = new AtomicBoolean(false);
        server.createContext("/v1beta/models/test-model:generateContent", ex -> {
            requests.incrementAndGet();
            stop.set(true); // Stop pressed while the client is about to back off
            respond(ex, 503, "{}");
        });
        server.start();

        long t0 = System.currentTimeMillis();
        RuntimeException e = assertThrows(RuntimeException.class, () -> client(stop::get).generateContent("sys", "task", "b64"));
        assertTrue(e.getMessage().contains("AgentAbortedException"), e.getMessage());
        assertTrue(System.currentTimeMillis() - t0 < 1500, "Stop must not wait out the retry backoff");
    }

    @Test
    public void responseWithoutContentGivesReadableError() {
        server.createContext("/v1beta/models/test-model:generateContent", ex -> {
            respond(ex, 200, "{\"candidates\":[{\"finishReason\":\"SAFETY\"}]}");
        });
        server.start();

        RuntimeException e = assertThrows(RuntimeException.class, () -> client(() -> false).generateContent("sys", "task", "b64"));
        assertTrue(e.getMessage().contains("SAFETY"), e.getMessage());
    }

    @Test
    public void thoughtPartsAreSkipped() throws Exception {
        String body = "{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":["
                + "{\"text\":\"thinking...\",\"thought\":true},"
                + "{\"text\":\"{\\\"actions\\\":[]}\"}]}}]}";
        assertEquals("{\"actions\":[]}", client(() -> false).extractText(body));
    }

    @Test
    public void debugLogsArePruned() throws Exception {
        File dir = logDir.toFile();
        for (int i = 0; i < VisionLlmClient.MAX_DEBUG_LOG_FILES + 15; i++) {
            File f = new File(dir, "x_" + String.format("%04d", i) + ".json");
            assertTrue(f.createNewFile());
            f.setLastModified(1_000_000L + i * 1000L);
        }
        VisionLlmClient.pruneDebugLogs(dir);
        File[] left = dir.listFiles();
        assertEquals(VisionLlmClient.MAX_DEBUG_LOG_FILES, left.length);
        assertFalse(new File(dir, "x_0000.json").exists(), "Oldest dumps are removed first");
    }
}

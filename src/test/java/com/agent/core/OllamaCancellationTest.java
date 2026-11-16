package com.agent.core;

import com.agent.config.AppConfig;
import com.agent.executor.OsExecutionEngine;
import com.agent.llm.Provider;
import com.agent.vision.ScreenCapturer;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

public class OllamaCancellationTest {

    private HttpServer server;
    private int port;

    @BeforeEach
    public void setup() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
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
    public void testStopCancelsSlowLocalCallAndRunsNoAction() throws Exception {
        CountDownLatch requestReceived = new CountDownLatch(1);
        AtomicBoolean actionExecuted = new AtomicBoolean(false);

        server.createContext("/api/chat", exchange -> {
            exchange.getRequestBody().readAllBytes();
            requestReceived.countDown();
            try {
                // Simulate a very slow local model (10 seconds)
                Thread.sleep(10000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                return;
            }
            String resp = """
            {
              "model": "fake-vision:latest",
              "done": true,
              "done_reason": "stop",
              "message": {
                "role": "assistant",
                "content": "{\\"actions\\": [{\\"type\\": \\"LAUNCH_APP\\", \\"app\\": \\"notepad\\"}], \\"reason\\": \\"slow response\\"}"
              }
            }
            """;
            byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            try {
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            } catch (IOException ignored) {
                // Client already cancelled
            }
        });

        AppConfig config = new AppConfig(
                null, "gemini-3.5-flash", Collections.emptyList(), null, 20,
                3, 3, 15, 60, 0, "16x9", 1280, 0, true, false, false,
                Collections.emptyList(), "low", Provider.OLLAMA,
                "http://127.0.0.1:" + port, "fake-vision:latest", 8192, "10m", 30, 1024, 0.2, false
        );

        SafetyGuard guard = new SafetyGuard(3, 15, 60);
        OsExecutionEngine engine = new OsExecutionEngine(guard, List.of("notepad"), true) {
            @Override
            public void launchApp(String app) {
                actionExecuted.set(true);
                super.launchApp(app);
            }
        };
        ScreenCapturer capturer = new ScreenCapturer(new Rectangle(0, 0, 320, 240));

        List<Integer> waitingSeconds = Collections.synchronizedList(new ArrayList<>());
        List<AgentResult> finishedResults = Collections.synchronizedList(new ArrayList<>());

        AgentListener listener = new AgentListener() {
            @Override public void onTaskStarted(String task) {}
            @Override public void onIteration(int n) {}
            @Override public void onReason(String reason) {}
            @Override public void onAction(String description) {
                actionExecuted.set(true);
            }
            @Override public void onApprovalRequested(String description) {}
            @Override public void onWarning(String warning) {}
            @Override public void onWaitingForModel(int elapsedSeconds) {
                waitingSeconds.add(elapsedSeconds);
            }
            @Override public void onFinished(AgentResult result) {
                finishedResults.add(result);
            }
        };

        AgentController controller = new AgentController(config, guard, engine, capturer, listener, null, null);

        // Trigger stop shortly after the HTTP request hits the server
        Thread stopper = new Thread(() -> {
            try {
                assertTrue(requestReceived.await(5, TimeUnit.SECONDS));
                Thread.sleep(300);
                guard.requestStop();
            } catch (InterruptedException ignored) {}
        });
        stopper.start();

        long startMs = System.currentTimeMillis();
        AgentResult result = controller.runTask("Test slow cancel");
        long elapsedMs = System.currentTimeMillis() - startMs;

        stopper.join(2000);

        assertEquals(AgentResult.ABORTED, result, "Cancelled slow call must return ABORTED");
        assertTrue(finishedResults.contains(AgentResult.ABORTED), "Listener must receive ABORTED");
        assertFalse(actionExecuted.get(), "No action may run from a cancelled request");
        assertFalse(waitingSeconds.isEmpty(), "Waiting progress updates should have been reported");
        assertTrue(elapsedMs < 4000, "Cancellation must end promptly without waiting for the 10s server sleep (took " + elapsedMs + "ms)");
    }

    @Test
    public void testStopRightAsResponseArrivesExecutesNoAction() {
        AtomicBoolean actionExecuted = new AtomicBoolean(false);
        SafetyGuard guard = new SafetyGuard(3, 15, 60);

        server.createContext("/api/chat", exchange -> {
            exchange.getRequestBody().readAllBytes();
            // Request stop right as server sends valid action response
            guard.requestStop();
            String resp = """
            {
              "model": "fake-vision:latest",
              "done": true,
              "done_reason": "stop",
              "message": {
                "role": "assistant",
                "content": "{\\"actions\\": [{\\"type\\": \\"LAUNCH_APP\\", \\"app\\": \\"notepad\\"}], \\"reason\\": \\"arrived too late\\"}"
              }
            }
            """;
            byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        AppConfig config = new AppConfig(
                null, "gemini-3.5-flash", Collections.emptyList(), null, 20,
                3, 3, 15, 60, 0, "16x9", 1280, 0, true, false, false,
                Collections.emptyList(), "low", Provider.OLLAMA,
                "http://127.0.0.1:" + port, "fake-vision:latest", 8192, "10m", 30, 1024, 0.2, false
        );

        OsExecutionEngine engine = new OsExecutionEngine(guard, List.of("notepad"), true) {
            @Override
            public void launchApp(String app) {
                actionExecuted.set(true);
                super.launchApp(app);
            }
        };
        ScreenCapturer capturer = new ScreenCapturer(new Rectangle(0, 0, 320, 240));
        AgentController controller = new AgentController(config, guard, engine, capturer, null, null, null);

        AgentResult result = controller.runTask("Test stop race");

        assertEquals(AgentResult.ABORTED, result);
        assertFalse(actionExecuted.get(), "No action may run when stop was requested right as response arrived");
    }
}

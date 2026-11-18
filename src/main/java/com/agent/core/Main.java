package com.agent.core;

import com.agent.config.AppConfig;

public class Main {
    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "false");
        
        java.io.File tmpDir = com.agent.config.AppPaths.tmpDir();
        if (!tmpDir.exists()) tmpDir.mkdirs();
        System.setProperty("java.io.tmpdir", tmpDir.getAbsolutePath());

        if (shouldLaunchGui(args)) {
            AppConfig config = null;
            try {
                config = AppConfig.load(args);
            } catch (IllegalArgumentException e) {
                // Still open the GUI so the user can fix it in Settings; Start re-checks the config
                javax.swing.JOptionPane.showMessageDialog(null, e.getMessage(), "Invalid Configuration", javax.swing.JOptionPane.ERROR_MESSAGE);
            }
            startGui(config, args);
            return;
        }

        if (args != null) {
            for (String arg : args) {
                if (arg.equals("--help")) {
                    printHelp();
                    return;
                }
            }
        }

        try {
            AppConfig config = AppConfig.load(args);
            System.out.println("Loaded Configuration:");
            System.out.println("Provider: " + config.provider());
            if (config.provider() == com.agent.llm.Provider.OLLAMA) {
                System.out.println("Ollama URL: " + config.ollamaUrl());
                System.out.println("Ollama Model: " + config.ollamaModel());
                System.out.println("Ollama Num Ctx: " + config.ollamaNumCtx());
                System.out.println("Ollama Timeout: " + config.ollamaRequestTimeoutSeconds() + "s");
            } else {
                System.out.println("Model: " + config.model());
            }
            System.out.println("Max loop iterations: " + config.maxIterations());
            System.out.println("Max actions per response: " + config.maxActionsPerResponse());
            System.out.println("Max total actions: " + config.maxTotalActions());
            System.out.println("Timeout seconds: " + config.timeoutSeconds());
            System.out.println("Min call interval: " + config.minCallInterval());
            System.out.println("Grid: " + config.grid());
            System.out.println("Max image width: " + (config.provider() == com.agent.llm.Provider.OLLAMA ? config.ollamaMaxImageWidth() : config.maxImageWidth()));
            System.out.println("Countdown: " + config.countdown());
            System.out.println("Dry run: " + config.dryRun());
            System.out.println("Confirm all: " + config.confirmAll());
            System.out.println("Save debug frames: " + config.saveDebugFrames());
            System.out.println("App allowlist: " + config.appAllowlist());
            
            if (hasFlag(args, "--check-ollama")) {
                handleCheckOllama(config);
                return;
            }

            if (hasFlag(args, "--benchmark-ollama")) {
                handleBenchmarkOllama(args, config);
                return;
            }

            if (hasFlag(args, "--snapshot")) {
                handleSnapshot(config);
                return;
            }

            if (hasFlag(args, "--calibrate")) {
                handleCalibrate(config);
                return;
            }

            if (hasFlag(args, "--demo-notepad")) {
                handleDemoNotepad(config);
                return;
            }

            if (hasFlag(args, "--panic-test")) {
                handlePanicTest(config);
                return;
            }

            if (hasFlag(args, "--list-models")) {
                handleListModels(config);
                return;
            }
            
            if (hasFlag(args, "--set-key")) {
                String k = getFlagValue(args, "--set-key");
                if (k == null || k.isEmpty()) {
                    java.io.Console console = System.console();
                    if (console != null) {
                        char[] pass = console.readPassword("Enter key: ");
                        k = pass != null ? new String(pass).trim() : "";
                    } else {
                        System.out.println("Enter key:");
                        k = new java.util.Scanner(System.in).nextLine().trim();
                    }
                }
                new com.agent.config.KeyStore().save(k);
                System.out.println("Key saved securely.");
                return;
            }

            if (hasFlag(args, "--clear-key")) {
                new com.agent.config.KeyStore().delete();
                System.out.println("Key deleted.");
                return;
            }

            if (hasFlag(args, "--check-key")) {
                try {
                    String apiKey = config.apiKey();
                    if (apiKey == null) {
                        System.out.println("No key found to check.");
                        return;
                    }
                    java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                            .connectTimeout(java.time.Duration.ofSeconds(10))
                            .build();
                    java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder()
                            .uri(java.net.URI.create("https://generativelanguage.googleapis.com/v1beta/models"))
                            .header("x-goog-api-key", apiKey)
                            .timeout(java.time.Duration.ofSeconds(30))
                            .GET()
                            .build();
                    java.net.http.HttpResponse<String> res = client.send(req, java.net.http.HttpResponse.BodyHandlers.ofString());
                    int code = res.statusCode();
                    if (code == 200) System.out.println("valid");
                    else if (code == 400 || code == 401 || code == 403) System.out.println("key rejected");
                    else if (code == 429) System.out.println("valid but rate limited");
                    else System.out.println("error: " + code);
                } catch (Exception e) {
                    System.out.println("can't reach Google");
                }
                return;
            }

            if (hasFlag(args, "--offline-image")) {
                handleOfflineImage(args, config);
                return;
            }

            String task = getFlagValue(args, "--task");
            if (task != null && !task.isEmpty()) {
                handleLiveTask(task, config);
                return;
            }

            // Interactive mode: prompt Task>, run, repeat
            handleInteractiveMode(config);
            
        } catch (IllegalArgumentException e) {
            System.err.println("Error loading config: " + e.getMessage());
            System.err.println("Use --help for usage information.");
            System.exit(1);
        }
    }

    private static void handleLiveTask(String task, AppConfig config) {
        com.agent.core.SafetyGuard guard = initGuard(config);
        
        // Refuse live actions if hotkey hook failed and not dry-run
        if (!config.dryRun() && !guard.isRegistered()) {
            System.err.println("ERROR: Global hotkey could not be registered. Live actions are blocked for safety.");
            System.err.println("Use --dry-run to test without executing actions.");
            System.exit(1);
        }
        
        com.agent.executor.OsExecutionEngine engine = new com.agent.executor.OsExecutionEngine(
                guard, config.appAllowlist(), config.dryRun()
        );
        
        if (!config.dryRun()) {
            runCountdown(config.countdown());
        }
        
        com.agent.core.ConsoleListener listener = new com.agent.core.ConsoleListener();
        com.agent.core.AgentController controller = new com.agent.core.AgentController(config, guard, engine, listener);
        AgentResult result = controller.runTask(task);
        System.exit(exitCodeFor(result));
    }

    /** 0 when the task finished (or the dry run completed), 1 for every other outcome. */
    static int exitCodeFor(AgentResult result) {
        return (result == AgentResult.DONE || result == AgentResult.DRY_RUN_COMPLETE) ? 0 : 1;
    }

    private static void handleInteractiveMode(AppConfig config) {
        System.out.println("\nInteractive mode. Type a task and press Enter. Type 'exit' to quit.");
        
        com.agent.core.SafetyGuard guard = initGuard(config);
        
        if (!config.dryRun() && !guard.isRegistered()) {
            System.err.println("ERROR: Global hotkey could not be registered. Live actions are blocked for safety.");
            System.err.println("Use --dry-run to test without executing actions.");
            System.exit(1);
        }
        
        com.agent.executor.OsExecutionEngine engine = new com.agent.executor.OsExecutionEngine(
                guard, config.appAllowlist(), config.dryRun()
        );
        
        java.util.Scanner scanner = new java.util.Scanner(System.in);
        while (true) {
            System.out.print("\nTask> ");
            if (!scanner.hasNextLine()) { // Ctrl+Z / end of input
                System.out.println("\nGoodbye.");
                break;
            }
            String task = scanner.nextLine().trim();
            if (task.isEmpty()) continue;
            if (task.equalsIgnoreCase("exit")) {
                System.out.println("Goodbye.");
                break;
            }
            
            if (!config.dryRun()) {
                runCountdown(config.countdown());
            }
            
            com.agent.core.ConsoleListener listener = new com.agent.core.ConsoleListener();
            com.agent.core.AgentController controller = new com.agent.core.AgentController(config, guard, engine, listener);
            controller.runTask(task);
        }
        System.exit(0);
    }

    private static com.agent.core.SafetyGuard initGuard(AppConfig config) {
        com.agent.core.SafetyGuard guard = new com.agent.core.SafetyGuard(
                config.maxIterations(), config.maxTotalActions(), config.timeoutSeconds()
        );
        guard.initialize();
        return guard;
    }

    private static void runCountdown(int seconds) {
        System.out.println("\n*** PANIC HOTKEY: Ctrl+Alt+Shift+Q ***");
        System.out.println("Minimize this terminal now if needed.");
        for (int i = seconds; i > 0; i--) {
            System.out.println("Starting in " + i + "...");
            try { Thread.sleep(1000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        System.out.println("Go!\n");
    }

    private static boolean hasFlag(String[] args, String flag) {
        if (args == null) return false;
        for (String arg : args) {
            if (arg.equals(flag)) return true;
        }
        return false;
    }

    private static String getFlagValue(String[] args, String flag) {
        if (args == null) return null;
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals(flag)) return args[i+1];
        }
        return null;
    }

    public static boolean shouldLaunchGui(String[] args) {
        if (args == null || args.length == 0) return true;
        for (String arg : args) {
            if (arg.equals("--gui")) return true;
        }
        return false;
    }

    private static void startGui(AppConfig config, String[] args) {
        com.agent.gui.GuiStarter.start(config, args);
    }

    private static void handleListModels(AppConfig config) {
        if (config.provider() == com.agent.llm.Provider.OLLAMA) {
            com.agent.llm.OllamaApi api = new com.agent.llm.OllamaApi(config.ollamaUrl());
            try {
                java.util.List<com.agent.llm.OllamaApi.ModelInfo> models = api.listModels();
                System.out.println("Installed Ollama models at " + config.ollamaUrl() + ":");
                if (models.isEmpty()) {
                    System.out.println("  (None installed. Run: ollama pull <model>)");
                } else {
                    for (com.agent.llm.OllamaApi.ModelInfo m : models) {
                        String tag = switch (m.visionSupport()) {
                            case YES -> " [VISION CAPABLE]";
                            case NO -> " [NO VISION DETECTED]";
                            case UNKNOWN -> " [CAPABILITY UNKNOWN]";
                        };
                        System.out.println("  - " + m.name() + tag);
                    }
                }
            } catch (Exception e) {
                System.err.println("Failed to connect to Ollama at " + config.ollamaUrl() + ": " + e.getMessage());
                System.err.println("Ollama isn't running. Start the Ollama app and try again.");
            }
        } else {
            com.agent.llm.RateLimiter limiter = new com.agent.llm.RateLimiter(0);
            com.agent.llm.VisionLlmClient client = new com.agent.llm.VisionLlmClient(config.apiKey(), config.model(), limiter, config.thinkingLevel());
            client.listModels();
        }
    }

    private static void handleCheckOllama(AppConfig config) {
        System.out.println("Checking Ollama connection at " + config.ollamaUrl() + "...");
        com.agent.llm.OllamaApi api = new com.agent.llm.OllamaApi(config.ollamaUrl());
        try {
            String version = api.checkConnection();
            System.out.println("Ollama version: " + version);
            java.util.List<com.agent.llm.OllamaApi.ModelInfo> models = api.listModels();
            System.out.println("Installed models (" + models.size() + "):");
            for (com.agent.llm.OllamaApi.ModelInfo m : models) {
                String cap = switch (m.visionSupport()) {
                    case YES -> " (vision supported)";
                    case NO -> " (text-only/no vision detected)";
                    case UNKNOWN -> " (capability unknown)";
                };
                System.out.println("  - " + m.name() + cap);
            }
            String configured = config.ollamaModel();
            if (configured != null && !configured.isEmpty()) {
                boolean installed = api.isModelInstalled(configured);
                System.out.println("Configured model '" + configured + "': " + (installed ? "INSTALLED" : "NOT INSTALLED (Run: ollama pull " + configured + ")"));
            } else {
                System.out.println("No Ollama model configured. (Use --ollama-model <name> or pick in settings)");
            }
        } catch (Exception e) {
            String err = e.getMessage() != null ? e.getMessage() : (e.getCause() != null && e.getCause().getMessage() != null ? e.getCause().getMessage() : e.getClass().getSimpleName());
            System.err.println("Ollama check failed: " + err);
            System.err.println("Ollama isn't running. Start the Ollama app and try again.");
        }
    }

    private static void handleBenchmarkOllama(String[] args, AppConfig config) {
        String imagePath = getFlagValue(args, "--benchmark-ollama");
        String task = getFlagValue(args, "--task");
        if (task == null || task.isEmpty()) {
            task = "Benchmark test task";
        }

        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.File(imagePath));
            if (img == null) throw new RuntimeException("Could not read image: " + imagePath);

            com.agent.vision.SetOfMarksAnnotator annotator = new com.agent.vision.SetOfMarksAnnotator(config.grid(), config.ollamaMaxImageWidth());
            com.agent.vision.AnnotatedFrame frame = annotator.annotate(img);

            String sysPrompt = com.agent.llm.PromptTemplates.forLocalModel(frame.cols(), frame.rows(), config.appAllowlist(), config.maxActionsPerResponse());
            String taskPrompt = com.agent.llm.PromptTemplates.buildTaskPrompt(task, "");
            String imagePayload = frame.toBase64Jpeg(0.85f);

            com.agent.llm.OllamaLlmClient client = new com.agent.llm.OllamaLlmClient(
                    config.ollamaUrl(),
                    config.ollamaModel(),
                    config.ollamaNumCtx(),
                    config.ollamaKeepAlive(),
                    config.ollamaRequestTimeoutSeconds(),
                    config.ollamaTemperature(),
                    () -> false,
                    null
            );

            System.out.println("Benchmarking Ollama model '" + config.ollamaModel() + "' with 3 iterations (no actions executed)...");
            for (int r = 1; r <= 3; r++) {
                System.out.println("--- Benchmark Run " + r + " ---");
                long t0 = System.currentTimeMillis();
                com.agent.llm.ActionRequest response = client.generateContent(sysPrompt, taskPrompt, imagePayload);
                long elapsed = System.currentTimeMillis() - t0;
                System.out.println("Latency: " + elapsed + "ms");
                System.out.println("Reason: " + (response.reason != null ? response.reason : ""));
                System.out.println("Parsed actions (" + response.actions.size() + "):");
                for (com.agent.llm.ActionRequest.ActionItem item : response.actions) {
                    System.out.println("  " + formatAction(item));
                }
            }
            System.out.println("No actions were executed.");
        } catch (Exception e) {
            System.err.println("Benchmark failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void handleOfflineImage(String[] args, AppConfig config) {
        String imagePath = getFlagValue(args, "--offline-image");
        String task = getFlagValue(args, "--task");
        if (task == null || task.isEmpty()) {
            System.err.println("Error: --task is required with --offline-image");
            return;
        }
        
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.File(imagePath));
            if (img == null) throw new RuntimeException("Could not read image: " + imagePath);
            
            int maxWidth = (config.provider() == com.agent.llm.Provider.OLLAMA) ? config.ollamaMaxImageWidth() : config.maxImageWidth();
            com.agent.vision.SetOfMarksAnnotator annotator = new com.agent.vision.SetOfMarksAnnotator(config.grid(), maxWidth);
            com.agent.vision.AnnotatedFrame frame = annotator.annotate(img);
            
            String model = (config.provider() == com.agent.llm.Provider.OLLAMA) ? config.ollamaModel() : config.model();
            com.agent.llm.LlmClient client = com.agent.llm.LlmClientFactory.create(config, model, null, () -> false);
            
            String sysPrompt;
            String imagePayload;
            if (config.provider() == com.agent.llm.Provider.OLLAMA) {
                sysPrompt = com.agent.llm.PromptTemplates.forLocalModel(frame.cols(), frame.rows(), config.appAllowlist(), config.maxActionsPerResponse());
                imagePayload = frame.toBase64Jpeg(0.85f);
            } else {
                sysPrompt = com.agent.llm.PromptTemplates.buildSystemPrompt(frame.cols(), frame.rows(), config.appAllowlist(), config.maxActionsPerResponse());
                imagePayload = frame.toBase64Png();
            }
            String taskPrompt = com.agent.llm.PromptTemplates.buildTaskPrompt(task, "");
            
            System.out.println("Sending to " + config.provider() + " model (" + model + ")...");
            com.agent.llm.ActionRequest response = client.generateContent(sysPrompt, taskPrompt, imagePayload);
            response.validate(config.maxActionsPerResponse());
            String reason = response.reason != null ? response.reason : "";
            if (reason.length() > 120) {
                reason = reason.substring(0, 120) + "...";
            }
            System.out.println("Reason: " + reason);
            for (com.agent.llm.ActionRequest.ActionItem item : response.actions) {
                System.out.println(formatAction(item));
            }
            
        } catch (Exception e) {
            System.err.println("Offline image test failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /** Format an action item with all non-null fields for logging. */
    static String formatAction(com.agent.llm.ActionRequest.ActionItem item) {
        StringBuilder sb = new StringBuilder("- Action: " + item.type);
        if (item.mark != null) {
            sb.append(", mark=").append(item.mark);
            sb.append(", offsetX=").append(item.offsetX != null ? item.offsetX : 0.0);
            sb.append(", offsetY=").append(item.offsetY != null ? item.offsetY : 0.0);
        } else {
            if (item.offsetX != null) sb.append(", offsetX=").append(item.offsetX);
            if (item.offsetY != null) sb.append(", offsetY=").append(item.offsetY);
        }
        if (item.text != null) sb.append(", text=").append(item.text);
        if (item.app != null) sb.append(", app=").append(item.app);
        if (item.key != null) sb.append(", key=").append(item.key);
        if (item.keys != null) sb.append(", keys=").append(item.keys);
        if (item.amount != null) sb.append(", amount=").append(item.amount);
        if (item.seconds != null) sb.append(", seconds=").append(item.seconds);
        if (item.message != null) sb.append(", message=").append(item.message);
        if (item.risky != null) sb.append(", risky=").append(item.risky);
        return sb.toString();
    }

    private static void handlePanicTest(AppConfig config) {
        System.out.println("Running Panic Test...");
        com.agent.core.SafetyGuard guard = new com.agent.core.SafetyGuard(
                config.maxIterations(), config.maxTotalActions(), config.timeoutSeconds()
        );
        guard.initialize();
        if (!config.dryRun() && !guard.isRegistered()) {
            System.err.println("ERROR: Global hotkey could not be registered, so the panic test cannot run.");
            System.exit(1);
        }
        guard.startTask();

        com.agent.executor.OsExecutionEngine engine = new com.agent.executor.OsExecutionEngine(
                guard, config.appAllowlist(), config.dryRun()
        );

        System.out.println("Moving mouse in a slow pattern for 30 seconds. Press Ctrl+Alt+Shift+Q to stop.");
        try {
            int cx = 500, cy = 500;
            for (int i = 0; i < 300; i++) {
                int dx = (int) (100 * Math.cos(i * 0.1));
                int dy = (int) (100 * Math.sin(i * 0.1));
                engine.moveMouse(cx + dx, cy + dy);
                engine.waitSeconds(0.1);
            }
            System.out.println("Panic test finished without being aborted.");
        } catch (Exception e) {
            System.err.println("Panic test stopped: " + e.getMessage());
        } finally {
            guard.endTask();
            System.exit(0);
        }
    }

    private static void handleDemoNotepad(AppConfig config) {
        System.out.println("Running Notepad Demo...");
        com.agent.core.SafetyGuard guard = new com.agent.core.SafetyGuard(
                config.maxIterations(), config.maxTotalActions(), config.timeoutSeconds()
        );
        guard.initialize();
        if (!config.dryRun() && !guard.isRegistered()) {
            System.err.println("ERROR: Global hotkey could not be registered. Live actions are blocked for safety.");
            System.exit(1);
        }
        guard.startTask();

        com.agent.executor.OsExecutionEngine engine = new com.agent.executor.OsExecutionEngine(
                guard, config.appAllowlist(), config.dryRun()
        );

        try {
            engine.launchApp("notepad");
            engine.waitSeconds(1);
            engine.typeText("hello@example.com");
            System.out.println("Demo complete.");
        } catch (Exception e) {
            System.err.println("Demo failed: " + e.getMessage());
        } finally {
            guard.endTask();
            System.exit(0);
        }
    }

    private static void handleSnapshot(AppConfig config) {
        System.out.println("Taking snapshot...");
        com.agent.vision.ScreenCapturer capturer = new com.agent.vision.ScreenCapturer();
        java.awt.image.BufferedImage original = capturer.capture();
        
        com.agent.vision.SetOfMarksAnnotator annotator = new com.agent.vision.SetOfMarksAnnotator(config.grid(), config.maxImageWidth());
        com.agent.vision.AnnotatedFrame frame = annotator.annotate(original);
        
        java.io.File runsDir = com.agent.config.AppPaths.runsDir();
        if (!runsDir.exists()) runsDir.mkdirs();
        
        java.io.File out = new java.io.File(runsDir, "snapshot-" + System.currentTimeMillis() + ".png");
        try {
            java.nio.file.Files.write(out.toPath(), frame.toPng());
            System.out.println("Snapshot saved to " + out.getAbsolutePath());
        } catch (java.io.IOException e) {
            System.err.println("Failed to save snapshot: " + e.getMessage());
        }
    }

    private static void handleCalibrate(AppConfig config) {
        System.out.println("Calibrating...");
        com.agent.vision.ScreenCapturer capturer = new com.agent.vision.ScreenCapturer();
        java.awt.image.BufferedImage original = capturer.capture();
        com.agent.vision.SetOfMarksAnnotator annotator = new com.agent.vision.SetOfMarksAnnotator(config.grid(), config.maxImageWidth());
        com.agent.vision.AnnotatedFrame frame = annotator.annotate(original);
        
        int cols = frame.cols();
        int rows = frame.rows();
        int totalMarks = cols * rows;
        int middleMark = totalMarks / 2;
        
        int[] marks = {1, cols, middleMark, totalMarks};
        
        try {
            java.awt.Robot robot = new java.awt.Robot();
            for (int mark : marks) {
                java.awt.Point p = frame.resolve(mark, 0, 0);
                System.out.println("Moving to mark " + mark + " at " + p.x + ", " + p.y);
                robot.mouseMove(p.x, p.y);
                Thread.sleep(1500);
            }
        } catch (Exception e) {
            System.err.println("Calibration failed: " + e.getMessage());
        }
    }

    private static void printHelp() {
        System.out.println("Usage: desktop-agent [options]");
        System.out.println();
        System.out.println("Run modes:");
        System.out.println("  --task <task>             Single run with the given task");
        System.out.println("  (no --task)               Interactive mode: prompt Task>, type 'exit' to quit");
        System.out.println();
        System.out.println("Options:");
        System.out.println("  --help                    Show this help message");
        System.out.println("  --dry-run                 Log actions without executing them");
        System.out.println("  --confirm-all             Ask for confirmation before every action");
        System.out.println("  --provider <gemini|ollama> Provider to use (default: gemini)");
        System.out.println("  --model <model>           Gemini model to use (default: gemini-3.5-flash)");
        System.out.println("  --ollama-url <url>        Ollama server base URL (default: http://localhost:11434)");
        System.out.println("  --ollama-model <model>    Ollama model to use (e.g. llama3.2-vision)");
        System.out.println("  --num-ctx <N>             Ollama context window size (default: 8192)");
        System.out.println("  --ollama-timeout <N>      Ollama request timeout in seconds (default: 300)");
        System.out.println("  --thinking-level <level>  Thinking level: minimal, low, medium, high (default: low)");
        System.out.println("  --max-iterations <N>      Max loop iterations (default: 8, max: 10)");
        System.out.println("  --timeout-seconds <N>     Wall-clock timeout per task (default: 120 for Gemini, 600 for Ollama)");
        System.out.println("  --min-call-interval <N>   Min seconds between API calls (default: 6 for Gemini, 0 for Ollama)");
        System.out.println("  --grid <cols>x<rows>      Grid size (default: 16x9)");
        System.out.println("  --countdown <N>           Start countdown seconds (default: 5)");
        System.out.println("  --no-debug-frames         Disable saving debug frames to %APPDATA%\\DesktopAgent\\runs");
        System.out.println("  --fallback-models <a,b>   Gemini models to try when the daily quota is used up");
        System.out.println("  --ollama-fallback-models <a,b>  Local Ollama models to try if the model is missing or too large");
        System.out.println();
        System.out.println("Utility commands (no agent loop):");
        System.out.println("  --check-ollama            Check Ollama connection, version, and models");
        System.out.println("  --benchmark-ollama <png>  Run 3 latency benchmarks on a screenshot with Ollama (requires --task)");
        System.out.println("  --snapshot                Capture screen, annotate, and save to %APPDATA%\\DesktopAgent\\runs");
        System.out.println("  --calibrate               Move cursor to calibration points");
        System.out.println("  --demo-notepad            Hardcoded demo: open notepad and type");
        System.out.println("  --panic-test              Move mouse in a pattern for 30s to test Ctrl+Alt+Shift+Q");
        System.out.println("  --offline-image <png>     Send saved screenshot to model (requires --task)");
        System.out.println("  --list-models             List available models for the active provider");
        System.out.println();
        System.out.println("Exit code (--task): 0 if the task finished or the dry run completed, 1 otherwise.");
        System.out.println("Safety: Press Ctrl+Alt+Shift+Q at any time to abort.");
    }
}

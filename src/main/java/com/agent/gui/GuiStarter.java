package com.agent.gui;

import javax.swing.*;
import java.awt.BorderLayout;
import java.net.ServerSocket;

import com.agent.config.AppConfig;
import com.agent.llm.Provider;
import com.agent.llm.UserMessages;

public class GuiStarter {

    private static ServerSocket lockSocket;

    public static void start(AppConfig config, String[] args) {
        try {
            lockSocket = new ServerSocket(29482);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null, 
                "Desktop Agent is already running.", 
                "Already Running", 
                JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
        
        setupLogging();

        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            e.printStackTrace();
            showErrorDialog("An unexpected error occurred:", e);
        });

        // Look and feel: FlatLaf with the app's own colours and fonts
        try {
            Theme.install();
        } catch (Exception e) {
            System.err.println("Could not apply the app theme: " + e.getMessage());
        }

        SwingUtilities.invokeLater(() -> {
            new MainFrame(config, args).setVisible(true);
        });
    }

    public static void showErrorDialog(String defaultFriendlyMessage, Throwable e) {
        showErrorDialog(null, defaultFriendlyMessage, e);
    }

    public static void showErrorDialog(Provider provider, String defaultFriendlyMessage, Throwable e) {
        SwingUtilities.invokeLater(() -> {
            Throwable root = e;
            while (root != null && root.getCause() != null) root = root.getCause();

            String rawMsg = (root != null && root.getMessage() != null) ? root.getMessage()
                    : (e != null && e.getMessage() != null ? e.getMessage() : "");
            rawMsg = sanitizeErrorMessage(rawMsg, new com.agent.config.KeyStore().load().orElse(""));
            rawMsg = sanitizeErrorMessage(rawMsg, System.getenv("GEMINI_API_KEY"));

            String friendlyMessage = defaultFriendlyMessage;
            if (provider == Provider.OLLAMA) {
                if (root instanceof java.net.ConnectException) {
                    friendlyMessage = "Ollama isn't running. Start the Ollama app and try again.";
                } else if (root instanceof java.net.http.HttpTimeoutException) {
                    friendlyMessage = "The local model took too long. Try a smaller model, a smaller image width, or raise the timeout.";
                } else if (friendlyMessage == null || friendlyMessage.isEmpty()) {
                    friendlyMessage = UserMessages.mapError(Provider.OLLAMA, "", e instanceof Exception ? (Exception) e : new Exception(e));
                }
            } else {
                if (root instanceof javax.net.ssl.SSLHandshakeException) {
                    friendlyMessage = "Secure connection failed (runtime/SSL problem)";
                } else if (root instanceof java.net.UnknownHostException) {
                    friendlyMessage = "No internet or DNS problem";
                } else if (root instanceof java.net.http.HttpTimeoutException) {
                    friendlyMessage = "Google didn't respond in time";
                }
            }

            String className = root != null ? root.getClass().getName() : Exception.class.getName();
            String details = className + ": " + rawMsg;

            java.util.logging.Logger.getLogger(GuiStarter.class.getName())
                .log(java.util.logging.Level.SEVERE, details);

            JPanel panel = new JPanel(new BorderLayout(5, 5));
            panel.add(new JLabel(friendlyMessage), BorderLayout.NORTH);
            JTextArea ta = new JTextArea(details, 5, 40);
            ta.setEditable(false);
            ta.setLineWrap(true);
            ta.setWrapStyleWord(true);
            panel.add(new JScrollPane(ta), BorderLayout.CENTER);

            JButton copyBtn = new JButton("Copy details");
            copyBtn.addActionListener(ev -> {
                java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new java.awt.datatransfer.StringSelection(details), null);
            });
            panel.add(copyBtn, BorderLayout.SOUTH);

            JOptionPane.showMessageDialog(null, panel, "Error", JOptionPane.ERROR_MESSAGE);
        });
    }

    public static String sanitizeErrorMessage(String rawMsg, String apiKey) {
        if (rawMsg == null) return "";
        String clean = rawMsg;
        if (apiKey != null && !apiKey.trim().isEmpty() && clean.contains(apiKey.trim())) {
            clean = clean.replace(apiKey.trim(), "***MASKED***");
        }
        // Strip data URI image prefixes or long base64 strings so image data never leaks into error details or logs
        clean = clean.replaceAll("data:image/[a-zA-Z0-9+.-]+;base64,[A-Za-z0-9+/=]+", "[IMAGE_DATA_REDACTED]");
        clean = clean.replaceAll("[A-Za-z0-9+/]{200,}={0,2}", "[IMAGE_DATA_REDACTED]");
        if (clean.length() > 1000) {
            clean = clean.substring(0, 1000) + "...";
        }
        return clean;
    }

    /**
     * A UTF-8 PrintStream that hands each complete line to {@code sink}. Bytes are collected
     * and decoded per line, so non-ASCII text is logged correctly.
     */
    static java.io.PrintStream loggingStream(java.util.function.Consumer<String> sink) {
        java.io.OutputStream lineBuffer = new java.io.OutputStream() {
            private final java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            @Override
            public synchronized void write(int b) {
                if (b == '\n') {
                    String line = buf.toString(java.nio.charset.StandardCharsets.UTF_8);
                    buf.reset();
                    if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);
                    sink.accept(line);
                } else {
                    buf.write(b);
                }
            }
        };
        return new java.io.PrintStream(lineBuffer, true, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static void setupLogging() {
        try {
            java.io.File logDir = com.agent.config.AppPaths.logsDir();
            if (!logDir.exists()) logDir.mkdirs();

            java.util.logging.FileHandler fh = new java.util.logging.FileHandler(
                new java.io.File(logDir, "agent-%g.log").getAbsolutePath(),
                1024 * 1024 * 5, // 5MB max
                10, // 10 files
                true); // append
            fh.setEncoding("UTF-8");
            fh.setFormatter(new java.util.logging.SimpleFormatter());
            java.util.logging.Logger rootLogger = java.util.logging.Logger.getLogger("");
            // Make sure the root ConsoleHandler binds to the real stderr before it is redirected below,
            // otherwise logging would write to the redirected stream and loop back into itself.
            rootLogger.getHandlers();
            rootLogger.addHandler(fh);

            // In the GUI there is no console, so send System.out/err lines into the log file.
            System.setOut(loggingStream(line -> rootLogger.info(line)));
            System.setErr(loggingStream(line -> rootLogger.severe(line)));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}

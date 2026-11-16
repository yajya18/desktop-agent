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

        // Setup Look and Feel
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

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
            String key = new com.agent.config.KeyStore().load().orElse("");
            rawMsg = sanitizeErrorMessage(rawMsg, key);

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
        if (apiKey != null && !apiKey.isEmpty() && clean.contains(apiKey)) {
            clean = clean.replace(apiKey, "***MASKED***");
        }
        // Strip data URI image prefixes or long base64 strings so image data never leaks into error details or logs
        clean = clean.replaceAll("data:image/[a-zA-Z0-9+.-]+;base64,[A-Za-z0-9+/=]+", "[IMAGE_DATA_REDACTED]");
        clean = clean.replaceAll("[A-Za-z0-9+/]{200,}={0,2}", "[IMAGE_DATA_REDACTED]");
        if (clean.length() > 1000) {
            clean = clean.substring(0, 1000) + "...";
        }
        return clean;
    }

    private static void setupLogging() {
        try {
            java.io.File logDir = new java.io.File(System.getenv("APPDATA") + "\\DesktopAgent\\logs");
            if (!logDir.exists()) logDir.mkdirs();
            
            java.util.logging.FileHandler fh = new java.util.logging.FileHandler(
                logDir.getAbsolutePath() + "\\agent-%g.log", 
                1024 * 1024 * 5, // 5MB max
                10, // 10 files
                true); // append
                
            fh.setFormatter(new java.util.logging.SimpleFormatter());
            java.util.logging.Logger rootLogger = java.util.logging.Logger.getLogger("");
            rootLogger.addHandler(fh);
            
            // Redirect System.out and System.err to logger?
            // Actually, spec doesn't require System.out redirection, just rotation.
            // Wait, "Log file %APPDATA%\DesktopAgent\logs\ with rotation".
            // Since we use System.out.println in CLI and we don't want to break it, 
            // for the GUI we can redirect it.
            java.io.PrintStream outStream = new java.io.PrintStream(new java.io.OutputStream() {
                private StringBuilder sb = new StringBuilder();
                @Override
                public void write(int b) {
                    if (b == '\n') {
                        rootLogger.info(sb.toString());
                        sb.setLength(0);
                    } else if (b != '\r') {
                        sb.append((char) b);
                    }
                }
            }, true);
            System.setOut(outStream);
            
            java.io.PrintStream errStream = new java.io.PrintStream(new java.io.OutputStream() {
                private StringBuilder sb = new StringBuilder();
                @Override
                public void write(int b) {
                    if (b == '\n') {
                        rootLogger.severe(sb.toString());
                        sb.setLength(0);
                    } else if (b != '\r') {
                        sb.append((char) b);
                    }
                }
            }, true);
            System.setErr(errStream);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}

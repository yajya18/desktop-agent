package com.agent.gui;

import com.agent.config.AppConfig;
import com.agent.config.KeyStore;
import com.agent.config.OllamaUrl;
import com.agent.config.Settings;
import com.agent.core.AgentController;
import com.agent.core.AgentListener;
import com.agent.core.AgentResult;
import com.agent.core.SafetyGuard;
import com.agent.executor.OsExecutionEngine;
import com.agent.llm.Provider;
import com.agent.llm.UsageTracker;
import com.agent.llm.UserMessages;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.io.File;
import java.util.logging.Logger;

public class MainFrame extends JFrame implements AgentListener {

    private static final Logger log = Logger.getLogger(MainFrame.class.getName());

    private JTextField taskField;
    private JButton startButton;
    private JButton stopButton;
    private JLabel statusLabel;
    private JTextArea logArea;
    private JLabel providerLabel;
    private JLabel usageLabel;
    
    private TrayIcon trayIcon;
    private SystemTray systemTray;
    
    private AppConfig currentConfig;
    private String[] startupArgs;
    private volatile SafetyGuard safetyGuard;
    private Thread agentThread;
    private volatile String lastErrorMessage;
    private volatile Throwable lastErrorCause;
    
    public MainFrame(AppConfig initialConfig, String[] args) {
        super("Desktop Agent");
        this.currentConfig = initialConfig;
        this.startupArgs = args != null ? args : new String[0];
        
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(800, 600);
        setLocationRelativeTo(null);
        
        setupMenu();
        setupTray();
        
        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        
        JPanel topPanel = new JPanel(new BorderLayout(5, 5));
        topPanel.add(new JLabel("Task:"), BorderLayout.WEST);
        taskField = new JTextField();
        topPanel.add(taskField, BorderLayout.CENTER);
        
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        
        if (currentConfig != null && currentConfig.mockLlmFile() != null) {
            JLabel mockLabel = new JLabel("MOCK MODE");
            mockLabel.setForeground(Color.RED);
            mockLabel.setFont(mockLabel.getFont().deriveFont(Font.BOLD));
            mockLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 15));
            buttonPanel.add(mockLabel);
        }
        
        startButton = new JButton("Start");
        stopButton = new JButton("Stop");
        stopButton.setEnabled(false);
        JButton settingsBtn = new JButton("Settings");
        
        buttonPanel.add(startButton);
        buttonPanel.add(stopButton);
        buttonPanel.add(settingsBtn);
        topPanel.add(buttonPanel, BorderLayout.EAST);
        
        mainPanel.add(topPanel, BorderLayout.NORTH);
        
        logArea = new JTextArea();
        logArea.setEditable(false);
        mainPanel.add(new JScrollPane(logArea), BorderLayout.CENTER);
        
        JPanel bottomPanel = new JPanel(new BorderLayout(10, 0));
        statusLabel = new JLabel("Ready.");
        JPanel rightStatusPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        providerLabel = new JLabel("");
        usageLabel = new JLabel("");
        rightStatusPanel.add(providerLabel);
        rightStatusPanel.add(usageLabel);
        bottomPanel.add(statusLabel, BorderLayout.WEST);
        bottomPanel.add(rightStatusPanel, BorderLayout.EAST);
        
        mainPanel.add(bottomPanel, BorderLayout.SOUTH);
        add(mainPanel);
        
        // Listeners
        settingsBtn.addActionListener(e -> openSettings());
        startButton.addActionListener(this::onStart);
        stopButton.addActionListener(e -> requestStopOnGuard());
        
        refreshUsage();
    }

    private void requestStopOnGuard() {
        SafetyGuard guard = this.safetyGuard;
        if (guard != null) {
            guard.requestStop();
            SwingUtilities.invokeLater(() -> statusLabel.setText("Stop requested..."));
        }
    }

    private void setupMenu() {
        JMenuBar mb = new JMenuBar();
        JMenu menu = new JMenu("File");
        
        JMenuItem settingsItem = new JMenuItem("Settings");
        settingsItem.addActionListener(e -> openSettings());
        
        JMenuItem changeKeyItem = new JMenuItem("Provider & API Key Setup");
        changeKeyItem.addActionListener(e -> {
            FirstRunDialog frd = new FirstRunDialog(this);
            frd.setVisible(true);
            if (frd.isSetupComplete()) {
                this.currentConfig = AppConfig.load(startupArgs);
                refreshUsage();
            }
        });
        
        JMenuItem clearKeyItem = new JMenuItem("Clear API Key");
        clearKeyItem.addActionListener(e -> {
            new KeyStore().delete();
            JOptionPane.showMessageDialog(this, "API Key cleared.");
        });
        
        JMenuItem viewLogsItem = new JMenuItem("View Logs Folder");
        viewLogsItem.addActionListener(e -> {
            try {
                Desktop.getDesktop().open(new File(System.getenv("APPDATA") + "\\DesktopAgent\\logs"));
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        });
        
        JMenuItem deleteDataItem = new JMenuItem("Uninstall / Delete my data");
        deleteDataItem.addActionListener(e -> {
            int result = JOptionPane.showConfirmDialog(this,
                    "This will delete all keys, settings, and logs from %APPDATA%\\DesktopAgent.\nAre you sure?",
                    "Confirm Deletion",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE);
            if (result == JOptionPane.YES_OPTION) {
                deleteDirectory(new File(System.getenv("APPDATA") + "\\DesktopAgent"));
                JOptionPane.showMessageDialog(this, "Data deleted. The app will now exit.");
                System.exit(0);
            }
        });
        
        JMenuItem aboutItem = new JMenuItem("About");
        aboutItem.addActionListener(e -> {
            JOptionPane.showMessageDialog(this, "Desktop Agent 1.0\nLicenses: MIT");
        });
        
        JMenuItem quitItem = new JMenuItem("Quit");
        quitItem.addActionListener(e -> System.exit(0));
        
        menu.add(settingsItem);
        menu.add(changeKeyItem);
        menu.add(clearKeyItem);
        menu.add(viewLogsItem);
        menu.add(deleteDataItem);
        menu.addSeparator();
        menu.add(aboutItem);
        menu.add(quitItem);
        
        mb.add(menu);
        setJMenuBar(mb);
    }
    
    private void deleteDirectory(File dir) {
        if (dir.isDirectory()) {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File file : files) {
                    deleteDirectory(file);
                }
            }
        }
        dir.delete();
    }
    
    private void setupTray() {
        if (!SystemTray.isSupported()) return;
        systemTray = SystemTray.getSystemTray();
        
        PopupMenu popup = new PopupMenu();
        MenuItem showItem = new MenuItem("Show Window");
        showItem.addActionListener(e -> {
            setExtendedState(JFrame.NORMAL);
            setVisible(true);
        });
        MenuItem stopItem = new MenuItem("Stop Task");
        stopItem.addActionListener(e -> requestStopOnGuard());
        
        popup.add(showItem);
        popup.add(stopItem);
        
        // Use a 16x16 dummy image for now
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics g = img.getGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, 16, 16);
        g.dispose();
        
        trayIcon = new TrayIcon(img, "Desktop Agent", popup);
        trayIcon.setImageAutoSize(true);
        try {
            systemTray.add(trayIcon);
        } catch (Exception e) {}
    }
    
    @Override
    public void setVisible(boolean b) {
        boolean isMock = currentConfig != null && currentConfig.mockLlmFile() != null;
        boolean isOllama = currentConfig != null && currentConfig.provider() == Provider.OLLAMA;
        if (b && !isMock && !isOllama && !new KeyStore().load().isPresent()) {
            FirstRunDialog frd = new FirstRunDialog(this);
            frd.setVisible(true);
            if (!frd.isSetupComplete()) {
                System.exit(0);
            }
            this.currentConfig = AppConfig.load(startupArgs);
            refreshUsage();
        }
        super.setVisible(b);
    }
    
    private void openSettings() {
        SettingsDialog sd = new SettingsDialog(this);
        sd.setVisible(true);
        if (sd.isSaved()) {
            this.currentConfig = AppConfig.load(startupArgs);
        }
        refreshUsage();
    }
    
    private void refreshUsage() {
        AppConfig cfg = currentConfig != null ? currentConfig : AppConfig.load(startupArgs);
        if (cfg.mockLlmFile() != null) {
            providerLabel.setText("Provider: Mock");
            usageLabel.setText("");
            usageLabel.setVisible(false);
            return;
        }
        if (cfg.provider() == Provider.OLLAMA) {
            String modelName = (cfg.ollamaModel() != null && !cfg.ollamaModel().isEmpty())
                    ? cfg.ollamaModel() : "not set";
            providerLabel.setText("Provider: Ollama (" + modelName + ")");
            usageLabel.setText("");
            usageLabel.setVisible(false);
        } else {
            Settings s = Settings.load();
            UsageTracker ut = new UsageTracker();
            int calls = ut.callsToday(cfg.model());
            providerLabel.setText("Provider: Gemini (" + cfg.model() + ")");
            usageLabel.setText("Calls today: " + calls + "/" + s.dailyQuotaSoftLimit);
            usageLabel.setVisible(true);
        }
    }

    private void onStart(ActionEvent ev) {
        String task = taskField.getText().trim();
        if (task.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please enter a task.");
            return;
        }
        
        currentConfig = AppConfig.load(startupArgs);
        refreshUsage();
        boolean isMock = currentConfig != null && currentConfig.mockLlmFile() != null;
        boolean isOllama = currentConfig != null && currentConfig.provider() == Provider.OLLAMA;
        if (!isMock && !isOllama && (currentConfig.apiKey() == null || currentConfig.apiKey().isEmpty())) {
            JOptionPane.showMessageDialog(this, "No API key found. Please setup in File -> Provider & API Key Setup.");
            return;
        }
        if (!isMock && isOllama) {
            if (currentConfig.ollamaModel() == null || currentConfig.ollamaModel().trim().isEmpty()) {
                JOptionPane.showMessageDialog(this, "No Ollama model selected. Please pick a model in Settings.", "Ollama Model Missing", JOptionPane.WARNING_MESSAGE);
                return;
            }
            try {
                OllamaUrl parsedUrl = OllamaUrl.parse(currentConfig.ollamaUrl());
                Settings s = Settings.load();
                if (parsedUrl.isRemote() && !s.ollamaRemoteConfirmed) {
                    int choice = JOptionPane.showConfirmDialog(
                            this,
                            OllamaGuiHelper.remoteUrlWarningMessage(parsedUrl.getNormalizedUrl())
                                    + "\n\nDo you want to continue and confirm this remote URL?",
                            "Remote Ollama URL Confirmation",
                            JOptionPane.YES_NO_OPTION,
                            JOptionPane.WARNING_MESSAGE
                    );
                    if (choice != JOptionPane.YES_OPTION) {
                        return;
                    }
                    s.ollamaRemoteConfirmed = true;
                    s.save();
                }
            } catch (IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid Ollama URL", JOptionPane.ERROR_MESSAGE);
                return;
            }
        }
        
        lastErrorMessage = null;
        lastErrorCause = null;
        startButton.setEnabled(false);
        stopButton.setEnabled(true);
        logArea.setText("");
        statusLabel.setText("Starting...");
        
        // Countdown
        JDialog cd = new JDialog(this, "Starting in...", true);
        cd.setUndecorated(true);
        JLabel l = new JLabel("3", SwingConstants.CENTER);
        l.setFont(l.getFont().deriveFont(48f));
        l.setBorder(BorderFactory.createEmptyBorder(20, 40, 20, 40));
        cd.add(l);
        cd.pack();
        cd.setLocationRelativeTo(this);
        
        new Thread(() -> {
            try {
                for (int i = 3; i > 0; i--) {
                    final String sec = String.valueOf(i);
                    SwingUtilities.invokeLater(() -> l.setText(sec));
                    Thread.sleep(1000);
                }
                SwingUtilities.invokeLater(cd::dispose);
            } catch (Exception e) {}
        }).start();
        
        cd.setVisible(true);
        
        setExtendedState(JFrame.ICONIFIED);
        
        safetyGuard = new SafetyGuard(currentConfig.maxIterations(), currentConfig.maxTotalActions(), currentConfig.timeoutSeconds());
        
        agentThread = new Thread(() -> {
            try {
                Thread.sleep(600); // Wait for minimize
                
                if (safetyGuard.isStopRequested()) {
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("Finished: ABORTED");
                        setExtendedState(JFrame.NORMAL);
                        setVisible(true);
                        startButton.setEnabled(true);
                        stopButton.setEnabled(false);
                    });
                    return;
                }
                
                safetyGuard.initialize();
                
                if (!safetyGuard.isRegistered() && !currentConfig.dryRun()) {
                    SwingUtilities.invokeLater(() -> {
                        JOptionPane.showMessageDialog(MainFrame.this, "Safety hotkey could not start, so live tasks are disabled. Your antivirus may be blocking it.", "Safety Hotkey Error", JOptionPane.ERROR_MESSAGE);
                    });
                    throw new RuntimeException("Safety hotkey unavailable");
                }
                
                OsExecutionEngine engine = new OsExecutionEngine(safetyGuard, currentConfig.appAllowlist(), currentConfig.dryRun());
                AgentController controller = new AgentController(currentConfig, safetyGuard, engine, this);
                
                AgentResult result = controller.runTask(task);
                final String errMsg = lastErrorMessage;
                final Throwable errCause = lastErrorCause;
                
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Finished: " + result);
                    setExtendedState(JFrame.NORMAL);
                    setVisible(true);
                    startButton.setEnabled(true);
                    stopButton.setEnabled(false);
                    refreshUsage();
                    if (result == AgentResult.ERROR && errMsg != null) {
                        GuiStarter.showErrorDialog(currentConfig.provider(), errMsg,
                                errCause != null ? errCause : new RuntimeException(errMsg));
                    }
                });
            } catch (Exception ex) {
                ex.printStackTrace();
                String friendly = UserMessages.mapError(
                        currentConfig.provider(),
                        currentConfig.provider() == Provider.OLLAMA ? currentConfig.ollamaModel() : currentConfig.model(),
                        ex
                );
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Error: " + friendly);
                    setExtendedState(JFrame.NORMAL);
                    setVisible(true);
                    startButton.setEnabled(true);
                    stopButton.setEnabled(false);
                    if (ex.getMessage() == null || !ex.getMessage().contains("Safety hotkey unavailable")) {
                        GuiStarter.showErrorDialog(currentConfig.provider(), friendly, ex);
                    }
                });
            }
        });
        agentThread.start();
    }

    // AgentListener implementation
    @Override
    public void onTaskStarted(String task) {
        logLine("Task started: " + task);
    }

    @Override
    public void onIteration(int iteration) {
        logLine("--- Iteration " + iteration + " ---");
    }

    @Override
    public void onReason(String reason) {
        logLine("Reason: " + reason);
    }

    @Override
    public void onAction(String actionDesc) {
        logLine("Action: " + actionDesc);
    }

    @Override
    public void onApprovalRequested(String desc) {
        logLine("Awaiting approval: " + desc);
    }

    @Override
    public void onWarning(String warning) {
        logLine("WARNING: " + warning);
    }

    @Override
    public void onWaitingForModel(int elapsedSeconds) {
        SwingUtilities.invokeLater(() ->
            statusLabel.setText("Waiting for the local model... (elapsed " + elapsedSeconds + "s)")
        );
    }

    @Override
    public void onError(String friendlyMessage, Throwable cause) {
        this.lastErrorMessage = friendlyMessage;
        this.lastErrorCause = cause;
    }

    @Override
    public void onFinished(AgentResult result) {
        logLine("Task finished with result: " + result.name());
    }
    
    private void logLine(String s) {
        log.info(s);
        SwingUtilities.invokeLater(() -> {
            logArea.append(s + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }
}

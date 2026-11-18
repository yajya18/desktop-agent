package com.agent.gui;

import com.agent.config.AppConfig;
import com.agent.config.AppPaths;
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
import java.awt.image.BufferedImage;
import java.io.File;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.Logger;

public class MainFrame extends JFrame implements AgentListener {

    private static final Logger log = Logger.getLogger(MainFrame.class.getName());
    private static final String CARD_READY = "ready";
    private static final String CARD_RUN = "run";
    private static final String CARD_STEPS = "steps";
    private static final String CARD_LOG = "log";
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter HHMMSS = DateTimeFormatter.ofPattern("HH:mm:ss");

    private AppConfig currentConfig;
    private final String[] startupArgs;
    private volatile SafetyGuard safetyGuard;
    private Thread agentThread;
    private volatile String lastErrorMessage;
    private volatile Throwable lastErrorCause;
    private boolean hookAvailable;
    private boolean running;

    // Task bar
    private JTextField taskField;
    private JButton runButton;

    // Center
    private final CardLayout contentCards = new CardLayout();
    private final JPanel content = new JPanel(contentCards);
    private final CardLayout runCards = new CardLayout();
    private final JPanel runViews = new JPanel(runCards);
    private final RunTimeline timeline = new RunTimeline();
    private final JTextArea rawLog = new JTextArea();
    private JLabel runMeta;
    private JToggleButton stepsToggle;
    private Widgets.RoundPanel resultBanner;
    private JLabel resultTitle;
    private JLabel resultMeta;
    private JTextArea resultDetail;

    // Ready view
    private JLabel hookRowText;
    private JLabel hookRowIcon;
    private JLabel providerRowIcon;
    private JLabel providerRowText;
    private JLabel providerRowRight;
    private JLabel modeRowText;
    private JLabel modeRowSub;
    private JCheckBox dryRunCheck;
    private JPanel lastRunSection;
    private JLabel lastRunIcon;
    private JLabel lastRunTitle;
    private JLabel lastRunMeta;
    private JLabel lastRunTask;

    // Rail + status
    private final SafetyRail rail = new SafetyRail();
    private JLabel statusLabel;
    private JPanel approvalHint;
    private JLabel usageLabel;
    private Timer meterTimer;

    // Run bookkeeping
    private String runTask;
    private long runStart;
    private volatile int runActions;
    private volatile String lastNotice;

    private TrayIcon trayIcon;

    public MainFrame(AppConfig initialConfig, String[] args) {
        super("Desktop Agent");
        this.currentConfig = initialConfig;
        this.startupArgs = args != null ? args : new String[0];

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setIconImage(appIconImage());
        setSize(1120, 760);
        setMinimumSize(new Dimension(920, 640));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.WHITE);
        root.add(buildTaskBar(), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout());
        body.setBackground(Theme.WHITE);
        content.setBackground(Theme.WHITE);
        content.add(buildReadyView(), CARD_READY);
        content.add(buildRunView(), CARD_RUN);
        body.add(content, BorderLayout.CENTER);
        body.add(rail, BorderLayout.EAST);
        root.add(body, BorderLayout.CENTER);
        root.add(buildStatusBar(), BorderLayout.SOUTH);
        setContentPane(root);

        rail.settingsLink().addActionListener(e -> openSettings(SettingsDialog.SECTION_SAFETY));
        setupTray();

        hookAvailable = SafetyGuard.ensureHookAvailable();
        refreshAll();
        setIdleStatus();
        SwingUtilities.invokeLater(() -> taskField.requestFocusInWindow());
    }

    // ------------------------------------------------------------------ layout

    private JComponent buildTaskBar() {
        JPanel bar = new JPanel(new BorderLayout(12, 0));
        bar.setBackground(Theme.WHITE);
        bar.setBorder(BorderFactory.createCompoundBorder(Theme.bottomLine(Theme.LINE_SOFT), Theme.empty(16, 20, 16, 20)));

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        JLabel label = Theme.label("Task", Theme.sansBold(12f), Theme.MUTED);
        label.setDisplayedMnemonic('T');
        taskField = new JTextField();
        Theme.styleField(taskField, false);
        taskField.putClientProperty("JTextField.placeholderText", "Say what to do and name the app, e.g. Open Calculator and work out 18% of 240");
        taskField.setFont(Theme.sans(15f, Font.PLAIN));
        Theme.height(taskField, 44);
        taskField.addActionListener(e -> {
            if (!running) onStart();
        });
        label.setLabelFor(taskField);
        left.add(Theme.left(label));
        left.add(Box.createVerticalStrut(6));
        left.add(Theme.left(taskField));
        bar.add(left, BorderLayout.CENTER);

        JPanel right = new JPanel();
        right.setOpaque(false);
        right.setLayout(new BoxLayout(right, BoxLayout.X_AXIS));
        runButton = Theme.primaryButton("Start");
        runButton.setIcon(Icons.play(13, Theme.WHITE));
        runButton.setIconTextGap(9);
        runButton.setPreferredSize(new Dimension(200, 44));
        runButton.setMaximumSize(new Dimension(220, 44));
        runButton.addActionListener(e -> {
            if (running) requestStopOnGuard();
            else onStart();
        });
        JButton more = Theme.iconButton(Icons.gear(18, Theme.INK), "Settings and more");
        more.setPreferredSize(new Dimension(44, 44));
        more.setMaximumSize(new Dimension(44, 44));
        JPopupMenu menu = buildMenu();
        more.addActionListener(e -> menu.show(more, more.getWidth() - menu.getPreferredSize().width, more.getHeight() + 4));
        right.add(runButton);
        right.add(Box.createHorizontalStrut(12));
        right.add(more);
        JPanel rightWrap = new JPanel(new BorderLayout());
        rightWrap.setOpaque(false);
        rightWrap.add(right, BorderLayout.SOUTH);
        bar.add(rightWrap, BorderLayout.EAST);
        return bar;
    }

    private JPopupMenu buildMenu() {
        JPopupMenu m = new JPopupMenu();
        m.add(menuItem("Settings…", () -> openSettings(null)));
        m.add(menuItem("Provider and API key…", () -> {
            FirstRunDialog frd = new FirstRunDialog(this, false);
            frd.setVisible(true);
            if (frd.isSetupComplete()) {
                reloadConfig();
                refreshAll();
            }
        }));
        m.addSeparator();
        m.add(menuItem("Open logs folder", this::openLogs));
        m.add(menuItem("Forget saved API key", () -> {
            new KeyStore().delete();
            reloadConfig();
            refreshAll();
            JOptionPane.showMessageDialog(this, "The saved API key was removed from this PC.");
        }));
        m.add(menuItem("Delete all my data…", () -> {
            int result = JOptionPane.showConfirmDialog(this,
                    "This deletes your saved key, settings, logs and screenshots from\n" + AppPaths.baseDir() + "\nand closes the app. It can't be undone.",
                    "Delete all data", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (result == JOptionPane.YES_OPTION) {
                deleteDirectory(AppPaths.baseDir());
                JOptionPane.showMessageDialog(this, "Your data was deleted. The app will now close.");
                System.exit(0);
            }
        }));
        m.addSeparator();
        m.add(menuItem("About", () -> JOptionPane.showMessageDialog(this,
                "Desktop Agent 1.0\nMIT License. Third-party notices are in THIRD_PARTY_NOTICES.md.", "About", JOptionPane.PLAIN_MESSAGE)));
        m.add(menuItem("Quit", () -> System.exit(0)));
        return m;
    }

    private static JMenuItem menuItem(String text, Runnable r) {
        JMenuItem i = new JMenuItem(text);
        i.setFont(Theme.sans(13f, Font.PLAIN));
        i.addActionListener(e -> r.run());
        return i;
    }

    private JComponent buildReadyView() {
        JPanel col = new JPanel();
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
        col.setBackground(Theme.WHITE);
        col.setBorder(Theme.empty(24, 24, 24, 28));

        col.add(Theme.left(Theme.heading("Ready to run", 16f)));
        col.add(Box.createVerticalStrut(12));

        Widgets.RoundPanel checklist = card();
        hookRowIcon = new JLabel();
        hookRowText = Theme.text("");
        hookRowText.setFont(Theme.sans(14f, Font.PLAIN));
        checklist.add(checkRow(hookRowIcon, hookRowText, null, new Widgets.Keycap("Ctrl Alt Shift Q"), false));

        providerRowIcon = new JLabel();
        providerRowText = Theme.text("");
        providerRowText.setFont(Theme.sans(14f, Font.PLAIN));
        providerRowRight = Theme.label("", Theme.sans(13f, Font.PLAIN), Theme.INK_2);
        checklist.add(checkRow(providerRowIcon, providerRowText, null, providerRowRight, true));

        modeRowText = Theme.text("");
        modeRowText.setFont(Theme.sans(14f, Font.PLAIN));
        modeRowSub = Theme.muted("");
        dryRunCheck = new JCheckBox("Dry run");
        dryRunCheck.setFont(Theme.sansBold(13f));
        dryRunCheck.setOpaque(false);
        dryRunCheck.addActionListener(e -> refreshAll());
        checklist.add(checkRow(new JLabel(Icons.monitor(16, Theme.INK)), modeRowText, modeRowSub, dryRunCheck, true));
        col.add(checklist);
        col.add(Box.createVerticalStrut(28));

        // Last run
        lastRunSection = new JPanel();
        lastRunSection.setOpaque(false);
        lastRunSection.setLayout(new BoxLayout(lastRunSection, BoxLayout.Y_AXIS));
        lastRunSection.setAlignmentX(Component.LEFT_ALIGNMENT);
        lastRunSection.add(Theme.left(Theme.heading("Last run", 16f)));
        lastRunSection.add(Box.createVerticalStrut(12));
        Widgets.RoundPanel lastCard = card();
        lastCard.setLayout(new BorderLayout(16, 0));
        lastCard.setBorder(Theme.empty(14, 16, 14, 16));
        lastRunIcon = new JLabel();
        lastRunIcon.setPreferredSize(new Dimension(40, 40));
        lastRunIcon.setHorizontalAlignment(SwingConstants.CENTER);
        lastRunIcon.setBorder(BorderFactory.createLineBorder(Theme.LINE_SOFT));
        lastRunIcon.setOpaque(true);
        lastRunIcon.setBackground(Theme.PANEL);
        lastCard.add(lastRunIcon, BorderLayout.WEST);
        JPanel lastText = new JPanel();
        lastText.setOpaque(false);
        lastText.setLayout(new BoxLayout(lastText, BoxLayout.Y_AXIS));
        FlowLayout titleFlow = new FlowLayout(FlowLayout.LEFT, 0, 0);
        titleFlow.setAlignOnBaseline(true);
        JPanel titleRow = new JPanel(titleFlow);
        titleRow.setOpaque(false);
        lastRunTitle = Theme.label("", Theme.sansBold(14f), Theme.INK);
        lastRunMeta = Theme.monoLabel("", 12f, Theme.MUTED);
        titleRow.add(lastRunTitle);
        titleRow.add(Box.createHorizontalStrut(10));
        titleRow.add(lastRunMeta);
        titleRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        lastText.add(titleRow);
        lastText.add(Box.createVerticalStrut(4));
        lastRunTask = Theme.label("", Theme.sans(13f, Font.PLAIN), Theme.INK_2);
        lastRunTask.setAlignmentX(Component.LEFT_ALIGNMENT);
        lastRunTask.setMinimumSize(new Dimension(0, 18));
        lastText.add(lastRunTask);
        lastCard.add(lastText, BorderLayout.CENTER);
        JPanel lastButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        lastButtons.setOpaque(false);
        JButton viewSteps = Theme.secondaryButton("View steps");
        viewSteps.addActionListener(e -> contentCards.show(content, CARD_RUN));
        JButton again = Theme.secondaryButton("Run again");
        again.addActionListener(e -> runAgain());
        lastButtons.add(viewSteps);
        lastButtons.add(again);
        JPanel lastButtonsWrap = new JPanel(new GridBagLayout());
        lastButtonsWrap.setOpaque(false);
        lastButtonsWrap.add(lastButtons);
        lastCard.add(lastButtonsWrap, BorderLayout.EAST);
        lastRunSection.add(lastCard);
        lastRunSection.add(Box.createVerticalStrut(28));
        lastRunSection.setVisible(false);
        col.add(lastRunSection);

        // Guidance
        col.add(Theme.left(Theme.label("Works best when", Theme.sansBold(13f), Theme.MUTED)));
        col.add(Box.createVerticalStrut(8));
        for (String tip : new String[]{
                "the task is a few steps and names the app it should use",
                "you stay off the mouse and keyboard while it runs",
                "it is never asked to log in, pay, or delete files"}) {
            JLabel l = Theme.label("•  " + tip, Theme.sans(13f, Font.PLAIN), Theme.INK_2);
            l.setBorder(Theme.empty(0, 2, 6, 0));
            col.add(Theme.left(l));
        }
        return Widgets.verticalScroll(col, Theme.WHITE);
    }

    private JComponent buildRunView() {
        JPanel view = new JPanel(new BorderLayout());
        view.setBackground(Theme.WHITE);
        view.setBorder(Theme.empty(18, 20, 0, 20));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JPanel titles = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        titles.setOpaque(false);
        titles.add(Theme.heading("Run", 16f));
        titles.add(Box.createHorizontalStrut(12));
        runMeta = Theme.muted("");
        titles.add(runMeta);
        header.add(titles, BorderLayout.WEST);

        JPanel seg = new JPanel(new GridLayout(1, 2, 0, 0));
        seg.setOpaque(false);
        stepsToggle = segment("Steps", true);
        JToggleButton logToggle = segment("Raw log", false);
        ButtonGroup g = new ButtonGroup();
        g.add(stepsToggle);
        g.add(logToggle);
        stepsToggle.addActionListener(e -> runCards.show(runViews, CARD_STEPS));
        logToggle.addActionListener(e -> runCards.show(runViews, CARD_LOG));
        seg.add(stepsToggle);
        seg.add(logToggle);
        header.add(seg, BorderLayout.EAST);
        header.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(header);
        top.add(Box.createVerticalStrut(14));

        resultBanner = new Widgets.RoundPanel(new BorderLayout(14, 0), Theme.PANEL, Theme.LINE_SOFT, 10);
        resultBanner.setBorder(Theme.empty(12, 14, 12, 14));
        resultBanner.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel resultText = new JPanel();
        resultText.setOpaque(false);
        resultText.setLayout(new BoxLayout(resultText, BoxLayout.Y_AXIS));
        FlowLayout headFlow = new FlowLayout(FlowLayout.LEFT, 0, 0);
        headFlow.setAlignOnBaseline(true);
        JPanel resultHead = new JPanel(headFlow);
        resultHead.setOpaque(false);
        resultTitle = Theme.label("", Theme.sansBold(14f), Theme.INK);
        resultTitle.setIconTextGap(8);
        resultMeta = Theme.monoLabel("", 12f, Theme.MUTED);
        resultHead.add(resultTitle);
        resultHead.add(Box.createHorizontalStrut(10));
        resultHead.add(resultMeta);
        resultHead.setAlignmentX(Component.LEFT_ALIGNMENT);
        resultText.add(resultHead);
        resultDetail = Theme.wrapText("", Theme.sans(13f, Font.PLAIN), Theme.INK_2);
        resultDetail.setAlignmentX(Component.LEFT_ALIGNMENT);
        resultText.add(resultDetail);
        resultBanner.add(resultText, BorderLayout.CENTER);
        JPanel resultButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        resultButtons.setOpaque(false);
        JButton newTask = Theme.secondaryButton("New task");
        newTask.addActionListener(e -> {
            taskField.setText("");
            contentCards.show(content, CARD_READY);
            taskField.requestFocusInWindow();
        });
        JButton again = Theme.secondaryButton("Run again");
        again.addActionListener(e -> runAgain());
        resultButtons.add(newTask);
        resultButtons.add(again);
        JPanel rbWrap = new JPanel(new GridBagLayout());
        rbWrap.setOpaque(false);
        rbWrap.add(resultButtons);
        resultBanner.add(rbWrap, BorderLayout.EAST);
        resultBanner.setVisible(false);
        top.add(resultBanner);
        top.add(Box.createVerticalStrut(14));
        view.add(top, BorderLayout.NORTH);

        rawLog.setEditable(false);
        rawLog.setFont(Theme.mono(12f, Font.PLAIN));
        rawLog.setForeground(Theme.INK);
        rawLog.setBorder(Theme.empty(10, 12, 10, 12));
        JScrollPane logScroll = new JScrollPane(rawLog);
        logScroll.setBorder(BorderFactory.createLineBorder(Theme.LINE_SOFT));

        runViews.setOpaque(false);
        runViews.add(timeline, CARD_STEPS);
        runViews.add(logScroll, CARD_LOG);
        view.add(runViews, BorderLayout.CENTER);
        return view;
    }

    private static JToggleButton segment(String text, boolean selected) {
        JToggleButton b = new JToggleButton(text, selected);
        b.setFont(Theme.sansBold(12f));
        b.putClientProperty("FlatLaf.style",
                "selectedBackground: #15171A; selectedForeground: #FFFFFF; background: #FFFFFF; borderColor: #D9DCE0; arc: 6; margin: 4,12,4,12");
        b.setFocusPainted(false);
        return b;
    }

    private JComponent buildStatusBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(Theme.PANEL);
        bar.setBorder(BorderFactory.createCompoundBorder(Theme.topLine(Theme.LINE_SOFT), Theme.empty(5, 20, 5, 12)));

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.X_AXIS));
        statusLabel = Theme.label("", Theme.sans(12f, Font.PLAIN), Theme.INK_2);
        statusLabel.setIconTextGap(8);
        left.add(statusLabel);
        approvalHint = new JPanel();
        approvalHint.setOpaque(false);
        approvalHint.setLayout(new BoxLayout(approvalHint, BoxLayout.X_AXIS));
        approvalHint.add(Box.createHorizontalStrut(8));
        approvalHint.add(new Widgets.Keycap("Ctrl Alt Shift Y"));
        approvalHint.add(Theme.label("  allow  ·  ", Theme.sans(12f, Font.PLAIN), Theme.SAFETY_DARK));
        approvalHint.add(new Widgets.Keycap("N"));
        approvalHint.add(Theme.label("  deny", Theme.sans(12f, Font.PLAIN), Theme.SAFETY_DARK));
        approvalHint.setVisible(false);
        left.add(approvalHint);
        bar.add(left, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        right.setOpaque(false);
        usageLabel = Theme.label("", Theme.sans(12f, Font.PLAIN), Theme.INK_2);
        right.add(usageLabel);
        JButton logs = Theme.linkButton("Open logs");
        logs.addActionListener(e -> openLogs());
        right.add(logs);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    private static Widgets.RoundPanel card() {
        Widgets.RoundPanel p = new Widgets.RoundPanel(null, Theme.WHITE, Theme.LINE_SOFT, 10);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    private static JPanel checkRow(JLabel icon, JLabel title, JLabel sub, JComponent right, boolean divider) {
        JPanel row = new JPanel(new BorderLayout(12, 0));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createCompoundBorder(
                divider ? Theme.topLine(Theme.LINE_SOFT) : Theme.empty(0, 0, 0, 0),
                Theme.empty(sub != null ? 11 : 14, 16, sub != null ? 11 : 14, 16)));
        icon.setPreferredSize(new Dimension(18, 18));
        JPanel iconWrap = new JPanel(new GridBagLayout());
        iconWrap.setOpaque(false);
        iconWrap.add(icon);
        row.add(iconWrap, BorderLayout.WEST);
        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.add(title);
        if (sub != null) {
            text.add(Box.createVerticalStrut(2));
            text.add(sub);
        }
        row.add(text, BorderLayout.CENTER);
        if (right != null) {
            JPanel rw = new JPanel(new GridBagLayout());
            rw.setOpaque(false);
            rw.add(right);
            row.add(rw, BorderLayout.EAST);
        }
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        return row;
    }

    // ------------------------------------------------------------------ state

    private boolean isDryRun() {
        return dryRunCheck.isSelected() || (currentConfig != null && currentConfig.dryRun());
    }

    /** Refreshes the ready checklist, rail and usage from the current config. */
    private void refreshAll() {
        AppConfig cfg = currentConfig;
        if (cfg != null && cfg.dryRun() && !dryRunCheck.isSelected()) {
            dryRunCheck.setSelected(true);
        }
        boolean dry = isDryRun();

        // Hotkey row
        if (hookAvailable) {
            hookRowIcon.setIcon(Icons.check(16, Theme.INK));
            hookRowText.setText("Emergency stop is listening");
            hookRowText.setForeground(Theme.INK);
        } else {
            hookRowIcon.setIcon(Icons.alert(16, Theme.SAFETY));
            hookRowText.setText("Emergency stop couldn't start, so live runs are blocked (antivirus?)");
            hookRowText.setForeground(Theme.SAFETY_DARK);
        }
        rail.setHookAvailable(hookAvailable);

        // Provider row
        if (cfg == null) {
            providerRowIcon.setIcon(Icons.alert(16, Theme.SAFETY));
            providerRowText.setText("Settings are invalid. Open Settings to fix them.");
            providerRowRight.setText("");
        } else if (cfg.mockLlmFile() != null) {
            providerRowIcon.setIcon(Icons.check(16, Theme.INK));
            providerRowText.setText("Mock model · " + new File(cfg.mockLlmFile()).getName());
            providerRowRight.setText("No real model is called");
        } else if (cfg.provider() == Provider.OLLAMA) {
            boolean hasModel = cfg.ollamaModel() != null && !cfg.ollamaModel().isBlank();
            providerRowIcon.setIcon(hasModel ? Icons.check(16, Theme.INK) : Icons.alert(16, Theme.SAFETY));
            providerRowText.setText(hasModel ? "Ollama · " + cfg.ollamaModel() : "No Ollama model chosen. Pick one in Settings.");
            boolean remote = false;
            try {
                remote = OllamaUrl.parse(cfg.ollamaUrl()).isRemote();
            } catch (IllegalArgumentException ignored) {
            }
            providerRowRight.setText(remote ? "Remote server" : "On this PC");
        } else {
            boolean hasKey = cfg.apiKey() != null && !cfg.apiKey().isBlank();
            providerRowIcon.setIcon(hasKey ? Icons.check(16, Theme.INK) : Icons.alert(16, Theme.SAFETY));
            providerRowText.setText(hasKey ? "Gemini key ready · " + cfg.model() : "No Gemini key yet. Add one under Provider and API key.");
            int used = new UsageTracker().callsToday(cfg.model());
            int left = Math.max(0, cfg.dailyQuotaSoftLimit() - used);
            providerRowRight.setText(hasKey ? left + " free calls left today" : "");
        }

        // Mode row
        modeRowText.setText(dry ? "Dry run" : "Live mode");
        modeRowSub.setText(dry ? "Nothing is clicked or typed. You'll see what it would do."
                : "Actions really run. Turn on dry run to only see what it would do.");
        rail.showConfig(cfg, dry);
        refreshUsage();
    }

    private void refreshUsage() {
        AppConfig cfg = currentConfig;
        if (cfg == null) {
            usageLabel.setText("");
        } else if (cfg.mockLlmFile() != null) {
            usageLabel.setText("Mock model");
        } else if (cfg.provider() == Provider.OLLAMA) {
            usageLabel.setText("Ollama · " + (cfg.ollamaModel() == null || cfg.ollamaModel().isBlank() ? "no model" : cfg.ollamaModel()));
        } else {
            int calls = new UsageTracker().callsToday(cfg.model());
            usageLabel.setText("Gemini · " + calls + " / " + cfg.dailyQuotaSoftLimit() + " calls today");
        }
    }

    private void setStatus(Icon icon, String text, Color color) {
        statusLabel.setIcon(icon);
        statusLabel.setText(text);
        statusLabel.setForeground(color);
        approvalHint.setVisible(false);
    }

    private void setIdleStatus() {
        setStatus(Icons.dot(10, Theme.INK, false), "Ready", Theme.INK_2);
    }

    private void setRunning(boolean r) {
        running = r;
        taskField.setEditable(!r);
        if (r) {
            runButton.setText("Stop   Ctrl Alt Shift Q");
            runButton.setIcon(Icons.stop(13, Theme.WHITE));
            runButton.putClientProperty("FlatLaf.style", "background: #C2410C; foreground: #FFFFFF; borderColor: #C2410C; hoverBackground: #D4501A; pressedBackground: #9A3412");
            runButton.setPreferredSize(new Dimension(230, 44));
            runButton.setMaximumSize(new Dimension(240, 44));
        } else {
            runButton.setText("Start");
            runButton.setIcon(Icons.play(13, Theme.WHITE));
            runButton.putClientProperty("FlatLaf.style", "background: #15171A; foreground: #FFFFFF; borderColor: #15171A; hoverBackground: #2B2E33; pressedBackground: #000000");
            runButton.setPreferredSize(new Dimension(200, 44));
            runButton.setMaximumSize(new Dimension(220, 44));
        }
        runButton.revalidate();
    }

    @Override
    public void setVisible(boolean b) {
        boolean isMock = currentConfig != null && currentConfig.mockLlmFile() != null;
        boolean isOllama = currentConfig != null && currentConfig.provider() == Provider.OLLAMA;
        boolean hasKey = currentConfig != null && currentConfig.apiKey() != null && !currentConfig.apiKey().isBlank();
        if (b && !isMock && !isOllama && !hasKey && !isShowing()) {
            FirstRunDialog frd = new FirstRunDialog(this, true);
            frd.setVisible(true);
            if (!frd.isSetupComplete()) {
                System.exit(0);
            }
            reloadConfig();
            refreshAll();
        }
        super.setVisible(b);
    }

    /** Reloads the config; shows the problem and returns false if it is invalid. */
    private boolean reloadConfig() {
        try {
            this.currentConfig = AppConfig.load(startupArgs);
            return true;
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid configuration", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    private void openSettings(String section) {
        SettingsDialog sd = new SettingsDialog(this, section);
        sd.setVisible(true);
        if (sd.isSaved()) {
            reloadConfig();
        }
        refreshAll();
    }

    private void openLogs() {
        try {
            File logsDir = AppPaths.logsDir();
            logsDir.mkdirs();
            Desktop.getDesktop().open(logsDir);
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    private void runAgain() {
        if (running || runTask == null) return;
        taskField.setText(runTask);
        onStart();
    }

    private void requestStopOnGuard() {
        SafetyGuard guard = this.safetyGuard;
        if (guard != null) {
            guard.requestStop();
            setStatus(Icons.stop(10, Theme.SAFETY), "Stopping…", Theme.SAFETY_DARK);
        }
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
        SystemTray systemTray = SystemTray.getSystemTray();
        PopupMenu popup = new PopupMenu();
        MenuItem showItem = new MenuItem("Show window");
        showItem.addActionListener(e -> {
            setExtendedState(JFrame.NORMAL);
            setVisible(true);
        });
        MenuItem stopItem = new MenuItem("Stop task");
        stopItem.addActionListener(e -> requestStopOnGuard());
        popup.add(showItem);
        popup.add(stopItem);
        trayIcon = new TrayIcon(appIconImage(), "Desktop Agent", popup);
        trayIcon.setImageAutoSize(true);
        try {
            systemTray.add(trayIcon);
        } catch (Exception ignored) {
        }
    }

    private static Image appIconImage() {
        int s = 64;
        BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Theme.INK);
        g.fillRoundRect(0, 0, s, s, 14, 14);
        Icons.logo(44, Theme.WHITE).paintIcon(null, g, 10, 10);
        g.dispose();
        return img;
    }

    // ------------------------------------------------------------------ run

    private void onStart() {
        String task = taskField.getText().trim();
        if (task.isEmpty()) {
            taskField.requestFocusInWindow();
            setStatus(Icons.alert(12, Theme.INK), "Type a task first.", Theme.INK);
            return;
        }
        if (!reloadConfig()) {
            return;
        }
        refreshAll();
        AppConfig cfg = currentConfig.withDryRun(isDryRun());
        boolean isMock = cfg.mockLlmFile() != null;
        boolean isOllama = cfg.provider() == Provider.OLLAMA;
        if (!isMock && !isOllama && (cfg.apiKey() == null || cfg.apiKey().isEmpty())) {
            JOptionPane.showMessageDialog(this, "There's no Gemini API key yet. Add one from the gear menu → Provider and API key.");
            return;
        }
        if (!isMock && isOllama) {
            if (cfg.ollamaModel() == null || cfg.ollamaModel().trim().isEmpty()) {
                JOptionPane.showMessageDialog(this, "No Ollama model is selected. Pick one in Settings → Local Ollama.", "Ollama model missing", JOptionPane.WARNING_MESSAGE);
                return;
            }
            try {
                OllamaUrl parsedUrl = OllamaUrl.parse(cfg.ollamaUrl());
                Settings s = Settings.load();
                if (parsedUrl.isRemote() && !s.ollamaRemoteConfirmed) {
                    int choice = JOptionPane.showConfirmDialog(this,
                            OllamaGuiHelper.remoteUrlWarningMessage(parsedUrl.getNormalizedUrl()) + "\n\nContinue with this remote server?",
                            "Remote Ollama server", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                    if (choice != JOptionPane.YES_OPTION) {
                        return;
                    }
                    s.ollamaRemoteConfirmed = true;
                    s.save();
                }
            } catch (IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid Ollama address", JOptionPane.ERROR_MESSAGE);
                return;
            }
        }
        if (!cfg.dryRun() && !hookAvailable) {
            JOptionPane.showMessageDialog(this,
                    "The emergency stop hotkey couldn't start, so live runs are blocked. Your antivirus may be blocking it.\nYou can still use Dry run.",
                    "Emergency stop unavailable", JOptionPane.ERROR_MESSAGE);
            return;
        }

        String providerName = isMock ? "Mock model" : (isOllama ? "Ollama" : "Gemini");
        String modeText = (cfg.dryRun() ? "Dry run" : "Live mode") + " · " + providerName;
        if (!CountdownDialog.run(this, 3, modeText)) {
            setIdleStatus();
            return;
        }
        startRun(task, cfg, providerName);
    }

    private void startRun(String task, AppConfig cfg, String providerName) {
        lastErrorMessage = null;
        lastErrorCause = null;
        runTask = task;
        runStart = System.currentTimeMillis();
        runActions = 0;
        lastNotice = null;
        timeline.clear();
        rawLog.setText("");
        resultBanner.setVisible(false);
        stepsToggle.setSelected(true);
        runCards.show(runViews, CARD_STEPS);
        contentCards.show(content, CARD_RUN);
        String model = cfg.mockLlmFile() != null ? "" : " · " + (cfg.provider() == Provider.OLLAMA ? cfg.ollamaModel() : cfg.model());
        runMeta.setText("Started " + LocalTime.now().format(HHMMSS) + " · " + providerName + model + (cfg.dryRun() ? " · dry run" : ""));
        setRunning(true);
        setStatus(Icons.running(11, Theme.ACTIVE), "Starting…", Theme.ACTIVE);

        if (!cfg.dryRun()) setExtendedState(JFrame.ICONIFIED);

        SafetyGuard guard = new SafetyGuard(cfg.maxIterations(), cfg.maxTotalActions(), cfg.timeoutSeconds());
        safetyGuard = guard;
        meterTimer = new Timer(300, e -> rail.setLimits(guard.getIterations(), guard.getMaxIterations(),
                guard.getActions(), guard.getMaxTotalActions(), guard.getElapsedMillis(), guard.getTimeoutMillis()));
        meterTimer.start();

        agentThread = new Thread(() -> {
            AgentResult result = AgentResult.ERROR;
            try {
                Thread.sleep(cfg.dryRun() ? 50 : 600); // let the window minimize
                if (guard.isStopRequested()) {
                    result = AgentResult.ABORTED;
                    return;
                }
                guard.initialize();
                if (!guard.isRegistered() && !cfg.dryRun()) {
                    throw new RuntimeException("Safety hotkey unavailable");
                }
                OsExecutionEngine engine = new OsExecutionEngine(guard, cfg.appAllowlist(), cfg.dryRun());
                AgentController.ApprovalProvider approval = cfg.dryRun() ? MainFrame::askApprovalDialog : null;
                AgentController controller = new AgentController(cfg, guard, engine, null, this, approval, null);
                result = controller.runTask(task);
            } catch (Exception ex) {
                ex.printStackTrace();
                String friendly = UserMessages.mapError(cfg.provider(),
                        cfg.provider() == Provider.OLLAMA ? cfg.ollamaModel() : cfg.model(), ex);
                lastErrorMessage = friendly;
                lastErrorCause = ex;
                result = AgentResult.ERROR;
            } finally {
                guard.release();
                final AgentResult r = result;
                SwingUtilities.invokeLater(() -> finishRun(r, cfg));
            }
        }, "agent-run");
        agentThread.start();
    }

    private void finishRun(AgentResult result, AppConfig cfg) {
        if (meterTimer != null) meterTimer.stop();
        long took = runStart > 0 ? System.currentTimeMillis() - runStart : 0;
        timeline.finish();
        setRunning(false);
        setExtendedState(JFrame.NORMAL);
        super.setVisible(true);
        toFront();

        int steps = timeline.stepCount();
        String meta = LocalTime.now().format(HHMM) + " · " + steps + (steps == 1 ? " step" : " steps") + " · "
                + runActions + (runActions == 1 ? " action" : " actions") + " · " + SafetyRail.clock(took);
        String word = resultWord(result);
        boolean good = result == AgentResult.DONE || result == AgentResult.DRY_RUN_COMPLETE;
        boolean stopped = result == AgentResult.ABORTED;
        Icon icon = good ? Icons.check(16, Theme.INK) : (stopped ? Icons.stop(14, Theme.SAFETY) : Icons.alert(16, Theme.INK));

        String detail = resultExplanation(result);
        resultTitle.setText(word);
        resultTitle.setIcon(icon);
        resultMeta.setText(meta);
        resultDetail.setText(detail);
        resultDetail.setVisible(!detail.isEmpty());
        resultBanner.setColors(stopped ? Theme.SAFETY_TINT : Theme.PANEL, stopped ? Theme.SAFETY_LINE : Theme.LINE_SOFT);
        resultBanner.setVisible(true);

        lastRunIcon.setIcon(icon);
        lastRunTitle.setText(word);
        lastRunMeta.setText(meta);
        lastRunTask.setText(runTask);
        lastRunSection.setVisible(true);

        setStatus(icon, "Finished: " + word.toLowerCase(), good ? Theme.INK_2 : (stopped ? Theme.SAFETY_DARK : Theme.INK));
        refreshAll();
        // Keep the run's final usage on the meters (refreshAll resets them to the idle limits)
        SafetyGuard g = safetyGuard;
        if (g != null) {
            rail.setLimits(g.getIterations(), g.getMaxIterations(), g.getActions(), g.getMaxTotalActions(),
                    took, g.getTimeoutMillis());
        }

        if (result == AgentResult.ERROR && lastErrorMessage != null
                && (lastErrorCause == null || lastErrorCause.getMessage() == null || !lastErrorCause.getMessage().contains("Safety hotkey unavailable"))) {
            GuiStarter.showErrorDialog(cfg.provider(), lastErrorMessage,
                    lastErrorCause != null ? lastErrorCause : new RuntimeException(lastErrorMessage));
        }
    }

    static String resultWord(AgentResult r) {
        return switch (r) {
            case DONE -> "Done";
            case DRY_RUN_COMPLETE -> "Dry run complete";
            case FAILED -> "The agent gave up";
            case MAX_ITERATIONS -> "Ran out of steps";
            case ABORTED -> "Stopped";
            case STUCK -> "Stuck";
            case ERROR -> "Error";
        };
    }

    private String resultExplanation(AgentResult r) {
        return switch (r) {
            case DONE -> "";
            case DRY_RUN_COMPLETE -> "Nothing was clicked or typed. A dry run shows one step; turn it off to run the whole task.";
            case FAILED -> lastNotice != null ? lastNotice : "The model said it couldn't finish the task.";
            case MAX_ITERATIONS -> "It used every allowed step without finishing. Try a shorter task or allow more steps in Settings → Safety.";
            case ABORTED -> "Stopped by you, an approval that was denied or timed out, or the emergency stop.";
            case STUCK -> "The screen stopped changing, so it gave up instead of repeating itself.";
            case ERROR -> lastErrorMessage != null ? lastErrorMessage : (lastNotice != null ? lastNotice : "Something went wrong. The raw log has details.");
        };
    }

    /** Dry-run approval: a plain always-on-top Yes/No dialog, waited on from the agent thread. */
    private static boolean askApprovalDialog(String actionDesc, String labelText) {
        final boolean[] approved = {false};
        try {
            SwingUtilities.invokeAndWait(() -> {
                JOptionPane pane = new JOptionPane(
                        labelText + "\n\n" + actionDesc + "\n\n(Dry run: nothing will actually be executed.)",
                        JOptionPane.WARNING_MESSAGE, JOptionPane.YES_NO_OPTION);
                JDialog dialog = pane.createDialog(null, "Approve action");
                dialog.setAlwaysOnTop(true);
                dialog.setVisible(true);
                Object value = pane.getValue();
                approved[0] = value instanceof Integer && (Integer) value == JOptionPane.YES_OPTION;
                dialog.dispose();
            });
        } catch (Exception e) {
            return false;
        }
        return approved[0];
    }

    // ------------------------------------------------------------------ AgentListener (agent thread)

    private static void ui(Runnable r) {
        SwingUtilities.invokeLater(r);
    }

    @Override
    public void onTaskStarted(String task) {
        logLine("Task started: " + task);
    }

    @Override
    public void onIteration(int n) {
        logLine("--- Step " + n + " ---");
        ui(() -> {
            timeline.startStep(n);
            setStatus(Icons.running(11, Theme.ACTIVE), "Looking at the screen · step " + n, Theme.ACTIVE);
        });
    }

    @Override
    public void onFrame(int step, BufferedImage annotated, int cols, int rows) {
        BufferedImage thumb = RunTimeline.thumbnail(annotated);
        ui(() -> timeline.setFrame(step, thumb, cols, rows));
    }

    @Override
    public void onReason(String reason) {
        logLine("Reason: " + reason);
        ui(() -> {
            timeline.setReason(reason);
            setStatus(Icons.running(11, Theme.ACTIVE), "Acting", Theme.ACTIVE);
        });
    }

    @Override
    public void onAction(String actionDesc) {
        logLine("Action: " + actionDesc);
        ui(() -> timeline.addAction(actionDesc));
    }

    @Override
    public void onActionResult(boolean ok, long millis, String detail) {
        if (ok) runActions++;
        logLine(ok ? "  ok (" + millis + " ms)" : "  failed: " + detail);
        ui(() -> {
            timeline.actionResult(ok, millis, detail);
            if (!running) return;
            setStatus(Icons.running(11, Theme.ACTIVE), "Acting", Theme.ACTIVE);
        });
    }

    @Override
    public void onApprovalRequested(String desc) {
        logLine("Awaiting approval: " + desc);
        ui(() -> {
            if (!timeline.markWaiting(30)) {
                timeline.addNotice(desc, true);
            }
            setStatus(Icons.dot(10, Theme.SAFETY, true), "Waiting for you:", Theme.SAFETY_DARK);
            approvalHint.setVisible(!isDryRun());
        });
    }

    @Override
    public void onWarning(String warning) {
        logLine("WARNING: " + warning);
        lastNotice = warning;
        boolean important = warning.startsWith("Agent is stuck") || warning.startsWith("Task stopped")
                || warning.contains("blocked") || warning.contains("refused") || warning.contains("Switching");
        ui(() -> timeline.addNotice(warning, important));
    }

    @Override
    public void onWaitingForModel(int elapsedSeconds) {
        ui(() -> setStatus(Icons.running(11, Theme.ACTIVE), "Waiting for the local model · " + elapsedSeconds + "s", Theme.ACTIVE));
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
        ui(() -> {
            rawLog.append(s + "\n");
            rawLog.setCaretPosition(rawLog.getDocument().getLength());
        });
    }
}

package com.agent.gui;

import com.agent.config.OllamaUrl;
import com.agent.config.Settings;
import com.agent.llm.OllamaApi;
import com.agent.llm.Provider;
import com.agent.llm.RateLimiter;
import com.agent.llm.UserMessages;
import com.agent.llm.VisionLlmClient;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.Arrays;
import java.util.List;

public class SettingsDialog extends JDialog {

    public static final String SECTION_GENERAL = "general";
    public static final String SECTION_SAFETY = "safety";
    public static final String SECTION_GEMINI = "gemini";
    public static final String SECTION_OLLAMA = "ollama";

    private final Settings settings;
    private boolean saved = false;

    private final CardLayout cards = new CardLayout();
    private final JPanel cardPanel = new JPanel(cards);
    private final ButtonGroup navGroup = new ButtonGroup();
    private JToggleButton geminiNav;
    private JToggleButton ollamaNav;
    private Widgets.Tag geminiActive;
    private Widgets.Tag ollamaActive;

    // General
    private JComboBox<Provider> providerCombo;
    private JTextField gridField;
    private JCheckBox debugCheck;

    // Safety
    private JSpinner maxIterSpinner;
    private JCheckBox riskyCheck;
    private JCheckBox allCheck;

    // Gemini
    private JComboBox<String> modelCombo;
    private JButton refreshGeminiBtn;
    private JTextField fallbackField;
    private JSpinner timeoutSpinner;
    private JComboBox<String> thinkingCombo;

    // Ollama
    private JTextField ollamaUrlField;
    private JComboBox<String> ollamaModelCombo;
    private JButton refreshOllamaBtn;
    private JSpinner ollamaNumCtxSpinner;
    private JSpinner ollamaTimeoutSpinner;
    private JSpinner ollamaMaxWidthSpinner;
    private JSpinner ollamaTempSpinner;
    private JCheckBox allowCloudFallbackCheck;
    private JTextField ollamaFallbackField;
    private JCheckBox remoteConfirmCheck;
    private JPanel remoteConfirmRow;
    private JLabel ollamaStatusLabel;
    private String lastWarnedRemoteUrl = null;

    public SettingsDialog(JFrame parent) {
        this(parent, null);
    }

    public SettingsDialog(JFrame parent, String section) {
        super(parent, "Settings", true);
        this.settings = Settings.load();

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.WHITE);

        JPanel nav = new JPanel();
        nav.setLayout(new BoxLayout(nav, BoxLayout.Y_AXIS));
        nav.setBackground(Theme.PANEL);
        nav.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, Theme.LINE_SOFT), Theme.empty(14, 10, 14, 10)));
        nav.setPreferredSize(new Dimension(210, 100));
        nav.getAccessibleContext().setAccessibleName("Settings sections");

        cardPanel.setBackground(Theme.WHITE);
        addSection(nav, SECTION_GENERAL, "General", buildGeneralPanel(), null);
        addSection(nav, SECTION_SAFETY, "Safety", buildSafetyPanel(), null);
        geminiActive = activeTag();
        geminiNav = addSection(nav, SECTION_GEMINI, "Google Gemini", buildGeminiPanel(), geminiActive);
        ollamaActive = activeTag();
        ollamaNav = addSection(nav, SECTION_OLLAMA, "Local Ollama", buildOllamaPanel(), ollamaActive);
        nav.add(Box.createVerticalGlue());

        root.add(nav, BorderLayout.WEST);
        root.add(cardPanel, BorderLayout.CENTER);

        JButton cancel = Theme.secondaryButton("Cancel");
        cancel.addActionListener(e -> dispose());
        JButton save = Theme.primaryButton("Save");
        save.addActionListener(e -> onSave());
        root.add(Forms.footer("Changes apply to the next task.", cancel, save), BorderLayout.SOUTH);
        getRootPane().setDefaultButton(save);

        setContentPane(root);
        updateActiveTags();
        providerCombo.addActionListener(e -> updateActiveTags());

        String start = section != null ? section
                : (Provider.fromString(settings.provider) == Provider.OLLAMA ? SECTION_OLLAMA : SECTION_GENERAL);
        selectSection(start);

        setSize(960, 720);
        setMinimumSize(new Dimension(820, 600));
        setLocationRelativeTo(parent);
    }

    private static Widgets.Tag activeTag() {
        Widgets.Tag t = new Widgets.Tag("ACTIVE", Theme.WHITE, Theme.INK, null);
        t.setFont(Theme.sansBold(9.5f));
        return t;
    }

    private JToggleButton addSection(JPanel nav, String key, String title, JComponent panel, Widgets.Tag tag) {
        JToggleButton b = new JToggleButton();
        b.setLayout(new BorderLayout());
        b.setBorder(Theme.empty(0, 12, 0, 10));
        b.getAccessibleContext().setAccessibleName(title);
        b.putClientProperty("FlatLaf.style", "selectedBackground: #FFFFFF; background: #F6F7F8; hoverBackground: #ECEEF0");
        b.putClientProperty("section", key);
        JLabel name = Theme.label(title, Theme.sans(13f, Font.PLAIN), Theme.INK);
        b.add(name, BorderLayout.CENTER);
        if (tag != null) {
            JPanel tw = new JPanel(new GridBagLayout());
            tw.setOpaque(false);
            tw.add(tag);
            b.add(tw, BorderLayout.EAST);
        }
        b.addItemListener(e -> name.setFont(b.isSelected() ? Theme.sansBold(13f) : Theme.sans(13f, Font.PLAIN)));
        b.addActionListener(e -> cards.show(cardPanel, key));
        Theme.height(b, 38);
        b.setAlignmentX(Component.LEFT_ALIGNMENT);
        navGroup.add(b);
        nav.add(b);
        nav.add(Box.createVerticalStrut(2));

        JScrollPane sp = Widgets.verticalScroll(panel, Theme.WHITE);
        cardPanel.add(sp, key);
        return b;
    }

    private void selectSection(String key) {
        for (AbstractButton b : java.util.Collections.list(navGroup.getElements())) {
            if (key.equals(b.getClientProperty("section"))) {
                b.setSelected(true);
                cards.show(cardPanel, key);
            }
        }
    }

    private void updateActiveTags() {
        boolean ollama = providerCombo.getSelectedItem() == Provider.OLLAMA;
        ollamaActive.setVisible(ollama);
        geminiActive.setVisible(!ollama);
    }

    private static JPanel page(String title, String subtitle) {
        JPanel p = Forms.column();
        p.setBorder(Theme.empty(22, 28, 22, 28));
        p.add(Theme.left(Theme.heading(title, 18f)));
        p.add(Box.createVerticalStrut(4));
        p.add(Theme.left(Theme.label(subtitle, Theme.sans(13f, Font.PLAIN), Theme.INK_2)));
        p.add(Box.createVerticalStrut(20));
        return p;
    }

    private JPanel buildGeneralPanel() {
        JPanel p = page("General", "Which model the agent uses and how it sees the screen.");

        providerCombo = new JComboBox<>(Provider.values());
        providerCombo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean sel, boolean focus) {
                super.getListCellRendererComponent(list, value, index, sel, focus);
                setText(value == Provider.OLLAMA ? "Local Ollama (screenshots stay on this PC)" : "Google Gemini (screenshots go to Google)");
                return this;
            }
        });
        providerCombo.setSelectedItem(Provider.fromString(settings.provider));
        Theme.height(providerCombo, 40);
        p.add(Forms.field("Model provider", providerCombo, null));
        p.add(Box.createVerticalStrut(18));

        gridField = Forms.textField(settings.grid, true);
        gridField.setMaximumSize(new Dimension(200, 40));
        p.add(Forms.field("Grid (columns × rows)", gridField,
                "The numbered grid drawn on each screenshot so the model can point at things. 16x9 suits most screens; more cells means finer aim but smaller labels."));
        p.add(Box.createVerticalStrut(18));

        debugCheck = new JCheckBox("", settings.saveDebugFrames);
        p.add(Forms.checkWithText(debugCheck, "Save each screenshot to disk",
                "Keeps the gridded screenshots in " + com.agent.config.AppPaths.runsDir() + " for troubleshooting. They can contain anything that was on screen."));
        return p;
    }

    private JPanel buildSafetyPanel() {
        JPanel p = page("Safety", "When the agent stops by itself and when it asks you first.");

        maxIterSpinner = Forms.spinner(new SpinnerNumberModel(settings.maxIterations, 1, 10, 1));
        maxIterSpinner.setMaximumSize(new Dimension(140, 38));
        p.add(Forms.field("Most steps per task (1–10)", maxIterSpinner,
                "Each step is one screenshot and up to 3 actions. Tasks also stop after 25 actions or the time limit."));
        p.add(Box.createVerticalStrut(22));

        p.add(Theme.left(Theme.label("Ask before", Theme.sansBold(13f), Theme.INK)));
        p.add(Box.createVerticalStrut(10));
        riskyCheck = new JCheckBox("", settings.confirmRiskyActions);
        p.add(Forms.checkWithText(riskyCheck, "Risky actions",
                "Anything the model marks as deleting, sending, submitting, buying, installing or changing settings. Strongly recommended."));
        p.add(Box.createVerticalStrut(12));
        allCheck = new JCheckBox("", settings.confirmAll);
        p.add(Forms.checkWithText(allCheck, "Every action",
                "Slow, but you see and approve each click and keystroke."));
        p.add(Box.createVerticalStrut(12));
        JCheckBox winAlways = new JCheckBox("", true);
        winAlways.setEnabled(false);
        p.add(Forms.checkWithText(winAlways, "Windows-key shortcuts (always on)",
                "Shortcuts like WIN+R can start any program, so they always need your approval."));
        p.add(Box.createVerticalStrut(22));

        Widgets.RoundPanel keys = new Widgets.RoundPanel(null, Theme.PANEL, Theme.LINE_SOFT, 10);
        keys.setLayout(new BoxLayout(keys, BoxLayout.Y_AXIS));
        keys.setBorder(Theme.empty(14, 16, 14, 16));
        keys.setAlignmentX(Component.LEFT_ALIGNMENT);
        keys.add(Theme.left(Theme.label("Hotkeys (work even when the window is minimized)", Theme.sansBold(12f), Theme.MUTED)));
        keys.add(Box.createVerticalStrut(10));
        keys.add(hotkeyRow("Ctrl Alt Shift Q", "Stop everything", true));
        keys.add(Box.createVerticalStrut(6));
        keys.add(hotkeyRow("Ctrl Alt Shift Y", "Allow the action being asked about", false));
        keys.add(Box.createVerticalStrut(6));
        keys.add(hotkeyRow("Ctrl Alt Shift N", "Deny it", false));
        keys.setMaximumSize(new Dimension(Integer.MAX_VALUE, keys.getPreferredSize().height + 4));
        p.add(keys);
        p.add(Box.createVerticalStrut(16));
        p.add(Theme.left(Theme.muted("Apps it may open are set by app.allowlist in config.local.properties.")));
        return p;
    }

    private static JPanel hotkeyRow(String keys, String text, boolean safety) {
        JPanel r = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        r.setOpaque(false);
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        Widgets.Keycap k = safety ? Widgets.Keycap.safety(keys) : new Widgets.Keycap(keys);
        k.setPreferredSize(new Dimension(130, k.getPreferredSize().height));
        r.add(k);
        r.add(Box.createHorizontalStrut(12));
        r.add(Theme.label(text, Theme.sans(13f, Font.PLAIN), Theme.INK));
        return r;
    }

    private JPanel buildGeminiPanel() {
        JPanel p = page("Google Gemini", "Cloud model. Faster and more accurate; screenshots are sent to Google.");

        modelCombo = new JComboBox<>(new String[]{settings.model});
        modelCombo.setEditable(true);
        modelCombo.setFont(Theme.mono(13f, Font.PLAIN));
        refreshGeminiBtn = Theme.iconButton(Icons.refresh(16, Theme.INK), "Refresh model list");
        refreshGeminiBtn.setPreferredSize(new Dimension(40, 40));
        refreshGeminiBtn.addActionListener(e -> refreshGeminiModels());
        p.add(Forms.field("Model", Forms.withButton(modelCombo, refreshGeminiBtn), "The exact model ID, for example gemini-3.5-flash."));
        p.add(Box.createVerticalStrut(18));

        fallbackField = Forms.textField(String.join(", ", settings.fallbackModels), true);
        p.add(Forms.field("Backup models", fallbackField, "Tried in order when the main model's free daily quota is used up."));
        p.add(Box.createVerticalStrut(18));

        JPanel row = Forms.grid(2, 20, 0);
        int timeoutVal = Math.max(10, Math.min(3600, settings.timeoutSeconds));
        timeoutSpinner = Forms.spinner(new SpinnerNumberModel(timeoutVal, 10, 3600, 10));
        row.add(Forms.field("Time limit per task (s)", timeoutSpinner, null));
        thinkingCombo = new JComboBox<>(new String[]{"minimal", "low", "medium", "high"});
        thinkingCombo.setSelectedItem(settings.thinkingLevel);
        Theme.height(thinkingCombo, 38);
        row.add(Forms.field("Thinking", thinkingCombo, null));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        p.add(row);
        p.add(Box.createVerticalStrut(6));
        p.add(Theme.left(Theme.muted("More thinking is more careful but slower and uses more of the quota.")));
        return p;
    }

    private JPanel buildOllamaPanel() {
        JPanel p = page("Local Ollama", "Runs the vision model on this PC. Screenshots stay here.");

        ollamaStatusLabel = Theme.label("", Theme.sans(12f, Font.PLAIN), Theme.MUTED);
        ollamaStatusLabel.setIconTextGap(8);
        Forms.setStatus(ollamaStatusLabel, "Not checked yet. Install Ollama from ollama.com, then run: ollama pull <model>", Forms.Kind.INFO);
        p.add(Theme.left(ollamaStatusLabel));
        p.add(Box.createVerticalStrut(16));

        JPanel top = Forms.grid(2, 20, 0);
        ollamaUrlField = Forms.textField(settings.ollamaUrl != null ? settings.ollamaUrl : "http://localhost:11434", true);
        JButton check = Theme.secondaryButton("Check");
        check.addActionListener(e -> refreshOllamaModels());
        top.add(Forms.field("Server address", Forms.withButton(ollamaUrlField, check), null));

        ollamaModelCombo = new JComboBox<>();
        ollamaModelCombo.setEditable(true);
        ollamaModelCombo.setFont(Theme.mono(13f, Font.PLAIN));
        if (settings.ollamaModel != null && !settings.ollamaModel.isEmpty()) {
            ollamaModelCombo.addItem(settings.ollamaModel);
            ollamaModelCombo.setSelectedItem(settings.ollamaModel);
        }
        refreshOllamaBtn = Theme.iconButton(Icons.refresh(16, Theme.INK), "Refresh model list");
        refreshOllamaBtn.setPreferredSize(new Dimension(40, 40));
        refreshOllamaBtn.addActionListener(e -> refreshOllamaModels());
        top.add(Forms.field("Vision model", Forms.withButton(ollamaModelCombo, refreshOllamaBtn), null));
        top.setMaximumSize(new Dimension(Integer.MAX_VALUE, top.getPreferredSize().height));
        p.add(top);
        p.add(Box.createVerticalStrut(6));
        p.add(Theme.left(Theme.muted("Only models that can see images will work; they're marked (vision) after you check.")));

        remoteConfirmCheck = new JCheckBox("", settings.ollamaRemoteConfirmed);
        remoteConfirmRow = Forms.checkWithText(remoteConfirmCheck, "I trust this remote server",
                "This address isn't this PC, so screenshots of your screen will travel over the network to it.");
        remoteConfirmRow.setBorder(Theme.empty(12, 0, 0, 0));
        remoteConfirmRow.setVisible(false);
        p.add(remoteConfirmRow);
        p.add(Box.createVerticalStrut(18));

        ollamaFallbackField = Forms.textField(String.join(", ", settings.ollamaFallbackModels), true);
        p.add(Forms.field("Backup local models", ollamaFallbackField,
                "Tried in order if the main model isn't installed or won't fit in memory. Separate from the Gemini backups."));
        p.add(Box.createVerticalStrut(20));
        p.add(Forms.divider());
        p.add(Box.createVerticalStrut(16));

        p.add(Theme.left(Theme.label("Performance", Theme.sansBold(13f), Theme.INK)));
        p.add(Box.createVerticalStrut(10));
        JPanel perf = Forms.grid(4, 16, 0);
        ollamaNumCtxSpinner = Forms.spinner(new SpinnerNumberModel(Math.max(512, Math.min(131072, settings.ollamaNumCtx)), 512, 131072, 512));
        ollamaTimeoutSpinner = Forms.spinner(new SpinnerNumberModel(Math.max(10, Math.min(3600, settings.ollamaRequestTimeoutSeconds)), 10, 3600, 10));
        ollamaMaxWidthSpinner = Forms.spinner(new SpinnerNumberModel(Math.max(256, Math.min(3840, settings.ollamaMaxImageWidth)), 256, 3840, 64));
        ollamaTempSpinner = Forms.spinner(new SpinnerNumberModel(Math.max(0.0, Math.min(2.0, settings.ollamaTemperature)), 0.0, 2.0, 0.05));
        perf.add(smallField("Context window", ollamaNumCtxSpinner));
        perf.add(smallField("Wait per step (s)", ollamaTimeoutSpinner));
        perf.add(smallField("Screenshot width (px)", ollamaMaxWidthSpinner));
        perf.add(smallField("Temperature", ollamaTempSpinner));
        perf.setMaximumSize(new Dimension(Integer.MAX_VALUE, perf.getPreferredSize().height));
        p.add(perf);
        p.add(Box.createVerticalStrut(6));
        p.add(Theme.left(Theme.muted("Slow PC? Lower the screenshot width first; it speeds up every step.")));
        p.add(Box.createVerticalStrut(20));

        Widgets.RoundPanel cloud = new Widgets.RoundPanel(new BorderLayout(), new Color(0xFFF8F3), Theme.SAFETY_LINE, 10);
        cloud.setBorder(Theme.empty(14, 16, 14, 16));
        cloud.setAlignmentX(Component.LEFT_ALIGNMENT);
        allowCloudFallbackCheck = new JCheckBox("", settings.allowCloudFallback);
        cloud.add(Forms.checkWithText(allowCloudFallbackCheck, "Offer Gemini if the local model can't run",
                "Off by default. You'll be asked each time, and screenshots then go to Google. Needs a Gemini key."), BorderLayout.CENTER);
        cloud.setMaximumSize(new Dimension(Integer.MAX_VALUE, cloud.getPreferredSize().height + 20));
        p.add(cloud);

        final String initialUrl = settings.ollamaUrl != null ? settings.ollamaUrl.trim() : "";
        ollamaUrlField.getDocument().addDocumentListener(new DocumentListener() {
            private void onUrlEdited() {
                if (!ollamaUrlField.getText().trim().equals(initialUrl)) {
                    remoteConfirmCheck.setSelected(false);
                }
                updateRemoteConfirmState(false);
            }

            @Override public void insertUpdate(DocumentEvent e) { onUrlEdited(); }
            @Override public void removeUpdate(DocumentEvent e) { onUrlEdited(); }
            @Override public void changedUpdate(DocumentEvent e) { onUrlEdited(); }
        });
        ollamaUrlField.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                updateRemoteConfirmState(true);
            }
        });
        updateRemoteConfirmState(false);
        return p;
    }

    private static JPanel smallField(String label, JComponent control) {
        JPanel p = Forms.column();
        JLabel l = Theme.label(label, Theme.sans(12f, Font.PLAIN), Theme.INK_2);
        l.setLabelFor(control);
        p.add(Theme.left(l));
        p.add(Box.createVerticalStrut(6));
        control.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(control);
        return p;
    }

    private void updateRemoteConfirmState(boolean warnDialogIfRemote) {
        String raw = ollamaUrlField.getText().trim();
        try {
            OllamaUrl parsed = OllamaGuiHelper.validateUrl(raw);
            boolean remote = parsed.isRemote();
            if (remoteConfirmRow.isVisible() != remote) {
                remoteConfirmRow.setVisible(remote);
                if (!remote) {
                    remoteConfirmCheck.setSelected(false);
                    lastWarnedRemoteUrl = null;
                }
                remoteConfirmRow.getParent().revalidate();
            }
            if (remote && warnDialogIfRemote && !parsed.getNormalizedUrl().equals(lastWarnedRemoteUrl)) {
                lastWarnedRemoteUrl = parsed.getNormalizedUrl();
                OllamaGuiHelper.showRemoteUrlWarningDialog(this, parsed.getNormalizedUrl());
            }
        } catch (IllegalArgumentException ex) {
            if (remoteConfirmRow.isVisible()) {
                remoteConfirmRow.setVisible(false);
                remoteConfirmCheck.setSelected(false);
                remoteConfirmRow.getParent().revalidate();
            }
        }
    }

    private String getSelectedOllamaModel() {
        Object editorVal = ollamaModelCombo.getEditor().getItem();
        if (editorVal != null && !editorVal.toString().trim().isEmpty()) {
            return OllamaGuiHelper.extractModelName(editorVal.toString());
        }
        Object sel = ollamaModelCombo.getSelectedItem();
        return sel != null ? OllamaGuiHelper.extractModelName(sel.toString()) : "";
    }

    private void onSave() {
        Provider selectedProvider = (Provider) providerCombo.getSelectedItem();
        String grid = gridField.getText().trim();
        String geminiModel = modelCombo.getEditor().getItem() != null
                ? modelCombo.getEditor().getItem().toString().trim()
                : (modelCombo.getSelectedItem() != null ? modelCombo.getSelectedItem().toString().trim() : "");
        String ollamaUrlRaw = ollamaUrlField.getText().trim();
        String ollamaModel = getSelectedOllamaModel();
        int numCtx = (int) ollamaNumCtxSpinner.getValue();
        int ollamaTimeout = (int) ollamaTimeoutSpinner.getValue();
        int ollamaMaxWidth = (int) ollamaMaxWidthSpinner.getValue();
        double ollamaTemp = ((Number) ollamaTempSpinner.getValue()).doubleValue();

        String validationError = validateInputs(selectedProvider, grid, geminiModel, ollamaUrlRaw, ollamaModel,
                numCtx, ollamaTimeout, ollamaMaxWidth, ollamaTemp);
        if (validationError != null) {
            JOptionPane.showMessageDialog(this, validationError, "Check your settings", JOptionPane.ERROR_MESSAGE);
            return;
        }

        OllamaUrl parsedOllamaUrl = OllamaGuiHelper.validateUrl(ollamaUrlRaw);
        if (parsedOllamaUrl.isRemote() && !remoteConfirmCheck.isSelected()) {
            selectSection(SECTION_OLLAMA);
            remoteConfirmRow.setVisible(true);
            remoteConfirmRow.getParent().revalidate();
            OllamaGuiHelper.showRemoteUrlWarningDialog(this, parsedOllamaUrl.getNormalizedUrl());
            lastWarnedRemoteUrl = parsedOllamaUrl.getNormalizedUrl();
            return;
        }

        settings.provider = selectedProvider == Provider.OLLAMA ? "ollama" : "gemini";
        settings.grid = grid;
        settings.maxIterations = (int) maxIterSpinner.getValue();
        settings.confirmRiskyActions = riskyCheck.isSelected();
        settings.confirmAll = allCheck.isSelected();
        settings.saveDebugFrames = debugCheck.isSelected();

        settings.model = geminiModel;
        settings.fallbackModels = splitList(fallbackField.getText());
        settings.timeoutSeconds = (int) timeoutSpinner.getValue();
        settings.thinkingLevel = (String) thinkingCombo.getSelectedItem();

        settings.ollamaUrl = parsedOllamaUrl.getNormalizedUrl();
        settings.ollamaModel = ollamaModel;
        settings.ollamaNumCtx = numCtx;
        settings.ollamaRequestTimeoutSeconds = ollamaTimeout;
        settings.ollamaMaxImageWidth = ollamaMaxWidth;
        settings.ollamaTemperature = ollamaTemp;
        settings.allowCloudFallback = allowCloudFallbackCheck.isSelected();
        settings.ollamaFallbackModels = splitList(ollamaFallbackField.getText());
        settings.ollamaRemoteConfirmed = parsedOllamaUrl.isRemote() && remoteConfirmCheck.isSelected();

        settings.save();
        saved = true;
        dispose();
    }

    private static List<String> splitList(String text) {
        List<String> list = new java.util.ArrayList<>(Arrays.asList(text.split(",")));
        list.replaceAll(String::trim);
        list.removeIf(String::isEmpty);
        return list;
    }

    static String validateInputs(
            Provider provider,
            String grid,
            String geminiModel,
            String ollamaUrl,
            String ollamaModel,
            int numCtx,
            int ollamaTimeout,
            int ollamaMaxWidth,
            double ollamaTemp
    ) {
        try {
            com.agent.vision.SetOfMarksAnnotator.parseGrid(grid);
        } catch (IllegalArgumentException ex) {
            return ex.getMessage();
        }
        if (geminiModel == null || geminiModel.isEmpty() || geminiModel.contains(" ")) {
            return "Gemini model ID cannot be empty or contain spaces.";
        }
        try {
            OllamaGuiHelper.validateUrl(ollamaUrl);
        } catch (IllegalArgumentException ex) {
            return ex.getMessage();
        }
        if (provider == Provider.OLLAMA && (ollamaModel == null || ollamaModel.trim().isEmpty())) {
            return "Please enter or select an Ollama vision model.";
        }
        if (numCtx <= 0) {
            return "Context window (num_ctx) must be positive.";
        }
        if (ollamaTimeout <= 0) {
            return "Ollama request timeout must be positive.";
        }
        if (ollamaMaxWidth < 128) {
            return "Max image width must be at least 128 pixels.";
        }
        if (ollamaTemp < 0.0 || ollamaTemp > 2.0) {
            return "Temperature must be between 0.0 and 2.0.";
        }
        return null;
    }

    private void refreshOllamaModels() {
        String rawUrl = ollamaUrlField.getText().trim();
        OllamaUrl parsed;
        try {
            parsed = OllamaGuiHelper.validateUrl(rawUrl);
        } catch (IllegalArgumentException ex) {
            Forms.setStatus(ollamaStatusLabel, ex.getMessage(), Forms.Kind.PROBLEM);
            return;
        }
        updateRemoteConfirmState(true);

        refreshOllamaBtn.setEnabled(false);
        Forms.setStatus(ollamaStatusLabel, "Checking Ollama…", Forms.Kind.WORKING);

        String baseUrl = parsed.getNormalizedUrl();
        new Thread(() -> {
            try {
                OllamaApi api = new OllamaApi(baseUrl);
                String version = api.checkConnection();
                List<OllamaApi.ModelInfo> models = api.listModels();

                SwingUtilities.invokeLater(() -> {
                    String currentModel = getSelectedOllamaModel();
                    OllamaGuiHelper.populateModelComboAndStatus(ollamaModelCombo, ollamaStatusLabel, version, models, currentModel);
                    boolean anyVision = models.stream().anyMatch(OllamaApi.ModelInfo::visionCapable);
                    Forms.setStatus(ollamaStatusLabel, ollamaStatusLabel.getText(),
                            models.isEmpty() || !anyVision ? Forms.Kind.PROBLEM : Forms.Kind.OK);
                    refreshOllamaBtn.setEnabled(true);
                });
            } catch (Exception ex) {
                String friendly = UserMessages.mapError(Provider.OLLAMA, "", ex);
                SwingUtilities.invokeLater(() -> {
                    Forms.setStatus(ollamaStatusLabel, friendly, Forms.Kind.PROBLEM);
                    refreshOllamaBtn.setEnabled(true);
                });
            }
        }, "ollama-check").start();
    }

    private void refreshGeminiModels() {
        String key = new com.agent.config.KeyStore().load().orElse(null);
        if (key == null) {
            String envKey = System.getenv("GEMINI_API_KEY");
            key = (envKey != null && !envKey.isBlank()) ? envKey.trim() : null;
        }
        if (key == null) {
            JOptionPane.showMessageDialog(this, "Add a Gemini API key first (gear menu → Provider and API key).");
            return;
        }
        final String apiKey = key;
        refreshGeminiBtn.setEnabled(false);
        new Thread(() -> {
            try {
                VisionLlmClient client = new VisionLlmClient(apiKey, "unused", new RateLimiter(0), "low");
                List<String> list = client.listModelsGui();
                SwingUtilities.invokeLater(() -> {
                    String current = modelCombo.getSelectedItem() != null ? modelCombo.getSelectedItem().toString() : "";
                    modelCombo.removeAllItems();
                    for (String s : list) {
                        modelCombo.addItem(s);
                    }
                    if (!current.isEmpty()) {
                        modelCombo.setSelectedItem(current);
                    }
                    refreshGeminiBtn.setEnabled(true);
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    refreshGeminiBtn.setEnabled(true);
                    GuiStarter.showErrorDialog(Provider.GEMINI, "Couldn't load the model list.", ex);
                });
            }
        }, "gemini-models").start();
    }

    public boolean isSaved() {
        return saved;
    }
}

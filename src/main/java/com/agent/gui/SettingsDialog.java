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

    private final Settings settings;
    private boolean saved = false;

    private JTabbedPane tabs;

    // General
    private JComboBox<Provider> providerCombo;
    private JTextField gridField;
    private JSpinner maxIterSpinner;
    private JCheckBox riskyCheck;
    private JCheckBox allCheck;
    private JCheckBox debugCheck;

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
    private JCheckBox remoteConfirmCheck;
    private JLabel ollamaStatusLabel;
    private String lastWarnedRemoteUrl = null;

    public SettingsDialog(JFrame parent) {
        super(parent, "Settings", true);
        this.settings = Settings.load();

        setLayout(new BorderLayout(8, 8));

        tabs = new JTabbedPane();
        tabs.addTab("General", buildGeneralPanel());
        tabs.addTab("Local Ollama", buildOllamaPanel());
        tabs.addTab("Google Gemini", buildGeminiPanel());

        if (Provider.fromString(settings.provider) == Provider.OLLAMA) {
            tabs.setSelectedIndex(1);
        }

        add(tabs, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton cancel = new JButton("Cancel");
        JButton save = new JButton("Save");

        cancel.addActionListener(e -> dispose());
        save.addActionListener(e -> onSave());

        buttons.add(cancel);
        buttons.add(save);
        add(buttons, BorderLayout.SOUTH);

        pack();
        setMinimumSize(new Dimension(520, 420));
        setLocationRelativeTo(parent);
    }

    private JPanel buildGeneralPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel form = new JPanel(new GridLayout(0, 2, 10, 10));

        form.add(new JLabel("Active Provider:"));
        providerCombo = new JComboBox<>(Provider.values());
        providerCombo.setSelectedItem(Provider.fromString(settings.provider));
        form.add(providerCombo);

        form.add(new JLabel("Grid (cols x rows):"));
        gridField = new JTextField(settings.grid);
        form.add(gridField);

        form.add(new JLabel("Max Iterations (1-10):"));
        maxIterSpinner = new JSpinner(new SpinnerNumberModel(settings.maxIterations, 1, 10, 1));
        form.add(maxIterSpinner);

        form.add(new JLabel("Confirm Risky Actions:"));
        riskyCheck = new JCheckBox("", settings.confirmRiskyActions);
        form.add(riskyCheck);

        form.add(new JLabel("Confirm ALL Actions:"));
        allCheck = new JCheckBox("", settings.confirmAll);
        form.add(allCheck);

        form.add(new JLabel("Save Debug Frames:"));
        debugCheck = new JCheckBox("", settings.saveDebugFrames);
        form.add(debugCheck);

        panel.add(form, BorderLayout.NORTH);

        JLabel note = new JLabel("<html><i>Changing the active provider takes effect on the next task.</i></html>");
        panel.add(note, BorderLayout.SOUTH);

        return panel;
    }

    private JPanel buildOllamaPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel form = new JPanel(new GridLayout(0, 2, 10, 8));

        form.add(new JLabel("Ollama URL:"));
        ollamaUrlField = new JTextField(settings.ollamaUrl != null ? settings.ollamaUrl : "http://localhost:11434");
        form.add(ollamaUrlField);

        form.add(new JLabel("Ollama Vision Model:"));
        JPanel modelPanel = new JPanel(new BorderLayout(5, 0));
        ollamaModelCombo = new JComboBox<>();
        ollamaModelCombo.setEditable(true);
        if (settings.ollamaModel != null && !settings.ollamaModel.isEmpty()) {
            ollamaModelCombo.addItem(settings.ollamaModel);
            ollamaModelCombo.setSelectedItem(settings.ollamaModel);
        }
        modelPanel.add(ollamaModelCombo, BorderLayout.CENTER);
        refreshOllamaBtn = new JButton("Refresh");
        refreshOllamaBtn.addActionListener(e -> refreshOllamaModels());
        modelPanel.add(refreshOllamaBtn, BorderLayout.EAST);
        form.add(modelPanel);

        form.add(new JLabel("Context Window (num_ctx):"));
        int numCtxVal = Math.max(512, Math.min(131072, settings.ollamaNumCtx));
        ollamaNumCtxSpinner = new JSpinner(new SpinnerNumberModel(numCtxVal, 512, 131072, 512));
        form.add(ollamaNumCtxSpinner);

        form.add(new JLabel("Request Timeout (seconds):"));
        int reqTimeoutVal = Math.max(10, Math.min(3600, settings.ollamaRequestTimeoutSeconds));
        ollamaTimeoutSpinner = new JSpinner(new SpinnerNumberModel(reqTimeoutVal, 10, 3600, 10));
        form.add(ollamaTimeoutSpinner);

        form.add(new JLabel("Max Image Width (px):"));
        int maxWidthVal = Math.max(256, Math.min(3840, settings.ollamaMaxImageWidth));
        ollamaMaxWidthSpinner = new JSpinner(new SpinnerNumberModel(maxWidthVal, 256, 3840, 64));
        form.add(ollamaMaxWidthSpinner);

        form.add(new JLabel("Temperature (0.0 - 2.0):"));
        double tempVal = Math.max(0.0, Math.min(2.0, settings.ollamaTemperature));
        ollamaTempSpinner = new JSpinner(new SpinnerNumberModel(tempVal, 0.0, 2.0, 0.05));
        form.add(ollamaTempSpinner);

        form.add(new JLabel("Allow Cloud Fallback (Gemini):"));
        allowCloudFallbackCheck = new JCheckBox("", settings.allowCloudFallback);
        form.add(allowCloudFallbackCheck);

        panel.add(form, BorderLayout.NORTH);

        JPanel footer = new JPanel();
        footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));

        JLabel fallbackWarn = new JLabel("<html><font color='#A52A2A'>Warning: Cloud fallback is off by default. Enabling it allows fallback to Google Gemini (sends screenshots to Google, requires confirmation).</font></html>");
        fallbackWarn.setAlignmentX(Component.LEFT_ALIGNMENT);
        footer.add(fallbackWarn);
        footer.add(Box.createRigidArea(new Dimension(0, 6)));

        remoteConfirmCheck = new JCheckBox("<html><b>Remote URL Warning:</b> I understand screenshots will cross the network to this remote Ollama host.</html>");
        remoteConfirmCheck.setForeground(new Color(165, 42, 42));
        remoteConfirmCheck.setAlignmentX(Component.LEFT_ALIGNMENT);
        remoteConfirmCheck.setSelected(settings.ollamaRemoteConfirmed);
        remoteConfirmCheck.setVisible(false);
        footer.add(remoteConfirmCheck);
        footer.add(Box.createRigidArea(new Dimension(0, 6)));

        ollamaStatusLabel = new JLabel("<html><i>" + OllamaGuiHelper.OLLAMA_MISSING_INSTRUCTIONS.replace("`", "") + "</i></html>");
        ollamaStatusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        footer.add(ollamaStatusLabel);

        panel.add(footer, BorderLayout.SOUTH);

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
        return panel;
    }

    private JPanel buildGeminiPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel form = new JPanel(new GridLayout(0, 2, 10, 10));

        form.add(new JLabel("Gemini Model:"));
        JPanel modelPanel = new JPanel(new BorderLayout(5, 0));
        modelCombo = new JComboBox<>(new String[]{settings.model});
        modelCombo.setEditable(true);
        modelPanel.add(modelCombo, BorderLayout.CENTER);
        refreshGeminiBtn = new JButton("Refresh");
        refreshGeminiBtn.addActionListener(e -> refreshGeminiModels());
        modelPanel.add(refreshGeminiBtn, BorderLayout.EAST);
        form.add(modelPanel);

        form.add(new JLabel("Fallback Models (comma-sep):"));
        fallbackField = new JTextField(String.join(",", settings.fallbackModels));
        form.add(fallbackField);

        form.add(new JLabel("Task Timeout (seconds):"));
        int timeoutVal = Math.max(10, Math.min(3600, settings.timeoutSeconds));
        timeoutSpinner = new JSpinner(new SpinnerNumberModel(timeoutVal, 10, 3600, 10));
        form.add(timeoutSpinner);

        form.add(new JLabel("Thinking Level:"));
        thinkingCombo = new JComboBox<>(new String[]{"minimal", "low", "medium", "high"});
        thinkingCombo.setSelectedItem(settings.thinkingLevel);
        form.add(thinkingCombo);

        panel.add(form, BorderLayout.NORTH);
        return panel;
    }

    private void updateRemoteConfirmState(boolean warnDialogIfRemote) {
        String raw = ollamaUrlField.getText().trim();
        try {
            OllamaUrl parsed = OllamaGuiHelper.validateUrl(raw);
            boolean remote = parsed.isRemote();
            if (remoteConfirmCheck.isVisible() != remote) {
                remoteConfirmCheck.setVisible(remote);
                if (!remote) {
                    remoteConfirmCheck.setSelected(false);
                    lastWarnedRemoteUrl = null;
                }
                pack();
            }
            if (remote && warnDialogIfRemote && !parsed.getNormalizedUrl().equals(lastWarnedRemoteUrl)) {
                lastWarnedRemoteUrl = parsed.getNormalizedUrl();
                OllamaGuiHelper.showRemoteUrlWarningDialog(this, parsed.getNormalizedUrl());
            }
        } catch (IllegalArgumentException ex) {
            if (remoteConfirmCheck.isVisible()) {
                remoteConfirmCheck.setVisible(false);
                remoteConfirmCheck.setSelected(false);
                pack();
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

        String validationError = validateInputs(
                selectedProvider, grid, geminiModel, ollamaUrlRaw, ollamaModel,
                numCtx, ollamaTimeout, ollamaMaxWidth, ollamaTemp
        );
        if (validationError != null) {
            JOptionPane.showMessageDialog(this, validationError, "Invalid Settings", JOptionPane.ERROR_MESSAGE);
            return;
        }

        OllamaUrl parsedOllamaUrl = OllamaGuiHelper.validateUrl(ollamaUrlRaw);
        if (parsedOllamaUrl.isRemote() && !remoteConfirmCheck.isSelected()) {
            tabs.setSelectedIndex(1);
            remoteConfirmCheck.setVisible(true);
            pack();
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
        List<String> fbList = new java.util.ArrayList<>(Arrays.asList(fallbackField.getText().split(",")));
        fbList.replaceAll(String::trim);
        fbList.removeIf(String::isEmpty);
        settings.fallbackModels = fbList;
        settings.timeoutSeconds = (int) timeoutSpinner.getValue();
        settings.thinkingLevel = (String) thinkingCombo.getSelectedItem();

        settings.ollamaUrl = parsedOllamaUrl.getNormalizedUrl();
        settings.ollamaModel = ollamaModel;
        settings.ollamaNumCtx = numCtx;
        settings.ollamaRequestTimeoutSeconds = ollamaTimeout;
        settings.ollamaMaxImageWidth = ollamaMaxWidth;
        settings.ollamaTemperature = ollamaTemp;
        settings.allowCloudFallback = allowCloudFallbackCheck.isSelected();
        settings.ollamaRemoteConfirmed = parsedOllamaUrl.isRemote() && remoteConfirmCheck.isSelected();

        settings.save();
        saved = true;
        dispose();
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
        if (grid == null || !grid.matches("\\d+x\\d+")) {
            return "Grid must be in format COLSxROWS (for example: 16x9).";
        }
        String[] parts = grid.split("x");
        int cols = Integer.parseInt(parts[0]);
        int rows = Integer.parseInt(parts[1]);
        if (cols < 2 || rows < 2 || cols > 64 || rows > 64) {
            return "Grid columns and rows must be between 2 and 64.";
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
            ollamaStatusLabel.setForeground(Color.RED);
            ollamaStatusLabel.setText(ex.getMessage());
            return;
        }
        updateRemoteConfirmState(true);

        refreshOllamaBtn.setEnabled(false);
        ollamaStatusLabel.setForeground(Color.BLUE);
        ollamaStatusLabel.setText("Refreshing Ollama models...");

        String baseUrl = parsed.getNormalizedUrl();
        new Thread(() -> {
            try {
                OllamaApi api = new OllamaApi(baseUrl);
                String version = api.checkConnection();
                List<OllamaApi.ModelInfo> models = api.listModels();

                SwingUtilities.invokeLater(() -> {
                    String currentModel = getSelectedOllamaModel();
                    OllamaGuiHelper.populateModelComboAndStatus(
                            ollamaModelCombo, ollamaStatusLabel, version, models, currentModel
                    );
                    refreshOllamaBtn.setEnabled(true);
                });
            } catch (Exception ex) {
                String friendly = UserMessages.mapError(Provider.OLLAMA, "", ex);
                SwingUtilities.invokeLater(() -> {
                    ollamaStatusLabel.setForeground(Color.RED);
                    ollamaStatusLabel.setText(friendly);
                    refreshOllamaBtn.setEnabled(true);
                    GuiStarter.showErrorDialog(Provider.OLLAMA, friendly, ex);
                });
            }
        }).start();
    }

    private void refreshGeminiModels() {
        String key = new com.agent.config.KeyStore().load().orElse(null);
        if (key == null) {
            JOptionPane.showMessageDialog(this, "API key missing.");
            return;
        }
        refreshGeminiBtn.setEnabled(false);
        new Thread(() -> {
            try {
                VisionLlmClient client = new VisionLlmClient(key, "gemini-1.5-flash", new RateLimiter(0), "low");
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
                    GuiStarter.showErrorDialog(Provider.GEMINI, "Failed to refresh models.", ex);
                });
            }
        }).start();
    }

    public boolean isSaved() {
        return saved;
    }
}

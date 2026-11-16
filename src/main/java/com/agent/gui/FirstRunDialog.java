package com.agent.gui;

import com.agent.config.KeyStore;
import com.agent.config.OllamaUrl;
import com.agent.config.Settings;
import com.agent.llm.OllamaApi;
import com.agent.llm.Provider;
import com.agent.llm.UserMessages;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

public class FirstRunDialog extends JDialog {

    private static final String CARD_GEMINI = "GEMINI";
    private static final String CARD_OLLAMA = "OLLAMA";

    private final JRadioButton geminiRadio;
    private final JRadioButton ollamaRadio;
    private final JPanel cardsPanel;
    private final CardLayout cardLayout;

    // Gemini components
    private JPasswordField keyField;
    private JButton checkButton;
    private JCheckBox privacyCheck;
    private JLabel statusLabel;
    private boolean keyCheckedAndValid = false;

    // Ollama components
    private JTextField ollamaUrlField;
    private JButton checkOllamaButton;
    private JComboBox<String> ollamaModelCombo;
    private JButton refreshOllamaButton;
    private JLabel ollamaStatusLabel;
    private JCheckBox ollamaRemoteConfirmCheck;
    private JCheckBox ollamaPrivacyCheck;
    private String lastWarnedRemoteUrl = null;

    // Bottom buttons
    private final JButton saveButton;
    private final JButton sessionOnlyButton;

    private boolean setupComplete = false;

    public FirstRunDialog(JFrame parent) {
        super(parent, "Desktop Agent - First Run Setup", true);
        setLayout(new BorderLayout(10, 10));

        Settings existing = Settings.load();

        JPanel mainPanel = new JPanel();
        mainPanel.setLayout(new BoxLayout(mainPanel, BoxLayout.Y_AXIS));
        mainPanel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        JLabel welcomeLabel = new JLabel("<html><b>Welcome to Desktop Agent!</b><br>Choose how you want to run the vision model:</html>");
        welcomeLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        mainPanel.add(welcomeLabel);
        mainPanel.add(Box.createRigidArea(new Dimension(0, 8)));

        // Provider choice
        JPanel providerPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        providerPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        geminiRadio = new JRadioButton("Google Gemini (needs your API key)");
        ollamaRadio = new JRadioButton("Local Ollama (runs on this PC, no key)");
        ButtonGroup group = new ButtonGroup();
        group.add(geminiRadio);
        group.add(ollamaRadio);
        providerPanel.add(geminiRadio);
        providerPanel.add(ollamaRadio);
        mainPanel.add(providerPanel);
        mainPanel.add(Box.createRigidArea(new Dimension(0, 10)));

        // Cards
        cardLayout = new CardLayout();
        cardsPanel = new JPanel(cardLayout);
        cardsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);

        cardsPanel.add(buildGeminiPanel(), CARD_GEMINI);
        cardsPanel.add(buildOllamaPanel(existing), CARD_OLLAMA);
        mainPanel.add(cardsPanel);
        mainPanel.add(Box.createRigidArea(new Dimension(0, 10)));

        JLabel hotkeysLabel = new JLabel("<html><b>Safety Hotkeys:</b><br>Panic / Stop: Ctrl+Alt+Shift+Q<br>Approve action: Ctrl+Alt+Shift+Y<br>Deny action: Ctrl+Alt+Shift+N</html>");
        hotkeysLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        mainPanel.add(hotkeysLabel);

        add(mainPanel, BorderLayout.CENTER);

        JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        saveButton = new JButton("Save & Continue");
        sessionOnlyButton = new JButton("Use for this session only");
        saveButton.setEnabled(false);
        sessionOnlyButton.setEnabled(false);

        bottomPanel.add(sessionOnlyButton);
        bottomPanel.add(saveButton);
        add(bottomPanel, BorderLayout.SOUTH);

        // Select initial provider
        if ("ollama".equalsIgnoreCase(existing.provider)) {
            ollamaRadio.setSelected(true);
            cardLayout.show(cardsPanel, CARD_OLLAMA);
        } else {
            geminiRadio.setSelected(true);
            cardLayout.show(cardsPanel, CARD_GEMINI);
        }

        // Provider switch listeners
        geminiRadio.addActionListener(e -> onProviderChanged());
        ollamaRadio.addActionListener(e -> onProviderChanged());

        saveButton.addActionListener(e -> onSave());
        sessionOnlyButton.addActionListener(e -> {
            KeyStore ks = new KeyStore();
            ks.setSessionKey(new String(keyField.getPassword()));
            Settings s = Settings.load();
            s.provider = "gemini";
            s.save();
            setupComplete = true;
            dispose();
        });

        onProviderChanged();
        pack();
        setLocationRelativeTo(parent);
    }

    private JPanel buildGeminiPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createTitledBorder("Google Gemini Setup"));

        JButton linkButton = new JButton("Get an API key here: https://aistudio.google.com/apikey");
        linkButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        linkButton.addActionListener(e -> {
            try {
                Desktop.getDesktop().browse(new URI("https://aistudio.google.com/apikey"));
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        });
        panel.add(linkButton);
        panel.add(Box.createRigidArea(new Dimension(0, 8)));

        JPanel keyPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        keyPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        keyPanel.add(new JLabel("API Key:"));
        keyField = new JPasswordField(30);
        keyPanel.add(keyField);
        checkButton = new JButton("Check key");
        keyPanel.add(checkButton);
        panel.add(keyPanel);

        statusLabel = new JLabel(" ");
        statusLabel.setForeground(Color.BLUE);
        statusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(statusLabel);
        panel.add(Box.createRigidArea(new Dimension(0, 8)));

        privacyCheck = new JCheckBox("<html>I understand: Screenshots of my screen are sent to Google to decide what to do.<br>On Google's free tier, Google may use them to improve its products.<br>Close private windows before running tasks. Do not use this app for logins, payments or deleting important files.</html>");
        privacyCheck.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(privacyCheck);

        privacyCheck.addActionListener(e -> updateButtons());
        checkButton.addActionListener(this::checkKey);
        keyField.getDocument().addDocumentListener(simpleDocListener(() -> {
            keyCheckedAndValid = false;
            updateButtons();
        }));

        return panel;
    }

    private JPanel buildOllamaPanel(Settings existing) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createTitledBorder("Local Ollama Setup"));

        JPanel urlPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        urlPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        urlPanel.add(new JLabel("Ollama URL:"));
        ollamaUrlField = new JTextField(existing.ollamaUrl != null && !existing.ollamaUrl.isEmpty() ? existing.ollamaUrl : "http://localhost:11434", 24);
        urlPanel.add(ollamaUrlField);
        checkOllamaButton = new JButton("Check connection");
        urlPanel.add(checkOllamaButton);
        panel.add(urlPanel);
        panel.add(Box.createRigidArea(new Dimension(0, 6)));

        JPanel modelPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        modelPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        modelPanel.add(new JLabel("Vision Model:"));
        ollamaModelCombo = new JComboBox<>();
        ollamaModelCombo.setEditable(true);
        ollamaModelCombo.setPreferredSize(new Dimension(260, 26));
        if (existing.ollamaModel != null && !existing.ollamaModel.isEmpty()) {
            ollamaModelCombo.addItem(existing.ollamaModel);
            ollamaModelCombo.setSelectedItem(existing.ollamaModel);
        }
        modelPanel.add(ollamaModelCombo);
        refreshOllamaButton = new JButton("Refresh");
        modelPanel.add(refreshOllamaButton);
        panel.add(modelPanel);
        panel.add(Box.createRigidArea(new Dimension(0, 6)));

        JLabel instructionsLabel = new JLabel("<html><i>" + OllamaGuiHelper.OLLAMA_MISSING_INSTRUCTIONS.replace("`", "") + "</i></html>");
        instructionsLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(instructionsLabel);
        panel.add(Box.createRigidArea(new Dimension(0, 6)));

        ollamaStatusLabel = new JLabel(" ");
        ollamaStatusLabel.setForeground(Color.BLUE);
        ollamaStatusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(ollamaStatusLabel);
        panel.add(Box.createRigidArea(new Dimension(0, 6)));

        ollamaRemoteConfirmCheck = new JCheckBox("<html><b>Remote server warning:</b> I understand screenshots will travel over the network to this Ollama URL.</html>");
        ollamaRemoteConfirmCheck.setForeground(new Color(165, 42, 42));
        ollamaRemoteConfirmCheck.setAlignmentX(Component.LEFT_ALIGNMENT);
        ollamaRemoteConfirmCheck.setVisible(false);
        panel.add(ollamaRemoteConfirmCheck);
        panel.add(Box.createRigidArea(new Dimension(0, 6)));

        ollamaPrivacyCheck = new JCheckBox("<html>" + OllamaGuiHelper.OLLAMA_PRIVACY_TEXT.replace(". ", ".<br>") + "</html>");
        ollamaPrivacyCheck.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(ollamaPrivacyCheck);

        // Listeners
        checkOllamaButton.addActionListener(e -> checkOllamaConnection(true));
        refreshOllamaButton.addActionListener(e -> checkOllamaConnection(false));
        ollamaPrivacyCheck.addActionListener(e -> updateButtons());
        ollamaRemoteConfirmCheck.addActionListener(e -> updateButtons());
        ollamaModelCombo.addActionListener(e -> updateButtons());

        Component editorComp = ollamaModelCombo.getEditor().getEditorComponent();
        if (editorComp instanceof JTextField tf) {
            tf.getDocument().addDocumentListener(simpleDocListener(this::updateButtons));
        }

        ollamaUrlField.getDocument().addDocumentListener(simpleDocListener(() -> {
            updateRemoteCheckboxVisibility(false);
            updateButtons();
        }));
        ollamaUrlField.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                updateRemoteCheckboxVisibility(true);
                updateButtons();
            }
        });

        updateRemoteCheckboxVisibility(false);
        return panel;
    }

    private DocumentListener simpleDocListener(Runnable action) {
        return new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { action.run(); }
            @Override public void removeUpdate(DocumentEvent e) { action.run(); }
            @Override public void changedUpdate(DocumentEvent e) { action.run(); }
        };
    }

    private void onProviderChanged() {
        boolean isOllama = ollamaRadio.isSelected();
        cardLayout.show(cardsPanel, isOllama ? CARD_OLLAMA : CARD_GEMINI);
        sessionOnlyButton.setVisible(!isOllama);
        updateButtons();
        pack();
    }

    private void updateRemoteCheckboxVisibility(boolean warnIfRemote) {
        String rawUrl = ollamaUrlField.getText().trim();
        try {
            OllamaUrl parsed = OllamaGuiHelper.validateUrl(rawUrl);
            boolean remote = parsed.isRemote();
            if (ollamaRemoteConfirmCheck.isVisible() != remote) {
                ollamaRemoteConfirmCheck.setVisible(remote);
                if (!remote) {
                    ollamaRemoteConfirmCheck.setSelected(false);
                    lastWarnedRemoteUrl = null;
                }
                pack();
            }
            if (remote && warnIfRemote && !parsed.getNormalizedUrl().equals(lastWarnedRemoteUrl)) {
                lastWarnedRemoteUrl = parsed.getNormalizedUrl();
                OllamaGuiHelper.showRemoteUrlWarningDialog(this, parsed.getNormalizedUrl());
            }
        } catch (IllegalArgumentException ex) {
            if (ollamaRemoteConfirmCheck.isVisible()) {
                ollamaRemoteConfirmCheck.setVisible(false);
                ollamaRemoteConfirmCheck.setSelected(false);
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

    private void updateButtons() {
        if (ollamaRadio.isSelected()) {
            sessionOnlyButton.setEnabled(false);
            String urlText = ollamaUrlField.getText().trim();
            String model = getSelectedOllamaModel();
            boolean privacy = ollamaPrivacyCheck.isSelected();
            boolean valid = isOllamaReadyToSave(urlText, model, privacy, ollamaRemoteConfirmCheck.isSelected());
            saveButton.setEnabled(valid);
        } else {
            boolean hasKey = keyField.getPassword().length > 0;
            boolean privacy = privacyCheck.isSelected();
            sessionOnlyButton.setEnabled(hasKey && privacy);
            saveButton.setEnabled(hasKey && privacy && keyCheckedAndValid);
        }
    }

    static boolean isOllamaReadyToSave(String urlText, String model, boolean privacyChecked, boolean remoteConfirmed) {
        if (!privacyChecked || model == null || model.trim().isEmpty()) {
            return false;
        }
        try {
            OllamaUrl parsed = OllamaGuiHelper.validateUrl(urlText);
            return !parsed.isRemote() || remoteConfirmed;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private void onSave() {
        if (ollamaRadio.isSelected()) {
            String rawUrl = ollamaUrlField.getText().trim();
            OllamaUrl parsed;
            try {
                parsed = OllamaGuiHelper.validateUrl(rawUrl);
            } catch (IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid Ollama URL", JOptionPane.ERROR_MESSAGE);
                return;
            }

            if (parsed.isRemote() && !ollamaRemoteConfirmCheck.isSelected()) {
                ollamaRemoteConfirmCheck.setVisible(true);
                pack();
                OllamaGuiHelper.showRemoteUrlWarningDialog(this, parsed.getNormalizedUrl());
                lastWarnedRemoteUrl = parsed.getNormalizedUrl();
                updateButtons();
                return;
            }

            String model = getSelectedOllamaModel();
            if (model.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Please select or enter a vision model name.", "Model Required", JOptionPane.WARNING_MESSAGE);
                return;
            }

            Settings s = Settings.load();
            s.provider = "ollama";
            s.ollamaUrl = parsed.getNormalizedUrl();
            s.ollamaModel = model;
            s.ollamaRemoteConfirmed = parsed.isRemote() && ollamaRemoteConfirmCheck.isSelected();
            s.save();

            setupComplete = true;
            dispose();
        } else {
            new KeyStore().save(new String(keyField.getPassword()));
            Settings s = Settings.load();
            s.provider = "gemini";
            s.save();
            setupComplete = true;
            dispose();
        }
    }

    private void checkOllamaConnection(boolean showRemoteWarning) {
        String rawUrl = ollamaUrlField.getText().trim();
        OllamaUrl parsed;
        try {
            parsed = OllamaGuiHelper.validateUrl(rawUrl);
        } catch (IllegalArgumentException ex) {
            ollamaStatusLabel.setForeground(Color.RED);
            ollamaStatusLabel.setText(ex.getMessage());
            return;
        }

        updateRemoteCheckboxVisibility(showRemoteWarning);

        ollamaStatusLabel.setForeground(Color.BLUE);
        ollamaStatusLabel.setText("Connecting to Ollama...");
        checkOllamaButton.setEnabled(false);
        refreshOllamaButton.setEnabled(false);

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
                    checkOllamaButton.setEnabled(true);
                    refreshOllamaButton.setEnabled(true);
                    updateButtons();
                    pack();
                });
            } catch (Exception ex) {
                String friendly = UserMessages.mapError(Provider.OLLAMA, "", ex);
                SwingUtilities.invokeLater(() -> {
                    ollamaStatusLabel.setForeground(Color.RED);
                    ollamaStatusLabel.setText(friendly);
                    checkOllamaButton.setEnabled(true);
                    refreshOllamaButton.setEnabled(true);
                    updateButtons();
                    GuiStarter.showErrorDialog(Provider.OLLAMA, friendly, ex);
                });
            }
        }).start();
    }

    private void checkKey(ActionEvent e) {
        String key = new String(keyField.getPassword()).trim();
        if (key.isEmpty()) {
            statusLabel.setText("Please enter a key first.");
            return;
        }
        statusLabel.setText("Checking...");
        checkButton.setEnabled(false);
        keyCheckedAndValid = false;
        updateButtons();

        new Thread(() -> {
            try {
                HttpClient client = HttpClient.newHttpClient();
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models"))
                        .header("x-goog-api-key", key)
                        .GET()
                        .build();
                HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
                int code = res.statusCode();
                SwingUtilities.invokeLater(() -> {
                    if (code == 200 || code == 429) {
                        statusLabel.setText(code == 200 ? "Valid key!" : "Key is valid, but rate limited right now.");
                        keyCheckedAndValid = true;
                    } else if (code == 400 || code == 401 || code == 403) {
                        statusLabel.setText("Key rejected by Google.");
                    } else {
                        statusLabel.setText("Error checking key (HTTP " + code + ")");
                    }
                    checkButton.setEnabled(true);
                    updateButtons();
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Network error. See dialog for details.");
                    checkButton.setEnabled(true);
                    updateButtons();
                    GuiStarter.showErrorDialog(Provider.GEMINI, "Can't reach Google. Check internet.", ex);
                });
            }
        }).start();
    }

    public boolean isSetupComplete() {
        return setupComplete;
    }
}

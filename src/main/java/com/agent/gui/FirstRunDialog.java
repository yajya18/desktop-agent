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
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

/** First-run / provider setup: where screenshots go (Google or this PC) and the key or local model. */
public class FirstRunDialog extends JDialog {

    private static final String CARD_GEMINI = "GEMINI";
    private static final String CARD_OLLAMA = "OLLAMA";

    private final JRadioButton geminiRadio = new JRadioButton();
    private final JRadioButton ollamaRadio = new JRadioButton();
    private Widgets.RoundPanel geminiCard;
    private Widgets.RoundPanel ollamaCard;
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cardsPanel = new JPanel(cardLayout);

    // Gemini
    private JPasswordField keyField;
    private JButton checkButton;
    private JLabel statusLabel;
    private JCheckBox rememberCheck;
    private JCheckBox privacyCheck;
    private boolean keyCheckedAndValid = false;

    // Ollama
    private JTextField ollamaUrlField;
    private JButton checkOllamaButton;
    private JComboBox<String> ollamaModelCombo;
    private JButton refreshOllamaButton;
    private JLabel ollamaStatusLabel;
    private JCheckBox ollamaRemoteConfirmCheck;
    private JPanel ollamaRemoteRow;
    private JCheckBox ollamaPrivacyCheck;
    private String lastWarnedRemoteUrl = null;

    private final JButton continueButton;
    private boolean setupComplete = false;

    public FirstRunDialog(JFrame parent) {
        this(parent, true);
    }

    /** @param firstRun true at startup (the secondary button quits the app), false from the menu (it cancels). */
    public FirstRunDialog(JFrame parent, boolean firstRun) {
        super(parent, "Set up Desktop Agent", true);
        Settings existing = Settings.load();

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.WHITE);

        JPanel body = Forms.column();
        body.setBorder(Theme.empty(26, 32, 20, 32));
        body.add(Theme.left(Theme.label("Set up Desktop Agent", Theme.sansBold(12f), Theme.MUTED)));
        body.add(Box.createVerticalStrut(6));
        body.add(Theme.left(Theme.heading("Which model should look at your screen?", 21f)));
        body.add(Box.createVerticalStrut(6));
        JTextArea intro = Theme.wrapText("The agent sends a screenshot to a vision model at every step. Pick where that happens. You can change it later in Settings.",
                Theme.sans(13f, Font.PLAIN), Theme.INK_2);
        intro.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(intro);
        body.add(Box.createVerticalStrut(18));

        ButtonGroup group = new ButtonGroup();
        group.add(geminiRadio);
        group.add(ollamaRadio);
        JPanel choice = Forms.grid(2, 12, 0);
        geminiCard = providerCard(geminiRadio, "Google Gemini", "Cloud",
                "Faster and more accurate. Needs a free API key.", "Screenshots are sent to Google.", true);
        ollamaCard = providerCard(ollamaRadio, "Ollama", "This PC",
                "Slower and less accurate; needs Ollama and a vision model installed.", "Screenshots never leave this PC.", false);
        choice.add(geminiCard);
        choice.add(ollamaCard);
        choice.setMaximumSize(new Dimension(Integer.MAX_VALUE, choice.getPreferredSize().height));
        body.add(choice);
        body.add(Box.createVerticalStrut(22));
        body.add(Forms.divider());
        body.add(Box.createVerticalStrut(20));

        cardsPanel.setOpaque(false);
        cardsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        cardsPanel.add(buildGeminiPanel(), CARD_GEMINI);
        cardsPanel.add(buildOllamaPanel(existing), CARD_OLLAMA);
        body.add(cardsPanel);
        JPanel bodyWrap = new JPanel(new BorderLayout());
        bodyWrap.setBackground(Theme.WHITE);
        bodyWrap.add(body, BorderLayout.NORTH); // keep sections at their natural height
        root.add(bodyWrap, BorderLayout.CENTER);

        JButton secondary = Theme.secondaryButton(firstRun ? "Quit" : "Cancel");
        secondary.addActionListener(e -> dispose());
        continueButton = Theme.primaryButton("Continue");
        continueButton.addActionListener(e -> onContinue());
        root.add(Forms.footer("Don't use it for logins, payments or deleting files.", secondary, continueButton), BorderLayout.SOUTH);
        getRootPane().setDefaultButton(continueButton);
        setContentPane(root);

        if ("ollama".equalsIgnoreCase(existing.provider)) ollamaRadio.setSelected(true);
        else geminiRadio.setSelected(true);
        geminiRadio.addActionListener(e -> onProviderChanged());
        ollamaRadio.addActionListener(e -> onProviderChanged());
        onProviderChanged();

        setSize(720, 720);
        setMinimumSize(new Dimension(640, 640));
        setLocationRelativeTo(parent);
    }

    private Widgets.RoundPanel providerCard(JRadioButton radio, String title, String tagText, String text, String bold, boolean first) {
        Widgets.RoundPanel card = new Widgets.RoundPanel(new BorderLayout(), Theme.WHITE, Theme.LINE, 12);
        card.setBorder(Theme.empty(14, 14, 14, 16));
        card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.X_AXIS));
        radio.setOpaque(false);
        radio.getAccessibleContext().setAccessibleName(title + ". " + bold);
        head.add(radio);
        head.add(Box.createHorizontalStrut(4));
        head.add(Theme.label(title, Theme.sansBold(15f), Theme.INK));
        head.add(Box.createHorizontalGlue());
        head.add(new Widgets.Tag(tagText, Theme.INK_2, Theme.WHITE, Theme.LINE));
        card.add(head, BorderLayout.NORTH);

        JPanel textCol = Forms.column();
        textCol.setBorder(Theme.empty(10, 0, 0, 0));
        JTextArea b = Theme.wrapText(bold, Theme.sansBold(13f), Theme.INK);
        b.setAlignmentX(Component.LEFT_ALIGNMENT);
        JTextArea t = Theme.wrapText(text, Theme.sans(13f, Font.PLAIN), Theme.INK_2);
        t.setAlignmentX(Component.LEFT_ALIGNMENT);
        textCol.add(b);
        textCol.add(Box.createVerticalStrut(2));
        textCol.add(t);
        card.add(textCol, BorderLayout.CENTER);

        MouseAdapter click = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                radio.setSelected(true);
                onProviderChanged();
            }
        };
        card.addMouseListener(click);
        b.addMouseListener(click);
        t.addMouseListener(click);
        card.setPreferredSize(new Dimension(300, 140));
        return card;
    }

    private JPanel buildGeminiPanel() {
        JPanel panel = Forms.column();

        keyField = new JPasswordField();
        Theme.styleField(keyField, true);
        Theme.height(keyField, 44);
        keyField.putClientProperty("JTextField.placeholderText", "Paste your key");
        keyField.putClientProperty("JPasswordField.cutCopyAllowed", false);
        keyField.putClientProperty("FlatLaf.style", "showRevealButton: true; margin: 0,10,0,10");
        checkButton = Theme.secondaryButton("Test key");
        checkButton.setPreferredSize(new Dimension(100, 44));
        JPanel keyRow = new JPanel(new BorderLayout(8, 0));
        keyRow.setOpaque(false);
        keyRow.add(keyField, BorderLayout.CENTER);
        keyRow.add(checkButton, BorderLayout.EAST);
        Theme.height(keyRow, 44);

        JPanel labelRow = new JPanel(new BorderLayout());
        labelRow.setOpaque(false);
        labelRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel keyLabel = Theme.label("Gemini API key", Theme.sansBold(13f), Theme.INK);
        keyLabel.setLabelFor(keyField);
        labelRow.add(keyLabel, BorderLayout.WEST);
        JButton getKey = Theme.linkButton("Get a free key in Google AI Studio");
        getKey.addActionListener(e -> {
            try {
                Desktop.getDesktop().browse(new URI("https://aistudio.google.com/apikey"));
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        });
        labelRow.add(getKey, BorderLayout.EAST);
        labelRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, labelRow.getPreferredSize().height));
        panel.add(labelRow);
        panel.add(Box.createVerticalStrut(6));
        keyRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(keyRow);
        panel.add(Box.createVerticalStrut(8));
        statusLabel = Theme.label(" ", Theme.sans(12f, Font.PLAIN), Theme.MUTED);
        statusLabel.setIconTextGap(8);
        panel.add(Theme.left(statusLabel));
        panel.add(Box.createVerticalStrut(16));

        rememberCheck = new JCheckBox("", true);
        panel.add(Forms.checkWithText(rememberCheck, "Remember this key on this PC",
                "Encrypted with your Windows login. Untick to use it only until you close the app."));
        panel.add(Box.createVerticalStrut(12));
        privacyCheck = new JCheckBox("", false);
        panel.add(Forms.checkWithText(privacyCheck, "I understand screenshots of my screen go to Google",
                "On the free tier Google may use them to improve its products. Close private windows before running tasks."));

        privacyCheck.addActionListener(e -> updateButtons());
        rememberCheck.addActionListener(e -> updateButtons());
        checkButton.addActionListener(e -> checkKey());
        keyField.getDocument().addDocumentListener(simpleDocListener(() -> {
            keyCheckedAndValid = false;
            Forms.setStatus(statusLabel, " ", Forms.Kind.INFO);
            updateButtons();
        }));
        return panel;
    }

    private JPanel buildOllamaPanel(Settings existing) {
        JPanel panel = Forms.column();

        ollamaUrlField = Forms.textField(existing.ollamaUrl != null && !existing.ollamaUrl.isEmpty() ? existing.ollamaUrl : "http://localhost:11434", true);
        checkOllamaButton = Theme.secondaryButton("Check");
        panel.add(Forms.field("Ollama address", Forms.withButton(ollamaUrlField, checkOllamaButton), null));
        panel.add(Box.createVerticalStrut(14));

        ollamaModelCombo = new JComboBox<>();
        ollamaModelCombo.setEditable(true);
        ollamaModelCombo.setFont(Theme.mono(13f, Font.PLAIN));
        if (existing.ollamaModel != null && !existing.ollamaModel.isEmpty()) {
            ollamaModelCombo.addItem(existing.ollamaModel);
            ollamaModelCombo.setSelectedItem(existing.ollamaModel);
        }
        refreshOllamaButton = Theme.iconButton(Icons.refresh(16, Theme.INK), "Refresh model list");
        refreshOllamaButton.setPreferredSize(new Dimension(40, 40));
        panel.add(Forms.field("Vision model", Forms.withButton(ollamaModelCombo, refreshOllamaButton), null));
        panel.add(Box.createVerticalStrut(8));

        ollamaStatusLabel = Theme.label("", Theme.sans(12f, Font.PLAIN), Theme.MUTED);
        ollamaStatusLabel.setIconTextGap(8);
        Forms.setStatus(ollamaStatusLabel, OllamaGuiHelper.OLLAMA_MISSING_INSTRUCTIONS.replace("`", ""), Forms.Kind.INFO);
        panel.add(Theme.left(ollamaStatusLabel));

        ollamaRemoteConfirmCheck = new JCheckBox("", false);
        ollamaRemoteRow = Forms.checkWithText(ollamaRemoteConfirmCheck, "I trust this remote server",
                "This address isn't this PC, so screenshots will travel over the network to it.");
        ollamaRemoteRow.setBorder(Theme.empty(12, 0, 0, 0));
        ollamaRemoteRow.setVisible(false);
        panel.add(ollamaRemoteRow);
        panel.add(Box.createVerticalStrut(14));

        ollamaPrivacyCheck = new JCheckBox("", false);
        panel.add(Forms.checkWithText(ollamaPrivacyCheck, "I understand local models are slower and less accurate",
                "Screenshots stay on this PC. Don't use the agent for logins, payments or deleting important files."));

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
        geminiCard.setColors(Theme.WHITE, isOllama ? Theme.LINE : Theme.INK);
        geminiCard.setLineWidth(isOllama ? 1 : 2);
        ollamaCard.setColors(Theme.WHITE, isOllama ? Theme.INK : Theme.LINE);
        ollamaCard.setLineWidth(isOllama ? 2 : 1);
        updateButtons();
    }

    private void updateRemoteCheckboxVisibility(boolean warnIfRemote) {
        String rawUrl = ollamaUrlField.getText().trim();
        try {
            OllamaUrl parsed = OllamaGuiHelper.validateUrl(rawUrl);
            boolean remote = parsed.isRemote();
            if (ollamaRemoteRow.isVisible() != remote) {
                ollamaRemoteRow.setVisible(remote);
                if (!remote) {
                    ollamaRemoteConfirmCheck.setSelected(false);
                    lastWarnedRemoteUrl = null;
                }
                ollamaRemoteRow.getParent().revalidate();
            }
            if (remote && warnIfRemote && !parsed.getNormalizedUrl().equals(lastWarnedRemoteUrl)) {
                lastWarnedRemoteUrl = parsed.getNormalizedUrl();
                OllamaGuiHelper.showRemoteUrlWarningDialog(this, parsed.getNormalizedUrl());
            }
        } catch (IllegalArgumentException ex) {
            if (ollamaRemoteRow.isVisible()) {
                ollamaRemoteRow.setVisible(false);
                ollamaRemoteConfirmCheck.setSelected(false);
                ollamaRemoteRow.getParent().revalidate();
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
            continueButton.setEnabled(isOllamaReadyToSave(ollamaUrlField.getText().trim(), getSelectedOllamaModel(),
                    ollamaPrivacyCheck.isSelected(), ollamaRemoteConfirmCheck.isSelected()));
        } else {
            boolean hasKey = keyField.getPassword().length > 0;
            boolean privacy = privacyCheck.isSelected();
            // A key kept on this PC must pass the test first; a session-only key can be tried straight away
            continueButton.setEnabled(hasKey && privacy && (keyCheckedAndValid || !rememberCheck.isSelected()));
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

    private void onContinue() {
        if (ollamaRadio.isSelected()) {
            OllamaUrl parsed;
            try {
                parsed = OllamaGuiHelper.validateUrl(ollamaUrlField.getText().trim());
            } catch (IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid Ollama address", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (parsed.isRemote() && !ollamaRemoteConfirmCheck.isSelected()) {
                ollamaRemoteRow.setVisible(true);
                ollamaRemoteRow.getParent().revalidate();
                OllamaGuiHelper.showRemoteUrlWarningDialog(this, parsed.getNormalizedUrl());
                lastWarnedRemoteUrl = parsed.getNormalizedUrl();
                updateButtons();
                return;
            }
            String model = getSelectedOllamaModel();
            if (model.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Select or type a vision model name.", "Model required", JOptionPane.WARNING_MESSAGE);
                return;
            }
            Settings s = Settings.load();
            s.provider = "ollama";
            s.ollamaUrl = parsed.getNormalizedUrl();
            s.ollamaModel = model;
            s.ollamaRemoteConfirmed = parsed.isRemote() && ollamaRemoteConfirmCheck.isSelected();
            s.save();
        } else {
            String key = new String(keyField.getPassword()).trim();
            KeyStore ks = new KeyStore();
            if (rememberCheck.isSelected()) {
                ks.save(key);
            } else {
                ks.setSessionKey(key);
            }
            Settings s = Settings.load();
            s.provider = "gemini";
            s.save();
        }
        setupComplete = true;
        dispose();
    }

    private void checkOllamaConnection(boolean showRemoteWarning) {
        OllamaUrl parsed;
        try {
            parsed = OllamaGuiHelper.validateUrl(ollamaUrlField.getText().trim());
        } catch (IllegalArgumentException ex) {
            Forms.setStatus(ollamaStatusLabel, ex.getMessage(), Forms.Kind.PROBLEM);
            return;
        }
        updateRemoteCheckboxVisibility(showRemoteWarning);
        Forms.setStatus(ollamaStatusLabel, "Connecting to Ollama…", Forms.Kind.WORKING);
        checkOllamaButton.setEnabled(false);
        refreshOllamaButton.setEnabled(false);

        String baseUrl = parsed.getNormalizedUrl();
        new Thread(() -> {
            try {
                OllamaApi api = new OllamaApi(baseUrl);
                String version = api.checkConnection();
                List<OllamaApi.ModelInfo> models = api.listModels();
                SwingUtilities.invokeLater(() -> {
                    OllamaGuiHelper.populateModelComboAndStatus(ollamaModelCombo, ollamaStatusLabel, version, models, getSelectedOllamaModel());
                    boolean anyVision = models.stream().anyMatch(OllamaApi.ModelInfo::visionCapable);
                    Forms.setStatus(ollamaStatusLabel, ollamaStatusLabel.getText(),
                            models.isEmpty() || !anyVision ? Forms.Kind.PROBLEM : Forms.Kind.OK);
                    checkOllamaButton.setEnabled(true);
                    refreshOllamaButton.setEnabled(true);
                    updateButtons();
                });
            } catch (Exception ex) {
                String friendly = UserMessages.mapError(Provider.OLLAMA, "", ex);
                SwingUtilities.invokeLater(() -> {
                    Forms.setStatus(ollamaStatusLabel, friendly, Forms.Kind.PROBLEM);
                    checkOllamaButton.setEnabled(true);
                    refreshOllamaButton.setEnabled(true);
                    updateButtons();
                });
            }
        }, "ollama-check").start();
    }

    private void checkKey() {
        String key = new String(keyField.getPassword()).trim();
        if (key.isEmpty()) {
            Forms.setStatus(statusLabel, "Paste a key first.", Forms.Kind.PROBLEM);
            return;
        }
        Forms.setStatus(statusLabel, "Asking Google…", Forms.Kind.WORKING);
        checkButton.setEnabled(false);
        keyCheckedAndValid = false;
        updateButtons();

        new Thread(() -> {
            try {
                HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models"))
                        .header("x-goog-api-key", key)
                        .timeout(Duration.ofSeconds(30))
                        .GET()
                        .build();
                int code = client.send(req, HttpResponse.BodyHandlers.ofString()).statusCode();
                SwingUtilities.invokeLater(() -> {
                    if (code == 200 || code == 429) {
                        Forms.setStatus(statusLabel, code == 200 ? "Google accepted this key." : "Key works, but it's rate limited right now.", Forms.Kind.OK);
                        keyCheckedAndValid = true;
                    } else if (code == 400 || code == 401 || code == 403) {
                        Forms.setStatus(statusLabel, "Google rejected this key. Check you copied all of it.", Forms.Kind.PROBLEM);
                    } else {
                        Forms.setStatus(statusLabel, "Couldn't check the key (HTTP " + code + "). Try again.", Forms.Kind.PROBLEM);
                    }
                    checkButton.setEnabled(true);
                    updateButtons();
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    Forms.setStatus(statusLabel, "Can't reach Google. Check your internet connection.", Forms.Kind.PROBLEM);
                    checkButton.setEnabled(true);
                    updateButtons();
                });
            }
        }, "key-check").start();
    }

    public boolean isSetupComplete() {
        return setupComplete;
    }
}

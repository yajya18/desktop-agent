package com.agent.gui;

import com.agent.config.OllamaUrl;
import com.agent.llm.OllamaApi;

import java.awt.Color;
import java.awt.Component;
import java.util.List;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;

/**
 * Shared helpers for Ollama GUI dialogs (FirstRunDialog and SettingsDialog).
 */
public final class OllamaGuiHelper {

    public static final String OLLAMA_PRIVACY_TEXT =
            "Screenshots stay on this PC. Local models are slower and less accurate than cloud models. Do not use this app for logins, payments or deleting important files.";

    public static final String OLLAMA_MISSING_INSTRUCTIONS =
            "Install Ollama from ollama.com, then run `ollama pull <model>` in a terminal.";

    private static final String SUFFIX_VISION = " (vision)";
    private static final String SUFFIX_NO_VISION = " (no vision)";
    private static final String SUFFIX_VISION_UNKNOWN = " (vision unknown)";

    private OllamaGuiHelper() {
    }

    public static String formatModelDisplay(OllamaApi.ModelInfo info) {
        if (info == null) return "";
        return switch (info.visionSupport()) {
            case YES -> info.name() + SUFFIX_VISION;
            case NO -> info.name() + SUFFIX_NO_VISION;
            case UNKNOWN -> info.name() + SUFFIX_VISION_UNKNOWN;
        };
    }

    public static String extractModelName(String displayOrRaw) {
        if (displayOrRaw == null) return "";
        String s = displayOrRaw.trim();
        if (s.endsWith(SUFFIX_VISION)) {
            s = s.substring(0, s.length() - SUFFIX_VISION.length());
        } else if (s.endsWith(SUFFIX_NO_VISION)) {
            s = s.substring(0, s.length() - SUFFIX_NO_VISION.length());
        } else if (s.endsWith(SUFFIX_VISION_UNKNOWN)) {
            s = s.substring(0, s.length() - SUFFIX_VISION_UNKNOWN.length());
        }
        return s.trim();
    }

    public static OllamaUrl validateUrl(String urlText) {
        return OllamaUrl.parse(urlText);
    }

    public static String remoteUrlWarningMessage(String normalizedUrl) {
        return "The Ollama URL \"" + normalizedUrl + "\" points to a remote host (not localhost/loopback).\n"
                + "Screenshots of your screen will travel over the network to that server.\n\n"
                + "Confirm the remote URL checkbox if you trust this server and network.";
    }

    public static void showRemoteUrlWarningDialog(Component parent, String normalizedUrl) {
        JOptionPane.showMessageDialog(
                parent,
                remoteUrlWarningMessage(normalizedUrl),
                "Remote Ollama URL Warning",
                JOptionPane.WARNING_MESSAGE
        );
    }

    public static void populateModelComboAndStatus(
            JComboBox<String> combo,
            JLabel statusLabel,
            String version,
            List<OllamaApi.ModelInfo> models,
            String currentModel
    ) {
        combo.removeAllItems();
        boolean anyVision = false;
        for (OllamaApi.ModelInfo info : models) {
            combo.addItem(formatModelDisplay(info));
            if (info.visionSupport() == OllamaApi.VisionSupport.YES) {
                anyVision = true;
            }
        }

        if (currentModel != null && !currentModel.isEmpty()) {
            for (int i = 0; i < combo.getItemCount(); i++) {
                if (extractModelName(combo.getItemAt(i)).equalsIgnoreCase(currentModel)) {
                    combo.setSelectedIndex(i);
                    break;
                }
            }
        } else if (combo.getItemCount() > 0) {
            combo.setSelectedIndex(0);
        }

        if (models.isEmpty()) {
            statusLabel.setForeground(new Color(180, 95, 0));
            statusLabel.setText("Connected (v" + version + "), no models installed. Run: ollama pull <model>");
        } else if (!anyVision) {
            statusLabel.setForeground(new Color(180, 95, 0));
            statusLabel.setText("Connected (v" + version + "). Note: a vision-capable model is required.");
        } else {
            statusLabel.setForeground(new Color(0, 128, 0));
            statusLabel.setText("Connected! Ollama v" + version + " (" + models.size() + " model(s) found).");
        }
    }
}

package com.agent.gui;

import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Colours, fonts and the look-and-feel setup for the desktop UI.
 *
 * Rules: ink-black for primary actions; orange ({@link #SAFETY}) only for safety
 * (stop, approvals, risky actions, the panic key); blue ({@link #ACTIVE}) only for
 * "happening now". Status is never shown by colour alone.
 */
public final class Theme {
    private Theme() {
    }

    // Neutrals
    public static final Color INK = new Color(0x15171A);
    public static final Color INK_2 = new Color(0x3F444C);
    public static final Color MUTED = new Color(0x5B616B);
    public static final Color FIELD_LINE = new Color(0x9AA3AE);
    public static final Color LINE = new Color(0xD9DCE0);
    public static final Color LINE_SOFT = new Color(0xE3E5E8);
    public static final Color PANEL = new Color(0xF6F7F8);
    public static final Color WHITE = Color.WHITE;

    // Safety (orange) — only for stop, approvals, risky actions
    public static final Color SAFETY = new Color(0xC2410C);
    public static final Color SAFETY_DARK = new Color(0x9A3412);
    public static final Color SAFETY_BRIGHT = new Color(0xFB923C);
    public static final Color SAFETY_EDGE = new Color(0xEA580C);
    public static final Color SAFETY_TINT = new Color(0xFFF4ED);
    public static final Color SAFETY_LINE = new Color(0xF0C6AE);

    // Activity (blue) — "happening now"
    public static final Color ACTIVE = new Color(0x1D4ED8);
    public static final Color ACTIVE_TINT = new Color(0xEEF3FE);

    // Dark overlay (approval bar)
    public static final Color DARK = new Color(0x15171A);
    public static final Color DARK_PANEL = new Color(0x202328);
    public static final Color DARK_LINE = new Color(0x33373D);
    public static final Color DARK_KEY = new Color(0x2A2D32);
    public static final Color DARK_KEY_LINE = new Color(0x4A4F57);
    public static final Color DARK_TEXT_2 = new Color(0xD6DAE0);
    public static final Color DARK_MUTED = new Color(0xB4BAC2);

    private static String sansFamily = Font.SANS_SERIF;
    private static String monoFamily = Font.MONOSPACED;

    /** Sets up FlatLaf with this app's colours and the best available fonts. Call once, before any UI. */
    public static void install() {
        pickFonts();
        FlatLightLaf.setup();

        UIManager.put("defaultFont", sans(13f, Font.PLAIN));
        UIManager.put("Component.arc", 6);
        UIManager.put("Button.arc", 6);
        UIManager.put("TextComponent.arc", 6);
        UIManager.put("CheckBox.arc", 4);
        UIManager.put("Component.focusWidth", 2);
        UIManager.put("Component.innerFocusWidth", 0);
        UIManager.put("Component.focusColor", new Color(0xDCE5FB));
        UIManager.put("Component.focusedBorderColor", INK);
        UIManager.put("Component.borderColor", FIELD_LINE);
        UIManager.put("Button.borderColor", LINE);
        UIManager.put("Button.hoverBorderColor", FIELD_LINE);
        UIManager.put("Button.background", WHITE);
        UIManager.put("Button.focusedBorderColor", INK);
        UIManager.put("Button.default.background", INK);
        UIManager.put("Button.default.foreground", WHITE);
        UIManager.put("Button.default.borderColor", INK);
        UIManager.put("Button.default.focusedBorderColor", INK);
        UIManager.put("Button.default.hoverBackground", new Color(0x2B2E33));
        UIManager.put("CheckBox.icon.selectedBackground", INK);
        UIManager.put("CheckBox.icon.selectedBorderColor", INK);
        UIManager.put("CheckBox.icon.checkmarkColor", WHITE);
        UIManager.put("CheckBox.icon.focusedBorderColor", INK);
        UIManager.put("RadioButton.icon.centerDiameter", 8);
        UIManager.put("Panel.background", WHITE);
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
        UIManager.put("ScrollBar.track", WHITE);
        UIManager.put("ScrollPane.border", BorderFactory.createEmptyBorder());
        UIManager.put("TextField.placeholderForeground", MUTED);
        UIManager.put("ToolTip.background", INK);
        UIManager.put("ToolTip.foreground", WHITE);
        UIManager.put("PopupMenu.borderColor", LINE);
        UIManager.put("MenuItem.selectionBackground", PANEL);
        UIManager.put("MenuItem.selectionForeground", INK);
        UIManager.put("ComboBox.buttonStyle", "mac");
        UIManager.put("ComboBox.selectionBackground", PANEL);
        UIManager.put("ComboBox.selectionForeground", INK);
        UIManager.put("List.selectionBackground", PANEL);
        UIManager.put("List.selectionForeground", INK);
        UIManager.put("OptionPane.background", WHITE);
        UIManager.put("TitlePane.background", PANEL);
    }

    private static void pickFonts() {
        Set<String> available = new HashSet<>(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        sansFamily = firstAvailable(available, Font.SANS_SERIF, "Segoe UI Variable Text", "Segoe UI", "Inter", "Helvetica Neue", "Arial");
        monoFamily = firstAvailable(available, Font.MONOSPACED, "Cascadia Mono", "Consolas", "JetBrains Mono", "Menlo");
    }

    private static String firstAvailable(Set<String> available, String fallback, String... names) {
        for (String n : names) {
            if (available.contains(n)) return n;
        }
        return fallback;
    }

    public static Font sans(float size, int style) {
        return new Font(sansFamily, style, Math.round(size)).deriveFont(size);
    }

    public static Font mono(float size, int style) {
        return new Font(monoFamily, style, Math.round(size)).deriveFont(size);
    }

    /** Semibold isn't available in AWT; bold is the closest. */
    public static Font sansBold(float size) {
        return sans(size, Font.BOLD);
    }

    // ---------- small factories ----------

    public static JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    public static JLabel text(String text) {
        return label(text, sans(13f, Font.PLAIN), INK);
    }

    public static JLabel muted(String text) {
        return label(text, sans(12f, Font.PLAIN), MUTED);
    }

    /** Small grey section heading (12px semibold). */
    public static JLabel sectionTitle(String text) {
        return label(text, sansBold(12f), MUTED);
    }

    public static JLabel heading(String text, float size) {
        return label(text, sansBold(size), INK);
    }

    public static JLabel monoLabel(String text, float size, Color color) {
        return label(text, mono(size, Font.PLAIN), color);
    }

    /** Wrapping, read-only text (model text is shown as plain text, never HTML). */
    public static JTextArea wrapText(String text, Font font, Color color) {
        JTextArea a = new JTextArea(text);
        a.setFont(font);
        a.setForeground(color);
        a.setLineWrap(true);
        a.setWrapStyleWord(true);
        a.setEditable(false);
        a.setFocusable(false);
        a.setOpaque(false);
        a.setBorder(BorderFactory.createEmptyBorder());
        a.setHighlighter(null);
        return a;
    }

    public static JButton primaryButton(String text) {
        JButton b = new JButton(text);
        b.putClientProperty("JButton.buttonType", null);
        styleSolid(b, INK, WHITE);
        return b;
    }

    public static JButton dangerButton(String text) {
        JButton b = new JButton(text);
        styleSolid(b, SAFETY, WHITE);
        return b;
    }

    private static void styleSolid(JButton b, Color bg, Color fg) {
        b.setFont(sansBold(13f));
        b.putClientProperty("FlatLaf.style",
                "background: " + hex(bg) + "; foreground: " + hex(fg) + "; borderColor: " + hex(bg)
                        + "; hoverBackground: " + hex(bg.brighter()) + "; pressedBackground: " + hex(bg.darker())
                        + "; focusedBorderColor: " + hex(INK) + "; borderWidth: 1; disabledText: #E3E5E8");
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    public static JButton secondaryButton(String text) {
        JButton b = new JButton(text);
        b.setFont(sans(13f, Font.PLAIN));
        b.putClientProperty("FlatLaf.style", "background: #FFFFFF; borderColor: #D9DCE0; foreground: #15171A");
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    public static JButton iconButton(Icon icon, String accessibleName) {
        JButton b = new JButton(icon);
        b.setToolTipText(accessibleName);
        b.getAccessibleContext().setAccessibleName(accessibleName);
        b.putClientProperty("FlatLaf.style", "background: #FFFFFF; borderColor: #D9DCE0; margin: 0,0,0,0");
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    /** A text-only link-style button (keyboard accessible). */
    public static JButton linkButton(String text) {
        JButton b = new JButton(text);
        b.setFont(sans(12f, Font.PLAIN));
        b.setForeground(ACTIVE);
        b.putClientProperty("JButton.buttonType", "borderless");
        b.putClientProperty("FlatLaf.style", "margin: 2,4,2,4; hoverBackground: #EEF3FE");
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    public static void styleField(JComponent field, boolean mono) {
        field.setFont(mono ? mono(13f, Font.PLAIN) : sans(14f, Font.PLAIN));
        field.putClientProperty("FlatLaf.style", "margin: 0,10,0,10");
    }

    public static Border empty(int top, int left, int bottom, int right) {
        return BorderFactory.createEmptyBorder(top, left, bottom, right);
    }

    public static Border bottomLine(Color c) {
        return BorderFactory.createMatteBorder(0, 0, 1, 0, c);
    }

    public static Border topLine(Color c) {
        return BorderFactory.createMatteBorder(1, 0, 0, 0, c);
    }

    public static String hex(Color c) {
        return String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue());
    }

    /** Fixes a component's preferred and max height (useful inside BoxLayouts). */
    public static <T extends JComponent> T height(T c, int h) {
        Dimension p = c.getPreferredSize();
        c.setPreferredSize(new Dimension(p.width, h));
        c.setMinimumSize(new Dimension(0, h));
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
        return c;
    }

    public static <T extends JComponent> T left(T c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }
}

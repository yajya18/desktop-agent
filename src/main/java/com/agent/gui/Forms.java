package com.agent.gui;

import javax.swing.*;
import java.awt.*;

/** Form building blocks shared by the setup and settings dialogs. */
final class Forms {
    private Forms() {
    }

    /** Label above a control, with optional help text below. */
    static JPanel field(String label, JComponent control, String help) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel l = Theme.label(label, Theme.sansBold(13f), Theme.INK);
        l.setLabelFor(control instanceof JPanel ? firstFocusable((JPanel) control) : control);
        p.add(Theme.left(l));
        p.add(Box.createVerticalStrut(6));
        control.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(control);
        if (help != null && !help.isEmpty()) {
            p.add(Box.createVerticalStrut(5));
            JTextArea h = Theme.wrapText(help, Theme.sans(12f, Font.PLAIN), Theme.MUTED);
            h.setAlignmentX(Component.LEFT_ALIGNMENT);
            p.add(h);
        }
        return p;
    }

    private static Component firstFocusable(JPanel panel) {
        for (Component c : panel.getComponents()) {
            if (c instanceof JTextField || c instanceof JComboBox || c instanceof JSpinner) return c;
        }
        return null;
    }

    /** A control plus a button on its right (e.g. URL + Check). */
    static JPanel withButton(JComponent control, JComponent button) {
        JPanel p = new JPanel(new BorderLayout(8, 0));
        p.setOpaque(false);
        p.add(control, BorderLayout.CENTER);
        p.add(button, BorderLayout.EAST);
        Theme.height(p, 40);
        return p;
    }

    static JTextField textField(String value, boolean mono) {
        JTextField f = new JTextField(value);
        Theme.styleField(f, mono);
        Theme.height(f, 40);
        return f;
    }

    static JSpinner spinner(SpinnerNumberModel model) {
        JSpinner s = new JSpinner(model);
        s.setFont(Theme.mono(13f, Font.PLAIN));
        Theme.height(s, 38);
        return s;
    }

    /** Checkbox with a title and an explanation line underneath. */
    static JPanel checkWithText(JCheckBox box, String title, String explanation) {
        JPanel p = new JPanel(new BorderLayout(10, 0));
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        box.setOpaque(false);
        box.setText("");
        box.getAccessibleContext().setAccessibleName(title);
        JPanel boxWrap = new JPanel(new BorderLayout());
        boxWrap.setOpaque(false);
        boxWrap.add(box, BorderLayout.NORTH);
        p.add(boxWrap, BorderLayout.WEST);
        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel t = Theme.label(title, Theme.sansBold(13f), Theme.INK);
        t.setBorder(Theme.empty(2, 0, 0, 0));
        t.setAlignmentX(Component.LEFT_ALIGNMENT);
        t.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        t.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (box.isEnabled()) box.doClick();
            }
        });
        text.add(t);
        if (explanation != null && !explanation.isEmpty()) {
            text.add(Box.createVerticalStrut(3));
            JTextArea e = Theme.wrapText(explanation, Theme.sans(12f, Font.PLAIN), Theme.INK_2);
            e.setAlignmentX(Component.LEFT_ALIGNMENT);
            text.add(e);
        }
        p.add(text, BorderLayout.CENTER);
        return p;
    }

    /** Grey footer with a note on the left and buttons on the right. */
    static JPanel footer(String note, JButton... buttons) {
        JPanel f = new JPanel(new BorderLayout());
        f.setBackground(Theme.PANEL);
        f.setBorder(BorderFactory.createCompoundBorder(Theme.topLine(Theme.LINE_SOFT), Theme.empty(12, 24, 12, 20)));
        f.add(Theme.muted(note), BorderLayout.WEST);
        JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        b.setOpaque(false);
        for (JButton btn : buttons) {
            btn.setPreferredSize(new Dimension(Math.max(90, btn.getPreferredSize().width + 16), 40));
            b.add(btn);
        }
        f.add(b, BorderLayout.EAST);
        return f;
    }

    /** Status line: icon + text, coloured by kind. */
    static void setStatus(JLabel label, String text, Kind kind) {
        label.setText(text);
        switch (kind) {
            case OK -> {
                label.setIcon(Icons.check(14, Theme.INK));
                label.setForeground(Theme.INK);
            }
            case WORKING -> {
                label.setIcon(Icons.running(13, Theme.ACTIVE));
                label.setForeground(Theme.ACTIVE);
            }
            case PROBLEM -> {
                label.setIcon(Icons.alert(14, Theme.SAFETY));
                label.setForeground(Theme.SAFETY_DARK);
            }
            case INFO -> {
                label.setIcon(null);
                label.setForeground(Theme.MUTED);
            }
        }
    }

    enum Kind { OK, WORKING, PROBLEM, INFO }

    static JPanel column() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    static JPanel grid(int cols, int hgap, int vgap) {
        JPanel p = new JPanel(new GridLayout(0, cols, hgap, vgap));
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    /** Thin divider with space around it. */
    static Component divider() {
        JSeparator s = new JSeparator();
        s.setForeground(Theme.LINE_SOFT);
        s.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        s.setAlignmentX(Component.LEFT_ALIGNMENT);
        return s;
    }
}

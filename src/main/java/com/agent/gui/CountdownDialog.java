package com.agent.gui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;

/** "Hands off the mouse" countdown shown before a task starts. Esc or Cancel aborts. */
public final class CountdownDialog extends JDialog {

    private boolean cancelled = false;
    private Timer timer;

    private CountdownDialog(Frame owner, int seconds, String modeText) {
        super(owner, "Starting", true);
        setUndecorated(true);
        setContentPane(buildContent(seconds, modeText));
        pack();
        setLocationRelativeTo(owner);
    }

    /** Shows the countdown; returns true if it ran to the end, false if the user cancelled. */
    public static boolean run(Frame owner, int seconds, String modeText) {
        CountdownDialog d = new CountdownDialog(owner, seconds, modeText);
        d.setVisible(true); // blocks until disposed
        return !d.cancelled;
    }

    private JPanel buildContent(int seconds, String modeText) {
        Widgets.RoundPanel root = new Widgets.RoundPanel(new BorderLayout(), Theme.WHITE, new Color(0xC9CDD3), 0);
        root.setOpaque(true);
        root.setBackground(Theme.WHITE);
        root.setPreferredSize(new Dimension(480, 300));

        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.X_AXIS));
        body.setBorder(Theme.empty(28, 32, 28, 32));

        Widgets.Ring ring = new Widgets.Ring(116);
        ring.setAlignmentY(Component.CENTER_ALIGNMENT);
        body.add(ring);
        body.add(Box.createHorizontalStrut(28));

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.setAlignmentY(Component.CENTER_ALIGNMENT);
        text.add(Theme.left(Theme.heading("Hands off the mouse", 18f)));
        text.add(Box.createVerticalStrut(8));
        JTextArea info = Theme.wrapText("This window will minimize and the agent takes over the screen.",
                Theme.sans(13f, Font.PLAIN), Theme.INK_2);
        info.setColumns(20);
        info.setAlignmentX(Component.LEFT_ALIGNMENT);
        text.add(info);
        text.add(Box.createVerticalStrut(14));
        text.add(Theme.left(Theme.label("To stop at any time", Theme.sansBold(12f), Theme.SAFETY_DARK)));
        text.add(Box.createVerticalStrut(6));
        JPanel keys = Widgets.panicKeys();
        keys.setAlignmentX(Component.LEFT_ALIGNMENT);
        text.add(keys);
        body.add(text);
        root.add(body, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setBackground(Theme.PANEL);
        footer.setBorder(BorderFactory.createCompoundBorder(Theme.topLine(Theme.LINE_SOFT), Theme.empty(10, 32, 10, 16)));
        footer.add(Theme.muted(modeText), BorderLayout.WEST);
        JButton cancel = Theme.secondaryButton("Cancel  (Esc)");
        cancel.addActionListener(e -> cancel());
        footer.add(cancel, BorderLayout.EAST);
        root.add(footer, BorderLayout.SOUTH);

        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancel");
        root.getActionMap().put("cancel", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                cancel();
            }
        });

        long total = seconds * 1000L;
        long start = System.currentTimeMillis();
        timer = new Timer(50, null);
        timer.addActionListener(e -> {
            long left = Math.max(0, total - (System.currentTimeMillis() - start));
            ring.set(left / (double) total, String.valueOf((int) Math.ceil(left / 1000.0)));
            if (left == 0) {
                timer.stop();
                dispose();
            }
        });
        ring.set(1, String.valueOf(seconds));
        timer.start();
        return root;
    }

    private void cancel() {
        cancelled = true;
        timer.stop();
        dispose();
    }
}

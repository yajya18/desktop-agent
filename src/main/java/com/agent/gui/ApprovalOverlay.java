package com.agent.gui;

import com.agent.core.AgentController.ApprovalKind;

import javax.swing.*;
import java.awt.*;

/**
 * The approval bar shown at the top of the screen while the agent waits for
 * Ctrl+Alt+Shift+Y / N. It never takes keyboard focus, so it can't swallow
 * keystrokes meant for the app being controlled. All text is plain (no HTML),
 * so model output can't change what it shows.
 */
public final class ApprovalOverlay {

    /** What to show. */
    public record Request(ApprovalKind kind, String label, String actionDesc, String reason,
                          String stepText, int timeoutSeconds) {
    }

    static final int WIDTH = 680;

    private JWindow window;
    private Timer timer;

    ApprovalOverlay() {
    }

    /** Builds and shows the overlay (safe to call from any thread). */
    public static ApprovalOverlay show(Request req) {
        ApprovalOverlay o = new ApprovalOverlay();
        Runnable build = () -> o.build(req);
        if (SwingUtilities.isEventDispatchThread()) {
            build.run();
        } else {
            try {
                SwingUtilities.invokeAndWait(build);
            } catch (Exception e) {
                System.err.println("Could not show approval overlay: " + e.getMessage());
            }
        }
        return o;
    }

    public void close() {
        SwingUtilities.invokeLater(() -> {
            if (timer != null) timer.stop();
            if (window != null) window.dispose();
        });
    }

    private void build(Request req) {
        window = new JWindow();
        window.setAlwaysOnTop(true);
        window.setFocusableWindowState(false);
        window.setType(Window.Type.UTILITY);
        window.setContentPane(buildContent(req));
        window.pack();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice()
                .getDefaultConfiguration().getBounds();
        window.setLocation(screen.x + (screen.width - window.getWidth()) / 2, screen.y);
        window.setVisible(true);
    }

    /** Package-private so tests and screenshots can render it without a window. */
    JPanel buildContent(Request req) {
        int inner = WIDTH - 44;

        JPanel root = new JPanel();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBackground(Theme.DARK);
        root.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(4, 0, 0, 0, Theme.SAFETY_EDGE),
                Theme.empty(16, 22, 16, 22)));

        // Header: icon, title, tag, step
        boolean windows = req.kind() == ApprovalKind.WINDOWS_KEY;
        boolean cloud = req.kind() == ApprovalKind.CLOUD_FALLBACK;
        String title = switch (req.kind()) {
            case WINDOWS_KEY -> "Allow a Windows-key shortcut?";
            case CLOUD_FALLBACK -> "Send screenshots to Google?";
            default -> "Approve this action?";
        };
        JPanel header = row();
        JLabel titleLabel = Theme.label(title, Theme.sansBold(16f), Theme.WHITE);
        titleLabel.setIcon(windows ? Icons.windowsKey(18, Theme.SAFETY_BRIGHT) : Icons.alert(18, Theme.SAFETY_BRIGHT));
        titleLabel.setIconTextGap(10);
        header.add(titleLabel);
        if (req.kind() == ApprovalKind.RISKY) {
            header.add(Box.createHorizontalStrut(10));
            header.add(new Widgets.Tag("RISKY", Theme.DARK, Theme.SAFETY_BRIGHT, null));
        }
        header.add(Box.createHorizontalGlue());
        if (req.stepText() != null && !req.stepText().isEmpty()) {
            header.add(Theme.label(req.stepText(), Theme.sans(12f, Font.PLAIN), Theme.DARK_MUTED));
        }
        root.add(header);
        root.add(Box.createVerticalStrut(14));

        // Action box
        Widgets.RoundPanel box = new Widgets.RoundPanel(null, Theme.DARK_PANEL, Theme.DARK_LINE, 10);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setBorder(Theme.empty(12, 14, 12, 14));
        box.setAlignmentX(Component.LEFT_ALIGNMENT);
        if (cloud) {
            JTextArea t = Theme.wrapText("The local model couldn't run. Continuing with Google Gemini sends the screen to Google from now on in this task.",
                    Theme.sans(13f, Font.PLAIN), Theme.DARK_TEXT_2);
            t.setSize(new Dimension(inner - 28, 10));
            t.setAlignmentX(Component.LEFT_ALIGNMENT);
            box.add(t);
        } else {
            String[] parts = splitAction(req.actionDesc());
            JPanel actionRow = row();
            actionRow.add(Theme.label(parts[0], Theme.mono(14f, Font.BOLD), Theme.WHITE));
            actionRow.add(Box.createHorizontalStrut(12));
            String argText = parts[1].replace("risky=true", "").replace("risky=false", "").trim();
            JTextArea args = Theme.wrapText(argText, Theme.mono(14f, Font.PLAIN), Theme.DARK_TEXT_2);
            args.setSize(new Dimension(inner - 28 - 140, 10));
            actionRow.add(args);
            box.add(actionRow);
            String explain = windows
                    ? "Windows-key shortcuts can start programs outside the allowed apps (WIN+R opens the Run box)."
                    : (req.reason() != null && !req.reason().isBlank() ? "“" + req.reason() + "”" : "");
            if (!explain.isEmpty()) {
                box.add(Box.createVerticalStrut(6));
                JTextArea r = Theme.wrapText(explain, Theme.sans(13f, Font.PLAIN), Theme.DARK_MUTED);
                r.setSize(new Dimension(inner - 28, 10));
                r.setAlignmentX(Component.LEFT_ALIGNMENT);
                box.add(r);
            }
        }
        root.add(box);
        root.add(Box.createVerticalStrut(14));

        // Keys + countdown
        JPanel footer = row();
        footer.add(keyHint("Ctrl Alt Shift Y", "Allow"));
        footer.add(Box.createHorizontalStrut(22));
        footer.add(keyHint("Ctrl Alt Shift N", "Deny"));
        footer.add(Box.createHorizontalGlue());

        JPanel countdown = new JPanel();
        countdown.setOpaque(false);
        countdown.setLayout(new BoxLayout(countdown, BoxLayout.Y_AXIS));
        JLabel secs = Theme.label("", Theme.sans(12f, Font.PLAIN), Theme.DARK_TEXT_2);
        secs.setAlignmentX(Component.RIGHT_ALIGNMENT);
        Widgets.Meter meter = new Widgets.Meter(Theme.DARK_LINE, Theme.SAFETY_BRIGHT, 3);
        meter.setPreferredSize(new Dimension(150, 3));
        meter.setMaximumSize(new Dimension(150, 3));
        meter.setAlignmentX(Component.RIGHT_ALIGNMENT);
        countdown.add(secs);
        countdown.add(Box.createVerticalStrut(6));
        countdown.add(meter);
        footer.add(countdown);
        root.add(footer);

        long deadline = System.currentTimeMillis() + req.timeoutSeconds() * 1000L;
        Runnable tick = () -> {
            long left = Math.max(0, deadline - System.currentTimeMillis());
            secs.setText("Denies itself in " + (int) Math.ceil(left / 1000.0) + "s");
            meter.setFraction(left / (req.timeoutSeconds() * 1000.0));
        };
        tick.run();
        timer = new Timer(200, e -> tick.run());
        timer.start();

        root.setPreferredSize(new Dimension(WIDTH, root.getPreferredSize().height));
        return root;
    }

    /** "TYPE_TEXT text='hi'" -> {"TYPE_TEXT", "text='hi'"} */
    static String[] splitAction(String desc) {
        if (desc == null) return new String[]{"", ""};
        String d = desc.trim();
        int sp = d.indexOf(' ');
        return sp < 0 ? new String[]{d, ""} : new String[]{d.substring(0, sp), d.substring(sp + 1).trim()};
    }

    private static JPanel row() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    private static JPanel keyHint(String keys, String action) {
        JPanel p = row();
        p.add(Widgets.Keycap.dark(keys));
        p.add(Box.createHorizontalStrut(8));
        p.add(Theme.label(action, Theme.sans(13f, Font.PLAIN), Theme.WHITE));
        return p;
    }
}

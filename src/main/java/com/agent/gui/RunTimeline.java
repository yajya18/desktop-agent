package com.agent.gui;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;

/**
 * The step-by-step view of a run: one block per step with the model's reason,
 * the actions it took (with status and timing) and the screenshot it saw.
 * All methods must be called on the Swing thread.
 */
public class RunTimeline extends JPanel {

    static final int THUMB_W = 152;
    static final int THUMB_H = 86;

    private final JPanel list;
    private final JScrollPane scroll;
    private StepView current;
    private int steps;

    public RunTimeline() {
        super(new BorderLayout());
        setOpaque(false);
        list = new JPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setBackground(Theme.WHITE);
        scroll = Widgets.verticalScroll(list, Theme.WHITE);
        add(scroll, BorderLayout.CENTER);
    }

    public void clear() {
        list.removeAll();
        current = null;
        steps = 0;
        refresh();
    }

    public int stepCount() {
        return steps;
    }

    public void startStep(int n) {
        if (current != null && current.number == n) {
            current.reset(); // the same step is retried (e.g. after switching model)
        } else {
            if (current != null) current.setCurrent(false);
            current = new StepView(n);
            list.add(current);
            steps = Math.max(steps, n);
        }
        current.setCurrent(true);
        refresh();
    }

    public void setFrame(int n, Image thumb, int cols, int rows) {
        if (current != null && current.number == n) current.setFrame(thumb, cols, rows);
    }

    public void setReason(String reason) {
        if (current != null) current.setReason(reason);
        refresh();
    }

    public void addAction(String desc) {
        if (current != null) current.addAction(desc);
        refresh();
    }

    /** Marks the newest action as waiting for approval. Returns false if there is no pending action. */
    public boolean markWaiting(int timeoutSeconds) {
        return current != null && current.markWaiting(timeoutSeconds);
    }

    public void actionResult(boolean ok, long millis, String detail) {
        if (current != null) current.actionResult(ok, millis, detail);
    }

    public void addNotice(String text, boolean important) {
        if (current != null) {
            current.addNotice(text, important);
            refresh();
        }
    }

    public void finish() {
        if (current != null) {
            current.stopTimers();
            current.setCurrent(false);
        }
        refresh();
    }

    private void refresh() {
        list.revalidate();
        list.repaint();
        SwingUtilities.invokeLater(() -> {
            JScrollBar bar = scroll.getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
        });
    }

    /** Scales a screenshot down to the timeline thumbnail size (call off the Swing thread). */
    public static BufferedImage thumbnail(BufferedImage src) {
        BufferedImage out = new BufferedImage(THUMB_W, THUMB_H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setColor(Theme.PANEL);
        g.fillRect(0, 0, THUMB_W, THUMB_H);
        double scale = Math.min(THUMB_W / (double) src.getWidth(), THUMB_H / (double) src.getHeight());
        int w = (int) Math.round(src.getWidth() * scale), h = (int) Math.round(src.getHeight() * scale);
        g.drawImage(src, (THUMB_W - w) / 2, (THUMB_H - h) / 2, w, h, null);
        g.dispose();
        return out;
    }

    // ------------------------------------------------------------------

    /** Number + vertical line on the left of a step. */
    private static class Gutter extends JComponent {
        private final String number;
        private boolean active;
        private boolean last = true;

        Gutter(int n) {
            number = String.format("%02d", n);
            setPreferredSize(new Dimension(28, 20));
        }

        void setActive(boolean a) {
            active = a;
            repaint();
        }

        void setLast(boolean l) {
            last = l;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(Theme.mono(12f, Font.BOLD));
            g.setColor(active ? Theme.ACTIVE : Theme.MUTED);
            FontMetrics fm = g.getFontMetrics();
            int x = (getWidth() - fm.stringWidth(number)) / 2;
            g.drawString(number, x, fm.getAscent() + 1);
            if (!last) {
                g.setColor(Theme.LINE);
                g.fillRect(getWidth() / 2, 24, 1, getHeight() - 24);
            }
            g.dispose();
        }
    }

    private class StepView extends JPanel {
        final int number;
        private final Gutter gutter;
        private final JPanel content;
        private final JTextArea reason;
        private final Widgets.RoundPanel actions;
        private final JPanel notices;
        private final JLabel thumb;
        private final JLabel caption;
        private ActionRow lastRow;

        StepView(int n) {
            super(new BorderLayout(14, 0));
            number = n;
            setOpaque(false);
            setBorder(Theme.empty(0, 0, 18, 0));
            setAlignmentX(Component.LEFT_ALIGNMENT);

            gutter = new Gutter(n);
            add(gutter, BorderLayout.WEST);

            content = new JPanel();
            content.setOpaque(false);
            content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

            reason = Theme.wrapText("Looking at the screen…", Theme.sans(14f, Font.PLAIN), Theme.MUTED);
            reason.setAlignmentX(Component.LEFT_ALIGNMENT);
            content.add(reason);

            actions = new Widgets.RoundPanel(null, Theme.WHITE, Theme.LINE_SOFT, 10);
            actions.setLayout(new BoxLayout(actions, BoxLayout.Y_AXIS));
            actions.setBorder(Theme.empty(1, 1, 1, 1)); // keep row tints inside the outline
            actions.setAlignmentX(Component.LEFT_ALIGNMENT);
            actions.setVisible(false);
            content.add(Box.createVerticalStrut(8));
            content.add(actions);

            notices = new JPanel();
            notices.setOpaque(false);
            notices.setLayout(new BoxLayout(notices, BoxLayout.Y_AXIS));
            notices.setAlignmentX(Component.LEFT_ALIGNMENT);
            content.add(notices);
            add(content, BorderLayout.CENTER);

            JPanel fig = new JPanel();
            fig.setOpaque(false);
            fig.setLayout(new BoxLayout(fig, BoxLayout.Y_AXIS));
            thumb = new JLabel();
            thumb.setPreferredSize(new Dimension(THUMB_W + 2, THUMB_H + 2));
            thumb.setBorder(BorderFactory.createLineBorder(Theme.LINE));
            thumb.setOpaque(true);
            thumb.setBackground(Theme.PANEL);
            thumb.getAccessibleContext().setAccessibleName("Screenshot sent to the model");
            caption = Theme.monoLabel(" ", 10f, Theme.MUTED);
            fig.add(thumb);
            fig.add(Box.createVerticalStrut(4));
            fig.add(caption);
            add(fig, BorderLayout.EAST);

            // previous step's gutter now draws its connecting line
            Component[] siblings = list.getComponents();
            if (siblings.length > 0 && siblings[siblings.length - 1] instanceof StepView prev) {
                prev.gutter.setLast(false);
            }
        }

        void reset() {
            actions.removeAll();
            actions.setVisible(false);
            notices.removeAll();
            lastRow = null;
            reason.setText("Looking at the screen…");
            reason.setForeground(Theme.MUTED);
        }

        void setCurrent(boolean c) {
            gutter.setActive(c);
        }

        void setFrame(Image img, int cols, int rows) {
            thumb.setIcon(new ImageIcon(img));
            caption.setText("frame " + number + " · " + cols + "×" + rows);
        }

        void setReason(String r) {
            reason.setText(r == null || r.isBlank() ? "(no reason given)" : r);
            reason.setForeground(Theme.INK);
        }

        void addAction(String desc) {
            ActionRow row = new ActionRow(desc, actions.getComponentCount() > 0);
            actions.add(row);
            actions.setVisible(true);
            lastRow = row;
        }

        boolean markWaiting(int timeoutSeconds) {
            if (lastRow == null || lastRow.finished) return false;
            lastRow.setWaiting(timeoutSeconds);
            return true;
        }

        void actionResult(boolean ok, long ms, String detail) {
            if (lastRow != null && !lastRow.finished) lastRow.setResult(ok, ms, detail);
        }

        void addNotice(String text, boolean important) {
            JLabel l = Theme.label(text, Theme.sans(12f, Font.PLAIN), important ? Theme.SAFETY_DARK : Theme.MUTED);
            l.setIcon(important ? Icons.alert(13, Theme.SAFETY) : Icons.dot(9, Theme.MUTED, false));
            l.setIconTextGap(8);
            l.setBorder(Theme.empty(6, 2, 0, 0));
            l.setAlignmentX(Component.LEFT_ALIGNMENT);
            notices.add(l);
        }

        void stopTimers() {
            for (Component c : actions.getComponents()) {
                if (c instanceof ActionRow r) r.stopTimer();
            }
        }
    }

    /** One action: status icon, type, arguments and outcome. */
    private static class ActionRow extends JPanel {
        private final JLabel status;
        private final JLabel right;
        private final Widgets.Tag riskyTag;
        private Timer timer;
        boolean finished;

        ActionRow(String desc, boolean divider) {
            setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
            setOpaque(false);
            setBorder(BorderFactory.createCompoundBorder(
                    divider ? Theme.topLine(Theme.LINE_SOFT) : Theme.empty(0, 0, 0, 0),
                    Theme.empty(0, 12, 0, 12)));
            setAlignmentX(Component.LEFT_ALIGNMENT);
            Theme.height(this, 36);

            String[] parts = ApprovalOverlay.splitAction(desc);
            boolean risky = parts[1].contains("risky=true");
            String args = parts[1].replace("risky=true", "").replace("risky=false", "").trim();

            status = new JLabel(Icons.running(14, Theme.ACTIVE));
            add(status);
            add(Box.createHorizontalStrut(10));

            JLabel type = Theme.label(parts[0], Theme.mono(12f, Font.BOLD), Theme.INK);
            type.setPreferredSize(new Dimension(130, 20));
            type.setMinimumSize(new Dimension(130, 20));
            type.setMaximumSize(new Dimension(130, 20));
            add(type);

            JLabel argLabel = Theme.label(args, Theme.mono(12f, Font.PLAIN), Theme.INK_2);
            argLabel.setToolTipText(args.isEmpty() ? null : args);
            argLabel.setMinimumSize(new Dimension(0, 20));
            argLabel.setPreferredSize(new Dimension(80, 20));
            argLabel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 20));
            add(argLabel);

            riskyTag = new Widgets.Tag("Risky", Theme.SAFETY_DARK, Theme.WHITE, new Color(0xE8B496));
            riskyTag.setVisible(risky);
            add(riskyTag);
            add(Box.createHorizontalStrut(10));

            right = Theme.label("Running", Theme.sans(12f, Font.PLAIN), Theme.ACTIVE);
            add(right);
        }

        private boolean tinted;

        @Override
        protected void paintComponent(Graphics g0) {
            if (tinted) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Theme.SAFETY_TINT);
                g.fill(new java.awt.geom.RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 9, 9));
                g.dispose();
            }
            super.paintComponent(g0);
        }

        void setWaiting(int timeoutSeconds) {
            tinted = true;
            status.setIcon(Icons.clock(14, Theme.SAFETY));
            riskyTag.setVisible(true);
            right.setFont(Theme.sansBold(12f));
            right.setForeground(Theme.SAFETY_DARK);
            long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
            Runnable tick = () -> {
                long left = Math.max(0, deadline - System.currentTimeMillis());
                right.setText("Waiting for approval · " + (int) Math.ceil(left / 1000.0) + "s");
            };
            tick.run();
            timer = new Timer(250, e -> tick.run());
            timer.start();
        }

        void setResult(boolean ok, long ms, String detail) {
            finished = true;
            stopTimer();
            tinted = false;
            right.setFont(Theme.mono(12f, Font.PLAIN));
            if (ok) {
                status.setIcon(Icons.check(14, Theme.INK));
                right.setForeground(Theme.MUTED);
                right.setText(ms > 0 ? String.format("%.1fs", ms / 1000.0) : "");
                if (detail != null && !detail.isBlank()) {
                    right.setFont(Theme.sans(12f, Font.PLAIN));
                    right.setText(detail);
                }
            } else if ("Denied".equals(detail)) {
                status.setIcon(Icons.cross(14, Theme.SAFETY));
                right.setFont(Theme.sansBold(12f));
                right.setForeground(Theme.SAFETY_DARK);
                right.setText("Denied");
            } else {
                status.setIcon(Icons.alert(14, Theme.INK));
                right.setFont(Theme.sans(12f, Font.PLAIN));
                right.setForeground(Theme.INK);
                String msg = detail == null || detail.isBlank() ? "Failed" : "Failed: " + detail;
                right.setText(msg.length() > 60 ? msg.substring(0, 57) + "…" : msg);
                right.setToolTipText(detail);
            }
            repaint();
        }

        void stopTimer() {
            if (timer != null) timer.stop();
        }
    }
}

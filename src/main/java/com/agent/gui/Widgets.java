package com.agent.gui;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;

/** Small custom-painted components used across the UI. */
public final class Widgets {
    private Widgets() {
    }

    private static Graphics2D smooth(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g;
    }

    /** A panel with a rounded background and optional 1px outline. */
    public static class RoundPanel extends JPanel {
        private Color fill;
        private Color line;
        private int arc;
        private int lineWidth = 1;

        public RoundPanel(LayoutManager layout, Color fill, Color line, int arc) {
            super(layout);
            this.fill = fill;
            this.line = line;
            this.arc = arc;
            setOpaque(false);
        }

        public void setColors(Color fill, Color line) {
            this.fill = fill;
            this.line = line;
            repaint();
        }

        public void setLineWidth(int w) {
            this.lineWidth = w;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            double inset = lineWidth / 2.0;
            RoundRectangle2D r = new RoundRectangle2D.Double(inset, inset, getWidth() - lineWidth, getHeight() - lineWidth, arc, arc);
            if (fill != null) {
                g.setColor(fill);
                g.fill(r);
            }
            if (line != null) {
                g.setColor(line);
                g.setStroke(new BasicStroke(lineWidth));
                g.draw(r);
            }
            g.dispose();
            super.paintComponent(g0);
        }
    }

    /** A keyboard key, e.g. [Ctrl]. */
    public static class Keycap extends JLabel {
        private final Color bg;
        private final Color edge;

        public Keycap(String text) {
            this(text, Theme.WHITE, new Color(0xC9CDD3), Theme.INK);
        }

        public Keycap(String text, Color bg, Color edge, Color fg) {
            super(text);
            this.bg = bg;
            this.edge = edge;
            setFont(Theme.mono(11.5f, Font.PLAIN));
            setForeground(fg);
            setBorder(BorderFactory.createEmptyBorder(2, 7, 4, 7));
            setOpaque(false);
        }

        public static Keycap safety(String text) {
            Keycap k = new Keycap(text, Theme.WHITE, Theme.SAFETY, Theme.SAFETY);
            k.setFont(Theme.mono(11.5f, Font.BOLD));
            return k;
        }

        public static Keycap dark(String text) {
            Keycap k = new Keycap(text, Theme.DARK_KEY, Theme.DARK_KEY_LINE, Theme.WHITE);
            k.setFont(Theme.mono(12f, Font.PLAIN));
            return k;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int w = getWidth(), h = getHeight();
            g.setColor(edge);
            g.fill(new RoundRectangle2D.Double(0, 0, w, h, 7, 7));
            g.setColor(bg);
            g.fill(new RoundRectangle2D.Double(1, 1, w - 2, h - 3, 6, 6));
            g.dispose();
            super.paintComponent(g0);
        }
    }

    /** Row of keycaps joined by "+": Ctrl + Alt + Shift + Q, last key in safety orange. */
    public static JPanel panicKeys() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        p.setOpaque(false);
        String[] keys = {"Ctrl", "Alt", "Shift"};
        for (String k : keys) {
            p.add(new Keycap(k));
            p.add(Theme.label("+", Theme.sans(11f, Font.PLAIN), Theme.MUTED));
        }
        p.add(Keycap.safety("Q"));
        return p;
    }

    /** Small outlined or filled tag, e.g. RISKY, LIVE. */
    public static class Tag extends JLabel {
        private Color bg;
        private Color line;

        public Tag(String text, Color fg, Color bg, Color line) {
            super(text);
            this.bg = bg;
            this.line = line;
            setFont(Theme.sansBold(10.5f));
            setForeground(fg);
            setBorder(BorderFactory.createEmptyBorder(1, 6, 1, 6));
            setOpaque(false);
        }

        public void setStyle(String text, Color fg, Color bg, Color line) {
            setText(text);
            setForeground(fg);
            this.bg = bg;
            this.line = line;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            RoundRectangle2D r = new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, 5, 5);
            if (bg != null) {
                g.setColor(bg);
                g.fill(r);
            }
            if (line != null) {
                g.setColor(line);
                g.draw(r);
            }
            g.dispose();
            super.paintComponent(g0);
        }
    }

    /** A thin progress bar (4px). */
    public static class Meter extends JComponent {
        private double fraction;
        private Color track;
        private Color fill;

        public Meter(Color track, Color fill, int height) {
            this.track = track;
            this.fill = fill;
            setPreferredSize(new Dimension(100, height));
            setMinimumSize(new Dimension(10, height));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        }

        public void setFraction(double f) {
            fraction = Math.max(0, Math.min(1, f));
            repaint();
        }

        public void setFill(Color fill) {
            this.fill = fill;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int h = getHeight();
            g.setColor(track);
            g.fill(new RoundRectangle2D.Double(0, 0, getWidth(), h, h, h));
            if (fraction > 0) {
                g.setColor(fill);
                g.fill(new RoundRectangle2D.Double(0, 0, Math.max(h, getWidth() * fraction), h, h, h));
            }
            g.dispose();
        }
    }

    /** Monospace chip, e.g. an app name. */
    public static JLabel chip(String text) {
        Tag t = new Tag(text, Theme.INK, Theme.WHITE, Theme.LINE);
        t.setFont(Theme.mono(11f, Font.PLAIN));
        t.setBorder(BorderFactory.createEmptyBorder(2, 7, 2, 7));
        return t;
    }

    /**
     * FlowLayout that wraps and reports the wrapped height, so chips flow onto
     * new lines inside BoxLayouts.
     */
    public static class WrapLayout extends FlowLayout {
        public WrapLayout(int align, int hgap, int vgap) {
            super(align, hgap, vgap);
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            return layoutSize(target, true);
        }

        @Override
        public Dimension minimumLayoutSize(Container target) {
            Dimension d = layoutSize(target, false);
            d.width -= (getHgap() + 1);
            return d;
        }

        private Dimension layoutSize(Container target, boolean preferred) {
            synchronized (target.getTreeLock()) {
                int targetWidth = target.getSize().width;
                Container c = target;
                while (c.getSize().width == 0 && c.getParent() != null) c = c.getParent();
                if (targetWidth == 0) targetWidth = c.getSize().width;
                if (targetWidth == 0) targetWidth = Integer.MAX_VALUE;
                Insets in = target.getInsets();
                int maxWidth = targetWidth - (in.left + in.right + getHgap() * 2);
                Dimension dim = new Dimension(0, 0);
                int rowWidth = 0, rowHeight = 0;
                for (Component m : target.getComponents()) {
                    if (!m.isVisible()) continue;
                    Dimension d = preferred ? m.getPreferredSize() : m.getMinimumSize();
                    if (rowWidth + d.width > maxWidth) {
                        dim.width = Math.max(dim.width, rowWidth);
                        dim.height += rowHeight + getVgap();
                        rowWidth = 0;
                        rowHeight = 0;
                    }
                    if (rowWidth != 0) rowWidth += getHgap();
                    rowWidth += d.width;
                    rowHeight = Math.max(rowHeight, d.height);
                }
                dim.width = Math.max(dim.width, rowWidth);
                dim.height += rowHeight;
                dim.width += in.left + in.right + getHgap() * 2;
                dim.height += in.top + in.bottom + getVgap() * 2;
                return dim;
            }
        }
    }

    /** Panel that follows the scroll pane's width, so wrapped text reflows instead of scrolling sideways. */
    public static class WidthTrackingPanel extends JPanel implements Scrollable {
        public WidthTrackingPanel(LayoutManager layout) {
            super(layout);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return Math.max(16, visibleRect.height - 32);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport vp && vp.getHeight() > getPreferredSize().height;
        }
    }

    /** Wraps content in a borderless vertical scroll pane that tracks width. */
    public static JScrollPane verticalScroll(JComponent content, Color bg) {
        WidthTrackingPanel holder = new WidthTrackingPanel(new BorderLayout());
        holder.setBackground(bg);
        holder.add(content, BorderLayout.NORTH);
        JScrollPane sp = new JScrollPane(holder, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(bg);
        return sp;
    }

    /** Ring countdown: draws remaining fraction as an arc with the number inside. */
    public static class Ring extends JComponent {
        private double fraction = 1;
        private String text = "";

        public Ring(int size) {
            setPreferredSize(new Dimension(size, size));
            setMinimumSize(new Dimension(size, size));
            setMaximumSize(new Dimension(size, size));
        }

        public void set(double fraction, String text) {
            this.fraction = fraction;
            this.text = text;
            getAccessibleContext().setAccessibleName(text + " seconds");
            repaint();
        }

        /** Plain JComponents have no accessible context by default; give the timer one. */
        @Override
        public javax.accessibility.AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) {
                accessibleContext = new AccessibleJComponent() {
                    @Override
                    public javax.accessibility.AccessibleRole getAccessibleRole() {
                        return javax.accessibility.AccessibleRole.LABEL;
                    }
                };
            }
            return accessibleContext;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int s = Math.min(getWidth(), getHeight());
            float stroke = s * 0.05f;
            double pad = stroke / 2 + 1;
            g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(Theme.LINE_SOFT);
            g.draw(new java.awt.geom.Ellipse2D.Double(pad, pad, s - 2 * pad, s - 2 * pad));
            g.setColor(Theme.INK);
            g.draw(new java.awt.geom.Arc2D.Double(pad, pad, s - 2 * pad, s - 2 * pad, 90, -360 * fraction, java.awt.geom.Arc2D.OPEN));
            g.setFont(Theme.mono(s * 0.42f, Font.PLAIN));
            FontMetrics fm = g.getFontMetrics();
            int tw = fm.stringWidth(text);
            g.drawString(text, (s - tw) / 2, (s - fm.getHeight()) / 2 + fm.getAscent());
            g.dispose();
        }
    }
}

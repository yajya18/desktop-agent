package com.agent.gui;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.*;

/** Small stroke icons drawn with Java2D, so they stay crisp at any display scale. */
public final class Icons {
    private Icons() {
    }

    private interface Painter {
        void paint(Graphics2D g, int s);
    }

    private static Icon make(int size, Color color, float stroke, Painter p) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g0, int x, int y) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                g.translate(x, y);
                g.setColor(color);
                g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                p.paint(g, size);
                g.dispose();
            }

            @Override
            public int getIconWidth() {
                return size;
            }

            @Override
            public int getIconHeight() {
                return size;
            }
        };
    }

    public static Icon check(int size, Color color) {
        return make(size, color, 1.8f, (g, s) -> {
            Path2D p = new Path2D.Double();
            p.moveTo(s * 0.18, s * 0.54);
            p.lineTo(s * 0.40, s * 0.75);
            p.lineTo(s * 0.83, s * 0.25);
            g.draw(p);
        });
    }

    public static Icon clock(int size, Color color) {
        return make(size, color, 1.6f, (g, s) -> {
            g.draw(new Ellipse2D.Double(s * 0.1, s * 0.1, s * 0.8, s * 0.8));
            Path2D p = new Path2D.Double();
            p.moveTo(s * 0.5, s * 0.28);
            p.lineTo(s * 0.5, s * 0.52);
            p.lineTo(s * 0.66, s * 0.62);
            g.draw(p);
        });
    }

    /** Hollow circle with a moving-arc feel, used for "in progress". */
    public static Icon running(int size, Color color) {
        return make(size, color, 1.8f, (g, s) -> {
            g.draw(new Arc2D.Double(s * 0.12, s * 0.12, s * 0.76, s * 0.76, 90, -270, Arc2D.OPEN));
        });
    }

    public static Icon alert(int size, Color color) {
        return make(size, color, 1.6f, (g, s) -> {
            Path2D p = new Path2D.Double();
            p.moveTo(s * 0.5, s * 0.1);
            p.lineTo(s * 0.92, s * 0.86);
            p.lineTo(s * 0.08, s * 0.86);
            p.closePath();
            g.draw(p);
            g.draw(new Line2D.Double(s * 0.5, s * 0.4, s * 0.5, s * 0.6));
            g.draw(new Line2D.Double(s * 0.5, s * 0.73, s * 0.5, s * 0.74));
        });
    }

    public static Icon cross(int size, Color color) {
        return make(size, color, 1.6f, (g, s) -> {
            g.draw(new Line2D.Double(s * 0.25, s * 0.25, s * 0.75, s * 0.75));
            g.draw(new Line2D.Double(s * 0.75, s * 0.25, s * 0.25, s * 0.75));
        });
    }

    public static Icon play(int size, Color color) {
        return make(size, color, 1f, (g, s) -> {
            Path2D p = new Path2D.Double();
            p.moveTo(s * 0.25, s * 0.15);
            p.lineTo(s * 0.85, s * 0.5);
            p.lineTo(s * 0.25, s * 0.85);
            p.closePath();
            g.fill(p);
        });
    }

    public static Icon stop(int size, Color color) {
        return make(size, color, 1f, (g, s) -> g.fill(new RoundRectangle2D.Double(s * 0.15, s * 0.15, s * 0.7, s * 0.7, s * 0.2, s * 0.2)));
    }

    public static Icon dot(int size, Color color, boolean filled) {
        return make(size, color, 1.5f, (g, s) -> {
            Ellipse2D e = new Ellipse2D.Double(s * 0.15, s * 0.15, s * 0.7, s * 0.7);
            if (filled) g.fill(e);
            else g.draw(e);
        });
    }

    /** App mark: a framed 3x3 grid (the set-of-marks overlay). */
    public static Icon logo(int size, Color color) {
        return make(size, color, 1.4f, (g, s) -> {
            double a = s * 0.1, b = s * 0.9, w = b - a;
            g.draw(new RoundRectangle2D.Double(a, a, w, w, s * 0.18, s * 0.18));
            for (int i = 1; i < 3; i++) {
                double t = a + w * i / 3.0;
                g.draw(new Line2D.Double(t, a, t, b));
                g.draw(new Line2D.Double(a, t, b, t));
            }
        });
    }

    public static Icon windowsKey(int size, Color color) {
        return make(size, color, 1.5f, (g, s) -> {
            double m = s * 0.14, gap = s * 0.08, cell = (s - 2 * m - gap) / 2;
            for (int r = 0; r < 2; r++)
                for (int c = 0; c < 2; c++)
                    g.draw(new Rectangle2D.Double(m + c * (cell + gap), m + r * (cell + gap), cell, cell));
        });
    }

    public static Icon monitor(int size, Color color) {
        return make(size, color, 1.5f, (g, s) -> {
            g.draw(new Rectangle2D.Double(s * 0.1, s * 0.18, s * 0.8, s * 0.52));
            g.draw(new Line2D.Double(s * 0.35, s * 0.88, s * 0.65, s * 0.88));
            g.draw(new Line2D.Double(s * 0.5, s * 0.7, s * 0.5, s * 0.88));
        });
    }

    public static Icon refresh(int size, Color color) {
        return make(size, color, 1.6f, (g, s) -> {
            g.draw(new Arc2D.Double(s * 0.16, s * 0.16, s * 0.68, s * 0.68, 20, 290, Arc2D.OPEN));
            Path2D p = new Path2D.Double();
            p.moveTo(s * 0.86, s * 0.14);
            p.lineTo(s * 0.86, s * 0.40);
            p.lineTo(s * 0.60, s * 0.40);
            g.draw(p);
        });
    }

    public static Icon eye(int size, Color color) {
        return make(size, color, 1.5f, (g, s) -> {
            Path2D p = new Path2D.Double();
            p.moveTo(s * 0.06, s * 0.5);
            p.quadTo(s * 0.5, s * 0.05, s * 0.94, s * 0.5);
            p.quadTo(s * 0.5, s * 0.95, s * 0.06, s * 0.5);
            g.draw(p);
            g.draw(new Ellipse2D.Double(s * 0.37, s * 0.37, s * 0.26, s * 0.26));
        });
    }

    /** Three horizontal lines ("more"). */
    public static Icon menu(int size, Color color) {
        return make(size, color, 1.6f, (g, s) -> {
            for (int i = 0; i < 3; i++) {
                double y = s * (0.28 + i * 0.22);
                g.draw(new Line2D.Double(s * 0.18, y, s * 0.82, y));
            }
        });
    }

    public static Icon gear(int size, Color color) {
        return make(size, color, 1.5f, (g, s) -> {
            double cx = s / 2.0, cy = s / 2.0;
            int teeth = 8;
            Path2D p = new Path2D.Double();
            for (int i = 0; i < teeth * 2; i++) {
                double ang = Math.PI * i / teeth;
                double r = (i % 2 == 0) ? s * 0.44 : s * 0.33;
                double a1 = ang - Math.PI / (teeth * 2.6), a2 = ang + Math.PI / (teeth * 2.6);
                double x1 = cx + r * Math.cos(a1), y1 = cy + r * Math.sin(a1);
                double x2 = cx + r * Math.cos(a2), y2 = cy + r * Math.sin(a2);
                if (i == 0) p.moveTo(x1, y1);
                else p.lineTo(x1, y1);
                p.lineTo(x2, y2);
            }
            p.closePath();
            g.draw(p);
            g.draw(new Ellipse2D.Double(cx - s * 0.13, cy - s * 0.13, s * 0.26, s * 0.26));
        });
    }
}

package com.agent.gui;

import com.agent.config.AppConfig;

import javax.swing.*;
import java.awt.*;

/** Right-hand panel: mode, emergency stop, limits, approval rules and allowed apps. */
public class SafetyRail extends JPanel {

    private final Widgets.Tag modeTag;
    private final JTextArea modeText;
    private final JLabel hookStatus;
    private final JLabel stepsValue = value();
    private final JLabel actionsValue = value();
    private final JLabel timeValue = value();
    private final Widgets.Meter stepsMeter = meter();
    private final Widgets.Meter actionsMeter = meter();
    private final Widgets.Meter timeMeter = meter();
    private final JLabel riskyValue = ruleValue();
    private final JLabel allValue = ruleValue();
    private final JPanel apps;
    private final JButton settingsLink;

    public SafetyRail() {
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBackground(Theme.PANEL);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, Theme.LINE_SOFT),
                Theme.empty(18, 20, 18, 20)));
        setPreferredSize(new Dimension(300, 100));
        getAccessibleContext().setAccessibleName("Safety");

        // Mode
        JPanel modeHead = row();
        modeHead.add(Theme.sectionTitle("Mode"));
        modeHead.add(Box.createHorizontalGlue());
        modeTag = new Widgets.Tag("LIVE", Theme.WHITE, Theme.INK, null);
        modeHead.add(modeTag);
        add(modeHead);
        add(Box.createVerticalStrut(8));
        modeText = Theme.wrapText("", Theme.sans(13f, Font.PLAIN), Theme.INK);
        modeText.setAlignmentX(LEFT_ALIGNMENT);
        add(modeText);
        add(Box.createVerticalStrut(20));

        // Emergency stop
        Widgets.RoundPanel stop = new Widgets.RoundPanel(null, Theme.WHITE, Theme.LINE_SOFT, 10);
        stop.setLayout(new BoxLayout(stop, BoxLayout.Y_AXIS));
        stop.setBorder(Theme.empty(12, 14, 12, 14));
        stop.setAlignmentX(LEFT_ALIGNMENT);
        stop.add(Theme.left(Theme.sectionTitle("Emergency stop")));
        stop.add(Box.createVerticalStrut(8));
        JPanel keys = Widgets.panicKeys();
        keys.setAlignmentX(LEFT_ALIGNMENT);
        stop.add(keys);
        stop.add(Box.createVerticalStrut(8));
        hookStatus = Theme.label("", Theme.sans(12f, Font.PLAIN), Theme.INK_2);
        hookStatus.setIconTextGap(7);
        stop.add(Theme.left(hookStatus));
        stop.setMaximumSize(new Dimension(Integer.MAX_VALUE, stop.getPreferredSize().height + 8));
        add(stop);
        add(Box.createVerticalStrut(20));

        // Limits
        add(Theme.left(Theme.sectionTitle("Limits")));
        add(Box.createVerticalStrut(10));
        add(meterRow("Steps", stepsValue, stepsMeter));
        add(Box.createVerticalStrut(10));
        add(meterRow("Actions", actionsValue, actionsMeter));
        add(Box.createVerticalStrut(10));
        add(meterRow("Time", timeValue, timeMeter));
        add(Box.createVerticalStrut(20));

        // Approvals
        add(Theme.left(Theme.sectionTitle("Asks before")));
        add(Box.createVerticalStrut(8));
        add(ruleRow("Risky actions", riskyValue));
        add(Box.createVerticalStrut(6));
        JLabel winValue = ruleValue();
        winValue.setText("Always");
        add(ruleRow("Windows-key shortcuts", winValue));
        add(Box.createVerticalStrut(6));
        add(ruleRow("Every other action", allValue));
        add(Box.createVerticalStrut(20));

        // Apps
        add(Theme.left(Theme.sectionTitle("Apps it may open")));
        add(Box.createVerticalStrut(8));
        apps = new JPanel(new Widgets.WrapLayout(FlowLayout.LEFT, 6, 6));
        apps.setOpaque(false);
        apps.setBorder(Theme.empty(-6, -6, 0, 0));
        apps.setAlignmentX(LEFT_ALIGNMENT);
        add(apps);

        add(Box.createVerticalGlue());
        settingsLink = Theme.linkButton("Change safety settings");
        settingsLink.setFont(Theme.sans(13f, Font.PLAIN));
        settingsLink.setAlignmentX(LEFT_ALIGNMENT);
        add(settingsLink);
    }

    public JButton settingsLink() {
        return settingsLink;
    }

    /** Shows the config's mode, limits, approval rules and app list (idle values). */
    public void showConfig(AppConfig cfg, boolean dryRun) {
        if (dryRun) {
            modeTag.setStyle("DRY RUN", Theme.INK, Theme.WHITE, Theme.INK);
            modeText.setText("Nothing is clicked or typed. You'll see what it would do.");
        } else {
            modeTag.setStyle("LIVE", Theme.WHITE, Theme.INK, null);
            modeText.setText("Clicks and keystrokes really happen on this PC.");
        }
        if (cfg == null) return;
        riskyValue.setText(cfg.confirmRiskyActions() ? "Always" : "Off");
        riskyValue.setForeground(cfg.confirmRiskyActions() ? Theme.INK : Theme.SAFETY_DARK);
        allValue.setText(cfg.confirmAll() ? "Always" : "Off");
        allValue.setForeground(cfg.confirmAll() ? Theme.INK : Theme.MUTED);
        apps.removeAll();
        if (cfg.appAllowlist() != null) {
            for (String a : cfg.appAllowlist()) apps.add(Widgets.chip(a));
        }
        apps.revalidate();
        setLimits(0, cfg.maxIterations(), 0, cfg.maxTotalActions(), 0, cfg.timeoutSeconds() * 1000L);
    }

    public void setHookAvailable(boolean ok) {
        if (ok) {
            hookStatus.setIcon(Icons.dot(10, Theme.INK, true));
            hookStatus.setForeground(Theme.INK_2);
            hookStatus.setText("Listening, even when minimized");
        } else {
            hookStatus.setIcon(Icons.alert(13, Theme.SAFETY));
            hookStatus.setForeground(Theme.SAFETY_DARK);
            hookStatus.setText("Unavailable — live runs blocked");
        }
    }

    public void setLimits(int steps, int maxSteps, int actions, int maxActions, long elapsedMs, long timeoutMs) {
        stepsValue.setText(steps + " / " + maxSteps);
        actionsValue.setText(actions + " / " + maxActions);
        timeValue.setText(clock(elapsedMs) + " / " + clock(timeoutMs));
        stepsMeter.setFraction(maxSteps > 0 ? steps / (double) maxSteps : 0);
        actionsMeter.setFraction(maxActions > 0 ? actions / (double) maxActions : 0);
        double tf = timeoutMs > 0 ? elapsedMs / (double) timeoutMs : 0;
        timeMeter.setFraction(tf);
        timeMeter.setFill(tf > 0.85 ? Theme.SAFETY : Theme.INK);
    }

    static String clock(long ms) {
        long s = ms / 1000;
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    private static JLabel value() {
        return Theme.monoLabel("", 12f, Theme.INK);
    }

    private static JLabel ruleValue() {
        return Theme.label("", Theme.sansBold(13f), Theme.INK);
    }

    private static Widgets.Meter meter() {
        return new Widgets.Meter(Theme.LINE_SOFT, Theme.INK, 4);
    }

    private static JPanel row() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
        p.setAlignmentX(LEFT_ALIGNMENT);
        return p;
    }

    private static JPanel meterRow(String name, JLabel value, Widgets.Meter meter) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setAlignmentX(LEFT_ALIGNMENT);
        JPanel top = row();
        top.add(Theme.label(name, Theme.sans(12f, Font.PLAIN), Theme.INK));
        top.add(Box.createHorizontalGlue());
        top.add(value);
        p.add(top);
        p.add(Box.createVerticalStrut(5));
        meter.setAlignmentX(LEFT_ALIGNMENT);
        p.add(meter);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
        return p;
    }

    private static JPanel ruleRow(String name, JLabel value) {
        JPanel p = row();
        p.add(Theme.label(name, Theme.sans(13f, Font.PLAIN), Theme.INK));
        p.add(Box.createHorizontalGlue());
        p.add(value);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
        return p;
    }
}

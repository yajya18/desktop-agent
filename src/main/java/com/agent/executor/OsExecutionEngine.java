package com.agent.executor;

import com.agent.core.SafetyGuard;
import java.awt.AWTException;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.event.InputEvent;
import java.io.IOException;
import java.util.List;

public class OsExecutionEngine {
    private final Robot robot;
    private final SafetyGuard safetyGuard;
    private final ClipboardManager clipboardManager;
    private final List<String> appAllowlist;
    private final boolean dryRun;
    private final FocusChecker focusChecker;
    
    private Point lastMousePosition = null;

    public OsExecutionEngine(SafetyGuard safetyGuard, List<String> appAllowlist, boolean dryRun) {
        this.safetyGuard = safetyGuard;
        this.appAllowlist = appAllowlist;
        this.dryRun = dryRun;
        this.focusChecker = new FocusChecker();
        this.clipboardManager = new ClipboardManager();
        
        try {
            this.robot = new Robot();
            this.robot.setAutoDelay(40);
        } catch (AWTException e) {
            throw new RuntimeException("Failed to initialize Robot for OsExecutionEngine", e);
        }
    }

    private void checkFailsafeAndSafety() {
        safetyGuard.checkOrThrow();
        
        Point current = MouseInfo.getPointerInfo().getLocation();
        int screenWidth = Toolkit.getDefaultToolkit().getScreenSize().width;
        int screenHeight = Toolkit.getDefaultToolkit().getScreenSize().height;
        
        // Ignore the starting position (when lastMousePosition is null). 
        // Only failsafe if the user manually moved the mouse to a corner AFTER the agent has started moving it.
        if (lastMousePosition != null && !current.equals(lastMousePosition)) {
            if (current.x <= 2 && current.y <= 2) throw new RuntimeException("Corner failsafe triggered (Top-Left).");
            if (current.x >= screenWidth - 3 && current.y <= 2) throw new RuntimeException("Corner failsafe triggered (Top-Right).");
            if (current.x <= 2 && current.y >= screenHeight - 3) throw new RuntimeException("Corner failsafe triggered (Bottom-Left).");
            if (current.x >= screenWidth - 3 && current.y >= screenHeight - 3) throw new RuntimeException("Corner failsafe triggered (Bottom-Right).");
        }
    }
    
    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void moveMouseSmoothly(int destX, int destY) {
        checkFailsafeAndSafety();
        Point start = MouseInfo.getPointerInfo().getLocation();
        
        int steps = 10;
        double dx = (destX - start.x) / (double) steps;
        double dy = (destY - start.y) / (double) steps;
        
        if (dryRun) {
            System.out.println("[DRY-RUN] would move mouse from " + start.x + "," + start.y + " to " + destX + "," + destY);
        } else {
            for (int i = 1; i <= steps; i++) {
                robot.mouseMove((int) (start.x + dx * i), (int) (start.y + dy * i));
                sleep(2);
            }
            robot.mouseMove(destX, destY);
            lastMousePosition = new Point(destX, destY);
        }
    }

    public void moveMouse(int x, int y) {
        if (dryRun) {
            System.out.println("[DRY-RUN] would move mouse to " + x + ", " + y);
            return;
        }
        moveMouseSmoothly(x, y);
    }

    public void click(int x, int y) {
        if (dryRun) {
            System.out.println("[DRY-RUN] would click at " + x + ", " + y);
            return;
        }
        moveMouseSmoothly(x, y);
        checkFailsafeAndSafety();
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        sleep(400);
    }

    public void doubleClick(int x, int y) {
        if (dryRun) {
            System.out.println("[DRY-RUN] would double-click at " + x + ", " + y);
            return;
        }
        moveMouseSmoothly(x, y);
        checkFailsafeAndSafety();
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        sleep(400);
    }

    public void rightClick(int x, int y) {
        if (dryRun) {
            System.out.println("[DRY-RUN] would right-click at " + x + ", " + y);
            return;
        }
        moveMouseSmoothly(x, y);
        checkFailsafeAndSafety();
        robot.mousePress(InputEvent.BUTTON3_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON3_DOWN_MASK);
        sleep(400);
    }

    public void typeText(String text) {
        if (dryRun) {
            System.out.println("[DRY-RUN] would type text: " + text);
            return;
        }
        checkFailsafeAndSafety();
        if (focusChecker.isFocusLostOrBad()) {
            throw new RuntimeException("FOCUS_LOST: The foreground window changed to an unsafe target.");
        }
        clipboardManager.pasteText(text, robot);
        sleep(400);
    }

    public void pressKey(String keyName) {
        if (dryRun) {
            System.out.println("[DRY-RUN] would press key: " + keyName);
            return;
        }
        checkFailsafeAndSafety();
        if (focusChecker.isFocusLostOrBad()) {
            throw new RuntimeException("FOCUS_LOST: The foreground window changed to an unsafe target.");
        }
        int code = KeyNames.getCode(keyName);
        robot.keyPress(code);
        robot.keyRelease(code);
        sleep(400);
    }

    public void hotkey(List<String> keyNames) {
        if (dryRun) {
            System.out.println("[DRY-RUN] would press hotkey: " + keyNames);
            return;
        }
        checkFailsafeAndSafety();
        if (focusChecker.isFocusLostOrBad()) {
            throw new RuntimeException("FOCUS_LOST: The foreground window changed to an unsafe target.");
        }
        int[] codes = new int[keyNames.size()];
        for (int i = 0; i < keyNames.size(); i++) {
            codes[i] = KeyNames.getCode(keyNames.get(i));
        }
        
        for (int i = 0; i < codes.length; i++) {
            robot.keyPress(codes[i]);
        }
        for (int i = codes.length - 1; i >= 0; i--) {
            robot.keyRelease(codes[i]);
        }
        sleep(400);
    }

    public void scroll(int amount) {
        if (dryRun) {
            System.out.println("[DRY-RUN] would scroll by amount: " + amount);
            return;
        }
        checkFailsafeAndSafety();
        robot.mouseWheel(amount);
        sleep(400);
    }

    public void launchApp(String appName) {
        String lowerApp = appName == null ? "" : appName.toLowerCase().trim();
        // Check the allowlist in dry runs too, so a dry run shows what a live run would refuse
        if (appAllowlist == null || !appAllowlist.contains(lowerApp)) {
            throw new IllegalArgumentException("App not in allowlist: " + appName);
        }
        if (dryRun) {
            System.out.println("[DRY-RUN] would launch app: " + appName);
            return;
        }
        checkFailsafeAndSafety();

        String[] command;
        switch (lowerApp) {
            case "notepad": command = new String[]{"notepad.exe"}; break;
            case "calc": command = new String[]{"calc.exe"}; break;
            case "mspaint": command = new String[]{"mspaint.exe"}; break;
            case "chrome": command = new String[]{"cmd", "/c", "start", "\"\"", "chrome"}; break;
            case "msedge": command = new String[]{"cmd", "/c", "start", "\"\"", "msedge"}; break;
            case "explorer": command = new String[]{"explorer.exe"}; break;
            default: command = new String[]{lowerApp}; break;
        }

        try {
            new ProcessBuilder(command).start();
            sleep(2000);
        } catch (IOException e) {
            throw new RuntimeException("Failed to launch app: " + appName, e);
        }
    }

    public void waitSeconds(double seconds) {
        if (dryRun) {
            System.out.println("[DRY-RUN] would wait for " + seconds + " seconds");
            return;
        }
        checkFailsafeAndSafety();
        sleep((long)(seconds * 1000));
    }
}

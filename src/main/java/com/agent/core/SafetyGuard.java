package com.agent.core;

import com.github.kwhat.jnativehook.GlobalScreen;
import com.github.kwhat.jnativehook.NativeHookException;
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent;
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

public class SafetyGuard implements NativeKeyListener {
    private final AtomicBoolean stopRequested = new AtomicBoolean(false);
    private boolean isRegistered = false;
    
    // Limits
    private final int maxIterations;
    private final int maxTotalActions;
    private final long timeoutMillis;
    
    // State
    private int currentIterations = 0;
    private int currentActions = 0;
    private long startTime = 0;

    // Approval state
    private final java.util.concurrent.atomic.AtomicReference<Boolean> approvalResult = new java.util.concurrent.atomic.AtomicReference<>(null);
    private final java.util.concurrent.CountDownLatch[] approvalLatch = new java.util.concurrent.CountDownLatch[1];

    public SafetyGuard(int maxIterations, int maxTotalActions, int timeoutSeconds) {
        this.maxIterations = maxIterations;
        this.maxTotalActions = maxTotalActions;
        this.timeoutMillis = timeoutSeconds * 1000L;
    }

    public void initialize() {
        // Turn off JNativeHook logging
        Logger logger = Logger.getLogger(GlobalScreen.class.getPackage().getName());
        logger.setLevel(Level.WARNING);
        logger.setUseParentHandlers(false);

        try {
            GlobalScreen.registerNativeHook();
            GlobalScreen.addNativeKeyListener(this);
            isRegistered = true;
            System.out.println("Global hotkey registered. Press Ctrl+Alt+Shift+Q to abort.");
            
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    GlobalScreen.unregisterNativeHook();
                } catch (NativeHookException e) {
                    // Ignore on shutdown
                }
            }));
        } catch (NativeHookException e) {
            System.err.println("WARNING: Failed to register global hotkey: " + e.getMessage());
            System.err.println("Live actions will be blocked for safety.");
        }
    }

    public boolean isRegistered() {
        return isRegistered;
    }

    public void requestStop() {
        stopRequested.set(true);
        // If waiting for approval, unblock it
        synchronized (this) {
            if (approvalLatch[0] != null) {
                approvalResult.set(false);
                approvalLatch[0].countDown();
            }
        }
    }

    public void startTask() {
        stopRequested.set(false);
        currentIterations = 0;
        currentActions = 0;
        startTime = System.currentTimeMillis();
    }
    
    public void endTask() {
        if (isRegistered) {
            com.github.kwhat.jnativehook.GlobalScreen.removeNativeKeyListener(this);
            isRegistered = false;
        }
    }
    
    public void incrementIterations() {
        currentIterations++;
    }
    
    public void incrementActions() {
        currentActions++;
    }

    public boolean isStopRequested() {
        return stopRequested.get();
    }

    public void checkOrThrow() {
        if (stopRequested.get()) {
            throw new RuntimeException("AgentAbortedException: Stop requested by hotkey.");
        }
        if (currentIterations > maxIterations) {
            throw new RuntimeException("Max iterations reached.");
        }
        if (currentActions > maxTotalActions) {
            throw new RuntimeException("Max total actions reached.");
        }
        if (startTime > 0 && System.currentTimeMillis() - startTime > timeoutMillis) {
            throw new RuntimeException("Task timeout reached.");
        }
    }

    public boolean waitForApproval(long timeoutMillis) {
        approvalResult.set(null);
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        synchronized (this) {
            approvalLatch[0] = latch;
        }
        
        try {
            if (!latch.await(timeoutMillis, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                return false; // Timeout
            }
            Boolean res = approvalResult.get();
            return res != null && res;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            synchronized (this) {
                approvalLatch[0] = null;
            }
        }
    }

    // Ctrl + Alt + Shift + Q/Y/N
    private boolean ctrlPressed = false;
    private boolean altPressed = false;
    private boolean shiftPressed = false;

    public boolean areModifiersPressed() {
        return ctrlPressed || altPressed || shiftPressed;
    }

    @Override
    public void nativeKeyPressed(NativeKeyEvent e) {
        if (e.getKeyCode() == NativeKeyEvent.VC_CONTROL) ctrlPressed = true;
        if (e.getKeyCode() == NativeKeyEvent.VC_ALT) altPressed = true;
        if (e.getKeyCode() == NativeKeyEvent.VC_SHIFT) shiftPressed = true;
        
        if (ctrlPressed && altPressed && shiftPressed) {
            if (e.getKeyCode() == NativeKeyEvent.VC_Q) {
                stopRequested.set(true);
                System.out.println("\n[PANIC] Stop requested via global hotkey!");
                
                // If waiting for approval, unblock it
                synchronized (this) {
                    if (approvalLatch[0] != null) {
                        approvalResult.set(false);
                        approvalLatch[0].countDown();
                    }
                }
            } else if (e.getKeyCode() == NativeKeyEvent.VC_Y) {
                synchronized (this) {
                    if (approvalLatch[0] != null) {
                        approvalResult.set(true);
                        approvalLatch[0].countDown();
                    }
                }
            } else if (e.getKeyCode() == NativeKeyEvent.VC_N) {
                synchronized (this) {
                    if (approvalLatch[0] != null) {
                        approvalResult.set(false);
                        approvalLatch[0].countDown();
                    }
                }
            }
        }
    }

    @Override
    public void nativeKeyReleased(NativeKeyEvent e) {
        if (e.getKeyCode() == NativeKeyEvent.VC_CONTROL) ctrlPressed = false;
        if (e.getKeyCode() == NativeKeyEvent.VC_ALT) altPressed = false;
        if (e.getKeyCode() == NativeKeyEvent.VC_SHIFT) shiftPressed = false;
    }

    @Override
    public void nativeKeyTyped(NativeKeyEvent e) {
    }
}

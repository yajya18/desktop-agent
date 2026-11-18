package com.agent.core;

import com.github.kwhat.jnativehook.GlobalScreen;
import com.github.kwhat.jnativehook.NativeHookException;
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent;
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

public class SafetyGuard implements NativeKeyListener {
    /** The native hook is process-wide; register it and its shutdown hook only once. */
    private static final Object HOOK_LOCK = new Object();
    private static boolean hookRegistered = false;
    private static boolean shutdownHookAdded = false;

    private final AtomicBoolean stopRequested = new AtomicBoolean(false);
    /** True while this guard's key listener is attached to the global hook. */
    private volatile boolean listenerAttached = false;

    // Limits
    private final int maxIterations;
    private final int maxTotalActions;
    private final long timeoutMillis;

    // State
    private volatile int currentIterations = 0;
    private volatile int currentActions = 0;
    private volatile long startTime = 0;

    // Approval state
    private final AtomicReference<Boolean> approvalResult = new AtomicReference<>(null);
    private CountDownLatch approvalLatch; // guarded by this

    public SafetyGuard(int maxIterations, int maxTotalActions, int timeoutSeconds) {
        this.maxIterations = maxIterations;
        this.maxTotalActions = maxTotalActions;
        this.timeoutMillis = timeoutSeconds * 1000L;
    }

    /**
     * Registers the global hook (once per process) and attaches this guard's listener.
     * The listener stays attached across tasks until {@link #release()} is called, so the
     * panic and approval hotkeys keep working when one guard is reused for many tasks.
     */
    public void initialize() {
        if (listenerAttached) return;

        // Turn off JNativeHook logging
        Logger logger = Logger.getLogger(GlobalScreen.class.getPackage().getName());
        logger.setLevel(Level.WARNING);
        logger.setUseParentHandlers(false);

        try {
            synchronized (HOOK_LOCK) {
                if (!hookRegistered || !GlobalScreen.isNativeHookRegistered()) {
                    GlobalScreen.registerNativeHook();
                    hookRegistered = true;
                }
                if (!shutdownHookAdded) {
                    Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                        try {
                            GlobalScreen.unregisterNativeHook();
                        } catch (NativeHookException e) {
                            // Ignore on shutdown
                        }
                    }));
                    shutdownHookAdded = true;
                }
            }
            GlobalScreen.addNativeKeyListener(this);
            listenerAttached = true;
            System.out.println("Global hotkey registered. Press Ctrl+Alt+Shift+Q to abort.");
        } catch (NativeHookException e) {
            System.err.println("WARNING: Failed to register global hotkey: " + e.getMessage());
            System.err.println("Live actions will be blocked for safety.");
        }
    }

    /** True while the panic/approval hotkeys are being listened for. */
    public boolean isRegistered() {
        return listenerAttached;
    }

    /** Detaches this guard's key listener. Call when the guard will not be used again. */
    public void release() {
        if (listenerAttached) {
            GlobalScreen.removeNativeKeyListener(this);
            listenerAttached = false;
        }
    }

    public void requestStop() {
        stopRequested.set(true);
        resolveApproval(false); // If waiting for approval, unblock it as a deny
    }

    /**
     * Resets the per-task counters. A stop requested before the task starts is kept,
     * so pressing Stop during the countdown still aborts the task.
     */
    public void startTask() {
        currentIterations = 0;
        currentActions = 0;
        startTime = System.currentTimeMillis();
    }

    /** Ends the task and clears the stop flag. The hotkey listener stays attached for the next task. */
    public void endTask() {
        stopRequested.set(false);
        startTime = 0;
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

    // Live counters for the UI's limit meters
    public int getIterations() {
        return currentIterations;
    }

    public int getActions() {
        return currentActions;
    }

    public long getElapsedMillis() {
        long start = startTime;
        return start > 0 ? System.currentTimeMillis() - start : 0;
    }

    public int getMaxIterations() {
        return maxIterations;
    }

    public int getMaxTotalActions() {
        return maxTotalActions;
    }

    public long getTimeoutMillis() {
        return timeoutMillis;
    }

    /**
     * Registers the process-wide keyboard hook if it isn't yet, without attaching a guard.
     * Lets the UI show whether the emergency stop will work before a task starts.
     */
    public static boolean ensureHookAvailable() {
        Logger logger = Logger.getLogger(GlobalScreen.class.getPackage().getName());
        logger.setLevel(Level.WARNING);
        logger.setUseParentHandlers(false);
        try {
            synchronized (HOOK_LOCK) {
                if (!hookRegistered || !GlobalScreen.isNativeHookRegistered()) {
                    GlobalScreen.registerNativeHook();
                    hookRegistered = true;
                }
            }
            return true;
        } catch (NativeHookException | UnsatisfiedLinkError e) {
            return false;
        }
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
        CountDownLatch latch = new CountDownLatch(1);
        synchronized (this) {
            approvalLatch = latch;
        }

        try {
            if (!latch.await(timeoutMillis, TimeUnit.MILLISECONDS)) {
                return false; // Timeout
            }
            Boolean res = approvalResult.get();
            return res != null && res;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            synchronized (this) {
                approvalLatch = null;
            }
        }
    }

    private synchronized void resolveApproval(boolean approved) {
        if (approvalLatch != null) {
            approvalResult.set(approved);
            approvalLatch.countDown();
        }
    }

    // Ctrl + Alt + Shift + Q/Y/N (written by the hook thread, read by the agent thread)
    private volatile boolean ctrlPressed = false;
    private volatile boolean altPressed = false;
    private volatile boolean shiftPressed = false;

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
                resolveApproval(false);
            } else if (e.getKeyCode() == NativeKeyEvent.VC_Y) {
                resolveApproval(true);
            } else if (e.getKeyCode() == NativeKeyEvent.VC_N) {
                resolveApproval(false);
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

package com.agent.core;

import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent;
import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

public class SafetyGuardTest {

    @Test
    public void testLimits() {
        SafetyGuard guard = new SafetyGuard(2, 5, 10);
        guard.startTask();
        
        guard.checkOrThrow();
        
        guard.incrementIterations();
        guard.incrementIterations();
        guard.incrementIterations();
        
        assertThrows(RuntimeException.class, () -> guard.checkOrThrow());
    }

    @Test
    public void testApprovalTimeoutMeansDeny() {
        SafetyGuard guard = new SafetyGuard(10, 10, 10);
        
        long start = System.currentTimeMillis();
        boolean result = guard.waitForApproval(500); // Wait 0.5s
        long end = System.currentTimeMillis();
        
        assertFalse(result); // Timeout = deny
        assertTrue(end - start >= 400); // Should have waited
    }

    private NativeKeyEvent createKeyEvent(int keyCode) {
        return new NativeKeyEvent(NativeKeyEvent.NATIVE_KEY_PRESSED, 0, 0, keyCode, ' ');
    }

    @Test
    public void testApprovalDeny() throws Exception {
        SafetyGuard guard = new SafetyGuard(10, 10, 10);
        
        Thread t = new Thread(() -> {
            try { Thread.sleep(100); } catch (Exception e) {}
            // Simulate Ctrl+Alt+Shift+N
            guard.nativeKeyPressed(createKeyEvent(NativeKeyEvent.VC_CONTROL));
            guard.nativeKeyPressed(createKeyEvent(NativeKeyEvent.VC_ALT));
            guard.nativeKeyPressed(createKeyEvent(NativeKeyEvent.VC_SHIFT));
            guard.nativeKeyPressed(createKeyEvent(NativeKeyEvent.VC_N));
        });
        
        t.start();
        boolean result = guard.waitForApproval(5000);
        assertFalse(result); // Explicit deny
    }
    
    @Test
    public void testApprovalAllow() throws Exception {
        SafetyGuard guard = new SafetyGuard(10, 10, 10);
        
        Thread t = new Thread(() -> {
            try { Thread.sleep(100); } catch (Exception e) {}
            // Simulate Ctrl+Alt+Shift+Y
            guard.nativeKeyPressed(createKeyEvent(NativeKeyEvent.VC_CONTROL));
            guard.nativeKeyPressed(createKeyEvent(NativeKeyEvent.VC_ALT));
            guard.nativeKeyPressed(createKeyEvent(NativeKeyEvent.VC_SHIFT));
            guard.nativeKeyPressed(createKeyEvent(NativeKeyEvent.VC_Y));
        });
        
        t.start();
        boolean result = guard.waitForApproval(5000);
        assertTrue(result); // Explicit allow
    }

    @Test
    public void testPanicOverridesApproval() throws Exception {
        SafetyGuard guard = new SafetyGuard(10, 10, 10);
        
        Thread t = new Thread(() -> {
            try { Thread.sleep(100); } catch (Exception e) {}
            // Simulate Ctrl+Alt+Shift+Q (Panic)
            guard.nativeKeyPressed(createKeyEvent(NativeKeyEvent.VC_CONTROL));
            guard.nativeKeyPressed(createKeyEvent(NativeKeyEvent.VC_ALT));
            guard.nativeKeyPressed(createKeyEvent(NativeKeyEvent.VC_SHIFT));
            guard.nativeKeyPressed(createKeyEvent(NativeKeyEvent.VC_Q));
        });
        
        t.start();
        boolean result = guard.waitForApproval(5000);
        assertFalse(result); // Panic unblocks and returns deny
        
        // After panic, checkOrThrow should fail
        assertThrows(RuntimeException.class, () -> guard.checkOrThrow());
    }
}

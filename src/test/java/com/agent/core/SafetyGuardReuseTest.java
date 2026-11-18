package com.agent.core;

import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class SafetyGuardReuseTest {

    @Test
    public void hotkeyListenerSurvivesAcrossTasks() {
        SafetyGuard guard = new SafetyGuard(8, 25, 120);
        guard.initialize();
        assumeTrue(guard.isRegistered(), "Native hook unavailable in this environment");
        try {
            guard.startTask();
            guard.endTask();
            // CLI interactive mode reuses one guard; the panic hotkey must still be live
            assertTrue(guard.isRegistered(), "Hotkey listener must stay attached after a task ends");
            guard.startTask();
            assertTrue(guard.isRegistered());
            guard.endTask();
        } finally {
            guard.release();
        }
        assertFalse(guard.isRegistered(), "release() detaches the listener");
    }

    @Test
    public void stopBeforeStartIsKeptAndEndTaskClearsIt() {
        SafetyGuard guard = new SafetyGuard(8, 25, 120);
        guard.requestStop();      // e.g. Stop pressed during the countdown
        guard.startTask();
        assertThrows(RuntimeException.class, guard::checkOrThrow, "Stop pressed before start must abort the task");
        guard.endTask();
        assertFalse(guard.isStopRequested(), "Next task starts clean");
        guard.startTask();
        assertDoesNotThrow(guard::checkOrThrow);
    }

    @Test
    public void panicStillWorksForSecondTask() {
        SafetyGuard guard = new SafetyGuard(8, 25, 120);
        guard.startTask();
        guard.endTask();
        guard.startTask();
        guard.nativeKeyPressed(new NativeKeyEvent(NativeKeyEvent.NATIVE_KEY_PRESSED, 0, 0, NativeKeyEvent.VC_CONTROL, ' '));
        guard.nativeKeyPressed(new NativeKeyEvent(NativeKeyEvent.NATIVE_KEY_PRESSED, 0, 0, NativeKeyEvent.VC_ALT, ' '));
        guard.nativeKeyPressed(new NativeKeyEvent(NativeKeyEvent.NATIVE_KEY_PRESSED, 0, 0, NativeKeyEvent.VC_SHIFT, ' '));
        guard.nativeKeyPressed(new NativeKeyEvent(NativeKeyEvent.NATIVE_KEY_PRESSED, 0, 0, NativeKeyEvent.VC_Q, ' '));
        assertThrows(RuntimeException.class, guard::checkOrThrow);
    }
}

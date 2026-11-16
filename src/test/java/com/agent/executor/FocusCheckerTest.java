package com.agent.executor;

import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.ptr.IntByReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class FocusCheckerTest {

    @Test
    public void testFocusGood() {
        FocusChecker.ForegroundProvider fakeGood = new FocusChecker.ForegroundProvider() {
            @Override
            public HWND getForegroundWindow() {
                return new HWND();
            }
            @Override
            public int getWindowThreadProcessId(HWND hWnd, IntByReference pref) {
                pref.setValue(12345); // Not my pid
                return 0;
            }
            @Override
            public int getClassName(HWND hWnd, char[] lpClassName, int nMaxCount) {
                String name = "Notepad";
                System.arraycopy(name.toCharArray(), 0, lpClassName, 0, name.length());
                return name.length();
            }
        };

        FocusChecker checker = new FocusChecker(fakeGood);
        assertFalse(checker.isFocusLostOrBad());
    }

    @Test
    public void testFocusLostToConsole() {
        FocusChecker.ForegroundProvider fakeBad = new FocusChecker.ForegroundProvider() {
            @Override
            public HWND getForegroundWindow() {
                return new HWND();
            }
            @Override
            public int getWindowThreadProcessId(HWND hWnd, IntByReference pref) {
                pref.setValue(12345); // Not my pid
                return 0;
            }
            @Override
            public int getClassName(HWND hWnd, char[] lpClassName, int nMaxCount) {
                String name = "ConsoleWindowClass";
                System.arraycopy(name.toCharArray(), 0, lpClassName, 0, name.length());
                return name.length();
            }
        };

        FocusChecker checker = new FocusChecker(fakeBad);
        assertTrue(checker.isFocusLostOrBad());
    }
}

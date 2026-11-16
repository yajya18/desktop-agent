package com.agent.executor;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.ptr.IntByReference;

public class FocusChecker {

    public interface ForegroundProvider {
        HWND getForegroundWindow();
        int getWindowThreadProcessId(HWND hWnd, IntByReference pref);
        int getClassName(HWND hWnd, char[] lpClassName, int nMaxCount);
    }

    private final ForegroundProvider provider;
    private final int myProcessId;

    public FocusChecker() {
        this(new DefaultForegroundProvider());
    }

    public FocusChecker(ForegroundProvider provider) {
        this.provider = provider;
        this.myProcessId = com.sun.jna.platform.win32.Kernel32.INSTANCE.GetCurrentProcessId();
    }

    public boolean isFocusLostOrBad() {
        HWND hwnd = provider.getForegroundWindow();
        if (hwnd == null) return false;

        IntByReference pid = new IntByReference();
        provider.getWindowThreadProcessId(hwnd, pid);

        if (pid.getValue() == myProcessId) {
            System.err.println("Focus Check: Foreground window belongs to this agent process.");
            return true;
        }

        char[] className = new char[512];
        provider.getClassName(hwnd, className, 512);
        String cls = Native.toString(className);

        if ("ConsoleWindowClass".equalsIgnoreCase(cls) || "CASCADIA_HOSTING_WINDOW_CLASS".equalsIgnoreCase(cls)) {
            System.err.println("Focus Check: Foreground window is a console window (" + cls + ").");
            return true;
        }

        return false;
    }

    private static class DefaultForegroundProvider implements ForegroundProvider {
        @Override
        public HWND getForegroundWindow() {
            return User32.INSTANCE.GetForegroundWindow();
        }

        @Override
        public int getWindowThreadProcessId(HWND hWnd, IntByReference pref) {
            return User32.INSTANCE.GetWindowThreadProcessId(hWnd, pref);
        }

        @Override
        public int getClassName(HWND hWnd, char[] lpClassName, int nMaxCount) {
            return User32.INSTANCE.GetClassName(hWnd, lpClassName, nMaxCount);
        }
    }
}

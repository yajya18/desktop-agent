package com.agent.executor;

import java.awt.event.KeyEvent;
import java.util.HashMap;
import java.util.Map;

public class KeyNames {
    private static final Map<String, Integer> NAME_TO_CODE = new HashMap<>();

    static {
        for (char c = 'A'; c <= 'Z'; c++) {
            NAME_TO_CODE.put(String.valueOf(c), KeyEvent.getExtendedKeyCodeForChar(c));
        }
        for (char c = '0'; c <= '9'; c++) {
            NAME_TO_CODE.put(String.valueOf(c), KeyEvent.getExtendedKeyCodeForChar(c));
        }
        for (int i = 1; i <= 12; i++) {
            NAME_TO_CODE.put("F" + i, KeyEvent.VK_F1 + (i - 1));
        }
        
        NAME_TO_CODE.put("ENTER", KeyEvent.VK_ENTER);
        NAME_TO_CODE.put("TAB", KeyEvent.VK_TAB);
        NAME_TO_CODE.put("ESC", KeyEvent.VK_ESCAPE);
        NAME_TO_CODE.put("ESCAPE", KeyEvent.VK_ESCAPE);
        NAME_TO_CODE.put("SPACE", KeyEvent.VK_SPACE);
        NAME_TO_CODE.put("BACKSPACE", KeyEvent.VK_BACK_SPACE);
        NAME_TO_CODE.put("DELETE", KeyEvent.VK_DELETE);
        NAME_TO_CODE.put("HOME", KeyEvent.VK_HOME);
        NAME_TO_CODE.put("END", KeyEvent.VK_END);
        NAME_TO_CODE.put("PAGE_UP", KeyEvent.VK_PAGE_UP);
        NAME_TO_CODE.put("PAGE_DOWN", KeyEvent.VK_PAGE_DOWN);
        NAME_TO_CODE.put("UP", KeyEvent.VK_UP);
        NAME_TO_CODE.put("DOWN", KeyEvent.VK_DOWN);
        NAME_TO_CODE.put("LEFT", KeyEvent.VK_LEFT);
        NAME_TO_CODE.put("RIGHT", KeyEvent.VK_RIGHT);
        
        NAME_TO_CODE.put("CTRL", KeyEvent.VK_CONTROL);
        NAME_TO_CODE.put("ALT", KeyEvent.VK_ALT);
        NAME_TO_CODE.put("SHIFT", KeyEvent.VK_SHIFT);
        NAME_TO_CODE.put("WIN", KeyEvent.VK_WINDOWS);
    }

    public static int getCode(String name) {
        if (name == null) throw new IllegalArgumentException("Key name cannot be null");
        Integer code = NAME_TO_CODE.get(name.toUpperCase());
        if (code == null) {
            throw new IllegalArgumentException("Unknown key name: " + name);
        }
        return code;
    }
}

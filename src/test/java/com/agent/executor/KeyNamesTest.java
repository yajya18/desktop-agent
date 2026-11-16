package com.agent.executor;

import org.junit.jupiter.api.Test;
import java.awt.event.KeyEvent;
import static org.junit.jupiter.api.Assertions.*;

public class KeyNamesTest {

    @Test
    public void testValidKeys() {
        assertEquals(KeyEvent.VK_A, KeyNames.getCode("A"));
        assertEquals(KeyEvent.VK_A, KeyNames.getCode("a"));
        assertEquals(KeyEvent.VK_ENTER, KeyNames.getCode("ENTER"));
        assertEquals(KeyEvent.VK_CONTROL, KeyNames.getCode("ctrl"));
        assertEquals(KeyEvent.VK_UP, KeyNames.getCode("UP"));
        assertEquals(KeyEvent.VK_F1, KeyNames.getCode("f1"));
        assertEquals(KeyEvent.VK_5, KeyNames.getCode("5"));
    }

    @Test
    public void testUnknownKey() {
        assertThrows(IllegalArgumentException.class, () -> KeyNames.getCode("UNKNOWN_KEY_XYZ"));
    }
}

package com.agent.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class MainTest {
    @Test
    public void testShouldLaunchGui() {
        assertTrue(Main.shouldLaunchGui(null));
        assertTrue(Main.shouldLaunchGui(new String[0]));
        assertTrue(Main.shouldLaunchGui(new String[]{"--gui"}));
        assertTrue(Main.shouldLaunchGui(new String[]{"--gui", "--mock-llm", "file.json"}));
        
        assertFalse(Main.shouldLaunchGui(new String[]{"--task", "test"}));
        assertFalse(Main.shouldLaunchGui(new String[]{"--help"}));
        assertFalse(Main.shouldLaunchGui(new String[]{"--check-ollama"}));
        assertFalse(Main.shouldLaunchGui(new String[]{"--benchmark-ollama", "img.png"}));
        assertFalse(Main.shouldLaunchGui(new String[]{"--provider", "ollama", "--task", "test"}));
    }
}

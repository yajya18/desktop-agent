package com.agent.gui;

import org.junit.jupiter.api.Test;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class LoggingStreamTest {

    @Test
    public void nonAsciiLinesAreDecodedCorrectly() {
        List<String> lines = new ArrayList<>();
        PrintStream ps = GuiStarter.loggingStream(lines::add);
        ps.println("hello");
        ps.print("Ünïcödé — test\r\n");
        assertEquals(List.of("hello", "Ünïcödé — test"), lines);
    }

    @Test
    public void environmentStyleKeyIsMasked() {
        String masked = GuiStarter.sanitizeErrorMessage("bad key AIzaXYZ in request", " AIzaXYZ ");
        assertFalse(masked.contains("AIzaXYZ"));
    }
}

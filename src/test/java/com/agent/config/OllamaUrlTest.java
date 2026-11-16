package com.agent.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class OllamaUrlTest {

    @Test
    public void testValidSchemes() {
        OllamaUrl u1 = new OllamaUrl("http://localhost:11434");
        assertEquals("http://localhost:11434", u1.getNormalizedUrl());

        OllamaUrl u2 = new OllamaUrl("https://my-server.com:11434/");
        assertEquals("https://my-server.com:11434", u2.getNormalizedUrl());
    }

    @Test
    public void testInvalidSchemes() {
        assertThrows(IllegalArgumentException.class, () -> new OllamaUrl("ftp://localhost:11434"));
        assertThrows(IllegalArgumentException.class, () -> new OllamaUrl("file:///tmp/ollama"));
        assertThrows(IllegalArgumentException.class, () -> new OllamaUrl("localhost:11434"));
        assertThrows(IllegalArgumentException.class, () -> new OllamaUrl(""));
        assertThrows(IllegalArgumentException.class, () -> new OllamaUrl(null));
    }

    @Test
    public void testLoopbackDetection() {
        assertTrue(new OllamaUrl("http://localhost:11434").isLoopback());
        assertTrue(new OllamaUrl("http://127.0.0.1:11434").isLoopback());
        assertTrue(new OllamaUrl("http://127.0.0.2:11434").isLoopback());
        assertTrue(new OllamaUrl("http://[::1]:11434").isLoopback());
        assertFalse(new OllamaUrl("http://localhost:11434").isRemote());

        OllamaUrl remote1 = new OllamaUrl("http://192.168.1.50:11434");
        assertFalse(remote1.isLoopback());
        assertTrue(remote1.isRemote());

        OllamaUrl remote2 = new OllamaUrl("https://ollama.mycompany.internal:11434");
        assertFalse(remote2.isLoopback());
        assertTrue(remote2.isRemote());
    }

    @Test
    public void testLookalikeHostsAndUserinfoNotLoopback() {
        // Lookalike hosts must NOT be treated as loopback
        OllamaUrl u1 = new OllamaUrl("http://localhost.evil.com:11434");
        assertFalse(u1.isLoopback());
        assertTrue(u1.isRemote());

        OllamaUrl u2 = new OllamaUrl("http://127.0.0.1.evil.com:11434");
        assertFalse(u2.isLoopback());
        assertTrue(u2.isRemote());

        // 0.0.0.0 is INADDR_ANY, not loopback
        OllamaUrl u3 = new OllamaUrl("http://0.0.0.0:11434");
        assertFalse(u3.isLoopback());
        assertTrue(u3.isRemote());

        // evil.com@127.0.0.1 style userinfo tricks
        OllamaUrl u4 = new OllamaUrl("http://evil.com@127.0.0.1:11434");
        assertFalse(u4.isLoopback());
        assertTrue(u4.isRemote());

        OllamaUrl u5 = new OllamaUrl("http://127.0.0.1@evil.com:11434");
        assertFalse(u5.isLoopback());
        assertTrue(u5.isRemote());

        OllamaUrl u6 = new OllamaUrl("http://localhost@evil.com:11434");
        assertFalse(u6.isLoopback());
        assertTrue(u6.isRemote());
    }

    @Test
    public void testTrailingSlashesTrimmed() {
        OllamaUrl u = new OllamaUrl("http://localhost:11434///");
        assertEquals("http://localhost:11434", u.getNormalizedUrl());
        assertEquals("http://localhost:11434", u.toString());
    }
}

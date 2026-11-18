package com.agent.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;

public class KeyStoreTest {

    @TempDir
    Path tempDir;

    @AfterEach
    public void clearSessionKey() {
        new KeyStore(tempDir.toFile()).setSessionKey(null);
    }

    @Test
    public void testSaveLoadDelete() throws Exception {
        // Uses a temp folder so the developer's real saved key in %APPDATA% is never touched
        KeyStore store = new KeyStore(tempDir.toFile());

        store.save("  my-secret-key \n");
        Optional<String> loaded = store.load();

        assertTrue(loaded.isPresent());
        assertEquals("my-secret-key", loaded.get(), "Saved key must be trimmed");

        File keyFile = tempDir.resolve("key.bin").toFile();
        assertTrue(keyFile.exists());

        byte[] encrypted = Files.readAllBytes(keyFile.toPath());
        String content = new String(encrypted, java.nio.charset.StandardCharsets.UTF_8);
        assertFalse(content.contains("my-secret-key")); // Not in plain text

        store.delete();
        assertFalse(keyFile.exists());
    }

    @Test
    public void testSessionKeyIsVisibleToOtherInstances() {
        KeyStore first = new KeyStore(tempDir.toFile());
        first.setSessionKey("session-only-key");

        // AppConfig and the GUI each create their own KeyStore; they must see the session key
        KeyStore second = new KeyStore(tempDir.resolve("other").toFile());
        assertEquals(Optional.of("session-only-key"), second.load());
        assertFalse(tempDir.resolve("key.bin").toFile().exists(), "Session key must not be written to disk");
    }
}

package com.agent.config;

import org.junit.jupiter.api.Test;
import java.io.File;
import java.nio.file.Files;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;

public class KeyStoreTest {

    @Test
    public void testSaveLoadDelete() throws Exception {
        KeyStore store = new KeyStore();
        store.delete();
        
        store.save("my-secret-key");
        Optional<String> loaded = store.load();
        
        assertTrue(loaded.isPresent());
        assertEquals("my-secret-key", loaded.get());
        
        File keyFile = new File(System.getenv("APPDATA") + "\\DesktopAgent\\key.bin");
        assertTrue(keyFile.exists());
        
        byte[] encrypted = Files.readAllBytes(keyFile.toPath());
        String content = new String(encrypted, java.nio.charset.StandardCharsets.UTF_8);
        assertFalse(content.contains("my-secret-key")); // Not in plain text
        
        store.delete();
        assertFalse(keyFile.exists());
    }
}

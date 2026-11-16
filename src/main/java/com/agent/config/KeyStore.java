package com.agent.config;

import com.sun.jna.platform.win32.Crypt32Util;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Optional;

public class KeyStore {
    private static final File DIR = new File(System.getenv("APPDATA") + "\\DesktopAgent");
    private static final File KEY_FILE = new File(DIR, "key.bin");

    private String sessionKey = null;

    public void setSessionKey(String key) {
        this.sessionKey = key;
    }

    public void save(String key) {
        try {
            if (!DIR.exists()) DIR.mkdirs();
            byte[] encrypted = Crypt32Util.cryptProtectData(key.getBytes("UTF-8"));
            Files.write(KEY_FILE.toPath(), encrypted);
            this.sessionKey = null; // Clear session key if we persisted successfully
        } catch (Exception e) {
            throw new RuntimeException("Failed to encrypt and save API key: " + e.getMessage(), e);
        }
    }

    public Optional<String> load() {
        if (sessionKey != null && !sessionKey.trim().isEmpty()) {
            return Optional.of(sessionKey);
        }
        if (KEY_FILE.exists()) {
            try {
                byte[] encrypted = Files.readAllBytes(KEY_FILE.toPath());
                byte[] decrypted = Crypt32Util.cryptUnprotectData(encrypted);
                return Optional.of(new String(decrypted, "UTF-8"));
            } catch (Exception e) {
                System.err.println("Failed to read or decrypt stored API key. It may be corrupted or created by another user.");
                // We do not throw here, we just return empty so it falls back
            }
        }
        return Optional.empty();
    }

    public void delete() {
        this.sessionKey = null;
        if (KEY_FILE.exists()) {
            KEY_FILE.delete();
        }
    }
}

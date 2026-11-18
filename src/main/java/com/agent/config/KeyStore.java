package com.agent.config;

import com.sun.jna.platform.win32.Crypt32Util;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Optional;

public class KeyStore {
    /**
     * Key entered with "Use for this session only". Static so every KeyStore in this
     * process (AppConfig, the GUI, error dialogs) sees it; it is never written to disk.
     */
    private static volatile String sessionKey = null;

    private final File dir;
    private final File keyFile;

    public KeyStore() {
        this(AppPaths.baseDir());
    }

    /** For tests: store the key in another folder so the real saved key is untouched. */
    KeyStore(File dir) {
        this.dir = dir;
        this.keyFile = new File(dir, "key.bin");
    }

    public void setSessionKey(String key) {
        sessionKey = (key == null || key.trim().isEmpty()) ? null : key.trim();
    }

    public void save(String key) {
        if (key == null || key.trim().isEmpty()) {
            throw new IllegalArgumentException("API key cannot be empty");
        }
        try {
            if (!dir.exists()) dir.mkdirs();
            byte[] encrypted = Crypt32Util.cryptProtectData(key.trim().getBytes(StandardCharsets.UTF_8));
            Files.write(keyFile.toPath(), encrypted);
            sessionKey = null; // The saved key now takes over
        } catch (Exception e) {
            throw new RuntimeException("Failed to encrypt and save API key: " + e.getMessage(), e);
        }
    }

    public Optional<String> load() {
        String session = sessionKey;
        if (session != null) {
            return Optional.of(session);
        }
        if (keyFile.exists()) {
            try {
                byte[] encrypted = Files.readAllBytes(keyFile.toPath());
                byte[] decrypted = Crypt32Util.cryptUnprotectData(encrypted);
                String key = new String(decrypted, StandardCharsets.UTF_8).trim();
                return key.isEmpty() ? Optional.empty() : Optional.of(key);
            } catch (Exception e) {
                System.err.println("Failed to read or decrypt stored API key. It may be corrupted or created by another user.");
                // We do not throw here, we just return empty so it falls back
            }
        }
        return Optional.empty();
    }

    public void delete() {
        sessionKey = null;
        if (keyFile.exists()) {
            keyFile.delete();
        }
    }
}

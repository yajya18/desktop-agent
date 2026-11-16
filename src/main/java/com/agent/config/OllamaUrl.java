package com.agent.config;

import java.net.URI;
import java.net.URISyntaxException;

public class OllamaUrl {
    private final String rawUrl;
    private final URI uri;
    private final boolean loopback;

    public OllamaUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) {
            throw new IllegalArgumentException("Ollama URL cannot be empty");
        }
        this.rawUrl = rawUrl.trim();
        try {
            this.uri = new URI(this.rawUrl);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid Ollama URL syntax: " + rawUrl, e);
        }

        String scheme = uri.getScheme();
        if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
            throw new IllegalArgumentException("Ollama URL scheme must be http or https, got: " + scheme);
        }

        String host = uri.getHost();
        if (host == null || host.trim().isEmpty()) {
            throw new IllegalArgumentException("Ollama URL must contain a valid host: " + rawUrl);
        }

        if (uri.getUserInfo() != null && !uri.getUserInfo().isEmpty()) {
            this.loopback = false;
        } else {
            this.loopback = checkLoopback(host);
        }
    }

    private static boolean checkLoopback(String host) {
        String h = host.toLowerCase().trim();
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        if (h.equals("localhost") || h.equals("::1") || h.equals("0:0:0:0:0:0:0:1")) {
            return true;
        }
        return isIpv4Loopback(h);
    }

    private static boolean isIpv4Loopback(String host) {
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4 || !"127".equals(parts[0])) {
            return false;
        }
        for (int i = 1; i < 4; i++) {
            String p = parts[i];
            if (p.isEmpty() || p.length() > 3) return false;
            for (int j = 0; j < p.length(); j++) {
                if (!Character.isDigit(p.charAt(j))) return false;
            }
            int val = Integer.parseInt(p);
            if (val < 0 || val > 255) return false;
        }
        return true;
    }

    public static OllamaUrl parse(String url) {
        return new OllamaUrl(url);
    }

    public boolean isLoopback() {
        return loopback;
    }

    public boolean isRemote() {
        return !loopback;
    }

    public String getRawUrl() {
        return rawUrl;
    }

    public String getNormalizedUrl() {
        String s = rawUrl;
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    @Override
    public String toString() {
        return getNormalizedUrl();
    }
}

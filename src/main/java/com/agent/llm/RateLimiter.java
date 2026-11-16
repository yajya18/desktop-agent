package com.agent.llm;

public class RateLimiter {
    private final long minIntervalMillis;
    private long lastCallTime = 0;

    public RateLimiter(int minCallIntervalSeconds) {
        this.minIntervalMillis = minCallIntervalSeconds * 1000L;
    }

    public synchronized void awaitTurn() {
        long now = System.currentTimeMillis();
        long elapsed = now - lastCallTime;
        if (elapsed < minIntervalMillis) {
            long sleepTime = minIntervalMillis - elapsed;
            try {
                Thread.sleep(sleepTime);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Rate limiter interrupted", e);
            }
        }
        lastCallTime = System.currentTimeMillis();
    }
}

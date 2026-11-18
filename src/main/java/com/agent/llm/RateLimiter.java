package com.agent.llm;

import java.util.function.BooleanSupplier;

public class RateLimiter {
    private final long minIntervalMillis;
    private long lastCallTime = 0;

    public RateLimiter(int minCallIntervalSeconds) {
        this.minIntervalMillis = minCallIntervalSeconds * 1000L;
    }

    public void awaitTurn() {
        awaitTurn(() -> false);
    }

    /** Waits until the next call is allowed, giving up early if {@code stopChecker} turns true. */
    public synchronized void awaitTurn(BooleanSupplier stopChecker) {
        long readyAt = lastCallTime + minIntervalMillis;
        while (System.currentTimeMillis() < readyAt) {
            if (stopChecker.getAsBoolean()) {
                throw new RuntimeException("AgentAbortedException: Stop requested.");
            }
            long remaining = readyAt - System.currentTimeMillis();
            try {
                Thread.sleep(Math.max(1, Math.min(100, remaining)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Rate limiter interrupted", e);
            }
        }
        lastCallTime = System.currentTimeMillis();
    }
}

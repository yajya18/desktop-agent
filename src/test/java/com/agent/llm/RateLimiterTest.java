package com.agent.llm;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class RateLimiterTest {

    @Test
    public void testSpacing() {
        RateLimiter limiter = new RateLimiter(1); // 1 second interval
        
        long start1 = System.currentTimeMillis();
        limiter.awaitTurn();
        long end1 = System.currentTimeMillis();
        
        // First call should not wait
        assertTrue(end1 - start1 < 500);
        
        long start2 = System.currentTimeMillis();
        limiter.awaitTurn();
        long end2 = System.currentTimeMillis();
        
        // Second call should wait roughly 1 second
        assertTrue(end2 - start2 >= 900); // Allow slight timing variations
    }
}

package com.stack.ecom.utils;

import com.stack.ecom.exceptions.TooManyRequestsException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Counts attempts per key in a fixed window. Held in memory, so it covers one running instance. */
@Component
public class AttemptLimiter {

    private static final Duration WINDOW = Duration.ofMinutes(15);

    private record Count(int attempts, Instant resetsAt) {
    }

    private final Map<String, Count> counts = new ConcurrentHashMap<>();

    public void check(String key, int limit) {
        Count count = counts.get(key);
        if (count != null && Instant.now().isBefore(count.resetsAt()) && count.attempts() >= limit) {
            throw new TooManyRequestsException("Too many attempts. Please try again in 15 minutes.");
        }
    }

    public void record(String key) {
        Instant now = Instant.now();
        if (counts.size() > 10_000) counts.values().removeIf(c -> now.isAfter(c.resetsAt()));
        counts.compute(key, (k, c) -> c == null || now.isAfter(c.resetsAt())
                ? new Count(1, now.plus(WINDOW)) : new Count(c.attempts() + 1, c.resetsAt()));
    }

    public void clear(String key) {
        counts.remove(key);
    }
}

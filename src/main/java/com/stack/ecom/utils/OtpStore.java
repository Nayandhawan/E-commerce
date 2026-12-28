package com.stack.ecom.utils;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class OtpStore {

    private record OtpEntry(String otp, Instant expiresAt, int failures) {}

    private static final int MAX_FAILURES = 5;

    private final Map<String, OtpEntry> store = new ConcurrentHashMap<>();
    private final Random random = new java.security.SecureRandom();

    public String generateAndStore(String email) {
        String otp = String.format("%06d", random.nextInt(1_000_000));
        store.put(email.toLowerCase(), new OtpEntry(otp, Instant.now().plusSeconds(600), 0));
        return otp;
    }

    public boolean verify(String email, String otp) {
        OtpEntry entry = store.get(email.toLowerCase());
        if (entry == null || Instant.now().isAfter(entry.expiresAt())) {
            store.remove(email.toLowerCase());
            return false;
        }
        if (entry.otp().equals(otp)) return true;
        // A six-digit code is guessable without a limit
        store.computeIfPresent(email.toLowerCase(), (key, e) ->
                e.failures() + 1 >= MAX_FAILURES ? null : new OtpEntry(e.otp(), e.expiresAt(), e.failures() + 1));
        return false;
    }

    public void remove(String email) {
        store.remove(email.toLowerCase());
    }
}

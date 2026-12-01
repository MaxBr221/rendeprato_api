package br.com.rendeprato.api.common;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Limitador de taxa thread-safe em memoria por janela fixa com suporte a Clock injetavel para testes.
 */
@Service
public class RateLimitService {

    private final Clock clock;
    private final ConcurrentHashMap<String, CounterWindow> buckets = new ConcurrentHashMap<>();

    @Autowired
    public RateLimitService() {
        this(Clock.systemUTC());
    }

    public RateLimitService(Clock clock) {
        this.clock = clock;
    }

    public RateLimitDecision tryConsume(String key, int maxRequests, int windowSeconds, int maxBuckets) {
        long nowMillis = clock.millis();
        long windowMillis = Math.max(1L, windowSeconds) * 1000L;
        long currentWindowStart = (nowMillis / windowMillis) * windowMillis;
        long windowResetMillis = currentWindowStart + windowMillis;

        if (buckets.size() >= maxBuckets && !buckets.containsKey(key)) {
            evictExpiredBuckets(currentWindowStart);
            if (buckets.size() >= maxBuckets) {
                evictExcessBuckets(maxBuckets);
            }
        }

        CounterWindow updated = buckets.compute(key, (k, existing) -> {
            if (existing == null || existing.windowStartMillis() < currentWindowStart) {
                return new CounterWindow(currentWindowStart, 1);
            }
            int nextCount = Math.min(maxRequests + 1, existing.count() + 1);
            return new CounterWindow(existing.windowStartMillis(), nextCount);
        });

        int count = updated.count();
        if (count <= maxRequests) {
            return new RateLimitDecision(true, maxRequests - count, 0L);
        }

        long remainingMillis = Math.max(1000L, windowResetMillis - nowMillis);
        long retryAfterSeconds = (remainingMillis + 999L) / 1000L;
        return new RateLimitDecision(false, 0, retryAfterSeconds);
    }

    private void evictExpiredBuckets(long currentWindowStart) {
        for (Map.Entry<String, CounterWindow> entry : buckets.entrySet()) {
            if (entry.getValue().windowStartMillis() < currentWindowStart) {
                buckets.remove(entry.getKey(), entry.getValue());
            }
        }
    }

    private void evictExcessBuckets(int maxBuckets) {
        int toRemove = (buckets.size() - maxBuckets) + 1;
        for (String existingKey : buckets.keySet()) {
            if (toRemove <= 0) {
                break;
            }
            if (buckets.remove(existingKey) != null) {
                toRemove--;
            }
        }
    }

    private record CounterWindow(long windowStartMillis, int count) {
    }

    public record RateLimitDecision(boolean allowed, int remaining, long retryAfterSeconds) {
    }
}

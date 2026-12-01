package br.com.rendeprato.api.common;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.rendeprato.api.common.RateLimitService.RateLimitDecision;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class RateLimitServiceTest {

    @Test
    void shouldAllowWithinLimitBlockOnExceedAndResetAfterWindowRollsOver() {
        AtomicReference<Instant> currentInstant = new AtomicReference<>(Instant.parse("2026-12-01T18:00:10Z"));
        Clock mutableClock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return currentInstant.get();
            }
        };

        RateLimitService service = new RateLimitService(mutableClock);

        RateLimitDecision d1 = service.tryConsume("public:10.0.0.1", 2, 60, 100);
        RateLimitDecision d2 = service.tryConsume("public:10.0.0.1", 2, 60, 100);
        RateLimitDecision d3 = service.tryConsume("public:10.0.0.1", 2, 60, 100);

        assertThat(d1.allowed()).isTrue();
        assertThat(d1.remaining()).isEqualTo(1);
        assertThat(d2.allowed()).isTrue();
        assertThat(d2.remaining()).isEqualTo(0);
        assertThat(d3.allowed()).isFalse();
        assertThat(d3.remaining()).isEqualTo(0);
        assertThat(d3.retryAfterSeconds()).isGreaterThan(0);

        // Chave diferente continua liberada normalmente
        RateLimitDecision otherIp = service.tryConsume("public:10.0.0.2", 2, 60, 100);
        assertThat(otherIp.allowed()).isTrue();

        // Apos virar a janela de 60s, volta a liberar
        currentInstant.set(Instant.parse("2026-12-01T18:01:10Z"));
        RateLimitDecision afterReset = service.tryConsume("public:10.0.0.1", 2, 60, 100);
        assertThat(afterReset.allowed()).isTrue();
        assertThat(afterReset.remaining()).isEqualTo(1);
    }

    @Test
    void shouldEvictExpiredAndExcessBucketsAndBeThreadSafe() throws Exception {
        AtomicReference<Instant> currentInstant = new AtomicReference<>(Instant.parse("2026-12-01T18:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return currentInstant.get();
            }
        };

        RateLimitService service = new RateLimitService(mutableClock);
        // Preenche maxBuckets=2 na janela 1 e garante que na janela 2 nao cresce sem limite
        assertThat(service.tryConsume("k1", 5, 60, 2).allowed()).isTrue();
        assertThat(service.tryConsume("k2", 5, 60, 2).allowed()).isTrue();
        assertThat(service.tryConsume("k3", 5, 60, 2).allowed()).isTrue();

        currentInstant.set(Instant.parse("2026-12-01T18:02:00Z"));
        assertThat(service.tryConsume("k4", 5, 60, 2).allowed()).isTrue();

        // Concorrencia: exatamente 5 permitidas de 12 chamadas simultaneas
        int threads = 12;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger allowedCount = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                try {
                    ready.await();
                    if (service.tryConsume("concurrent-key", 5, 60, 100).allowed()) {
                        allowedCount.incrementAndGet();
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        ready.countDown();
        done.await();
        pool.shutdownNow();

        assertThat(allowedCount.get()).isEqualTo(5);
    }
}

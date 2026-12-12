package ua.kpi.comsys.polyglot;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.kpi.comsys.polyglot.java.ConversionRequest;
import ua.kpi.comsys.polyglot.java.JavaRateRepository;
import ua.kpi.comsys.polyglot.java.RateFeePolicy;
import ua.kpi.comsys.polyglot.kotlin.CurrencyRiskProcessor;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(15)
class CurrencyRiskProcessorTest {
    private final List<ConversionRequest> batch = List.of(
            new ConversionRequest("GBP", "UAH", new BigDecimal("10")),
            new ConversionRequest("USD", "EUR", new BigDecimal("100"))
    );

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6})
    void allJavaOverloadsUseCorrectArguments(int overload) {
        var tier = new AtomicReference<String>();
        var repo = new JavaRateRepository() {
            @Override
            public RateFeePolicy getFeePolicy(String clientTier) {
                tier.set(clientTier);
                return super.getFeePolicy(clientTier);
            }

            @Override
            public BigDecimal findExchangeRate(String from, String to) {
                return "USD".equals(from) ? decimal("0.90") : null;
            }
        };
        var fallback = decimal("2");
        try (var service = new CurrencyRiskProcessor(repo)) {
            CompletableFuture<List<BigDecimal>> future = switch (overload) {
                case 1 -> service.convertBatchAsync(batch);
                case 2 -> service.convertBatchAsync(batch, fallback);
                case 3 -> service.convertBatchAsync(batch, fallback, "VIP");
                case 4 -> CurrencyRiskProcessor.convertBatchAsync(service, batch);
                case 5 -> CurrencyRiskProcessor.convertBatchAsync(service, batch, fallback);
                case 6 -> CurrencyRiskProcessor.convertBatchAsync(service, batch, fallback, "VIP");
                default -> throw new AssertionError(overload);
            };
            var expectedMissing = overload == 1 || overload == 4 ? decimal("10.10") : decimal("20.20");
            assertEquals(List.of(expectedMissing, decimal("90.9000")), future.join());
            assertEquals(overload == 3 || overload == 6 ? "VIP" : "STANDARD", tier.get());
        }
    }

    @Test
    void convertsRealRepositoryBatchInInputOrder() {
        var requests = List.of(
                new ConversionRequest("USD", "EUR", decimal("100")),
                new ConversionRequest("GBP", "UAH", decimal("10")),
                new ConversionRequest("EUR", "UAH", decimal("3"))
        );
        try (var service = new CurrencyRiskProcessor(new JavaRateRepository())) {
            assertEquals(List.of(decimal("90.9000"), decimal("10.10"), decimal("136.3500")),
                    service.convertBatchAsync(requests).join());
        }
    }

    @Test
    void emptyBatchDoesNotLookUpRates() {
        var repo = new JavaRateRepository() {
            @Override
            public BigDecimal findExchangeRate(String from, String to) {
                throw new AssertionError("Unexpected lookup");
            }
        };
        try (var service = new CurrencyRiskProcessor(repo)) {
            assertEquals(List.of(), service.convertBatchAsync(List.of()).join());
        }
    }

    @Test
    void appliesFallbackToEveryMissingRate() {
        var repo = new JavaRateRepository() {
            @Override
            public BigDecimal findExchangeRate(String from, String to) {
                return null;
            }
        };
        try (var service = new CurrencyRiskProcessor(repo)) {
            assertEquals(List.of(decimal("25.250"), decimal("252.500")),
                    service.convertBatchAsync(batch, decimal("2.5")).join());
        }
    }

    @Test
    void preservesDecimalPrecisionAndUsesRepositoryFee() {
        var repo = new JavaRateRepository() {
            @Override
            public BigDecimal findExchangeRate(String from, String to) {
                return decimal("0.12345");
            }

            @Override
            public RateFeePolicy getFeePolicy(String clientTier) {
                return new RateFeePolicy(decimal("0.025"), false);
            }
        };
        var requests = List.of(new ConversionRequest("USD", "EUR", decimal("0.1")));
        try (var service = new CurrencyRiskProcessor(repo)) {
            assertEquals(List.of(decimal("0.012653625")), service.convertBatchAsync(requests).join());
        }
    }

    @Test
    void obtainsFeeOncePerBatchAndProcessesEveryRequest() {
        var feeCalls = new AtomicInteger();
        var rateCalls = new AtomicInteger();
        var repo = new JavaRateRepository() {
            @Override
            public RateFeePolicy getFeePolicy(String clientTier) {
                feeCalls.incrementAndGet();
                return super.getFeePolicy(clientTier);
            }

            @Override
            public BigDecimal findExchangeRate(String from, String to) {
                rateCalls.incrementAndGet();
                return BigDecimal.ONE;
            }
        };
        try (var service = new CurrencyRiskProcessor(repo)) {
            var requests = List.of(batch.getFirst(), batch.getFirst(), batch.getLast());
            assertEquals(List.of(decimal("10.10"), decimal("10.10"), decimal("101.00")),
                    service.convertBatchAsync(requests).join());
            assertEquals(1, feeCalls.get());
            assertEquals(3, rateCalls.get());
        }
    }

    @Test
    void overlapsLookupsOnVirtualThreads() throws Exception {
        var started = new CountDownLatch(batch.size());
        var release = new CountDownLatch(1);
        var workers = new ConcurrentLinkedQueue<Thread>();
        var repo = new JavaRateRepository() {
            @Override
            public BigDecimal findExchangeRate(String from, String to) {
                workers.add(Thread.currentThread());
                started.countDown();
                awaitGate(release);
                return BigDecimal.ONE;
            }
        };
        try (var service = new CurrencyRiskProcessor(repo)) {
            var future = service.convertBatchAsync(batch);
            try {
                assertTrue(started.await(5, TimeUnit.SECONDS));
                assertFalse(future.isDone());
                assertEquals(batch.size(), workers.size());
                assertTrue(workers.stream().allMatch(Thread::isVirtual));
                assertEquals((long) batch.size(), workers.stream().distinct().count());
            } finally {
                release.countDown();
            }
            assertEquals(List.of(decimal("10.10"), decimal("101.00")), future.join());
        }
    }

    @Test
    void failedBatchDoesNotCancelOtherActiveBatch() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var repo = new JavaRateRepository() {
            @Override
            public BigDecimal findExchangeRate(String from, String to) {
                if ("GBP".equals(from)) {
                    throw new IllegalStateException("Database unavailable");
                }
                started.countDown();
                awaitGate(release);
                return decimal("0.90");
            }
        };
        try (var service = new CurrencyRiskProcessor(repo)) {
            var healthy = service.convertBatchAsync(List.of(batch.getLast()));
            try {
                assertTrue(started.await(5, TimeUnit.SECONDS));
                var failed = service.convertBatchAsync(List.of(batch.getFirst()));
                var error = assertThrows(ExecutionException.class, () -> failed.get(5, TimeUnit.SECONDS));
                assertInstanceOf(IllegalStateException.class, error.getCause());
                assertEquals("Database unavailable", error.getCause().getMessage());
                assertTrue(failed.isCompletedExceptionally());
                assertFalse(healthy.isDone());
            } finally {
                release.countDown();
            }
            assertEquals(List.of(decimal("90.9000")), healthy.join());
            assertEquals(List.of(), service.convertBatchAsync(List.of()).join());
        }
    }

    @Test
    void propagatesFeePolicyFailureThroughFuture() {
        var repo = new JavaRateRepository() {
            @Override
            public RateFeePolicy getFeePolicy(String clientTier) {
                throw new IllegalArgumentException("Unsupported tier");
            }
        };
        try (var service = new CurrencyRiskProcessor(repo)) {
            var future = service.convertBatchAsync(batch);
            var error = assertThrows(CompletionException.class, future::join);
            assertInstanceOf(IllegalArgumentException.class, error.getCause());
            assertEquals("Unsupported tier", error.getCause().getMessage());
        }
    }

    @Test
    void closedProcessorRejectsNewBatch() {
        var service = new CurrencyRiskProcessor(new JavaRateRepository());
        service.close();
        assertThrows(CancellationException.class, () -> service.convertBatchAsync(batch).join());
    }

    private static void awaitGate(CountDownLatch gate) {
        try {
            if (!gate.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("Gate timed out");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }
}
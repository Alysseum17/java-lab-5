package ua.kpi.comsys.polyglot.java;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import org.jspecify.annotations.Nullable;

public class JavaRateRepository {
    public static final String MODULE_CODE = "FX-RISK-25";

    private final Map<String, Map<String, BigDecimal>> rates = Map.of(
            "USD", Map.of("EUR", new BigDecimal("0.90")),
            "EUR", Map.of("UAH", new BigDecimal("45.00"))
    );

    public @Nullable BigDecimal findExchangeRate(String from, String to) {
        Objects.requireNonNull(from, "Source currency required");
        Objects.requireNonNull(to, "Target currency required");
        try {
            Thread.sleep(ThreadLocalRandom.current().nextInt(150, 251));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Rate lookup interrupted", e);
        }
        return rates.getOrDefault(from, Map.of()).get(to);
    }

    public RateFeePolicy getFeePolicy(String clientTier) {
        return new RateFeePolicy(
                new BigDecimal("0.01"),
                "VIP".equalsIgnoreCase(clientTier)
        );
    }
}

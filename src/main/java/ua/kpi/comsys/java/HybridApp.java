package ua.kpi.comsys.java;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import ua.kpi.comsys.polyglot.java.ConversionRequest;
import ua.kpi.comsys.polyglot.java.JavaRateRepository;
import ua.kpi.comsys.polyglot.kotlin.CurrencyRiskProcessor;
import ua.kpi.comsys.polyglot.kotlin.RepositoryExtensionsKt;

public class HybridApp {
    public static void main(String[] args) {
        System.out.println("=== Java 25 - Kotlin Polyglot Interop Application ===");
        var repo = new JavaRateRepository();
        String badge = RepositoryExtensionsKt.formattedHeader(repo);
        System.out.println("Extension Result: " + badge);

        try (var service = new CurrencyRiskProcessor(repo)) {
            var requests = List.of(
                    new ConversionRequest("USD", "EUR", new BigDecimal("100")),
                    new ConversionRequest("GBP", "UAH", new BigDecimal("10")),
                    new ConversionRequest("EUR", "UAH", new BigDecimal("2"))
            );
            CompletableFuture<List<BigDecimal>> future =
                    CurrencyRiskProcessor.convertBatchAsync(service, requests);
            var result = future.join();
            System.out.println("Processed result; " + result);
        }
    }
}

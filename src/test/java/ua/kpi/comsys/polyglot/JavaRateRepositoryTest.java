package ua.kpi.comsys.polyglot;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.kpi.comsys.polyglot.java.JavaRateRepository;
import ua.kpi.comsys.polyglot.java.RateFeePolicy;

import static org.junit.jupiter.api.Assertions.*;

class JavaRateRepositoryTest {
    private final JavaRateRepository repo = new JavaRateRepository();

    @Test
    void exposesModuleCode() {
        assertEquals("FX-RISK-25", JavaRateRepository.MODULE_CODE);
    }

    @ParameterizedTest
    @CsvSource({"USD, EUR, 0.90", "EUR, UAH, 45.00"})
    void returnsKnownRates(String from, String to, String rate) {
        assertEquals(new BigDecimal(rate), repo.findExchangeRate(from, to));
    }

    @ParameterizedTest
    @CsvSource({"USD, GBP", "GBP, EUR", "EUR, USD", "UAH, EUR"})
    void returnsNullForMissingPairs(String from, String to) {
        assertNull(repo.findExchangeRate(from, to));
    }

    @ParameterizedTest
    @CsvSource({"STANDARD, false", "PREMIUM, false", "VIP, true", "vip, true", "ViP, true"})
    void returnsFeePolicy(String tier, boolean vip) {
        assertEquals(new RateFeePolicy(new BigDecimal("0.01"), vip), repo.getFeePolicy(tier));
    }

    @Test
    void rejectsNullSourceCurrency() {
        assertThrows(NullPointerException.class, () -> repo.findExchangeRate(null, "EUR"));
    }

    @Test
    void rejectsNullTargetCurrency() {
        assertThrows(NullPointerException.class, () -> repo.findExchangeRate("USD", null));
    }

    @Test
    void interruptionPreservesFlagAndCause() {
        Thread.currentThread().interrupt();
        try {
            var error = assertThrows(IllegalStateException.class,
                    () -> repo.findExchangeRate("USD", "EUR"));
            assertInstanceOf(InterruptedException.class, error.getCause());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }
}
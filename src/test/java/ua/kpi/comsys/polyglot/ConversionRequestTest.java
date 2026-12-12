package ua.kpi.comsys.polyglot;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import ua.kpi.comsys.polyglot.java.ConversionRequest;
import ua.kpi.comsys.polyglot.java.RateFeePolicy;

import static org.junit.jupiter.api.Assertions.*;

class ConversionRequestTest {
    @ParameterizedTest
    @ValueSource(strings = {"1", "0.0001", "12345678901234567890.12345"})
    void preservesValidRequest(String amount) {
        var value = new BigDecimal(amount);
        var request = new ConversionRequest("USD", "EUR", value);
        assertEquals("USD", request.sourceCurrency());
        assertEquals("EUR", request.targetCurrency());
        assertEquals(value, request.amount());
    }

    @Test
    void rejectsNullSourceCurrency() {
        assertThrows(NullPointerException.class,
                () -> new ConversionRequest(null, "EUR", BigDecimal.ONE));
    }

    @Test
    void rejectsNullTargetCurrency() {
        assertThrows(NullPointerException.class,
                () -> new ConversionRequest("USD", null, BigDecimal.ONE));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "0.00", "-0.01"})
    void rejectsInvalidAmount(String amount) {
        var value = amount == null ? null : new BigDecimal(amount);
        assertThrows(IllegalArgumentException.class,
                () -> new ConversionRequest("USD", "EUR", value));
    }

    @Test
    void preservesFeePolicyComponents() {
        var fee = new BigDecimal("0.01");
        var policy = new RateFeePolicy(fee, true);
        assertEquals(fee, policy.feePercent());
        assertTrue(policy.isVip());
    }

    @Test
    void rejectsNullFee() {
        assertThrows(NullPointerException.class, () -> new RateFeePolicy(null, false));
    }
}
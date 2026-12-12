package ua.kpi.comsys.polyglot

import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import ua.kpi.comsys.polyglot.java.ConversionRequest
import ua.kpi.comsys.polyglot.java.JavaRateRepository
import ua.kpi.comsys.polyglot.java.RateFeePolicy
import ua.kpi.comsys.polyglot.kotlin.CurrencyRiskProcessor

class KotlinInteropTest {
    @Test
    fun suspendFunctionUsesDefaultClientTier() {
        val repository = object : JavaRateRepository() {
            var tier: String? = null

            override fun getFeePolicy(clientTier: String): RateFeePolicy {
                tier = clientTier
                return super.getFeePolicy(clientTier)
            }
        }

        CurrencyRiskProcessor(repository).use { processor ->
            val requests = listOf(
                ConversionRequest("USD", "EUR", BigDecimal("100")),
                ConversionRequest("GBP", "UAH", BigDecimal("10"))
            )

            val result = runBlocking {
                processor.processBatchConversions(
                    requests,
                    BigDecimal.ONE
                )
            }

            assertEquals(
                listOf(BigDecimal("90.9000"), BigDecimal("10.10")),
                result
            )
            assertEquals("STANDARD", repository.tier)
        }
    }
}
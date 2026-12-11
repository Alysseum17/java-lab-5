package ua.kpi.comsys.polyglot.kotlin

import java.math.BigDecimal
import java.util.concurrent.Executors
import kotlinx.coroutines.*
import ua.kpi.comsys.polyglot.java.ConversionRequest
import ua.kpi.comsys.polyglot.java.JavaRateRepository

class CurrencyRiskProcessor(
    private val repository: JavaRateRepository
) : AutoCloseable {
    private val LoomDispatcher = Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()

    suspend fun processBatchConversions(
        requests: List<ConversionRequest>,
        fallbackRate: BigDecimal,
        clientTier: String = "STANDARD"
    ): List<BigDecimal> = coroutineScope {
        val feePolicy = repository.getFeePolicy(clientTier)
        val feeMultiplier = BigDecimal.ONE.add(feePolicy.feePercent())
        requests.map { req ->
            async(LoomDispatcher) {
                val rate: BigDecimal = repository.findExchangeRate(req.sourceCurrency(), req.targetCurrency())
                    ?: fallbackRate
                val baseAmount = req.amount().multiply(rate)
                baseAmount.multiply(feeMultiplier)
            }
        }.awaitAll()
    }

    override fun close() {
        LoomDispatcher.close()
    }
}

package ua.kpi.comsys.polyglot.kotlin

import java.math.BigDecimal
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import kotlinx.coroutines.*
import kotlinx.coroutines.future.future
import ua.kpi.comsys.polyglot.java.ConversionRequest
import ua.kpi.comsys.polyglot.java.JavaRateRepository

class CurrencyRiskProcessor(
    private val repository: JavaRateRepository
) : AutoCloseable {
    private val LoomDispatcher = Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + LoomDispatcher)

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

    @JvmOverloads
    @Throws(IllegalArgumentException::class)
    fun convertBatchAsync(
        requests: List<ConversionRequest>,
        fallbackRate: BigDecimal = BigDecimal.ONE,
        clientTier: String = "STANDARD"
    ): CompletableFuture<List<BigDecimal>> = scope.future {
        processBatchConversions(requests, fallbackRate, clientTier)
    }

    companion object {
        @JvmStatic
        @JvmOverloads
        @JvmName("convertBatchAsync")
        @Throws(IllegalArgumentException::class)
        fun convertWithProcessor(
            processor: CurrencyRiskProcessor,
            requests: List<ConversionRequest>,
            fallbackRate: BigDecimal = BigDecimal.ONE,
            clientTier: String = "STANDARD"
        ): CompletableFuture<List<BigDecimal>> =
            processor.convertBatchAsync(requests, fallbackRate, clientTier)
    }

    override fun close() {
        scope.cancel()
        LoomDispatcher.close()
    }
}

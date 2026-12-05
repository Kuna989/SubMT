package pl.submt.domain.repository

import pl.submt.domain.model.ExchangeRateTable
import java.math.BigDecimal

interface ExchangeRateRepository {
    suspend fun latestTable(): ExchangeRateTable

    suspend fun ratesInPln(): Map<String, BigDecimal> = latestTable().ratesInPln
}

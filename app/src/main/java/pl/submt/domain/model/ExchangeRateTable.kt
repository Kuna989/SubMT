package pl.submt.domain.model

import java.math.BigDecimal
import java.time.LocalDate

enum class RateRefreshError { CONNECTION, TIMEOUT, HTTP, INVALID_RESPONSE }

data class ExchangeRateTable(
    val ratesInPln: Map<String, BigDecimal>,
    val effectiveDate: LocalDate,
    val refreshError: RateRefreshError? = null,
)

/** Przy braku zapisanej tabeli nie da się wiarygodnie przeliczyć kwoty. */
class RatesUnavailableException(val reason: RateRefreshError, cause: Exception) :
    Exception("NBP rates unavailable: $reason", cause)

package pl.submt.data.repository

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pl.submt.data.local.dao.ExchangeRateDao
import pl.submt.data.local.entity.ExchangeRateEntity
import pl.submt.data.remote.NbpApi
import pl.submt.domain.model.ExchangeRateTable
import pl.submt.domain.model.RateRefreshError
import pl.submt.domain.model.RatesUnavailableException
import pl.submt.domain.repository.ExchangeRateRepository
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NbpExchangeRateRepository @Inject constructor(
    private val api: NbpApi,
    private val dao: ExchangeRateDao,
    private val clock: Clock,
) : ExchangeRateRepository {
    private val refreshLock = Mutex()

    override suspend fun latestTable(): ExchangeRateTable = refreshLock.withLock {
        val cachedRates = dao.latest()
        val now = clock.millis()
        val fetchedAt = cachedRates.firstOrNull()?.fetchedAtMillis
        if (fetchedAt != null && now - fetchedAt in 0 until CACHE_LIFETIME_MS) {
            return@withLock cachedRates.toTable()
        }

        val downloadedRates = try {
            downloadRates(now)
        } catch (failure: Exception) {
            currentCoroutineContext().ensureActive()
            val reason = when (failure) {
                is SocketTimeoutException -> RateRefreshError.TIMEOUT
                is HttpException -> RateRefreshError.HTTP
                is IOException -> RateRefreshError.CONNECTION
                is IllegalArgumentException, is DateTimeParseException -> RateRefreshError.INVALID_RESPONSE
                else -> throw failure
            }
            if (cachedRates.isEmpty()) throw RatesUnavailableException(reason, failure)
            // Zachowujemy datę publikacji i czas pobrania poprzedniej tabeli.
            return@withLock cachedRates.toTable(reason)
        }

        dao.replace(downloadedRates)
        downloadedRates.toTable()
    }

    private suspend fun downloadRates(fetchedAt: Long): List<ExchangeRateEntity> {
        val table = requireNotNull(api.latestTable().singleOrNull()) { "Expected one NBP table" }
        val publicationDate = LocalDate.parse(table.effectiveDate).toString()
        require(table.rates.isNotEmpty())
        val currencyCodes = mutableSetOf<String>()
        return table.rates.map { rate ->
            require(rate.code.matches(CURRENCY_CODE) && currencyCodes.add(rate.code))
            val plnPerUnit = rate.mid.content.toBigDecimal()
            require(plnPerUnit.signum() > 0)
            ExchangeRateEntity(rate.code, plnPerUnit.toPlainString(), publicationDate, fetchedAt)
        }
    }

    private fun List<ExchangeRateEntity>.toTable(error: RateRefreshError? = null) =
        ExchangeRateTable(
            ratesInPln = associate { it.code to it.plnPerUnit.toBigDecimal() },
            effectiveDate = LocalDate.parse(first().effectiveDate),
            refreshError = error,
        )

    private companion object {
        val CACHE_LIFETIME_MS = Duration.ofHours(1).toMillis()
        val CURRENCY_CODE = Regex("[A-Z]{3}")
    }
}

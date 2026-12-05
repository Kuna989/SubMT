package pl.submt.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import pl.submt.data.local.SubMtDatabase
import pl.submt.data.local.entity.ExchangeRateEntity
import pl.submt.data.remote.NbpApi
import pl.submt.data.remote.NbpRate
import pl.submt.data.remote.NbpTable
import pl.submt.domain.model.Money
import pl.submt.domain.model.RateRefreshError
import pl.submt.domain.model.RatesUnavailableException
import pl.submt.domain.usecase.ConvertMoneyUseCase
import retrofit2.HttpException
import retrofit2.Response
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class NbpExchangeRateRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.inMemoryDatabaseBuilder(context, SubMtDatabase::class.java).build()
    private val dao = database.exchangeRateDao()
    private val clock = Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC)
    private val previousRate = ExchangeRateEntity("USD", "3.75", "2026-12-03", clock.millis() - 3_600_000)
    private val currentTable = NbpTable("2026-12-04", listOf(NbpRate("USD", JsonPrimitive(4))))
    private val failures = listOf(
        UnknownHostException() to RateRefreshError.CONNECTION,
        SocketTimeoutException() to RateRefreshError.TIMEOUT,
        HttpException(Response.error<Unit>(503, "".toResponseBody())) to RateRefreshError.HTTP,
    )

    private fun repository(fetch: suspend () -> List<NbpTable>) =
        NbpExchangeRateRepository(object : NbpApi {
            override suspend fun latestTable() = fetch()
        }, dao, clock)

    @After
    fun closeDatabase() = database.close()

    @Test
    fun expiredRatesRemainUsableForEachNetworkFailure() = runTest {
        dao.replace(listOf(previousRate))
        for ((failure, reason) in failures) {
            val repository = repository { throw failure }
            val table = repository.latestTable()
            assertEquals(reason, table.refreshError)
            assertEquals(LocalDate.parse(previousRate.effectiveDate), table.effectiveDate)
            assertEquals(Money(750, "PLN"), ConvertMoneyUseCase(repository)(Money(200, "USD"), "PLN"))
            assertEquals(listOf(previousRate), dao.latest())
        }
    }

    @Test
    fun emptyCacheReportsReasonAndRecoversOnRetry() = runTest {
        for ((failure, reason) in failures) {
            val error = runCatching { repository { throw failure }.latestTable() }.exceptionOrNull()
            assertEquals(reason, (error as RatesUnavailableException).reason)
            assertSame(failure, error.cause)
        }
        val recovered = repository { listOf(currentTable) }.latestTable()
        assertNull(recovered.refreshError)
        assertEquals("4".toBigDecimal(), recovered.ratesInPln["USD"])
        assertEquals(recovered, repository { error("Unexpected network request") }.latestTable())
    }

    @Test
    fun retryReplacesExpiredTableOnlyAfterSuccessfulDownload() = runTest {
        dao.replace(listOf(previousRate))
        var attempts = 0
        val repository = repository {
            if (++attempts == 1) throw SocketTimeoutException()
            listOf(currentTable)
        }
        assertEquals(RateRefreshError.TIMEOUT, repository.latestTable().refreshError)
        assertNull(repository.latestTable().refreshError)
        assertEquals(clock.millis(), dao.latest().single().fetchedAtMillis)
        assertEquals(Money(800, "PLN"), ConvertMoneyUseCase(repository)(Money(200, "USD"), "PLN"))
        assertEquals(2, attempts)
    }

    @Test
    fun invalidTableDoesNotReplacePreviousRates() = runTest {
        dao.replace(listOf(previousRate))
        val repository = repository { listOf(currentTable.copy(rates = emptyList())) }
        assertEquals(RateRefreshError.INVALID_RESPONSE, repository.latestTable().refreshError)
        assertEquals(listOf(previousRate), dao.latest())
    }

    @Test
    fun cancellationIsPropagatedEvenWhenRatesAreCached() = runTest {
        dao.replace(listOf(previousRate))
        val cancellation = CancellationException("Test")
        val error = runCatching { repository { throw cancellation }.latestTable() }.exceptionOrNull()
        assertSame(cancellation, error)
    }
}

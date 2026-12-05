package pl.submt.testing

import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import pl.submt.data.settings.AppSettings
import pl.submt.data.settings.SettingsRepository
import pl.submt.domain.model.ExchangeRateTable
import pl.submt.domain.model.RateRefreshError
import pl.submt.domain.model.RatesUnavailableException
import pl.submt.domain.repository.DocumentWriter
import pl.submt.domain.repository.ExchangeRateRepository
import java.io.IOException

/** Exchange rates without network: returns [table], or fails like NBP being offline. */
class FakeExchangeRateRepository(
    var table: ExchangeRateTable? = ExchangeRateTable(
        ratesInPln = mapOf("EUR" to "4.25".toBigDecimal(), "USD" to "4.00".toBigDecimal()),
        effectiveDate = TODAY,
    ),
) : ExchangeRateRepository {
    override suspend fun latestTable(): ExchangeRateTable =
        table ?: throw RatesUnavailableException(RateRefreshError.CONNECTION, IOException("offline"))
}

/** Records what would be written to the file chosen by the user. */
class FakeDocumentWriter : DocumentWriter {
    val written = mutableMapOf<String, String>()
    var failWith: Exception? = null

    override suspend fun writeText(destination: String, text: String) {
        failWith?.let { throw it }
        written[destination] = text
    }
}

/** SettingsRepository backed by a flow the test controls. */
fun fakeSettings(settings: Flow<AppSettings> = MutableStateFlow(AppSettings())): SettingsRepository =
    mockk<SettingsRepository>().also { every { it.settings } returns settings }

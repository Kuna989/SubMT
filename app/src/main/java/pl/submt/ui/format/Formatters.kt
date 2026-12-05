package pl.submt.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import pl.submt.domain.model.Money
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale

/** Formats money and dates using the device language (e.g. "43,00 zł" in Polish, "PLN 43.00" in English). */
class UiFormatter(private val locale: Locale) {

    private val dateFormat: DateTimeFormatter =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)

    fun money(money: Money): String {
        val format = NumberFormat.getCurrencyInstance(locale).apply {
            runCatching { currency = Currency.getInstance(money.currencyCode) }
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        return format.format(BigDecimal.valueOf(money.amountMinor, 2))
    }

    fun date(date: LocalDate): String = dateFormat.format(date)
}

@Composable
fun rememberUiFormatter(): UiFormatter {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { UiFormatter(locale) }
}

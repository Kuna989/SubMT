package pl.submt.domain.usecase

import pl.submt.domain.model.Money
import pl.submt.domain.repository.ExchangeRateRepository
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject

class ConvertMoneyUseCase @Inject constructor(private val repository: ExchangeRateRepository) {
    suspend operator fun invoke(amount: Money, baseCurrency: String): Money =
        if (amount.currencyCode == baseCurrency) amount
        else amount.convertTo(baseCurrency, repository.ratesInPln())
}

class MissingExchangeRate(val currencyCode: String) : IllegalArgumentException(currencyCode)

internal fun Money.convertTo(baseCurrency: String, ratesInPln: Map<String, BigDecimal>): Money {
    if (currencyCode == baseCurrency) return this
    fun rate(code: String): BigDecimal =
        if (code == "PLN") BigDecimal.ONE else ratesInPln[code] ?: throw MissingExchangeRate(code)

    // Zaokrąglamy dopiero końcowy wynik przeliczenia na setne części waluty.
    val converted = amountMinor.toBigDecimal()
        .multiply(rate(currencyCode))
        .divide(rate(baseCurrency), 0, RoundingMode.HALF_UP)
    return Money(converted.longValueExact(), baseCurrency)
}

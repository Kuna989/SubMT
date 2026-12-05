package pl.submt.domain.usecase

import pl.submt.domain.model.ExchangeRateTable
import pl.submt.domain.model.Money
import pl.submt.domain.model.Subscription
import pl.submt.domain.model.SubscriptionCategory
import pl.submt.domain.repository.ExchangeRateRepository
import javax.inject.Inject

data class CategoryCosts(val category: SubscriptionCategory, val monthly: Money, val yearly: Money)

data class SubscriptionStatistics(
    val monthly: Money,
    val yearly: Money,
    val categories: List<CategoryCosts>,
    val rateTable: ExchangeRateTable?,
)

class CalculateStatisticsUseCase @Inject constructor(private val repository: ExchangeRateRepository) {
    suspend operator fun invoke(subscriptions: List<Subscription>, baseCurrency: String): SubscriptionStatistics {
        val active = subscriptions.filter { it.isActive }
        // Jedna publikacja NBP dla całego zestawienia, także przy pracy z pamięci podręcznej.
        val table = if (active.any { it.price.currencyCode != baseCurrency }) repository.latestTable() else null
        val rates = table?.ratesInPln.orEmpty()
        val categories = active.groupBy { it.category }.map { (category, subscriptionsInCategory) ->
            val monthly = subscriptionsInCategory.sumOf { it.monthlyCost.convertTo(baseCurrency, rates).amountMinor }
            val yearly = subscriptionsInCategory.sumOf { it.yearlyCost.convertTo(baseCurrency, rates).amountMinor }
            CategoryCosts(category, Money(monthly, baseCurrency), Money(yearly, baseCurrency))
        }.sortedWith(compareByDescending<CategoryCosts> { it.monthly.amountMinor }.thenBy { it.category })

        return SubscriptionStatistics(
            monthly = Money(categories.sumOf { it.monthly.amountMinor }, baseCurrency),
            yearly = Money(categories.sumOf { it.yearly.amountMinor }, baseCurrency),
            categories = categories,
            rateTable = table,
        )
    }
}

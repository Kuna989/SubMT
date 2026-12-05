package pl.submt.ui.format

import androidx.annotation.StringRes
import pl.submt.R
import pl.submt.domain.model.BillingCycle
import pl.submt.domain.model.DataError
import pl.submt.domain.model.RateRefreshError
import pl.submt.domain.model.SubscriptionCategory
import pl.submt.domain.validation.SubscriptionValidator
import pl.submt.domain.validation.ValidationError

/** String resources for domain enums. Category names are shared with the statistics screen. */

@StringRes
fun SubscriptionCategory.labelRes(): Int = when (this) {
    SubscriptionCategory.STREAMING -> R.string.stats_streaming
    SubscriptionCategory.MUSIC -> R.string.stats_music
    SubscriptionCategory.SOFTWARE -> R.string.stats_software
    SubscriptionCategory.GAMING -> R.string.stats_gaming
    SubscriptionCategory.CLOUD -> R.string.stats_cloud
    SubscriptionCategory.NEWS -> R.string.stats_news
    SubscriptionCategory.FITNESS -> R.string.stats_fitness
    SubscriptionCategory.EDUCATION -> R.string.stats_education
    SubscriptionCategory.OTHER -> R.string.stats_other
}

@StringRes
fun BillingCycle.labelRes(): Int = when (this) {
    BillingCycle.WEEKLY -> R.string.cycle_weekly
    BillingCycle.MONTHLY -> R.string.cycle_monthly
    BillingCycle.QUARTERLY -> R.string.cycle_quarterly
    BillingCycle.YEARLY -> R.string.cycle_yearly
}

/** "%1$s / month" style string for a price shown next to its billing cycle. */
@StringRes
fun BillingCycle.pricePerCycleRes(): Int = when (this) {
    BillingCycle.WEEKLY -> R.string.price_per_week
    BillingCycle.MONTHLY -> R.string.price_per_month
    BillingCycle.QUARTERLY -> R.string.price_per_quarter
    BillingCycle.YEARLY -> R.string.price_per_year
}

@StringRes
fun DataError.messageRes(): Int = when (this) {
    DataError.NOT_FOUND -> R.string.error_not_found
    DataError.DATABASE -> R.string.error_database
    DataError.FILE_WRITE -> R.string.error_file_write
}

@StringRes
fun RateRefreshError.rateErrorRes(): Int = when (this) {
    RateRefreshError.CONNECTION -> R.string.rates_connection
    RateRefreshError.TIMEOUT -> R.string.rates_timeout
    RateRefreshError.HTTP -> R.string.rates_http
    RateRefreshError.INVALID_RESPONSE -> R.string.rates_invalid
}

/** Message shown under a form field. Some messages take the limit as an argument. */
data class ErrorText(@StringRes val res: Int, val args: List<Any> = emptyList())

fun ValidationError.toErrorText(): ErrorText = when (this) {
    ValidationError.REQUIRED -> ErrorText(R.string.validation_required)
    ValidationError.INVALID_NUMBER -> ErrorText(R.string.validation_invalid_number)
    ValidationError.TOO_LONG -> ErrorText(R.string.validation_too_long)
    ValidationError.NOT_POSITIVE -> ErrorText(R.string.validation_not_positive)
    ValidationError.TOO_LARGE -> ErrorText(R.string.validation_too_large)
    ValidationError.INVALID_CURRENCY -> ErrorText(R.string.validation_invalid_currency)
    ValidationError.TOO_FAR_IN_PAST -> ErrorText(R.string.validation_date_too_early)
    ValidationError.TOO_FAR_IN_FUTURE -> ErrorText(R.string.validation_date_too_late)
    ValidationError.OUT_OF_RANGE -> ErrorText(
        R.string.validation_out_of_range,
        listOf(SubscriptionValidator.REMINDER_DAYS_RANGE.first, SubscriptionValidator.REMINDER_DAYS_RANGE.last),
    )
}

package pl.submt.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "exchange_rates")
data class ExchangeRateEntity(
    @PrimaryKey val code: String,
    val plnPerUnit: String,
    val effectiveDate: String,
    val fetchedAtMillis: Long,
)

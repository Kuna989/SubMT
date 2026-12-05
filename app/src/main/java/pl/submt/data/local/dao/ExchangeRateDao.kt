package pl.submt.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import pl.submt.data.local.entity.ExchangeRateEntity

@Dao
abstract class ExchangeRateDao {
    @Query("SELECT * FROM exchange_rates")
    abstract suspend fun latest(): List<ExchangeRateEntity>

    @Query("DELETE FROM exchange_rates")
    protected abstract suspend fun clear()

    @Insert
    protected abstract suspend fun insert(rates: List<ExchangeRateEntity>)

    @Transaction
    open suspend fun replace(rates: List<ExchangeRateEntity>) {
        clear()
        insert(rates)
    }
}

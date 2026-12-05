package pl.submt.testing.di

import android.content.Context
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import pl.submt.data.local.SubMtDatabase
import pl.submt.data.local.dao.SubscriptionDao
import pl.submt.di.DatabaseModule
import pl.submt.di.DefaultDispatcher
import pl.submt.di.DispatchersModule
import pl.submt.di.ExchangeRateModule
import pl.submt.di.IoDispatcher
import pl.submt.di.TimeModule
import pl.submt.domain.repository.ExchangeRateRepository
import pl.submt.testing.FIXED_CLOCK
import pl.submt.testing.FakeExchangeRateRepository
import java.time.Clock
import javax.inject.Singleton

/** Fresh in-memory database for every test; queries run synchronously so Compose tests can wait for them. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DatabaseModule::class])
object TestDatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SubMtDatabase =
        Room.inMemoryDatabaseBuilder(context, SubMtDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()

    @Provides
    fun provideSubscriptionDao(database: SubMtDatabase): SubscriptionDao = database.subscriptionDao()
}

/** "Today" is always 21 Nov 2026 in UI tests. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [TimeModule::class])
object TestTimeModule {
    @Provides
    fun provideClock(): Clock = FIXED_CLOCK
}

/** Work runs on the main looper, which Compose tests wait for. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DispatchersModule::class])
object TestDispatchersModule {
    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.Main

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Main
}

/** No network in tests: fixed NBP rates. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [ExchangeRateModule::class])
abstract class TestExchangeRateModule {
    @Binds
    abstract fun bindRepository(repository: InjectableFakeExchangeRateRepository): ExchangeRateRepository
}

class InjectableFakeExchangeRateRepository @javax.inject.Inject constructor() :
    ExchangeRateRepository by FakeExchangeRateRepository()

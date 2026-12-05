package pl.submt.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import pl.submt.data.local.SubMtDatabase
import pl.submt.data.remote.NbpApi
import pl.submt.data.repository.NbpExchangeRateRepository
import pl.submt.domain.repository.ExchangeRateRepository
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ExchangeRateModule {
    @Binds
    abstract fun bindRepository(repository: NbpExchangeRateRepository): ExchangeRateRepository

    companion object {
        @Provides
        fun provideExchangeRateDao(db: SubMtDatabase) = db.exchangeRateDao()

        @Provides
        @Singleton
        fun provideNbpApi(): NbpApi {
            val json = Json { ignoreUnknownKeys = true }
            return Retrofit.Builder()
                .baseUrl("https://api.nbp.pl/api/")
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(NbpApi::class.java)
        }
    }
}

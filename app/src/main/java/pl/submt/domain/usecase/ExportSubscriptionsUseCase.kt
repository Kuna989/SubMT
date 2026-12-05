package pl.submt.domain.usecase

import kotlinx.coroutines.CancellationException
import pl.submt.domain.export.SubscriptionCsv
import pl.submt.domain.model.DataError
import pl.submt.domain.model.DataResult
import pl.submt.domain.repository.DocumentWriter
import pl.submt.domain.repository.SubscriptionRepository
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/**
 * Exports all subscriptions to a CSV document at [invoke]'s destination.
 * @return number of exported subscriptions, [DataError.DATABASE] when reading failed or
 * [DataError.FILE_WRITE] when the file could not be written.
 */
class ExportSubscriptionsUseCase @Inject constructor(
    private val repository: SubscriptionRepository,
    private val writer: DocumentWriter,
    private val clock: Clock,
) {
    suspend operator fun invoke(destination: String): DataResult<Int> {
        val subscriptions = try {
            repository.getSubscriptions()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return DataResult.Error(DataError.DATABASE)
        }

        val csv = SubscriptionCsv.build(subscriptions, LocalDate.now(clock))

        return try {
            writer.writeText(destination, csv)
            DataResult.Success(subscriptions.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DataResult.Error(DataError.FILE_WRITE)
        }
    }
}

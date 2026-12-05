package pl.submt.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.submt.domain.model.DataError
import pl.submt.domain.model.DataResult
import pl.submt.testing.FIXED_CLOCK
import pl.submt.testing.FakeDocumentWriter
import pl.submt.testing.FakeSubscriptionRepository
import pl.submt.testing.subscription
import java.io.IOException

class ExportSubscriptionsUseCaseTest {

    private val repository = FakeSubscriptionRepository(
        listOf(subscription(id = 1, name = "Netflix"), subscription(id = 2, name = "Spotify")),
    )
    private val writer = FakeDocumentWriter()
    private val export = ExportSubscriptionsUseCase(repository, writer, FIXED_CLOCK)

    @Test
    fun writesCsvToDestination_andReturnsCount() = runTest {
        val result = export("content://downloads/submt.csv")

        assertEquals(DataResult.Success(2), result)
        val csv = writer.written.getValue("content://downloads/submt.csv")
        assertTrue(csv.contains("Netflix"))
        assertTrue(csv.contains("Spotify"))
    }

    @Test
    fun fileWriteFailure_returnsFileWriteError() = runTest {
        writer.failWith = IOException("No space left on device")

        assertEquals(DataResult.Error(DataError.FILE_WRITE), export("content://x"))
    }

    @Test
    fun revokedPermission_returnsFileWriteError() = runTest {
        writer.failWith = SecurityException("Permission denial")

        assertEquals(DataResult.Error(DataError.FILE_WRITE), export("content://x"))
    }

    @Test
    fun databaseFailure_returnsDatabaseError_andWritesNothing() = runTest {
        val failingRepository = object : pl.submt.domain.repository.SubscriptionRepository by repository {
            override suspend fun getSubscriptions() = throw IllegalStateException("database closed")
        }

        val result = ExportSubscriptionsUseCase(failingRepository, writer, FIXED_CLOCK)("content://x")

        assertEquals(DataResult.Error(DataError.DATABASE), result)
        assertTrue(writer.written.isEmpty())
    }
}

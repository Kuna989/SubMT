package pl.submt.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SettingsRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    private suspend fun withStore(block: suspend (SettingsRepository) -> Unit) {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = File(folder.root, "settings.preferences_pb")
        try {
            block(SettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { file }))
        } finally {
            scope.coroutineContext.job.cancelAndJoin()
        }
    }

    @Test
    fun restoresFourPreferencesAfterReopeningFile() = runTest {
        withStore { repository ->
            assertEquals(AppSettings(), repository.settings.first())
            coroutineScope {
                launch { repository.setCurrency("EUR") }
                launch { repository.setReminderDays(0) }
                launch { repository.setTheme(AppTheme.DARK) }
                launch { repository.setLockRequested(true) }
            }
        }
        withStore { repository ->
            assertEquals(AppSettings("EUR", 0, AppTheme.DARK, true), repository.settings.first())
            repository.setReminderDays(30)
            assertEquals(30, repository.settings.first().defaultReminderDays)
        }
    }

    @Test
    fun invalidChangesPreserveExistingPreferences() = runTest {
        withStore { repository ->
            assertTrue(runCatching { repository.setReminderDays(31) }.exceptionOrNull() is IllegalArgumentException)
            assertTrue(runCatching { repository.setCurrency("XXX") }.exceptionOrNull() is IllegalArgumentException)
            assertEquals(AppSettings(), repository.settings.first())
        }
    }
}

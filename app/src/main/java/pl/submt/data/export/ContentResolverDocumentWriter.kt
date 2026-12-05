package pl.submt.data.export

import android.content.Context
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import pl.submt.di.IoDispatcher
import pl.submt.domain.repository.DocumentWriter
import java.io.IOException
import javax.inject.Inject

/**
 * Writes to a document the user picked with the system file picker (ACTION_CREATE_DOCUMENT).
 * No storage permission is needed: the picker grants access to this one file only.
 */
class ContentResolverDocumentWriter @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : DocumentWriter {

    override suspend fun writeText(destination: String, text: String) = withContext(ioDispatcher) {
        // "wt" truncates the file, so re-exporting to the same document does not leave old rows behind.
        val stream = context.contentResolver.openOutputStream(destination.toUri(), "wt")
            ?: throw IOException("Cannot open $destination")
        stream.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
    }
}

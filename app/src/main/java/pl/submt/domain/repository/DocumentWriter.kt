package pl.submt.domain.repository

/**
 * Writes text to a document chosen by the user (Storage Access Framework on Android).
 * The domain layer only knows the destination as an opaque string (a content URI).
 */
interface DocumentWriter {

    /** @throws java.io.IOException or SecurityException when the document cannot be written. */
    suspend fun writeText(destination: String, text: String)
}

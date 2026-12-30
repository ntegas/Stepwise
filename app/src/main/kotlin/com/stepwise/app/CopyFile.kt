package com.stepwise.app

import android.content.ContentResolver
import android.net.Uri
import com.stepwise.domain.Backup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import kotlin.time.Clock

/** Writes and reads the person's copy. The place is chosen in the phone's own window, so no permission is needed. */
class CopyFile(
    private val model: AppModel,
    private val resolver: ContentResolver,
) {
    suspend fun save(place: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val data = model.data.value ?: return@withContext false
            guarded {
                val out = resolver.openOutputStream(place, "wt") ?: return@guarded false
                out.use { it.write(Backup.write(data, Clock.System.now()).encodeToByteArray()) }
                true
            } ?: false
        }

    /** Null when the file can't be read or was not made by Stepwise. */
    suspend fun read(place: Uri): Backup.File? =
        withContext(Dispatchers.IO) {
            guarded { resolver.openInputStream(place)?.use(::textOf)?.let(Backup::read) }
        }

    /** A file from outside can be anything, so it is not read past the size a copy could ever have. */
    private fun textOf(input: InputStream): String? =
        input
            .readNBytesCompat(MAX_BYTES + 1)
            .takeIf {
                it.size <=
                    MAX_BYTES
            }?.decodeToString()

    private fun InputStream.readNBytesCompat(most: Int): ByteArray {
        val all = java.io.ByteArrayOutputStream()
        val part = ByteArray(PART)
        while (all.size() < most) {
            val count = read(part)
            if (count < 0) break
            all.write(part, 0, count)
        }
        return all.toByteArray()
    }

    private inline fun <T> guarded(work: () -> T): T? =
        try {
            work()
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private companion object {
        const val MAX_BYTES = 64 * 1024 * 1024
        const val PART = 64 * 1024
    }
}

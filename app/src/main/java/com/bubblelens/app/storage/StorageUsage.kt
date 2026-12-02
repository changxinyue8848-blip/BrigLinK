package com.bubblelens.app.storage

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

object StorageUsage {
    suspend fun appDataBytes(context: Context): Long = withContext(Dispatchers.IO) {
        val roots = listOf(
            File(context.applicationInfo.dataDir, "files"),
            context.noBackupFilesDir,
        )
        roots.asSequence()
            .filter { it.exists() }
            .flatMap { it.walkTopDown() }
            .filter { it.isFile }
            .sumOf { it.length().coerceAtLeast(0) }
    }

    fun format(bytes: Long): String {
        if (bytes <= 0) return "0 MB"
        val mib = bytes / (1024.0 * 1024.0)
        return String.format(Locale.ROOT, "%.1f MB", mib)
    }
}

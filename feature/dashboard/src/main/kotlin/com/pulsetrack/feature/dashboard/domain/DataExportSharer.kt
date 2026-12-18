package com.pulsetrack.feature.dashboard.domain

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ExportShareResult {
    data class Shared(
        val fileName: String,
        val byteCount: Int,
        val trimmedPrivacyPoints: Int = 0,
    ) : ExportShareResult

    data class SavedWithoutShareTarget(
        val fileName: String,
        val filePath: String,
        val trimmedPrivacyPoints: Int = 0,
    ) : ExportShareResult

    data class Failure(
        val message: String,
    ) : ExportShareResult
}

interface DataExportSharer {
    fun shareTextFile(
        fileName: String,
        mimeType: String,
        content: String,
        chooserTitle: String,
        trimmedPrivacyPoints: Int = 0,
    ): ExportShareResult
}

@Singleton
class AndroidDataExportSharer @Inject constructor(
    @ApplicationContext private val context: Context,
) : DataExportSharer {

    override fun shareTextFile(
        fileName: String,
        mimeType: String,
        content: String,
        chooserTitle: String,
        trimmedPrivacyPoints: Int,
    ): ExportShareResult {
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val exportsDir = File(context.cacheDir, EXPORTS_SUBDIR)
        if (!exportsDir.exists() && !exportsDir.mkdirs()) {
            return ExportShareResult.Failure("Unable to create export directory.")
        }

        val exportFile = File(exportsDir, safeName)
        return try {
            val bytes = content.toByteArray(Charsets.UTF_8)
            exportFile.writeBytes(bytes)

            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, exportFile)

            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, safeName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val handlers = context.packageManager.queryIntentActivities(sendIntent, 0)
            if (handlers.isEmpty()) {
                ExportShareResult.SavedWithoutShareTarget(
                    fileName = safeName,
                    filePath = exportFile.absolutePath,
                    trimmedPrivacyPoints = trimmedPrivacyPoints,
                )
            } else {
                val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(chooser)
                ExportShareResult.Shared(
                    fileName = safeName,
                    byteCount = bytes.size,
                    trimmedPrivacyPoints = trimmedPrivacyPoints,
                )
            }
        } catch (e: Exception) {
            ExportShareResult.Failure(e.message ?: "Failed to export $safeName")
        }
    }

    companion object {
        private const val EXPORTS_SUBDIR = "exports"
    }
}

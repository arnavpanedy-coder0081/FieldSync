package com.example.fieldsync.data.media

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.fieldsync.data.models.AttachmentItem
import com.example.fieldsync.data.models.AttachmentType
import com.example.fieldsync.data.models.AttachmentUploadStatus
import com.example.fieldsync.data.security.InputSanitizer
import com.example.fieldsync.data.security.Sha256
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class MediaStorageManager(private val context: Context) {

    val attachmentsDir: File = File(context.filesDir, "attachments").apply {
        if (!exists()) mkdirs()
    }

    val exportsDir: File = File(context.cacheDir, "exports").apply {
        if (!exists()) mkdirs()
    }

    fun createPhotoTargetFile(): File {
        val name = InputSanitizer.sanitizeFileName("photo_${UUID.randomUUID()}.jpg")
        return File(attachmentsDir, name)
    }

    fun createAudioTargetFile(): File {
        val name = InputSanitizer.sanitizeFileName("audio_${UUID.randomUUID()}.m4a")
        return File(attachmentsDir, name)
    }

    fun getFileProviderUri(file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun finalizePhotoFile(file: File, recordId: String, fieldId: String): AttachmentItem {
        require(InputSanitizer.isSafeAttachmentPath(file, attachmentsDir)) { "Unsafe attachment path" }
        require(file.exists() && file.length() > 0L) { "Captured photo file is empty" }
        val bytes = file.readBytes()
        return AttachmentItem(
            recordId = recordId,
            fieldId = fieldId,
            type = AttachmentType.PHOTO,
            filePath = file.absolutePath,
            mimeType = "image/jpeg",
            sizeBytes = file.length(),
            sha256Checksum = Sha256.hex(bytes),
            uploadStatus = AttachmentUploadStatus.PENDING
        )
    }

    fun importImageFromUri(
        contentResolver: ContentResolver,
        sourceUri: Uri,
        recordId: String,
        fieldId: String
    ): AttachmentItem {
        val targetFile = createPhotoTargetFile()
        var totalBytes = 0L
        contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(targetFile).use { output ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    totalBytes += read
                    if (totalBytes > MAX_ATTACHMENT_BYTES) {
                        targetFile.delete()
                        throw IllegalArgumentException("Attachment exceeds 25 MB limit.")
                    }
                    output.write(buffer, 0, read)
                }
            }
        } ?: throw IllegalStateException("Could not read selected image.")

        require(targetFile.exists() && targetFile.length() > 0L) { "Selected image is empty" }
        val mimeType = contentResolver.getType(sourceUri)?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
        val checksum = Sha256.hex(targetFile.readBytes())
        return AttachmentItem(
            recordId = recordId,
            fieldId = fieldId,
            type = AttachmentType.PHOTO,
            filePath = targetFile.absolutePath,
            mimeType = mimeType,
            sizeBytes = targetFile.length(),
            sha256Checksum = checksum,
            uploadStatus = AttachmentUploadStatus.PENDING
        )
    }

    fun finalizeAudioFile(
        file: File,
        recordId: String,
        fieldId: String,
        durationMs: Long
    ): AttachmentItem {
        require(InputSanitizer.isSafeAttachmentPath(file, attachmentsDir)) { "Unsafe audio path" }
        require(file.exists() && file.length() > 0L) { "Recorded audio file is empty" }
        val checksum = Sha256.hex(file.readBytes())
        return AttachmentItem(
            recordId = recordId,
            fieldId = fieldId,
            type = AttachmentType.AUDIO,
            filePath = file.absolutePath,
            mimeType = "audio/mp4",
            sizeBytes = file.length(),
            sha256Checksum = checksum,
            durationMs = durationMs,
            uploadStatus = AttachmentUploadStatus.PENDING
        )
    }

    fun saveSignatureBitmap(
        bitmap: Bitmap,
        recordId: String,
        fieldId: String
    ): AttachmentItem {
        val targetFile = File(
            attachmentsDir,
            InputSanitizer.sanitizeFileName("sig_${UUID.randomUUID()}.png")
        )
        FileOutputStream(targetFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val checksum = Sha256.hex(targetFile.readBytes())
        return AttachmentItem(
            recordId = recordId,
            fieldId = fieldId,
            type = AttachmentType.SIGNATURE,
            filePath = targetFile.absolutePath,
            mimeType = "image/png",
            sizeBytes = targetFile.length(),
            sha256Checksum = checksum,
            uploadStatus = AttachmentUploadStatus.PENDING
        )
    }

    fun deleteAttachmentFile(filePath: String) {
        if (filePath.isBlank()) return
        val file = File(filePath)
        if (InputSanitizer.isSafeAttachmentPath(file, attachmentsDir) && file.exists()) {
            file.delete()
        }
    }

    fun writeExportFile(fileName: String, content: String): File {
        val safeName = InputSanitizer.sanitizeFileName(fileName)
        val out = File(exportsDir, safeName)
        out.writeText(content, Charsets.UTF_8)
        return out
    }

    fun clearAllAttachments() {
        attachmentsDir.listFiles()?.forEach { it.delete() }
        exportsDir.listFiles()?.forEach { it.delete() }
    }

    companion object {
        private const val MAX_ATTACHMENT_BYTES = 25L * 1024L * 1024L
    }
}

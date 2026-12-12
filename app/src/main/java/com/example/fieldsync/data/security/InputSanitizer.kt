package com.example.fieldsync.data.security

import java.io.File
import java.net.URI

object InputSanitizer {

    private val unsafeFileChars = Regex("[^A-Za-z0-9._-]")
    private val localDebugHosts = setOf("localhost", "127.0.0.1", "10.0.2.2")

    fun validateServerUrl(rawUrl: String, allowDebugCleartext: Boolean = false): Result<String> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return Result.success("")

        val uri = runCatching { URI(trimmed) }.getOrElse {
            return Result.failure(IllegalArgumentException("Enter a valid server URL."))
        }
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        if (host.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Server URL must include a valid host."))
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Do not embed credentials in the server URL."))
        }

        when (scheme) {
            "https" -> return Result.success(trimmed)
            "http" -> {
                if (allowDebugCleartext && host in localDebugHosts) {
                    return Result.success(trimmed)
                }
                return Result.failure(
                    IllegalArgumentException("Only HTTPS URLs are permitted for field data synchronization.")
                )
            }
            else -> return Result.failure(IllegalArgumentException("Server URL must start with https://"))
        }
    }

    fun sanitizeFileName(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.replace("..", "_").replace(unsafeFileChars, "_")
        return cleaned.ifBlank { "attachment_${System.currentTimeMillis()}" }.take(120)
    }

    fun isSafeAttachmentPath(file: File, allowedRootDir: File): Boolean {
        val rootCanonical = runCatching { allowedRootDir.canonicalFile }.getOrNull() ?: return false
        val fileCanonical = runCatching { file.canonicalFile }.getOrNull() ?: return false
        return fileCanonical.path.startsWith(rootCanonical.path + File.separator)
    }

    fun sanitizeText(input: String, maxLength: Int = 10_000): String =
        input.take(maxLength)
}

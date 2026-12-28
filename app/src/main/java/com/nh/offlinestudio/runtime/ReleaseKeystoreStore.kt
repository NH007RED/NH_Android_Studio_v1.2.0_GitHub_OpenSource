package com.nh.offlinestudio.runtime

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream

data class ReleaseKeystoreConfig(
    val fileName: String = "",
    val filePath: String = "",
    val keyAlias: String = "",
    val storePassword: String = "",
    val keyPassword: String = "",
) {
    val hasFile: Boolean
        get() = filePath.isNotBlank() && File(filePath).exists()

    val isConfigured: Boolean
        get() = hasFile && keyAlias.isNotBlank() && storePassword.isNotBlank()

    val effectiveKeyPassword: String
        get() = keyPassword.ifBlank { storePassword }
}

class ReleaseKeystoreStore(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val keystoreDir: File
        get() = File(context.filesDir, "release_keystores").apply { mkdirs() }

    fun load(): ReleaseKeystoreConfig {
        val fileName = prefs.getString(KEY_FILE_NAME, "").orEmpty()
        val filePath = prefs.getString(KEY_FILE_PATH, "").orEmpty()
        val keyAlias = prefs.getString(KEY_ALIAS, "").orEmpty()
        val storePass = prefs.getString(KEY_STORE_PASS, "").orEmpty()
        val keyPass = prefs.getString(KEY_KEY_PASS, "").orEmpty()
        return ReleaseKeystoreConfig(
            fileName = fileName,
            filePath = filePath,
            keyAlias = keyAlias,
            storePassword = storePass,
            keyPassword = keyPass,
        )
    }

    fun save(config: ReleaseKeystoreConfig) {
        prefs.edit()
            .putString(KEY_FILE_NAME, config.fileName.trim())
            .putString(KEY_FILE_PATH, config.filePath.trim())
            .putString(KEY_ALIAS, config.keyAlias.trim())
            .putString(KEY_STORE_PASS, config.storePassword)
            .putString(KEY_KEY_PASS, config.keyPassword)
            .apply()
    }

    fun clear() {
        val existingPath = prefs.getString(KEY_FILE_PATH, "").orEmpty()
        if (existingPath.isNotBlank()) {
            runCatching { File(existingPath).delete() }
        }
        prefs.edit().clear().apply()
    }

    fun importKeystoreUri(uri: Uri): Result<Pair<String, String>> = runCatching {
        val displayName = queryDisplayName(uri).ifBlank { "release_keystore.jks" }
        val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destFile = File(keystoreDir, safeName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Could not read selected keystore file.")
        if (!destFile.exists() || destFile.length() == 0L) {
            throw IllegalStateException("Selected keystore file is empty.")
        }
        displayName to destFile.absolutePath
    }

    private fun queryDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(idx) ?: "release.jks"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "release.jks"
    }

    companion object {
        private const val PREFS_NAME = "nh_offline_release_keystore"
        private const val KEY_FILE_NAME = "ks_file_name"
        private const val KEY_FILE_PATH = "ks_file_path"
        private const val KEY_ALIAS = "ks_key_alias"
        private const val KEY_STORE_PASS = "ks_store_password"
        private const val KEY_KEY_PASS = "ks_key_password"
    }
}

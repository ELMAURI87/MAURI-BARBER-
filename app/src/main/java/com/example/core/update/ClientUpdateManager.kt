package com.example.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Datos publicados para una versión concreta del Cliente. */
data class ClientUpdateManifest(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val releaseNotes: String,
    val apkUrl: String,
    val sha256: String
) {
    companion object {
        const val EXPECTED_PACKAGE = "com.mauridev.mauribarber.cliente"

        fun fromJson(json: String): ClientUpdateManifest {
            val source = JSONObject(json)
            val result = ClientUpdateManifest(
                packageName = source.getString("packageName"),
                versionCode = source.getLong("versionCode"),
                versionName = source.getString("versionName"),
                releaseNotes = source.optString("releaseNotes", ""),
                apkUrl = source.getString("apkUrl"),
                sha256 = source.getString("sha256").lowercase()
            )
            require(result.packageName == EXPECTED_PACKAGE) { "Manifiesto de otra aplicación" }
            require(result.versionCode > 0L && result.versionName.isNotBlank()) { "Versión inválida" }
            require(result.apkUrl.startsWith("https://")) { "La APK debe descargarse por HTTPS" }
            require(URL(result.apkUrl).host == "github.com") { "La APK debe proceder de GitHub Releases" }
            require(result.apkUrl.endsWith("/MAURI-BARBER-CLIENTE.apk")) { "Artefacto Cliente inválido" }
            require(result.sha256.matches(Regex("[0-9a-f]{64}"))) { "SHA-256 inválido" }
            return result
        }
    }
}

sealed interface ClientInstallResult {
    data object NoUpdate : ClientInstallResult
    data class Available(val manifest: ClientUpdateManifest) : ClientInstallResult
    data object InstalledPromptOpened : ClientInstallResult
    data object PermissionRequired : ClientInstallResult
}

class ClientUpdateManager(private val context: Context) {
    companion object {
        const val MANIFEST_URL =
            "https://github.com/ELMAURI87/MAURI-BARBER-/releases/latest/download/cliente-update.json"
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 20_000
    }

    suspend fun checkForUpdate(): ClientInstallResult {
        val manifest = fetchManifest() ?: return ClientInstallResult.NoUpdate
        val installedVersion = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
        return if (manifest.versionCode > installedVersion) {
            ClientInstallResult.Available(manifest)
        } else {
            ClientInstallResult.NoUpdate
        }
    }

    suspend fun downloadAndOpenInstaller(manifest: ClientUpdateManifest): ClientInstallResult {
        val file = downloadAndVerify(manifest)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return ClientInstallResult.PermissionRequired
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        )
        return ClientInstallResult.InstalledPromptOpened
    }

    private fun fetchManifest(): ClientUpdateManifest? {
        val connection = (URL(MANIFEST_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            ClientUpdateManifest.fromJson(connection.inputStream.bufferedReader().use { it.readText() })
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadAndVerify(manifest: ClientUpdateManifest): File {
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        val output = File(directory, "cliente-${manifest.versionCode}.apk")
        val connection = (URL(manifest.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "GET"
        }
        try {
            require(connection.responseCode in 200..299) { "No se pudo descargar la actualización" }
            connection.inputStream.use { input -> output.outputStream().use { input.copyTo(it) } }
        } finally {
            connection.disconnect()
        }
        require(sha256(output) == manifest.sha256) { "La integridad de la APK no coincide" }
        return output
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var read: Int
            while (input.read(buffer).also { read = it } >= 0) {
                if (read > 0) digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

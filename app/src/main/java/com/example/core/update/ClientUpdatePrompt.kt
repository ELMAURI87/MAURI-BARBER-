package com.example.core.update

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ClientUpdatePrompt() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { ClientUpdateManager(context) }
    var manifest by remember { mutableStateOf<ClientUpdateManifest?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) { manager.checkForUpdate() }
        if (result is ClientInstallResult.Available) manifest = result.manifest
    }

    val update = manifest ?: return
    AlertDialog(
        onDismissRequest = { if (!isDownloading) manifest = null },
        title = { Text("Nueva versión ${update.versionName}") },
        text = {
            if (isDownloading) {
                CircularProgressIndicator()
            } else {
                Text(
                    buildString {
                        append("Hay una actualización disponible para MAURI BARBER Cliente.\n\n")
                        append(update.releaseNotes.ifBlank { "Mejoras y correcciones de seguridad." })
                        message?.let { append("\n\n$it") }
                    }
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isDownloading,
                onClick = {
                    scope.launch {
                        isDownloading = true
                        message = null
                        try {
                            val result = withContext(Dispatchers.IO) {
                                manager.downloadAndOpenInstaller(update)
                            }
                            if (result is ClientInstallResult.PermissionRequired) {
                                message = "Activa «Permitir desde esta fuente» para continuar y vuelve a pulsar Descargar."
                            } else {
                                manifest = null
                            }
                        } catch (_: Exception) {
                            message = "No se pudo verificar la APK descargada. No se instalará."
                        } finally {
                            isDownloading = false
                        }
                    }
                }
            ) { Text("Descargar e instalar") }
        },
        dismissButton = {
            TextButton(enabled = !isDownloading, onClick = { manifest = null }) {
                Text("Más tarde")
            }
        }
    )
}

package com.example

import com.example.core.update.ClientUpdateManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.Test

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClientUpdateManifestTest {
    private val validJson = """
        {"packageName":"com.mauridev.mauribarber.cliente","versionCode":2,"versionName":"1.1","releaseNotes":"Correcciones","apkUrl":"https://github.com/ELMAURI87/MAURI-BARBER-/releases/download/v1.1/MAURI-BARBER-CLIENTE.apk","sha256":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}
    """.trimIndent()

    @Test
    fun validManifest_isAcceptedAndKeepsOwnPackage() {
        val manifest = ClientUpdateManifest.fromJson(validJson)
        assertEquals(ClientUpdateManifest.EXPECTED_PACKAGE, manifest.packageName)
        assertEquals(2L, manifest.versionCode)
        assertTrue(manifest.apkUrl.startsWith("https://"))
    }

    @Test
    fun foreignPackage_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ClientUpdateManifest.fromJson(validJson.replace(ClientUpdateManifest.EXPECTED_PACKAGE, "com.other.app"))
        }
    }

    @Test
    fun invalidHashOrHttpUrl_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ClientUpdateManifest.fromJson(validJson.replace("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "not-a-hash"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ClientUpdateManifest.fromJson(validJson.replace("https://github.com", "http://github.com"))
        }
    }
}

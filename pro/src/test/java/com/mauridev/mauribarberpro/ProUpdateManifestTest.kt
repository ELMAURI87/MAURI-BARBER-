package com.mauridev.mauribarberpro

import com.mauridev.mauribarberpro.update.ProUpdateManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProUpdateManifestTest {
    private val validJson = """
        {"packageName":"com.mauridev.mauribarberpro","versionCode":3,"versionName":"1.2.0","releaseNotes":"Mejoras","apkUrl":"https://github.com/ELMAURI87/MAURI-BARBER-/releases/download/v1.2/MAURI-BARBER-PRO.apk","sha256":"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"}
    """.trimIndent()

    @Test
    fun validManifest_isAcceptedForProOnly() {
        val manifest = ProUpdateManifest.fromJson(validJson)
        assertEquals(ProUpdateManifest.EXPECTED_PACKAGE, manifest.packageName)
        assertEquals(3L, manifest.versionCode)
    }

    @Test
    fun clientPackage_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ProUpdateManifest.fromJson(validJson.replace(ProUpdateManifest.EXPECTED_PACKAGE, "com.mauridev.mauribarber.cliente"))
        }
    }

    @Test
    fun invalidHash_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ProUpdateManifest.fromJson(validJson.replace("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "xyz"))
        }
    }
}

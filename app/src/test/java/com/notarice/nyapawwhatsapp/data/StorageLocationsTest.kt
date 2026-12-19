package com.notarice.nyapawwhatsapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageLocationsTest {
    @Test
    fun targetsModernWhatsAppPackageFolder() {
        assertEquals("Android/media/com.whatsapp", StorageLocations.MODERN_WHATSAPP_DIRECTORY)
    }

    @Test
    fun acceptsModernPackageAndMediaDescendants() {
        accept("primary:Android/media/com.whatsapp")
        accept("primary:Android/media/com.whatsapp/WhatsApp/Media")
        accept("primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images")
        accept("primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media")
        accept("1A2B-3C4D:Android/media/com.whatsapp/WhatsApp/Media")
    }

    @Test
    fun acceptsAncestorAndLegacyLocationsAsFallback() {
        accept("primary:Android/media")
        accept("primary:WhatsApp")
        accept("primary:WhatsApp/Media")
        accept("primary:WhatsApp Business/Media")
    }

    @Test
    fun pathChecksIgnoreCaseAndTrailingSeparators() {
        accept("primary:android/media/com.whatsapp/")
        accept("primary:WHATSAPP/media")
    }

    @Test
    fun rejectsUnrelatedFolders() {
        reject("")
        reject("primary:")
        reject("primary:Download")
        reject("primary:Download/WhatsApp")
        reject("primary:WhatsApp Backup")
        reject("primary:Android/media/com.whatsapp_backup")
        reject("primary:Android/media/other")
        reject("primary:Android")
        reject("primary:DCIM/Camera")
    }

    private fun accept(documentId: String) {
        assertTrue(
            "Expected WhatsApp media tree: $documentId",
            StorageLocations.isWhatsAppMediaTreeDocumentId(documentId),
        )
    }

    private fun reject(documentId: String) {
        assertFalse(
            "Expected unrelated tree: $documentId",
            StorageLocations.isWhatsAppMediaTreeDocumentId(documentId),
        )
    }
}

package com.notarice.nyapawwhatsapp.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class FormattingTest {
    @Test
    fun storageSizesUseTheSelectedLocale() {
        val bytes = 1_572_864L

        assertEquals("1.5 MB", formatBytes(bytes, Locale.US))
        assertEquals("1,5 MB", formatBytes(bytes, Locale("in", "ID")))
        assertEquals("512 B", formatBytes(512L, Locale.US))
    }
}

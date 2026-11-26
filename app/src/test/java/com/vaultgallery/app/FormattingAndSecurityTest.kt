package com.vaultgallery.app

import com.vaultgallery.app.ui.util.FormattingUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingAndSecurityTest {

    @Test
    fun formatBytes_scalesCorrectly() {
        assertEquals("512 B", FormattingUtils.formatBytes(512))
        assertEquals("1.5 KB", FormattingUtils.formatBytes(1536))
        assertEquals("2.0 MB", FormattingUtils.formatBytes(2L * 1024 * 1024))
    }

    @Test
    fun formatDuration_formatsMinutesAndHours() {
        assertEquals("0:00", FormattingUtils.formatDuration(0))
        assertEquals("1:05", FormattingUtils.formatDuration(65_000))
        assertEquals("1:01:01", FormattingUtils.formatDuration(3_661_000))
    }
}

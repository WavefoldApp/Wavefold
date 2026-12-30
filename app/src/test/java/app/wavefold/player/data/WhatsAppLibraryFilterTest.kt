package app.wavefold.player.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppLibraryFilterTest {
    @Test fun excludesMediaStoreWhatsAppAndBusinessDirectories() {
        assertTrue(isWhatsAppDirectory("/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/file.mp3", null))
        assertTrue(isWhatsAppDirectory(null, "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Audio/"))
        assertTrue(isWhatsAppDirectory("/sdcard/WHATSAPP/Media/file.mp3", null))
        assertTrue(isWhatsAppDirectory(null, "Music/WhatsApp Voice Notes"))
    }

    @Test fun doesNotTreatAFilenameOrUnrelatedFolderAsWhatsApp() {
        assertFalse(isWhatsAppDirectory("/sdcard/Music/WhatsApp.mp3", "Music/"))
        assertFalse(isWhatsAppDirectory("/sdcard/Music/WhatsApp Mixes/file.flac", null))
        assertFalse(isWhatsAppDirectory("/sdcard/Music/com.whatsapp.backup/file.mp3", null))
        assertFalse(isWhatsAppDirectory(null, null))
    }
}

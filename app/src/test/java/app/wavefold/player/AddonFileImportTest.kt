package app.wavefold.player

import app.wavefold.player.data.sources.addon.AddonFileImport
import app.wavefold.player.data.sources.addon.AddonFileImport.Outcome
import org.junit.Assert.assertEquals
import org.junit.Test

class AddonFileImportTest {
    private fun read(text: String) = AddonFileImport.read(text.byteInputStream(Charsets.UTF_8))

    @Test fun addressDescriptor() {
        assertEquals(Outcome.Address("https://addon.example.com/token"),
            read("""{"url":"https://addon.example.com/token"}"""))
    }

    @Test fun manifestWithAddress() {
        assertEquals(Outcome.Address("https://addon.example.com/manifest.json"),
            read("""{"id":"demo","name":"Demo","resources":["search"],"manifestUrl":"https://addon.example.com/manifest.json"}"""))
    }

    @Test fun localServerAndBom() {
        assertEquals(Outcome.Address("http://192.168.0.2:8080"),
            read("\uFEFF" + """{"baseUrl":"http://192.168.0.2:8080"}"""))
    }

    @Test fun credentialsNeverImportedFromOtherFields() {
        assertEquals(Outcome.Address("https://example.com/demo"),
            read("""{"url":"https://example.com/demo","wavefoldAuth":true,"token":"ignored","proxy":"ignored"}"""))
    }

    @Test fun missingAddressDoesNotInventEndpoint() {
        assertEquals(Outcome.MissingAddress, read("""{"id":"demo","resources":["search"]}"""))
    }

    @Test fun malformedAndWrongSchema() {
        listOf("{broken", """[{"url":"https://example.com"}]""",
            """{"url":42}""", """{"url":null}""", "").forEach {
            assertEquals(Outcome.Invalid, read(it))
        }
    }

    @Test fun conflictingDestinations() {
        assertEquals(Outcome.Invalid,
            read("""{"url":"https://example.com","baseUrl":"https://other.example.com"}"""))
    }

    @Test fun rejectsJsIndexBeforeUsingAddress() {
        assertEquals(Outcome.Invalid,
            read("""{"url":"https://example.com","category:music":[]}"""))
    }

    @Test fun rejectsUnsafeAddresses() {
        listOf("file:///sdcard/music", "content://provider/file", "javascript:alert(1)",
            "ftp://example.com", "https://", "https://user:secret@example.com",
            "https://example.com/#fragment", "https://exam ple.com", "https:///example.com").forEach {
            assertEquals(Outcome.Invalid, read("""{"url":"$it"}"""))
        }
    }

    @Test fun rejectedOversizedFile() {
        val oversized = """{"url":"https://example.com","extra":"""" +
            "x".repeat(AddonFileImport.MAX_BYTES.toInt()) + "\"}"
        assertEquals(Outcome.Invalid, read(oversized))
    }

    @Test fun invalidUtf8() {
        assertEquals(Outcome.Invalid, AddonFileImport.read(byteArrayOf(0xc3.toByte(), 0x28).inputStream()))
    }
}

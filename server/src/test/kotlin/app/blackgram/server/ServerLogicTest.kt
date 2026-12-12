package app.blackgram.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerLogicTest {
    @Test fun usernameValidation() {
        assertNull(Validation.username("black_01"))
        assertNotNull(Validation.username("ab"))
        assertNotNull(Validation.username("bad name"))
        assertNotNull(Validation.username("кириллица"))
    }

    @Test fun passwordValidation() {
        assertNull(Validation.password("12345678"))
        assertNotNull(Validation.password("short"))
        assertNotNull(Validation.password("x".repeat(73)))
    }

    @Test fun displayNameAndBioValidation() {
        assertNull(Validation.displayName("Black User"))
        assertNotNull(Validation.displayName("x".repeat(65)))
        assertNull(Validation.bio("Коллекционер редких подарков BLACKGRAM"))
        assertNotNull(Validation.bio("x".repeat(301)))
    }

    @Test fun fileNameValidationBlocksTraversal() {
        assertTrue(Validation.fileName("0123456789abcdef0123456789abcdef.png"))
        assertFalse(Validation.fileName("../etc/passwd"))
        assertFalse(Validation.fileName("0123456789abcdef0123456789abcdef.png/../x"))
    }

    @Test fun sniffDetectsRealTypesAndDocuments() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertEquals("png", sniffType(png)?.ext)
        assertEquals("json", sniffType("  {\"v\":\"5.0\"}".toByteArray())?.ext)
        assertNull(sniffType("<script>alert(1)</script>".toByteArray(), allowDocuments = true))
        assertNull(sniffType(ByteArray(0), allowDocuments = true))
        val pdf = "%PDF-1.7\n...".toByteArray()
        assertEquals("pdf", sniffType(pdf, allowDocuments = true)?.ext)
        assertNull(sniffType(pdf, allowDocuments = false))
    }

    @Test fun rateLimiterBlocksAfterLimit() {
        val rl = RateLimiter(maxHits = 3, windowMs = 1000)
        repeat(3) { assertTrue(rl.allow("ip", now = 0)) }
        assertFalse(rl.allow("ip", now = 10))
        assertTrue(rl.allow("ip", now = 1000))
        assertTrue(rl.allow("another-ip", now = 10))
    }

    @Test fun otpGenerationAndHashing() {
        val code = generateOtpCode()
        assertTrue(Regex("^[0-9]{6}$").matches(code))
        val h1 = sha256Hex(code)
        val h2 = sha256Hex(code)
        assertEquals(64, h1.length)
        assertTrue(constantTimeEquals(h1, h2))
        assertNotEquals(h1, sha256Hex("000000".takeIf { it != code } ?: "111111"))
    }
}

class PhoneNumberTest {
    @Test fun normalizeAcceptsFormattedInput() {
        assertEquals("+88812345678", PhoneNumbers.normalize(" +888 1234-5678 "))
        assertEquals("+8881488", PhoneNumbers.normalize("+888 1488"))
        assertEquals("+15551234567", PhoneNumbers.normalize("+1 (555) 123-4567"))
        assertNull(PhoneNumbers.normalize("alice"))
        assertNull(PhoneNumbers.normalize("+0123456"))
        assertNull(PhoneNumbers.normalize("+12"))
        assertNull(PhoneNumbers.normalize("88812345678"))
    }

    @Test fun custom888Validation() {
        assertEquals("+8881488", PhoneNumbers.normalizeCustom("+888", "1488", 4, 10).first)
        assertEquals("+888123456", PhoneNumbers.normalizeCustom("+888", "+888 123456", 4, 10).first)
        assertEquals("+88877777777", PhoneNumbers.normalizeCustom("+888", "77777777", 4, 10).first)
        assertNotNull(PhoneNumbers.normalizeCustom("+888", "12", 4, 10).second)
        assertNotNull(PhoneNumbers.normalizeCustom("+888", "0123", 4, 10).second)
        assertNotNull(PhoneNumbers.normalizeCustom("+888", "12ab", 4, 10).second)
    }

    @Test fun generatedNumbersHaveRegionPrefixAndLength() {
        val rnd = java.util.Random(42)
        repeat(200) {
            val n = PhoneNumbers.generate("+222", 8, rnd)
            assertTrue(n.startsWith("+222"))
            assertEquals(4 + 8, n.length)
            assertTrue(n.drop(4).first() != '0')
            assertEquals(n, PhoneNumbers.normalize(n))
        }
        assertEquals(3 + 8, PhoneNumbers.generate("+52", 8, rnd).length)
    }

    @Test fun usernameCannotLookLikeNumber() {
        assertNotNull(Validation.username("+15551234567"))
    }
}

class ReleaseLogicTest {
    private fun fakeApk(withDex: Boolean = true): java.io.File {
        val f = java.io.File.createTempFile("fake", ".apk")
        java.util.zip.ZipOutputStream(f.outputStream()).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("AndroidManifest.xml")); z.write(byteArrayOf(1, 2, 3)); z.closeEntry()
            if (withDex) { z.putNextEntry(java.util.zip.ZipEntry("classes.dex")); z.write(byteArrayOf(4, 5)); z.closeEntry() }
        }
        return f
    }

    @Test fun apkStructureIsChecked() {
        assertTrue(looksLikeApk(fakeApk()))
        assertFalse(looksLikeApk(fakeApk(withDex = false)))
        val notZip = java.io.File.createTempFile("nozip", ".apk").apply { writeText("hello") }
        assertFalse(looksLikeApk(notZip))
    }

    @Test fun sha256MatchesKnownValue() {
        val f = java.io.File.createTempFile("hash", ".bin").apply { writeText("abc") }
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256(f))
    }

    @Test fun sizeFormatting() {
        assertEquals("24.3 МБ", Fmt.size((24.3 * 1048576).toLong()))
        assertEquals("512 КБ", Fmt.size(512 * 1024))
        assertEquals("10 Б", Fmt.size(10))
    }

    @Test fun captionFitsTelegramLimitAndEscapesHtml() {
        val r = ReleaseInfo(1, "0.1.5<b>", 5, "f.apk", 25_000_000, "a".repeat(64), "b".repeat(64), "x".repeat(5000), null, java.time.Instant.now())
        val c = releaseCaption(r)
        assertTrue(c.length <= 1024)
        assertTrue(c.contains("&lt;b&gt;"))
        assertFalse(c.contains("0.1.5<b>"))
    }

    @Test fun callbackParsing() {
        assertEquals(BotAction.Latest, parseCallback("dl:latest"))
        assertEquals(BotAction.Versions, parseCallback("list"))
        assertEquals(BotAction.Download(42), parseCallback("dl:42"))
        assertNull(parseCallback("dl:abc"))
        assertNull(parseCallback("evil"))
    }
}

package fr.antoinehory.ostinati.data.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundFontValidatorTest {

    @Test
    fun validRiffSfbkHeader_passesValidation() {
        val bytes = "RIFF\u0000\u0000\u0000\u0000sfbkLIST".toByteArray(Charsets.US_ASCII)
        assertNull(SoundFontValidator.validate(bytes))
    }

    @Test
    fun tooSmallFile_returnsFileTooSmall() {
        val bytes = byteArrayOf(0x52, 0x49, 0x46, 0x46)
        assertEquals(SoundFontValidationError.FileTooSmall, SoundFontValidator.validate(bytes))
    }

    @Test
    fun wrongRiffType_returnsInvalidRiffHeader() {
        val wavBytes = "RIFF\u0000\u0000\u0000\u0000WAVEfmt ".toByteArray(Charsets.US_ASCII)
        assertEquals(SoundFontValidationError.InvalidRiffHeader, SoundFontValidator.validate(wavBytes))
    }

    @Test
    fun oversizedFile_returnsFileTooLarge() {
        val bytes = "RIFF\u0000\u0000\u0000\u0000sfbk1234".toByteArray(Charsets.US_ASCII)
        val err = SoundFontValidator.validate(bytes, maxBytes = 12L)
        assertTrue(err is SoundFontValidationError.FileTooLarge)
    }
}

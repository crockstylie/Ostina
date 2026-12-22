package fr.antoinehory.ostinati.data.engine.tsf

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Joue un court `La 440` (MIDI 69) via une instance éphémère de [TsfNativeAudioEngine]
 * afin de valider immédiatement une SoundFont `.sf2` importée sans perturber la partition active.
 */
object SoundFontTestTone {

    /**
     * Construit un fichier SMF Format 0 valide contenant :
     * - Tempo 120 BPM (500 000 µs/noire, 480 ticks/noire)
     * - Program Change 0 (Piano GM)
     * - Note On `La 440` (MIDI 69, vélocité 100)
     * - Note Off après 600 ticks (~625 ms)
     */
    fun buildA440MidiBytes(): ByteArray {
        // Header MThd: format 0, 1 track, 480 TPQN
        val header = byteArrayOf(
            'M'.code.toByte(), 'T'.code.toByte(), 'h'.code.toByte(), 'd'.code.toByte(),
            0x00, 0x00, 0x00, 0x06,
            0x00, 0x00,
            0x00, 0x01,
            0x01, 0xE0.toByte()
        )
        // Track events
        val events = byteArrayOf(
            // Delta 0, Set Tempo 500000 (0x07A120)
            0x00, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20,
            // Delta 0, Program Change ch 0 -> 0
            0x00, 0xC0.toByte(), 0x00,
            // Delta 0, Note On ch 0, A4 (69 = 0x45), vel 100 (0x64)
            0x00, 0x90.toByte(), 0x45, 0x64,
            // Delta 600 (VLQ: 0x84 0x58), Note Off ch 0, A4, vel 0
            0x84.toByte(), 0x58, 0x80.toByte(), 0x45, 0x00,
            // Delta 0, End of Track
            0x00, 0xFF.toByte(), 0x2F, 0x00
        )
        val len = events.size
        val trackHeader = byteArrayOf(
            'M'.code.toByte(), 'T'.code.toByte(), 'r'.code.toByte(), 'k'.code.toByte(),
            ((len ushr 24) and 0xFF).toByte(),
            ((len ushr 16) and 0xFF).toByte(),
            ((len ushr 8) and 0xFF).toByte(),
            (len and 0xFF).toByte()
        )
        return header + trackHeader + events
    }

    suspend fun playA440(sf2Bytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        val engine = TsfNativeAudioEngine()
        try {
            engine.loadSoundFont(sf2Bytes).getOrThrow()
            engine.loadMidi(buildA440MidiBytes()).getOrThrow()
            engine.play()
            delay(850L)
            engine.stop()
            Result.success(Unit)
        } catch (err: Exception) {
            Result.failure(err)
        } finally {
            engine.release()
        }
    }
}

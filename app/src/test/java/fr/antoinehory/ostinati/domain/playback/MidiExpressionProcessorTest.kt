package fr.antoinehory.ostinati.domain.playback

import fr.antoinehory.ostinati.domain.model.GraceType
import fr.antoinehory.ostinati.domain.model.PitchValue
import fr.antoinehory.ostinati.domain.model.ScoreDocument
import fr.antoinehory.ostinati.domain.model.ScoreEvent
import fr.antoinehory.ostinati.domain.model.ScoreMeasure
import fr.antoinehory.ostinati.domain.model.ScoreNote
import fr.antoinehory.ostinati.domain.model.ScorePart
import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class MidiExpressionProcessorTest {

    private data class ParsedNote(val startTick: Long, val endTick: Long, val pitch: Int, val velocity: Int)

    @Test
    fun `staccato shortens NOTE_OFF without shifting NOTE_ON`() {
        val doc = singleNoteDoc(
            pitch = PitchValue('C', 0, 4), // MIDI 60
            articulations = listOf("staccato")
        )
        // Quarter note at 480 TPQ, 120 BPM (500ms)
        val midi = buildSingleNoteSmf(division = 480, note = 60, startTick = 0, durationTicks = 480, velocity = 80)
        val processed = MidiExpressionProcessor.process(
            midiBytes = midi,
            document = doc,
            options = MidiExpressionProcessor.Options(articulationsEnabled = true, ornamentsEnabled = true)
        )
        val notes = parseNotes(processed)
        assertEquals(1, notes.size)
        val n = notes.first()
        assertEquals("NOTE_ON must stay bit-exact at tick 0", 0L, n.startTick)
        assertTrue("staccato must shorten duration significantly (${n.endTick})", n.endTick < 250L)
        assertEquals(80, n.velocity)
    }

    @Test
    fun `accent and marcato boost velocity while keeping NOTE_ON exact`() {
        val doc = singleNoteDoc(
            pitch = PitchValue('D', 0, 4), // MIDI 62
            articulations = listOf("strong-accent")
        )
        val midi = buildSingleNoteSmf(division = 480, note = 62, startTick = 0, durationTicks = 480, velocity = 70)
        val processed = MidiExpressionProcessor.process(midi, doc)
        val notes = parseNotes(processed)
        assertEquals(1, notes.size)
        val n = notes.first()
        assertEquals(0L, n.startTick)
        assertEquals((70 + MidiExpressionProcessor.MARCATO_VELOCITY_BOOST).coerceAtMost(127), n.velocity)
        assertTrue("marcato must shorten duration to ~75% (${n.endTick})", n.endTick in 340L..380L)
    }

    @Test
    fun `articulations disabled leaves MIDI unchanged`() {
        val doc = singleNoteDoc(
            pitch = PitchValue('C', 0, 4),
            articulations = listOf("staccato", "accent")
        )
        val midi = buildSingleNoteSmf(division = 480, note = 60, startTick = 0, durationTicks = 480, velocity = 80)
        val processed = MidiExpressionProcessor.process(
            midiBytes = midi,
            document = doc,
            options = MidiExpressionProcessor.Options(articulationsEnabled = false, ornamentsEnabled = false)
        )
        assertTrue(midi.contentEquals(processed))
    }

    @Test
    fun `grace32 note is scheduled briefly before beat while keeping main note exact`() {
        val doc = ScoreDocument(
            title = "Bagpipe test",
            defaultTempoBpm = 120,
            parts = listOf(
                ScorePart(
                    info = ScoreTrackInfo(partId = "P1", name = "Bagpipe"),
                    measures = listOf(
                        ScoreMeasure(
                            number = 1,
                            divisions = 480,
                            voices = mapOf(
                                1 to listOf(
                                    ScoreEvent.Rest(durationTicks = 480, noteType = "quarter"),
                                    ScoreEvent.NoteGroup(
                                        notes = listOf(ScoreNote(PitchValue('G', 0, 5))), // MIDI 79
                                        durationTicks = 0,
                                        noteType = "32nd",
                                        graceType = GraceType.GRACE_SHORT
                                    ),
                                    ScoreEvent.NoteGroup(
                                        notes = listOf(ScoreNote(PitchValue('A', 0, 4))), // MIDI 69
                                        durationTicks = 480,
                                        noteType = "quarter"
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )
        // Verovio emits grace note at tick 480 + main note at tick 480
        val midi = buildMultiNoteSmf(
            division = 480,
            notes = listOf(
                Triple(79, 480L, 120L),
                Triple(69, 480L, 480L)
            )
        )
        val processed = MidiExpressionProcessor.process(midi, doc)
        val notes = parseNotes(processed)
        assertEquals(2, notes.size)
        val grace = notes.first { it.pitch == 79 }
        val main = notes.first { it.pitch == 69 }
        assertEquals("Main note must stay anchored at tick 480", 480L, main.startTick)
        assertTrue("Grace note must precede beat 480 (got ${grace.startTick})", grace.startTick < 480L)
        assertTrue("Grace note must be brief (~30ms ≈ 29 ticks, got ${grace.endTick - grace.startTick})",
            (grace.endTick - grace.startTick) in 15L..45L)
    }

    @Test
    fun `grace32 at measure 1 tick 0 clamps safely to tick 0 without negative ticks`() {
        val doc = ScoreDocument(
            title = "Start grace",
            defaultTempoBpm = 120,
            parts = listOf(
                ScorePart(
                    info = ScoreTrackInfo(partId = "P1", name = "Bagpipe"),
                    measures = listOf(
                        ScoreMeasure(
                            number = 1,
                            divisions = 480,
                            voices = mapOf(
                                1 to listOf(
                                    ScoreEvent.NoteGroup(
                                        notes = listOf(ScoreNote(PitchValue('G', 0, 5))), // MIDI 79
                                        durationTicks = 0,
                                        noteType = "32nd",
                                        graceType = GraceType.GRACE_SHORT
                                    ),
                                    ScoreEvent.NoteGroup(
                                        notes = listOf(ScoreNote(PitchValue('A', 0, 4))), // MIDI 69
                                        durationTicks = 480,
                                        noteType = "quarter"
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )
        val midi = buildMultiNoteSmf(
            division = 480,
            notes = listOf(
                Triple(79, 0L, 120L),
                Triple(69, 0L, 480L)
            )
        )
        val processed = MidiExpressionProcessor.process(midi, doc)
        val notes = parseNotes(processed)
        assertEquals(2, notes.size)
        val grace = notes.first { it.pitch == 79 }
        assertEquals(0L, grace.startTick)
        assertTrue(grace.endTick > 0L)
    }

    private fun singleNoteDoc(pitch: PitchValue, articulations: List<String>) = ScoreDocument(
        title = "Articulation test",
        defaultTempoBpm = 120,
        parts = listOf(
            ScorePart(
                info = ScoreTrackInfo(partId = "P1", name = "Trumpet"),
                measures = listOf(
                    ScoreMeasure(
                        number = 1,
                        divisions = 480,
                        voices = mapOf(
                            1 to listOf(
                                ScoreEvent.NoteGroup(
                                    notes = listOf(ScoreNote(pitch)),
                                    durationTicks = 480,
                                    noteType = "quarter",
                                    articulations = articulations
                                )
                            )
                        )
                    )
                )
            )
        )
    )

    private fun buildSingleNoteSmf(
        division: Int,
        note: Int,
        startTick: Long,
        durationTicks: Long,
        velocity: Int
    ): ByteArray = buildMultiNoteSmf(division, listOf(Triple(note, startTick, durationTicks)), velocity)

    private fun buildMultiNoteSmf(
        division: Int,
        notes: List<Triple<Int, Long, Long>>,
        velocity: Int = 80
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("MThd".toByteArray())
        out.write(byteArrayOf(0, 0, 0, 6))
        out.write(byteArrayOf(0, 1)) // format 1
        out.write(byteArrayOf(0, 2)) // 2 tracks (tempo + music)
        out.write(byteArrayOf(((division shr 8) and 0xFF).toByte(), (division and 0xFF).toByte()))

        // Track 0: tempo 120 BPM (500000 us/quarter)
        val t0 = byteArrayOf(0, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20, 0, 0xFF.toByte(), 0x2F, 0)
        out.write("MTrk".toByteArray())
        out.write(intBe32(t0.size))
        out.write(t0)

        // Track 1: notes
        data class Ev(val tick: Long, val status: Int, val d1: Int, val d2: Int)
        val evs = mutableListOf<Ev>()
        for ((pitch, start, dur) in notes) {
            evs += Ev(start, 0x90, pitch, velocity)
            evs += Ev(start + dur, 0x80, pitch, 0)
        }
        evs.sortWith(compareBy({ it.tick }, { if (it.status == 0x80) 0 else 1 }))
        val t1 = ByteArrayOutputStream()
        var lastTick = 0L
        for (ev in evs) {
            writeVlq(t1, ev.tick - lastTick)
            lastTick = ev.tick
            t1.write(ev.status)
            t1.write(ev.d1)
            t1.write(ev.d2)
        }
        writeVlq(t1, 0)
        t1.write(byteArrayOf(0xFF.toByte(), 0x2F, 0))
        val t1Bytes = t1.toByteArray()
        out.write("MTrk".toByteArray())
        out.write(intBe32(t1Bytes.size))
        out.write(t1Bytes)
        return out.toByteArray()
    }

    private fun parseNotes(smf: ByteArray): List<ParsedNote> {
        val active = HashMap<Int, ArrayDeque<Pair<Long, Int>>>()
        val result = mutableListOf<ParsedNote>()
        val numTracks = ((smf[10].toInt() and 0xFF) shl 8) or (smf[11].toInt() and 0xFF)
        var off = 14
        repeat(numTracks) {
            val len = ((smf[off + 4].toInt() and 0xFF) shl 24) or
                ((smf[off + 5].toInt() and 0xFF) shl 16) or
                ((smf[off + 6].toInt() and 0xFF) shl 8) or
                (smf[off + 7].toInt() and 0xFF)
            off += 8
            var cur = off
            val end = off + len
            off = end
            var tick = 0L
            while (cur < end) {
                var d = 0L
                while (cur < end) {
                    val b = smf[cur++].toInt() and 0xFF
                    d = (d shl 7) or (b and 0x7F).toLong()
                    if ((b and 0x80) == 0) break
                }
                tick += d
                val status = smf[cur++].toInt() and 0xFF
                if (status == 0xFF) {
                    val mt = smf[cur++].toInt() and 0xFF
                    val ml = smf[cur++].toInt() and 0xFF
                    cur += ml
                    if (mt == 0x2F) break
                } else {
                    val d1 = smf[cur++].toInt() and 0x7F
                    val d2 = if ((status and 0xF0) in listOf(0xC0, 0xD0)) 0 else smf[cur++].toInt() and 0x7F
                    if ((status and 0xF0) == 0x90 && d2 > 0) {
                        active.getOrPut(d1) { ArrayDeque() }.addLast(tick to d2)
                    } else if ((status and 0xF0) == 0x80 || ((status and 0xF0) == 0x90 && d2 == 0)) {
                        val start = active[d1]?.removeFirstOrNull()
                        if (start != null) {
                            result += ParsedNote(start.first, tick, d1, start.second)
                        }
                    }
                }
            }
        }
        return result
    }

    private fun intBe32(v: Int) = byteArrayOf(
        ((v shr 24) and 0xFF).toByte(),
        ((v shr 16) and 0xFF).toByte(),
        ((v shr 8) and 0xFF).toByte(),
        (v and 0xFF).toByte()
    )

    private fun writeVlq(out: ByteArrayOutputStream, v: Long) {
        var value = v.coerceAtLeast(0L)
        val buf = IntArray(4)
        var count = 0
        buf[count++] = (value and 0x7F).toInt()
        value = value shr 7
        while (value > 0 && count < 4) {
            buf[count++] = ((value and 0x7F).toInt()) or 0x80
            value = value shr 7
        }
        for (i in count - 1 downTo 0) out.write(buf[i])
    }
}

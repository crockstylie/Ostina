package fr.antoinehory.ostina.data.repository

import android.content.Context
import fr.antoinehory.ostina.data.local.AppDatabase
import fr.antoinehory.ostina.data.local.entity.PlaylistEntity
import fr.antoinehory.ostina.data.local.entity.PlaylistItemEntity
import fr.antoinehory.ostina.data.local.entity.ScoreEntity
import fr.antoinehory.ostina.data.storage.ScoreFileStorage
import fr.antoinehory.ostina.domain.model.LibraryScore
import fr.antoinehory.ostina.domain.model.PracticePreset
import fr.antoinehory.ostina.domain.model.PracticePresetCodec
import fr.antoinehory.ostina.domain.model.ScoreDocument
import fr.antoinehory.ostina.domain.model.ScoreFormat
import fr.antoinehory.ostina.domain.model.ScoreSummaryCalculator
import fr.antoinehory.ostina.domain.model.Setlist
import fr.antoinehory.ostina.domain.model.SetlistItem
import fr.antoinehory.ostina.domain.parser.MuseScoreParser
import fr.antoinehory.ostina.domain.parser.MusicXmlParser
import fr.antoinehory.ostina.domain.parser.MusicXmlSerializer
import fr.antoinehory.ostina.domain.parser.ScoreArchiveExtractor
import fr.antoinehory.ostina.domain.parser.XmlTextDecoder
import fr.antoinehory.ostina.domain.storage.OstinaPackageManifest
import fr.antoinehory.ostina.domain.storage.OstinaPackageScoreEntry
import fr.antoinehory.ostina.domain.storage.OstinaPackageType
import fr.antoinehory.ostina.domain.storage.OstinaPackageZip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Résultat d'import dans la bibliothèque locale (partition simple ou paquet `.ostina`). */
sealed interface LibraryImportResult {
    data class SingleScore(val score: LibraryScore, val document: ScoreDocument, val canonicalXml: String) : LibraryImportResult
    data class PackageImported(val scores: List<LibraryScore>, val createdPlaylistId: String?) : LibraryImportResult
    data class Failure(val message: String, val cause: Throwable? = null) : LibraryImportResult
}

/**
 * Source de vérité unique de la Bibliothèque, des Setlists, des Presets et des paquets `.ostina`.
 */
class LibraryRepository(
    private val database: AppDatabase,
    private val fileStorage: ScoreFileStorage,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val scoreDao = database.scoreDao()
    private val playlistDao = database.playlistDao()

    val scoresFlow: Flow<List<LibraryScore>> = scoreDao.observeAll().map { entities ->
        entities.map(::toDomain)
    }

    val groupTagsFlow: Flow<List<String>> = scoreDao.observeGroupTags()

    val setlistsFlow: Flow<List<Setlist>> = combine(
        playlistDao.observeAllPlaylists(),
        playlistDao.observeAllItems(),
        scoresFlow
    ) { playlists, items, scores ->
        val scoreById = scores.associateBy { it.id }
        val itemsByPlaylist = items.groupBy { it.playlistId }
        playlists.map { pl ->
            val domainItems = itemsByPlaylist[pl.id]
                .orEmpty()
                .sortedBy { it.position }
                .mapNotNull { item ->
                    val s = scoreById[item.scoreId] ?: return@mapNotNull null
                    SetlistItem(
                        id = item.id,
                        playlistId = item.playlistId,
                        scoreId = item.scoreId,
                        position = item.position,
                        score = s
                    )
                }
            Setlist(
                id = pl.id,
                name = pl.name,
                groupTag = pl.groupTag,
                createdAtEpochMs = pl.createdAt,
                updatedAtEpochMs = pl.updatedAt,
                items = domainItems
            )
        }
    }

    /** Importe une partition (`.musicxml/.xml/.mxl/.mscz/.mscx`) ou un paquet `.ostina`. */
    suspend fun importFile(
        fileName: String,
        bytes: ByteArray,
        groupTag: String = ""
    ): LibraryImportResult = withContext(Dispatchers.IO) {
        runCatching {
            val lower = fileName.lowercase()
            if (lower.endsWith(".ostina")) {
                return@runCatching importOstinaPackage(bytes, fallbackGroupTag = groupTag)
            }
            val format = ScoreFormat.fromFileName(fileName)
                ?: sniffScoreFormat(bytes)
                ?: error("Unsupported format: $fileName")
            val (doc, canonicalXml) = parseScoreBytes(format, bytes)
            val saved = persistScore(
                id = UUID.randomUUID().toString(),
                doc = doc,
                format = format,
                bytes = bytes,
                groupTag = groupTag,
                preset = PracticePreset()
            )
            LibraryImportResult.SingleScore(saved, doc, canonicalXml)
        }.getOrElse { err ->
            LibraryImportResult.Failure(err.message ?: "Import failed", err)
        }
    }

    private suspend fun importOstinaPackage(
        zipBytes: ByteArray,
        fallbackGroupTag: String
    ): LibraryImportResult {
        val extracted = OstinaPackageZip.unpack(zipBytes).getOrThrow()
        val imported = mutableListOf<LibraryScore>()
        for (item in extracted.scores) {
            val (doc, _) = parseScoreBytes(item.entry.format, item.fileBytes)
            val newId = UUID.randomUUID().toString()
            val saved = persistScore(
                id = newId,
                doc = doc.copy(
                    title = item.entry.title.ifBlank { doc.title },
                    composer = item.entry.composer.ifBlank { doc.composer }
                ),
                format = item.entry.format,
                bytes = item.fileBytes,
                groupTag = item.entry.groupTag.ifBlank { fallbackGroupTag },
                preset = item.entry.preset
            )
            imported.add(saved)
        }

        val createdPlaylistId = if (extracted.manifest.type == OstinaPackageType.PLAYLIST && imported.isNotEmpty()) {
            val pl = createPlaylist(
                name = extracted.manifest.title,
                groupTag = extracted.manifest.groupTag.ifBlank { fallbackGroupTag },
                initialScoreIds = imported.map { it.id }
            )
            pl.id
        } else {
            null
        }
        return LibraryImportResult.PackageImported(imported, createdPlaylistId)
    }

    private suspend fun persistScore(
        id: String,
        doc: ScoreDocument,
        format: ScoreFormat,
        bytes: ByteArray,
        groupTag: String,
        preset: PracticePreset
    ): LibraryScore {
        val summary = ScoreSummaryCalculator.compute(doc)
        val relativePath = fileStorage.saveScoreBytes(id, format, bytes)
        val now = clock()
        val entity = ScoreEntity(
            id = id,
            title = doc.title.ifBlank { "Untitled score" },
            composer = doc.composer,
            format = format.name,
            groupTag = groupTag.trim(),
            relativeFilePath = relativePath,
            measureCount = summary.measureCount,
            estimatedDurationSec = summary.estimatedDurationSec,
            instrumentsSummary = summary.instrumentsSummary,
            trackCount = summary.trackCount,
            defaultTempoBpm = summary.defaultTempoBpm,
            lastMeasureIndex = preset.lastMeasureIndex,
            lastOpenedAt = now,
            createdAt = now,
            presetJson = PracticePresetCodec.encode(preset)
        )
        scoreDao.upsert(entity)
        return toDomain(entity)
    }

    suspend fun getScoreById(scoreId: String): LibraryScore? =
        scoreDao.getById(scoreId)?.let(::toDomain)

    suspend fun readScoreBytes(score: LibraryScore): Result<ByteArray> =
        fileStorage.readScoreBytes(score.relativeFilePath)

    suspend fun parseStoredScore(score: LibraryScore): Result<Pair<ScoreDocument, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = fileStorage.readScoreBytes(score.relativeFilePath).getOrThrow()
                parseScoreBytes(score.format, bytes)
            }
        }

    suspend fun savePreset(scoreId: String, preset: PracticePreset) {
        scoreDao.updatePreset(
            scoreId = scoreId,
            presetJson = PracticePresetCodec.encode(preset),
            lastMeasureIndex = preset.lastMeasureIndex,
            lastOpenedAt = clock()
        )
    }

    suspend fun updateScoreGroupTag(scoreId: String, groupTag: String) {
        scoreDao.updateGroupTag(scoreId, groupTag.trim())
    }

    suspend fun deleteScore(scoreId: String) {
        val existing = scoreDao.getById(scoreId) ?: return
        scoreDao.deleteById(scoreId)
        fileStorage.deleteScoreFile(existing.relativeFilePath)
    }

    suspend fun createPlaylist(
        name: String,
        groupTag: String = "",
        initialScoreIds: List<String> = emptyList()
    ): PlaylistEntity {
        val now = clock()
        val id = UUID.randomUUID().toString()
        val entity = PlaylistEntity(
            id = id,
            name = name.trim().ifEmpty { "Setlist" },
            groupTag = groupTag.trim(),
            createdAt = now,
            updatedAt = now
        )
        playlistDao.upsertPlaylist(entity)
        if (initialScoreIds.isNotEmpty()) {
            val items = initialScoreIds.mapIndexed { idx, scoreId ->
                PlaylistItemEntity(
                    id = UUID.randomUUID().toString(),
                    playlistId = id,
                    scoreId = scoreId,
                    position = idx
                )
            }
            playlistDao.upsertItems(items)
        }
        return entity
    }

    suspend fun renamePlaylist(playlistId: String, name: String, groupTag: String) {
        val existing = playlistDao.getPlaylistById(playlistId) ?: return
        playlistDao.updatePlaylist(
            existing.copy(
                name = name.trim().ifEmpty { existing.name },
                groupTag = groupTag.trim(),
                updatedAt = clock()
            )
        )
    }

    suspend fun duplicatePlaylist(playlistId: String): PlaylistEntity? {
        val existing = playlistDao.getPlaylistById(playlistId) ?: return null
        val items = playlistDao.getItemsForPlaylist(playlistId)
        return createPlaylist(
            name = "${existing.name} (copie)",
            groupTag = existing.groupTag,
            initialScoreIds = items.sortedBy { it.position }.map { it.scoreId }
        )
    }

    suspend fun deletePlaylist(playlistId: String) {
        playlistDao.deletePlaylistById(playlistId)
    }

    suspend fun setPlaylistScores(playlistId: String, orderedScoreIds: List<String>) {
        val items = orderedScoreIds.mapIndexed { idx, scoreId ->
            PlaylistItemEntity(
                id = UUID.randomUUID().toString(),
                playlistId = playlistId,
                scoreId = scoreId,
                position = idx
            )
        }
        playlistDao.replacePlaylistItems(playlistId, items, updatedAt = clock())
    }

    suspend fun addScoreToPlaylist(playlistId: String, scoreId: String) {
        val existing = playlistDao.getItemsForPlaylist(playlistId).sortedBy { it.position }
        val nextIds = existing.map { it.scoreId } + scoreId
        setPlaylistScores(playlistId, nextIds)
    }

    /** Exporte une partition (+ preset) dans un fichier temporaire `.ostina` prêt au partage. */
    suspend fun exportScorePackage(scoreId: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val entity = scoreDao.getById(scoreId) ?: error("Score not found")
            val score = toDomain(entity)
            val bytes = fileStorage.readScoreBytes(score.relativeFilePath).getOrThrow()
            val entryPath = "${OstinaPackageManifest.SCORES_DIR}${OstinaPackageZip.sanitizeFileName(score.title)}.${score.format.extension}"
            val manifest = OstinaPackageManifest(
                type = OstinaPackageType.SCORE,
                title = score.title,
                groupTag = score.groupTag,
                exportedAtEpochMs = clock(),
                scores = listOf(
                    OstinaPackageScoreEntry(
                        id = score.id,
                        title = score.title,
                        composer = score.composer,
                        groupTag = score.groupTag,
                        format = score.format,
                        entryPath = entryPath,
                        preset = score.preset
                    )
                )
            )
            val zipBytes = OstinaPackageZip.pack(manifest, mapOf(entryPath to bytes))
            fileStorage.writeExportPackage(score.title, zipBytes)
        }
    }

    /** Exporte une Setlist complète (+ presets de chaque partition) dans un fichier `.ostina`. */
    suspend fun exportPlaylistPackage(setlist: Setlist): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val entries = mutableListOf<OstinaPackageScoreEntry>()
            val files = LinkedHashMap<String, ByteArray>()
            setlist.items.forEachIndexed { idx, item ->
                val s = item.score
                val bytes = fileStorage.readScoreBytes(s.relativeFilePath).getOrThrow()
                val safeTitle = OstinaPackageZip.sanitizeFileName(s.title, "score_$idx")
                val entryPath = "${OstinaPackageManifest.SCORES_DIR}${idx.toString().padStart(2, '0')}_$safeTitle.${s.format.extension}"
                entries.add(
                    OstinaPackageScoreEntry(
                        id = s.id,
                        title = s.title,
                        composer = s.composer,
                        groupTag = s.groupTag,
                        format = s.format,
                        entryPath = entryPath,
                        preset = s.preset
                    )
                )
                files[entryPath] = bytes
            }
            val manifest = OstinaPackageManifest(
                type = OstinaPackageType.PLAYLIST,
                title = setlist.name,
                groupTag = setlist.groupTag,
                exportedAtEpochMs = clock(),
                scores = entries
            )
            val zipBytes = OstinaPackageZip.pack(manifest, files)
            fileStorage.writeExportPackage(setlist.name, zipBytes)
        }
    }

    private fun toDomain(e: ScoreEntity): LibraryScore {
        val format = runCatching { ScoreFormat.valueOf(e.format) }.getOrDefault(ScoreFormat.MUSIC_XML)
        return LibraryScore(
            id = e.id,
            title = e.title,
            composer = e.composer,
            format = format,
            groupTag = e.groupTag,
            relativeFilePath = e.relativeFilePath,
            measureCount = e.measureCount,
            estimatedDurationSec = e.estimatedDurationSec,
            instrumentsSummary = e.instrumentsSummary,
            trackCount = e.trackCount,
            defaultTempoBpm = e.defaultTempoBpm,
            lastMeasureIndex = e.lastMeasureIndex,
            lastOpenedAtEpochMs = e.lastOpenedAt,
            createdAtEpochMs = e.createdAt,
            preset = PracticePresetCodec.decode(e.presetJson)
        )
    }

    companion object {
        fun create(context: Context): LibraryRepository {
            val appCtx = context.applicationContext
            return LibraryRepository(
                database = AppDatabase.getInstance(appCtx),
                fileStorage = ScoreFileStorage(appCtx)
            )
        }

        fun parseScoreBytes(format: ScoreFormat, bytes: ByteArray): Pair<ScoreDocument, String> {
            return when (format) {
                ScoreFormat.MUSIC_XML -> {
                    val xml = XmlTextDecoder.decode(bytes)
                    MusicXmlParser.parse(xml, ScoreFormat.MUSIC_XML) to xml
                }
                ScoreFormat.MXL -> {
                    val (_, xml) = ScoreArchiveExtractor
                        .extractMainXml(bytes, setOf("musicxml", "xml"))
                        .getOrThrow()
                    MusicXmlParser.parse(xml, ScoreFormat.MXL) to xml
                }
                ScoreFormat.MSCX -> {
                    val mscx = XmlTextDecoder.decode(bytes)
                    val parsed = MuseScoreParser.parseMscx(mscx, ScoreFormat.MSCX)
                    parsed to MusicXmlSerializer.serialize(parsed)
                }
                ScoreFormat.MSCZ -> {
                    val (_, mscx) = ScoreArchiveExtractor
                        .extractMainXml(bytes, setOf("mscx"))
                        .getOrThrow()
                    val parsed = MuseScoreParser.parseMscx(mscx, ScoreFormat.MSCZ)
                    parsed to MusicXmlSerializer.serialize(parsed)
                }
            }
        }

        fun sniffScoreFormat(bytes: ByteArray): ScoreFormat? {
            if (bytes.size >= 4 &&
                bytes[0] == 'P'.code.toByte() &&
                bytes[1] == 'K'.code.toByte() &&
                bytes[2] == 3.toByte() &&
                bytes[3] == 4.toByte()
            ) {
                return if (ScoreArchiveExtractor.extractMainXml(bytes, setOf("mscx")).isSuccess) {
                    ScoreFormat.MSCZ
                } else {
                    ScoreFormat.MXL
                }
            }
            val head = XmlTextDecoder.decode(bytes.copyOfRange(0, minOf(bytes.size, 2048)))
            return when {
                head.contains("<museScore", ignoreCase = true) -> ScoreFormat.MSCX
                head.contains("<score-partwise", ignoreCase = true) ||
                    head.contains("<score-timewise", ignoreCase = true) -> ScoreFormat.MUSIC_XML
                else -> null
            }
        }
    }
}

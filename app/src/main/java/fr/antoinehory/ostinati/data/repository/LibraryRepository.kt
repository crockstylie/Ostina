package fr.antoinehory.ostinati.data.repository

import android.content.Context
import androidx.room.withTransaction
import fr.antoinehory.ostinati.data.local.AppDatabase
import fr.antoinehory.ostinati.data.local.entity.PlaylistEntity
import fr.antoinehory.ostinati.data.local.entity.PlaylistItemEntity
import fr.antoinehory.ostinati.data.local.entity.ScoreEntity
import fr.antoinehory.ostinati.data.local.entity.TrustedPeerEntity
import fr.antoinehory.ostinati.data.storage.ScoreFileStorage
import fr.antoinehory.ostinati.domain.model.LibraryScore
import fr.antoinehory.ostinati.domain.model.PracticePreset
import fr.antoinehory.ostinati.domain.model.PracticePresetCodec
import fr.antoinehory.ostinati.domain.model.ScoreDocument
import fr.antoinehory.ostinati.domain.model.ScoreFormat
import fr.antoinehory.ostinati.domain.model.ScoreSummaryCalculator
import fr.antoinehory.ostinati.domain.model.Setlist
import fr.antoinehory.ostinati.domain.model.SetlistItem
import fr.antoinehory.ostinati.domain.parser.MuseScoreParser
import fr.antoinehory.ostinati.domain.parser.MusicXmlParser
import fr.antoinehory.ostinati.domain.parser.MusicXmlSerializer
import fr.antoinehory.ostinati.domain.parser.ScoreArchiveExtractor
import fr.antoinehory.ostinati.domain.parser.XmlTextDecoder
import fr.antoinehory.ostinati.domain.storage.BatchImportDetail
import fr.antoinehory.ostinati.domain.storage.BatchImportEntry
import fr.antoinehory.ostinati.domain.storage.BatchImportOptions
import fr.antoinehory.ostinati.domain.storage.BatchImportProgress
import fr.antoinehory.ostinati.domain.storage.BatchImportReport
import fr.antoinehory.ostinati.domain.storage.ContentHasher
import fr.antoinehory.ostinati.domain.storage.OstinatiPackageManifest
import fr.antoinehory.ostinati.domain.storage.OstinatiPackagePlaylistEntry
import fr.antoinehory.ostinati.domain.storage.OstinatiPackageScoreEntry
import fr.antoinehory.ostinati.domain.storage.OstinatiPackageTrustedPeerEntry
import fr.antoinehory.ostinati.domain.storage.OstinatiPackageType
import fr.antoinehory.ostinati.domain.storage.OstinatiPackageZip
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Résultat d'import dans la bibliothèque locale (partition simple, doublon ou paquet `.ostinati`). */
sealed interface LibraryImportResult {
    data class SingleScore(val score: LibraryScore, val document: ScoreDocument, val canonicalXml: String) : LibraryImportResult
    data class Duplicate(val existing: LibraryScore) : LibraryImportResult
    data class PackageImported(
        val scores: List<LibraryScore>,
        val createdPlaylistId: String?,
        val skippedDuplicates: Int = 0
    ) : LibraryImportResult
    data class Failure(val message: String, val cause: Throwable? = null) : LibraryImportResult
}

/**
 * Source de vérité unique de la Bibliothèque, des Setlists, des Presets et des paquets `.ostinati`.
 */
class LibraryRepository(
    private val database: AppDatabase,
    private val fileStorage: ScoreFileStorage,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val scoreDao = database.scoreDao()
    private val playlistDao = database.playlistDao()
    private val trustedPeerDao = database.trustedPeerDao()

    val trustedPeersFlow: Flow<List<TrustedPeerEntity>> = trustedPeerDao.observeAll()

    val scoresFlow: Flow<List<LibraryScore>> = scoreDao.observeAll().map { entities ->
        entities.map(::toDomain)
    }

    val groupTagsFlow: Flow<List<String>> = combine(
        scoreDao.observeGroupTags(),
        playlistDao.observeGroupTags()
    ) { scoreTags, playlistTags ->
        (scoreTags + playlistTags)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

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

    /** Importe une partition (`.musicxml/.xml/.mxl/.mscz/.mscx`) ou un paquet `.ostinati`. */
    suspend fun importFile(
        fileName: String,
        bytes: ByteArray,
        groupTag: String = ""
    ): LibraryImportResult = withContext(Dispatchers.IO) {
        runCatching {
            val lower = fileName.lowercase()
            if (lower.endsWith(".ostinati")) {
                return@runCatching importOstinatiPackage(bytes, fallbackGroupTag = groupTag)
            }
            val contentHash = ContentHasher.sha256Hex(bytes)
            val existing = scoreDao.getByContentHash(contentHash)
            if (existing != null) {
                return@runCatching LibraryImportResult.Duplicate(toDomain(existing))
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
                canonicalXml = canonicalXml,
                contentHash = contentHash,
                groupTag = groupTag,
                preset = PracticePreset()
            )
            LibraryImportResult.SingleScore(saved, doc, canonicalXml)
        }.getOrElse { err ->
            LibraryImportResult.Failure(err.message ?: "Import failed", err)
        }
    }

    /**
     * Importe un lot de partitions (99+ fichiers, dossiers SAF, archives `.zip` ou `.ostinati`).
     * Déduplique via SHA-256 (`content_hash`), ignore les fichiers non musicaux et crée
     * optionnellement une Setlist regroupant les partitions importées.
     */
    suspend fun importBatch(
        entries: List<BatchImportEntry>,
        options: BatchImportOptions,
        onProgress: (BatchImportProgress) -> Unit = {}
    ): BatchImportReport = withContext(Dispatchers.IO) {
        val importedIds = mutableListOf<String>()
        val duplicates = mutableListOf<BatchImportDetail>()
        val errors = mutableListOf<BatchImportDetail>()
        var ignoredCount = 0

        // Déplier les archives .zip multi-partitions avant de compter la progression totale
        val workQueue = mutableListOf<BatchImportEntry>()
        for (entry in entries) {
            val lower = entry.fileName.lowercase()
            if (lower.endsWith(".zip")) {
                val extracted = ScoreArchiveExtractor.extractAllScoreEntries(entry.bytes)
                extracted.onSuccess { inner ->
                    if (inner.isEmpty()) {
                        ignoredCount++
                    } else {
                        inner.forEach { (innerName, innerBytes) ->
                            workQueue.add(BatchImportEntry(innerName.substringAfterLast('/'), innerBytes))
                        }
                    }
                }.onFailure { err ->
                    errors.add(BatchImportDetail(entry.fileName, err.message ?: "Invalid ZIP archive"))
                }
            } else if (isSupportedImportFileName(lower)) {
                workQueue.add(entry)
            } else {
                ignoredCount++
            }
        }

        val total = workQueue.size
        val normalizedTag = options.groupTag.trim()

        workQueue.forEachIndexed { index, entry ->
            onProgress(
                BatchImportProgress(
                    currentIndex = index + 1,
                    totalCount = total,
                    currentFileName = entry.fileName
                )
            )
            val lower = entry.fileName.lowercase()
            if (lower.endsWith(".ostinati")) {
                runCatching {
                    val pkg = importOstinatiPackage(entry.bytes, fallbackGroupTag = normalizedTag)
                    if (pkg is LibraryImportResult.PackageImported) {
                        importedIds.addAll(pkg.scores.map { it.id })
                        repeat(pkg.skippedDuplicates) {
                            duplicates.add(BatchImportDetail(entry.fileName, "Duplicate inside .ostinati package"))
                        }
                    }
                }.onFailure { err ->
                    errors.add(BatchImportDetail(entry.fileName, err.message ?: "Invalid .ostinati package"))
                }
            } else {
                when (val res = importFile(entry.fileName, entry.bytes, groupTag = normalizedTag)) {
                    is LibraryImportResult.SingleScore -> {
                        importedIds.add(res.score.id)
                    }
                    is LibraryImportResult.Duplicate -> {
                        duplicates.add(BatchImportDetail(entry.fileName, res.existing.title))
                    }
                    is LibraryImportResult.PackageImported -> {
                        importedIds.addAll(res.scores.map { it.id })
                        repeat(res.skippedDuplicates) {
                            duplicates.add(BatchImportDetail(entry.fileName, "Duplicate inside package"))
                        }
                    }
                    is LibraryImportResult.Failure -> {
                        errors.add(BatchImportDetail(entry.fileName, res.message))
                    }
                }
            }
        }

        var createdSetlistName: String? = null
        if (options.createSetlist && importedIds.isNotEmpty()) {
            val name = options.setlistName.trim()
                .ifEmpty { normalizedTag.ifEmpty { "Import (${importedIds.size})" } }
            createPlaylist(
                name = name,
                groupTag = normalizedTag,
                initialScoreIds = importedIds
            )
            createdSetlistName = name
        }

        BatchImportReport(
            importedCount = importedIds.size,
            duplicateCount = duplicates.size,
            ignoredCount = ignoredCount,
            errorCount = errors.size,
            createdSetlistName = createdSetlistName,
            importedScoreIds = importedIds,
            duplicates = duplicates,
            errors = errors
        )
    }

    private suspend fun importOstinatiPackage(
        zipBytes: ByteArray,
        fallbackGroupTag: String
    ): LibraryImportResult {
        val extracted = OstinatiPackageZip.unpack(zipBytes).getOrThrow()
        val imported = mutableListOf<LibraryScore>()
        val playlistScoreIds = mutableListOf<String>()
        val originalIdToLocalId = LinkedHashMap<String, String>()
        var skippedDuplicates = 0
        val defaultGroup = extracted.manifest.groupTag.ifBlank { fallbackGroupTag }

        for (item in extracted.scores) {
            val hash = item.entry.contentHash.ifBlank { ContentHasher.sha256Hex(item.fileBytes) }
            val existing = scoreDao.getByContentHash(hash)
            if (existing != null) {
                skippedDuplicates++
                originalIdToLocalId[item.entry.id] = existing.id
                playlistScoreIds.add(existing.id)
                continue
            }
            val (doc, canonicalXml) = parseScoreBytes(item.entry.format, item.fileBytes)
            val newId = UUID.randomUUID().toString()
            val saved = persistScore(
                id = newId,
                doc = doc.copy(
                    title = item.entry.title.ifBlank { doc.title },
                    composer = item.entry.composer.ifBlank { doc.composer }
                ),
                format = item.entry.format,
                bytes = item.fileBytes,
                canonicalXml = canonicalXml,
                contentHash = hash,
                groupTag = item.entry.groupTag.ifBlank { defaultGroup },
                preset = item.entry.preset.copy(lastMeasureIndex = item.entry.lastMeasureIndex),
                isFavorite = item.entry.isFavorite
            )
            originalIdToLocalId[item.entry.id] = saved.id
            imported.add(saved)
            playlistScoreIds.add(saved.id)
        }

        // Restauration des Setlists incluses (GROUP ou LIBRARY_BACKUP)
        var createdPlaylistId: String? = null
        if (extracted.manifest.playlists.isNotEmpty()) {
            for (plEntry in extracted.manifest.playlists) {
                val mappedIds = plEntry.scoreIds.mapNotNull { originalIdToLocalId[it] }
                if (mappedIds.isNotEmpty()) {
                    val pl = createPlaylist(
                        name = plEntry.name,
                        groupTag = plEntry.groupTag.ifBlank { defaultGroup },
                        initialScoreIds = mappedIds
                    )
                    if (createdPlaylistId == null) createdPlaylistId = pl.id
                }
            }
        } else if (extracted.manifest.type == OstinatiPackageType.PLAYLIST && playlistScoreIds.isNotEmpty()) {
            val pl = createPlaylist(
                name = extracted.manifest.title,
                groupTag = defaultGroup,
                initialScoreIds = playlistScoreIds
            )
            createdPlaylistId = pl.id
        }

        // Restauration des amis de confiance inclus (LIBRARY_BACKUP)
        for (peer in extracted.manifest.trustedPeers) {
            trustedPeerDao.upsert(
                TrustedPeerEntity(
                    peerId = peer.peerId,
                    displayName = peer.displayName,
                    instrumentLabel = peer.instrumentLabel,
                    trustedSince = peer.trustedSince,
                    lastSeenAt = peer.lastSeenAt
                )
            )
        }

        return LibraryImportResult.PackageImported(imported, createdPlaylistId, skippedDuplicates)
    }

    private suspend fun persistScore(
        id: String,
        doc: ScoreDocument,
        format: ScoreFormat,
        bytes: ByteArray,
        canonicalXml: String,
        contentHash: String,
        groupTag: String,
        preset: PracticePreset,
        isFavorite: Boolean = false
    ): LibraryScore {
        val summary = ScoreSummaryCalculator.compute(doc)
        val relativePath = fileStorage.saveScoreBytes(id, format, bytes)
        val cachedXmlPath = fileStorage.saveCachedXml(id, canonicalXml)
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
            presetJson = PracticePresetCodec.encode(preset),
            contentHash = contentHash,
            cachedXmlPath = cachedXmlPath,
            isFavorite = isFavorite
        )
        scoreDao.upsert(entity)
        return toDomain(entity)
    }

    suspend fun getScoreById(scoreId: String): LibraryScore? =
        scoreDao.getById(scoreId)?.let(::toDomain)

    suspend fun readScoreBytes(score: LibraryScore): Result<ByteArray> =
        fileStorage.readScoreBytes(score.relativeFilePath)

    /**
     * Charge la partition en privilégiant le cache MusicXML canonique (`cachedXmlPath`) pour une
     * ouverture instantanée sans perte. En cas de cache absent (ex. partition migrée depuis v1),
     * re-parse l'original intact et régénère le cache silencieusement.
     */
    suspend fun parseStoredScore(score: LibraryScore): Result<Pair<ScoreDocument, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cachedPath = score.cachedXmlPath
                val isCurrentCacheVersion = !cachedPath.isNullOrBlank() &&
                    cachedPath.startsWith(ScoreFileStorage.CACHE_PREFIX)
                if (isCurrentCacheVersion) {
                    val cachedXml = fileStorage.readCachedXml(cachedPath!!).getOrNull()
                    if (!cachedXml.isNullOrBlank()) {
                        val doc = MusicXmlParser.parse(cachedXml, score.format)
                        return@runCatching doc to cachedXml
                    }
                }
                val bytes = fileStorage.readScoreBytes(score.relativeFilePath).getOrThrow()
                val parsed = parseScoreBytes(score.format, bytes)
                val newCachePath = runCatching {
                    fileStorage.saveCachedXml(score.id, parsed.second)
                }.getOrNull()
                if (newCachePath != null) {
                    if (!cachedPath.isNullOrBlank() && cachedPath != newCachePath) {
                        fileStorage.deleteScoreFile(cachedPath)
                    }
                    scoreDao.updateCachedXmlPath(score.id, newCachePath)
                }
                if (score.contentHash.isBlank()) {
                    scoreDao.updateContentHash(score.id, ContentHasher.sha256Hex(bytes))
                }
                parsed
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

    /** Réinitialise les réglages de travail (preset + position) sans toucher aux métadonnées ni aux stats. */
    suspend fun resetScorePreset(scoreId: String) {
        scoreDao.updatePreset(
            scoreId = scoreId,
            presetJson = PracticePresetCodec.encode(PracticePreset()),
            lastMeasureIndex = 0,
            lastOpenedAt = clock()
        )
    }

    suspend fun updateScoreGroupTag(scoreId: String, groupTag: String) {
        scoreDao.updateGroupTag(scoreId, groupTag.trim())
    }

    suspend fun updateScoresGroupTag(scoreIds: Collection<String>, groupTag: String) {
        if (scoreIds.isEmpty()) return
        scoreDao.updateGroupTags(scoreIds.toList(), groupTag.trim())
    }

    suspend fun setScoreFavorite(scoreId: String, isFavorite: Boolean) {
        scoreDao.updateFavorite(scoreId, isFavorite)
    }

    suspend fun setScoresFavorite(scoreIds: Collection<String>, isFavorite: Boolean) {
        if (scoreIds.isEmpty()) return
        scoreDao.updateFavorites(scoreIds.toList(), isFavorite)
    }

    suspend fun updateScoreMetadata(
        scoreId: String,
        title: String,
        composer: String,
        groupTag: String,
        instrumentsSummary: String
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        scoreDao.updateMetadata(
            scoreId = scoreId,
            title = cleanTitle,
            composer = composer.trim(),
            groupTag = groupTag.trim(),
            instrumentsSummary = instrumentsSummary.trim()
        )
    }

    suspend fun recordPlayStats(
        scoreId: String,
        incrementPlayCount: Boolean,
        addedPracticeSec: Long,
        playedAt: Long = clock()
    ) {
        val playDelta = if (incrementPlayCount) 1 else 0
        val safeSec = addedPracticeSec.coerceAtLeast(0L)
        if (playDelta == 0 && safeSec == 0L) return
        scoreDao.recordPlayStats(
            scoreId = scoreId,
            playDelta = playDelta,
            addedSec = safeSec,
            playedAt = playedAt
        )
    }

    suspend fun resetScoreStats(scoreId: String) {
        scoreDao.resetStats(scoreId)
    }

    suspend fun deleteScore(scoreId: String) {
        val existing = scoreDao.getById(scoreId) ?: return
        scoreDao.deleteById(scoreId)
        fileStorage.deleteScoreFile(existing.relativeFilePath)
        existing.cachedXmlPath?.let { fileStorage.deleteScoreFile(it) }
    }

    suspend fun deleteScores(scoreIds: Collection<String>) = withContext(Dispatchers.IO) {
        if (scoreIds.isEmpty()) return@withContext
        val targets = scoreIds.mapNotNull { scoreDao.getById(it) }
        scoreDao.deleteByIds(targets.map { it.id })
        targets.forEach { existing ->
            fileStorage.deleteScoreFile(existing.relativeFilePath)
            existing.cachedXmlPath?.let { fileStorage.deleteScoreFile(it) }
        }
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

    /** Renomme atomiquement un groupe dans les tables `scores` et `playlists`. */
    suspend fun renameGroupTag(oldTag: String, newTag: String) {
        val oldClean = oldTag.trim()
        val newClean = newTag.trim()
        if (oldClean.isEmpty() || newClean.isEmpty() || oldClean.equals(newClean, ignoreCase = false)) return
        val now = clock()
        database.withTransaction {
            scoreDao.renameGroupTag(oldClean, newClean)
            playlistDao.renameGroupTag(oldClean, newClean, now)
        }
    }

    suspend fun getScoreByContentHash(contentHash: String): LibraryScore? {
        if (contentHash.isBlank()) return null
        return scoreDao.getByContentHash(contentHash)?.let(::toDomain)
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
        addScoresToPlaylist(playlistId, listOf(scoreId))
    }

    suspend fun addScoresToPlaylist(playlistId: String, scoreIds: Collection<String>) {
        if (scoreIds.isEmpty()) return
        val existing = playlistDao.getItemsForPlaylist(playlistId).sortedBy { it.position }
        val existingSet = existing.map { it.scoreId }.toSet()
        val toAdd = scoreIds.filterNot { it in existingSet }.distinct()
        if (toAdd.isEmpty()) return
        setPlaylistScores(playlistId, existing.map { it.scoreId } + toAdd)
    }

    /** Exporte une partition (+ preset) dans un fichier temporaire `.ostinati` prêt au partage. */
    suspend fun exportScorePackage(scoreId: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val entity = scoreDao.getById(scoreId) ?: error("Score not found")
            val score = toDomain(entity)
            val bytes = fileStorage.readScoreBytes(score.relativeFilePath).getOrThrow()
            val entryPath = "${OstinatiPackageManifest.SCORES_DIR}${OstinatiPackageZip.sanitizeFileName(score.title)}.${score.format.extension}"
            val manifest = OstinatiPackageManifest(
                type = OstinatiPackageType.SCORE,
                title = score.title,
                groupTag = score.groupTag,
                exportedAtEpochMs = clock(),
                scores = listOf(
                    OstinatiPackageScoreEntry(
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
            val zipBytes = OstinatiPackageZip.pack(manifest, mapOf(entryPath to bytes))
            fileStorage.writeExportPackage(score.title, zipBytes)
        }
    }

    /** Exporte une Setlist complète (+ presets de chaque partition) dans un fichier `.ostinati`. */
    suspend fun exportPlaylistPackage(setlist: Setlist): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val entries = mutableListOf<OstinatiPackageScoreEntry>()
            val files = LinkedHashMap<String, ByteArray>()
            setlist.items.forEachIndexed { idx, item ->
                val s = item.score
                val bytes = fileStorage.readScoreBytes(s.relativeFilePath).getOrThrow()
                val safeTitle = OstinatiPackageZip.sanitizeFileName(s.title, "score_$idx")
                val entryPath = "${OstinatiPackageManifest.SCORES_DIR}${idx.toString().padStart(2, '0')}_$safeTitle.${s.format.extension}"
                entries.add(
                    OstinatiPackageScoreEntry(
                        id = s.id,
                        title = s.title,
                        composer = s.composer,
                        groupTag = s.groupTag,
                        format = s.format,
                        entryPath = entryPath,
                        preset = s.preset,
                        isFavorite = s.isFavorite,
                        contentHash = s.contentHash,
                        lastMeasureIndex = s.lastMeasureIndex
                    )
                )
                files[entryPath] = bytes
            }
            val manifest = OstinatiPackageManifest(
                type = OstinatiPackageType.PLAYLIST,
                title = setlist.name,
                groupTag = setlist.groupTag,
                exportedAtEpochMs = clock(),
                scores = entries,
                playlists = listOf(
                    OstinatiPackagePlaylistEntry(
                        id = setlist.id,
                        name = setlist.name,
                        groupTag = setlist.groupTag,
                        scoreIds = setlist.items.map { it.scoreId },
                        createdAtEpochMs = setlist.createdAtEpochMs,
                        updatedAtEpochMs = setlist.updatedAtEpochMs
                    )
                )
            )
            val zipBytes = OstinatiPackageZip.pack(manifest, files)
            fileStorage.writeExportPackage(setlist.name, zipBytes)
        }
    }

    /** Exporte un Groupe complet (toutes ses partitions + ses setlists). */
    suspend fun exportGroupPackage(groupTag: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanGroup = groupTag.trim()
            val allScores = scoresFlow.first().filter { it.groupTag.equals(cleanGroup, ignoreCase = true) }
            val allSetlists = setlistsFlow.first().filter { it.groupTag.equals(cleanGroup, ignoreCase = true) }
            val neededScores = (allScores + allSetlists.flatMap { pl -> pl.items.map { it.score } })
                .distinctBy { it.id }
            val (entries, files) = packScores(neededScores)
            val manifest = OstinatiPackageManifest(
                type = OstinatiPackageType.GROUP,
                title = cleanGroup.ifEmpty { "Ostinati Group" },
                groupTag = cleanGroup,
                exportedAtEpochMs = clock(),
                scores = entries,
                playlists = allSetlists.map { pl ->
                    OstinatiPackagePlaylistEntry(
                        id = pl.id,
                        name = pl.name,
                        groupTag = pl.groupTag,
                        scoreIds = pl.items.map { it.scoreId },
                        createdAtEpochMs = pl.createdAtEpochMs,
                        updatedAtEpochMs = pl.updatedAtEpochMs
                    )
                }
            )
            val zipBytes = OstinatiPackageZip.pack(manifest, files)
            fileStorage.writeExportPackage("group_${cleanGroup.ifEmpty { "ostinati" }}", zipBytes)
        }
    }

    /** Exporte une sélection multiple de partitions (+ presets) dans un paquet `.ostinati`. */
    suspend fun exportScoresPackage(
        scores: List<LibraryScore>,
        title: String = "Ostinati Selection"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(scores.isNotEmpty()) { "No scores selected" }
            val (entries, files) = packScores(scores)
            val manifest = OstinatiPackageManifest(
                type = if (scores.size == 1) OstinatiPackageType.SCORE else OstinatiPackageType.GROUP,
                title = title,
                groupTag = scores.firstOrNull()?.groupTag.orEmpty(),
                exportedAtEpochMs = clock(),
                scores = entries
            )
            val zipBytes = OstinatiPackageZip.pack(manifest, files)
            fileStorage.writeExportPackage(title, zipBytes)
        }
    }

    /** Exporte une sauvegarde intégrale de la bibliothèque (.ostinati). */
    suspend fun exportFullLibraryBackup(includeTrustedPeers: Boolean = true): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val allScores = scoresFlow.first()
                val allSetlists = setlistsFlow.first()
                val peers = if (includeTrustedPeers) trustedPeerDao.observeAll().first() else emptyList()
                val (entries, files) = packScores(allScores)
                val manifest = OstinatiPackageManifest(
                    type = OstinatiPackageType.LIBRARY_BACKUP,
                    title = "Ostinati Backup",
                    groupTag = "",
                    exportedAtEpochMs = clock(),
                    scores = entries,
                    playlists = allSetlists.map { pl ->
                        OstinatiPackagePlaylistEntry(
                            id = pl.id,
                            name = pl.name,
                            groupTag = pl.groupTag,
                            scoreIds = pl.items.map { it.scoreId },
                            createdAtEpochMs = pl.createdAtEpochMs,
                            updatedAtEpochMs = pl.updatedAtEpochMs
                        )
                    },
                    trustedPeers = peers.map { p ->
                        OstinatiPackageTrustedPeerEntry(
                            peerId = p.peerId,
                            displayName = p.displayName,
                            instrumentLabel = p.instrumentLabel,
                            trustedSince = p.trustedSince,
                            lastSeenAt = p.lastSeenAt
                        )
                    }
                )
                val zipBytes = OstinatiPackageZip.pack(manifest, files)
                fileStorage.writeExportPackage("ostinati_backup", zipBytes)
            }
        }

    /** Construit un paquet `.ostinati` filtré pour le Delta Sync Nearby (uniquement les hash manquants). */
    suspend fun buildOstinatiBytesForHashes(
        hashes: List<String>,
        type: OstinatiPackageType,
        title: String,
        groupTag: String
    ): ByteArray? = withContext(Dispatchers.IO) {
        val hashSet = hashes.filter { it.isNotBlank() }.toSet()
        val matchingScores = scoresFlow.first().filter { s ->
            hashSet.isEmpty() || s.contentHash in hashSet
        }
        if (matchingScores.isEmpty() && type == OstinatiPackageType.SCORE) return@withContext null
        val (entries, files) = packScores(matchingScores)
        val manifest = OstinatiPackageManifest(
            type = type,
            title = title,
            groupTag = groupTag,
            exportedAtEpochMs = clock(),
            scores = entries
        )
        OstinatiPackageZip.pack(manifest, files)
    }

    suspend fun getAllContentHashes(): Set<String> = withContext(Dispatchers.IO) {
        scoresFlow.first().mapNotNull { it.contentHash.takeIf(String::isNotBlank) }.toSet()
    }

    suspend fun isPeerTrusted(peerId: String): Boolean = trustedPeerDao.getById(peerId) != null

    suspend fun setPeerTrusted(peerId: String, displayName: String, instrumentLabel: String, trusted: Boolean) {
        if (trusted) {
            val now = clock()
            trustedPeerDao.upsert(
                TrustedPeerEntity(
                    peerId = peerId,
                    displayName = displayName,
                    instrumentLabel = instrumentLabel,
                    trustedSince = now,
                    lastSeenAt = now
                )
            )
        } else {
            trustedPeerDao.deleteById(peerId)
        }
    }

    private suspend fun packScores(
        scores: List<LibraryScore>
    ): Pair<List<OstinatiPackageScoreEntry>, Map<String, ByteArray>> {
        val entries = mutableListOf<OstinatiPackageScoreEntry>()
        val files = LinkedHashMap<String, ByteArray>()
        scores.forEachIndexed { idx, s ->
            val bytes = fileStorage.readScoreBytes(s.relativeFilePath).getOrThrow()
            val safeTitle = OstinatiPackageZip.sanitizeFileName(s.title, "score_$idx")
            val entryPath = "${OstinatiPackageManifest.SCORES_DIR}${idx.toString().padStart(3, '0')}_$safeTitle.${s.format.extension}"
            entries.add(
                OstinatiPackageScoreEntry(
                    id = s.id,
                    title = s.title,
                    composer = s.composer,
                    groupTag = s.groupTag,
                    format = s.format,
                    entryPath = entryPath,
                    preset = s.preset,
                    isFavorite = s.isFavorite,
                    contentHash = s.contentHash,
                    lastMeasureIndex = s.lastMeasureIndex
                )
            )
            files[entryPath] = bytes
        }
        return entries to files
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
            preset = PracticePresetCodec.decode(e.presetJson),
            contentHash = e.contentHash,
            cachedXmlPath = e.cachedXmlPath,
            isFavorite = e.isFavorite,
            playCount = e.playCount,
            totalPracticeSec = e.totalPracticeSec,
            lastPlayedAtEpochMs = e.lastPlayedAt
        )
    }

    companion object {
        private val SUPPORTED_EXTENSIONS = setOf("musicxml", "xml", "mxl", "mscz", "mscx", "ostinati")

        fun isSupportedImportFileName(fileName: String): Boolean {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return ext in SUPPORTED_EXTENSIONS
        }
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

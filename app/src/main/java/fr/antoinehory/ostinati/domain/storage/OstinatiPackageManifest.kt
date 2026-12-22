package fr.antoinehory.ostinati.domain.storage

import fr.antoinehory.ostinati.domain.model.MiniJson
import fr.antoinehory.ostinati.domain.model.PracticePreset
import fr.antoinehory.ostinati.domain.model.PracticePresetCodec
import fr.antoinehory.ostinati.domain.model.ScoreFormat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Type de contenu embarqué dans un paquet portable `.ostinati`. */
enum class OstinatiPackageType { SCORE, PLAYLIST, GROUP, LIBRARY_BACKUP }

/** Entrée décrivant une partition incluse dans un paquet `.ostinati`. */
data class OstinatiPackageScoreEntry(
    val id: String,
    val title: String,
    val composer: String,
    val groupTag: String,
    val format: ScoreFormat,
    val entryPath: String,
    val preset: PracticePreset,
    val isFavorite: Boolean = false,
    val contentHash: String = "",
    val lastMeasureIndex: Int = 0
)

/** Entrée décrivant une Setlist ordonnée dans un paquet `.ostinati` (groupe ou sauvegarde complète). */
data class OstinatiPackagePlaylistEntry(
    val id: String,
    val name: String,
    val groupTag: String = "",
    val scoreIds: List<String> = emptyList(),
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

/** Entrée décrivant un ami de confiance inclus optionnellement dans une sauvegarde complète. */
data class OstinatiPackageTrustedPeerEntry(
    val peerId: String,
    val displayName: String,
    val instrumentLabel: String,
    val trustedSince: Long = 0L,
    val lastSeenAt: Long = 0L
)

/** Manifeste JSON (`manifest.json`) racine d'une archive portable `.ostinati`. */
data class OstinatiPackageManifest(
    val version: Int = CURRENT_VERSION,
    val type: OstinatiPackageType = OstinatiPackageType.SCORE,
    val title: String,
    val groupTag: String = "",
    val exportedAtEpochMs: Long = 0L,
    val scores: List<OstinatiPackageScoreEntry> = emptyList(),
    val playlists: List<OstinatiPackagePlaylistEntry> = emptyList(),
    val trustedPeers: List<OstinatiPackageTrustedPeerEntry> = emptyList()
) {
    companion object {
        const val CURRENT_VERSION = 2
        const val MANIFEST_FILE = "manifest.json"
        const val SCORES_DIR = "scores/"
        const val MAX_ENTRIES = 1024
        const val MAX_SINGLE_ENTRY_BYTES = 20L * 1024L * 1024L // 20 Mo
        const val MAX_TOTAL_BYTES = 256L * 1024L * 1024L // 256 Mo
    }
}

/** Partition extraite d'un paquet `.ostinati` avec ses octets MusicXML/MSCZ bruts. */
data class ExtractedOstinatiScore(
    val entry: OstinatiPackageScoreEntry,
    val fileBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExtractedOstinatiScore) return false
        return entry == other.entry && fileBytes.contentEquals(other.fileBytes)
    }

    override fun hashCode(): Int {
        var result = entry.hashCode()
        result = 31 * result + fileBytes.contentHashCode()
        return result
    }
}

/** Résultat complet de l'extraction sécurisée d'un paquet `.ostinati`. */
data class ExtractedOstinatiPackage(
    val manifest: OstinatiPackageManifest,
    val scores: List<ExtractedOstinatiScore>
)

/** Sérialiseur/désérialiseur ZIP sécurisé (protection Zip Slip & Zip Bomb) pour `.ostinati`. */
object OstinatiPackageZip {

    fun encodeManifest(manifest: OstinatiPackageManifest): String {
        val map = linkedMapOf<String, Any?>(
            "version" to manifest.version,
            "type" to manifest.type.name,
            "title" to manifest.title,
            "groupTag" to manifest.groupTag,
            "exportedAtEpochMs" to manifest.exportedAtEpochMs,
            "scores" to manifest.scores.map { entry ->
                linkedMapOf<String, Any?>(
                    "id" to entry.id,
                    "title" to entry.title,
                    "composer" to entry.composer,
                    "groupTag" to entry.groupTag,
                    "format" to entry.format.name,
                    "entryPath" to entry.entryPath,
                    "presetJson" to PracticePresetCodec.encode(entry.preset),
                    "isFavorite" to entry.isFavorite,
                    "contentHash" to entry.contentHash,
                    "lastMeasureIndex" to entry.lastMeasureIndex
                )
            },
            "playlists" to manifest.playlists.map { pl ->
                linkedMapOf<String, Any?>(
                    "id" to pl.id,
                    "name" to pl.name,
                    "groupTag" to pl.groupTag,
                    "scoreIds" to pl.scoreIds,
                    "createdAtEpochMs" to pl.createdAtEpochMs,
                    "updatedAtEpochMs" to pl.updatedAtEpochMs
                )
            },
            "trustedPeers" to manifest.trustedPeers.map { peer ->
                linkedMapOf<String, Any?>(
                    "peerId" to peer.peerId,
                    "displayName" to peer.displayName,
                    "instrumentLabel" to peer.instrumentLabel,
                    "trustedSince" to peer.trustedSince,
                    "lastSeenAt" to peer.lastSeenAt
                )
            }
        )
        return MiniJson.stringify(map)
    }

    @Suppress("UNCHECKED_CAST")
    fun decodeManifest(json: String): OstinatiPackageManifest {
        val map = MiniJson.parseObject(json)
        val version = (map["version"] as? Number)?.toInt() ?: 1
        val type = runCatching {
            OstinatiPackageType.valueOf((map["type"] as? String) ?: "SCORE")
        }.getOrDefault(OstinatiPackageType.SCORE)
        val title = (map["title"] as? String)?.trim().orEmpty().ifEmpty { "Ostinati package" }
        val groupTag = (map["groupTag"] as? String)?.trim().orEmpty()
        val exportedAt = (map["exportedAtEpochMs"] as? Number)?.toLong() ?: 0L
        val scoresRaw = map["scores"] as? List<Map<String, Any?>> ?: emptyList()

        val scores = scoresRaw.mapNotNull { s ->
            val id = (s["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val entryPath = (s["entryPath"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            requireSafeRelativePath(entryPath)
            val format = runCatching {
                ScoreFormat.valueOf((s["format"] as? String) ?: "MUSIC_XML")
            }.getOrDefault(ScoreFormat.MUSIC_XML)
            val presetJson = s["presetJson"] as? String
            OstinatiPackageScoreEntry(
                id = id,
                title = (s["title"] as? String)?.trim().orEmpty().ifEmpty { id },
                composer = (s["composer"] as? String)?.trim().orEmpty(),
                groupTag = (s["groupTag"] as? String)?.trim().orEmpty(),
                format = format,
                entryPath = entryPath,
                preset = PracticePresetCodec.decode(presetJson),
                isFavorite = (s["isFavorite"] as? Boolean) ?: false,
                contentHash = (s["contentHash"] as? String)?.trim().orEmpty(),
                lastMeasureIndex = (s["lastMeasureIndex"] as? Number)?.toInt() ?: 0
            )
        }

        val playlistsRaw = map["playlists"] as? List<Map<String, Any?>> ?: emptyList()
        val playlists = playlistsRaw.mapNotNull { p ->
            val id = (p["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val name = (p["name"] as? String)?.trim().orEmpty().ifEmpty { id }
            val scoreIds = (p["scoreIds"] as? List<Any?>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()
            OstinatiPackagePlaylistEntry(
                id = id,
                name = name,
                groupTag = (p["groupTag"] as? String)?.trim().orEmpty(),
                scoreIds = scoreIds,
                createdAtEpochMs = (p["createdAtEpochMs"] as? Number)?.toLong() ?: 0L,
                updatedAtEpochMs = (p["updatedAtEpochMs"] as? Number)?.toLong() ?: 0L
            )
        }

        val peersRaw = map["trustedPeers"] as? List<Map<String, Any?>> ?: emptyList()
        val trustedPeers = peersRaw.mapNotNull { p ->
            val peerId = (p["peerId"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            OstinatiPackageTrustedPeerEntry(
                peerId = peerId,
                displayName = (p["displayName"] as? String)?.trim().orEmpty().ifEmpty { peerId },
                instrumentLabel = (p["instrumentLabel"] as? String)?.trim().orEmpty(),
                trustedSince = (p["trustedSince"] as? Number)?.toLong() ?: 0L,
                lastSeenAt = (p["lastSeenAt"] as? Number)?.toLong() ?: 0L
            )
        }

        return OstinatiPackageManifest(
            version = version,
            type = type,
            title = title,
            groupTag = groupTag,
            exportedAtEpochMs = exportedAt,
            scores = scores,
            playlists = playlists,
            trustedPeers = trustedPeers
        )
    }

    /** Construit les octets d'une archive ZIP `.ostinati`. */
    fun pack(
        manifest: OstinatiPackageManifest,
        scoreFilesByEntryPath: Map<String, ByteArray>
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            zos.putNextEntry(ZipEntry(OstinatiPackageManifest.MANIFEST_FILE))
            zos.write(encodeManifest(manifest).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            for (score in manifest.scores) {
                requireSafeRelativePath(score.entryPath)
                val bytes = scoreFilesByEntryPath[score.entryPath]
                    ?: throw IllegalArgumentException("Missing score bytes for ${score.entryPath}")
                zos.putNextEntry(ZipEntry(score.entryPath))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /**
     * Extrait une archive `.ostinati` avec protection stricte contre :
     * - **Zip Slip** (`../`, chemins absolus, backslashes Windows, lecteurs `C:\`)
     * - **Zip Bomb** (limite nombre d'entrées, taille par fichier et taille totale)
     */
    fun unpack(zipBytes: ByteArray): Result<ExtractedOstinatiPackage> = runCatching {
        val files = LinkedHashMap<String, ByteArray>()
        var entryCount = 0
        var totalBytes = 0L

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > OstinatiPackageManifest.MAX_ENTRIES) {
                    throw SecurityException("Too many entries in .ostinati archive (>$entryCount)")
                }
                val entryName = entry.name
                requireSafeRelativePath(entryName)

                if (!entry.isDirectory) {
                    val buf = ByteArray(8192)
                    val baos = ByteArrayOutputStream()
                    var entryBytes = 0L
                    while (true) {
                        val read = zis.read(buf)
                        if (read <= 0) break
                        entryBytes += read
                        totalBytes += read
                        if (entryBytes > OstinatiPackageManifest.MAX_SINGLE_ENTRY_BYTES) {
                            throw SecurityException("Entry exceeds max size: $entryName")
                        }
                        if (totalBytes > OstinatiPackageManifest.MAX_TOTAL_BYTES) {
                            throw SecurityException("Archive exceeds max total decompressed size")
                        }
                        baos.write(buf, 0, read)
                    }
                    files[entryName] = baos.toByteArray()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val manifestBytes = files[OstinatiPackageManifest.MANIFEST_FILE]
            ?: throw IllegalArgumentException("Missing ${OstinatiPackageManifest.MANIFEST_FILE} in .ostinati archive")
        val manifest = decodeManifest(manifestBytes.toString(Charsets.UTF_8))

        val extractedScores = manifest.scores.map { scoreEntry ->
            requireSafeRelativePath(scoreEntry.entryPath)
            val bytes = files[scoreEntry.entryPath]
                ?: throw IllegalArgumentException("Missing score file ${scoreEntry.entryPath} in .ostinati archive")
            ExtractedOstinatiScore(scoreEntry, bytes)
        }

        ExtractedOstinatiPackage(manifest, extractedScores)
    }

    /**
     * Valide qu'un chemin interne ZIP est strictement relatif et ne peut pas s'échapper du dossier cible.
     */
    fun requireSafeRelativePath(rawPath: String) {
        if (rawPath.isBlank()) {
            throw SecurityException("Empty ZIP entry path")
        }
        if (rawPath.contains('\u0000')) {
            throw SecurityException("Null byte in ZIP entry path: $rawPath")
        }
        if (rawPath.contains('\\')) {
            throw SecurityException("Backslash forbidden in ZIP entry path: $rawPath")
        }
        if (rawPath.startsWith("/") || Regex("^[A-Za-z]:").containsMatchIn(rawPath)) {
            throw SecurityException("Absolute path forbidden in ZIP entry: $rawPath")
        }
        val segments = rawPath.split('/')
        if (segments.any { it == ".." }) {
            throw SecurityException("Path traversal (Zip Slip) detected: $rawPath")
        }
    }

    /** Nettoie un nom de fichier pour générer un chemin `.ostinati` sûr. */
    fun sanitizeFileName(raw: String, fallback: String = "score"): String {
        val cleaned = raw
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_', '.', '-')
            .take(48)
        return cleaned.ifEmpty { fallback }
    }
}

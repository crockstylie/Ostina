package fr.antoinehory.ostina.data.storage

import android.content.Context
import fr.antoinehory.ostina.domain.model.ScoreFormat
import fr.antoinehory.ostina.domain.storage.OstinaPackageZip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Gestionnaire de fichiers privés pour les partitions (`filesDir/scores/`) et les exports `.ostina`
 * (`cacheDir/exports/`). Garantit l'absence de chemins absolus dangereux / Zip Slip.
 */
class ScoreFileStorage(context: Context) {

    private val scoresDir: File = File(context.filesDir, SCORES_FOLDER).apply { mkdirs() }
    private val exportsDir: File = File(context.cacheDir, EXPORTS_FOLDER).apply { mkdirs() }

    /** Sauvegarde les octets d'une partition originale et retourne son chemin relatif sécurisé. */
    suspend fun saveScoreBytes(scoreId: String, format: ScoreFormat, bytes: ByteArray): String =
        withContext(Dispatchers.IO) {
            val safeId = OstinaPackageZip.sanitizeFileName(scoreId, fallback = "score")
            val fileName = "$safeId.${format.extension}"
            val target = resolveSafeChild(scoresDir, fileName)
            target.writeBytes(bytes)
            fileName
        }

    /** Sauvegarde le MusicXML canonique en cache pour une ouverture instantanée sans perte. */
    suspend fun saveCachedXml(scoreId: String, canonicalXml: String): String =
        withContext(Dispatchers.IO) {
            val safeId = OstinaPackageZip.sanitizeFileName(scoreId, fallback = "score")
            val fileName = "$CACHE_PREFIX$safeId.musicxml"
            val target = resolveSafeChild(scoresDir, fileName)
            target.writeText(canonicalXml, Charsets.UTF_8)
            fileName
        }

    /** Lit le MusicXML canonique mis en cache s'il est disponible. */
    suspend fun readCachedXml(relativeFilePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = resolveSafeChild(scoresDir, relativeFilePath)
                if (!file.exists()) error("Cached XML file not found: $relativeFilePath")
                file.readText(Charsets.UTF_8)
            }
        }

    /** Lit les octets d'une partition stockée localement. */
    suspend fun readScoreBytes(relativeFilePath: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = resolveSafeChild(scoresDir, relativeFilePath)
                if (!file.exists()) error("Score file not found: $relativeFilePath")
                file.readBytes()
            }
        }

    /** Supprime un fichier partition privé (source ou cache). */
    suspend fun deleteScoreFile(relativeFilePath: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = resolveSafeChild(scoresDir, relativeFilePath)
                file.exists() && file.delete()
            }.getOrDefault(false)
        }

    /** Écrit un paquet `.ostina` temporaire dans `cacheDir/exports/` pour la feuille de partage. */
    suspend fun writeExportPackage(baseName: String, ostinaBytes: ByteArray): File =
        withContext(Dispatchers.IO) {
            val safeName = OstinaPackageZip.sanitizeFileName(baseName, fallback = "ostina_export")
            val target = resolveSafeChild(exportsDir, "$safeName.ostina")
            target.writeBytes(ostinaBytes)
            target
        }

    private fun resolveSafeChild(baseDir: File, relativeName: String): File {
        OstinaPackageZip.requireSafeRelativePath(relativeName)
        val baseCanonical = baseDir.canonicalFile
        val candidate = File(baseCanonical, relativeName).canonicalFile
        if (!candidate.path.startsWith(baseCanonical.path + File.separator) && candidate != baseCanonical) {
            throw SecurityException("Path traversal blocked: $relativeName")
        }
        return candidate
    }

    companion object {
        private const val SCORES_FOLDER = "scores"
        private const val EXPORTS_FOLDER = "exports"
        /** Version du cache MusicXML canonique (fix régression Lot 8) : invalide les anciens `cache_v3_`. */
        const val CACHE_PREFIX = "cache_v4_"
    }
}

package fr.antoinehory.ostinati.domain.parser

import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.nio.charset.Charset
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Extracteur ZIP pur JVM et sécurisé (protection Zip Slip & limite de taille)
 * pour les archives compressées `.mxl` (MusicXML) et `.mscz` (MuseScore).
 */
object ScoreArchiveExtractor {

    private const val MAX_UNCOMPRESSED_BYTES = 25L * 1024 * 1024 // 25 Mo

    /** Extrait le fichier XML principal d'une archive `.mxl` ou `.mscz`. */
    fun extractMainXml(archiveBytes: ByteArray, preferredExtensions: Set<String>): Result<Pair<String, String>> {
        return runCatching {
            val normalizedExtensions = preferredExtensions.map { it.lowercase() }.toSet()
            val entries = readZipEntries(archiveBytes)

            // 1. Rechercher META-INF/container.xml (insensible à la casse)
            val containerBytes = entries.entries.firstOrNull { (name, _) ->
                name.equals("META-INF/container.xml", ignoreCase = true)
            }?.value

            if (containerBytes != null) {
                val rootFiles = runCatching { parseContainerRootFiles(containerBytes) }.getOrDefault(emptyList())
                val matchedFromContainer = rootFiles
                    .mapNotNull { rawPath -> findEntryByContainerPath(entries, rawPath) }
                    .filter { (name, _) -> isCandidateScoreEntry(name, normalizedExtensions) }
                    .distinctBy { it.first }
                    .minByOrNull { (name, _) -> rankScoreEntry(name) }

                if (matchedFromContainer != null) {
                    return@runCatching matchedFromContainer.first to XmlTextDecoder.decode(matchedFromContainer.second)
                }
            }

            // 2. Fallback : meilleur fichier portant une extension attendue (racine avant Excerpts/Thumbnails)
            val fallback = entries.entries
                .filter { (name, _) -> isCandidateScoreEntry(name, normalizedExtensions) }
                .minByOrNull { (name, _) -> rankScoreEntry(name) }
                ?: error("No valid score XML found inside archive")

            fallback.key to XmlTextDecoder.decode(fallback.value)
        }
    }

    /**
     * Extrait toutes les partitions (`.musicxml`, `.xml`, `.mxl`, `.mscz`, `.mscx`, `.ostinati`)
     * contenues dans une archive `.zip` multi-partitions, avec protection Zip Slip & Zip Bomb.
     * Les fichiers non musicaux (PDF, TXT, images, `META-INF/`, `__MACOSX/`) sont ignorés.
     */
    fun extractAllScoreEntries(
        archiveBytes: ByteArray,
        allowedExtensions: Set<String> = SUPPORTED_BATCH_EXTENSIONS,
        maxTotalBytes: Long = MAX_BATCH_UNCOMPRESSED_BYTES
    ): Result<List<Pair<String, ByteArray>>> {
        return runCatching {
            val normalized = allowedExtensions.map { it.lowercase() }.toSet()
            val entries = readZipEntries(archiveBytes, maxTotalBytes)
            entries.entries
                .filter { (name, _) ->
                    val ext = name.substringAfterLast('.', "").lowercase()
                    ext in normalized &&
                        !name.startsWith("META-INF/", ignoreCase = true) &&
                        !name.startsWith("__MACOSX/", ignoreCase = true) &&
                        !name.substringAfterLast('/').startsWith("._")
                }
                .map { (name, bytes) -> name to bytes }
        }
    }

    /** Lit les entrées ZIP en UTF-8, avec repli ISO-8859-1 pour les noms non-UTF-8 (accents legacy). */
    private fun readZipEntries(
        archiveBytes: ByteArray,
        maxTotalBytes: Long = MAX_UNCOMPRESSED_BYTES
    ): LinkedHashMap<String, ByteArray> {
        return try {
            readZipEntriesWithCharset(archiveBytes, Charsets.UTF_8, maxTotalBytes)
        } catch (_: IllegalArgumentException) {
            readZipEntriesWithCharset(archiveBytes, Charsets.ISO_8859_1, maxTotalBytes)
        } catch (_: java.util.zip.ZipException) {
            readZipEntriesWithCharset(archiveBytes, Charsets.ISO_8859_1, maxTotalBytes)
        }
    }

    private const val MAX_BATCH_UNCOMPRESSED_BYTES = 128 * 1024 * 1024L // 128 Mo
    private val SUPPORTED_BATCH_EXTENSIONS = setOf("musicxml", "xml", "mxl", "mscz", "mscx", "ostinati")

    private fun readZipEntriesWithCharset(
        archiveBytes: ByteArray,
        charset: Charset,
        maxTotalBytes: Long
    ): LinkedHashMap<String, ByteArray> {
        val entries = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0L

        ZipInputStream(ByteArrayInputStream(archiveBytes), charset).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val safeName = sanitizeEntryName(entry.name)
                if (!entry.isDirectory && safeName != null) {
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    while (true) {
                        val read = zis.read(chunk)
                        if (read <= 0) break
                        totalBytes += read
                        require(totalBytes <= maxTotalBytes) {
                            "Archive exceeds maximum allowed size ($maxTotalBytes bytes)"
                        }
                        buffer.write(chunk, 0, read)
                    }
                    entries[safeName] = buffer.toByteArray()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return entries
    }

    private fun isCandidateScoreEntry(name: String, normalizedExtensions: Set<String>): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in normalizedExtensions && !name.startsWith("META-INF/", ignoreCase = true)
    }

    /**
     * Classe les candidats par priorité :
     * 0 = fichier à la racine (ex. `Ma Partition.mscx`, `score.mscx`)
     * 1 = sous-dossier normal (ex. `scores/main.musicxml`)
     * 2 = sous-dossier secondaire (`Excerpts/`, `Thumbnails/`)
     */
    private fun rankScoreEntry(name: String): Int {
        if ('/' !in name) return 0
        val topFolder = name.substringBefore('/').lowercase()
        return if (topFolder == "excerpts" || topFolder == "thumbnails" || topFolder == "meta-inf") {
            2
        } else {
            1
        }
    }

    private fun findEntryByContainerPath(
        entries: Map<String, ByteArray>,
        rawPath: String
    ): Pair<String, ByteArray>? {
        val candidates = listOf(
            sanitizeEntryName(rawPath),
            sanitizeEntryName(decodePercentEncoding(rawPath))
        ).filterNotNull().distinct()

        for (candidate in candidates) {
            entries[candidate]?.let { return candidate to it }
        }
        for (candidate in candidates) {
            entries.entries.firstOrNull { (name, _) ->
                name.equals(candidate, ignoreCase = true)
            }?.let { return it.key to it.value }
        }
        return null
    }

    /** Décode uniquement les séquences `%XX` en UTF-8 en préservant le caractère `+` littéral. */
    private fun decodePercentEncoding(raw: String): String {
        if ('%' !in raw) return raw
        val out = ByteArrayOutputStream(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '%' && i + 2 < raw.length) {
                val hi = raw[i + 1].digitToIntOrNull(16)
                val lo = raw[i + 2].digitToIntOrNull(16)
                if (hi != null && lo != null) {
                    out.write((hi shl 4) or lo)
                    i += 3
                    continue
                }
            }
            out.write(ch.toString().toByteArray(Charsets.UTF_8))
            i++
        }
        return out.toString(Charsets.UTF_8.name())
    }

    /** Rejette toute entrée contenant une traversée de chemin (Zip Slip). */
    internal fun sanitizeEntryName(rawName: String): String? {
        val normalized = rawName.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty()) return null
        val segments = normalized.split('/')
        if (segments.any { it == ".." || it.isEmpty() || it == "." }) return null
        return normalized
    }

    private fun parseContainerRootFiles(containerBytes: ByteArray): List<String> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        val builder = factory.newDocumentBuilder().apply {
            setEntityResolver { _, _ -> InputSource(StringReader("")) }
        }
        val doc = builder.parse(ByteArrayInputStream(containerBytes))
        val rootFiles = doc.getElementsByTagName("rootfile")
        val paths = mutableListOf<String>()
        for (i in 0 until rootFiles.length) {
            val elem = rootFiles.item(i) as? Element ?: continue
            val fullPath = elem.getAttribute("full-path")
            if (fullPath.isNotBlank()) {
                paths += fullPath
            }
        }
        return paths
    }
}

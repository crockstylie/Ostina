package fr.antoinehory.ostinati.data.storage

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Erreurs explicites lors de la validation ou de l'import d'une SoundFont `.sf2`. */
sealed interface SoundFontValidationError {
    data object FileTooSmall : SoundFontValidationError
    data class FileTooLarge(val sizeBytes: Long, val maxBytes: Long) : SoundFontValidationError
    data object InvalidRiffHeader : SoundFontValidationError
    data class IoFailure(val message: String) : SoundFontValidationError
}

/** Résultat d'import d'une SoundFont personnalisée. */
sealed interface SoundFontImportResult {
    data class Success(val entry: SoundFontEntry, val bytes: ByteArray) : SoundFontImportResult
    data class Failure(val error: SoundFontValidationError) : SoundFontImportResult
}

/** Entrée persistée représentant une SoundFont disponible (embarquée ou importée). */
data class SoundFontEntry(
    val id: String,
    val displayName: String,
    val fileName: String,
    val sizeBytes: Long,
    val isBuiltIn: Boolean
)

/**
 * Validateur pur (sans dépendance Android) de l'en-tête binaire RIFF `sfbk` d'une banque `.sf2`.
 * Vérifie la signature `bytes[0..3] == "RIFF"` et `bytes[8..11] == "sfbk"` ainsi qu'une taille saine.
 */
object SoundFontValidator {
    const val MIN_SF2_BYTES: Long = 12L
    const val MAX_SF2_BYTES: Long = 150L * 1024L * 1024L // 150 Mo max (garde-fou OOM)

    fun validate(bytes: ByteArray, maxBytes: Long = MAX_SF2_BYTES): SoundFontValidationError? {
        val size = bytes.size.toLong()
        if (size < MIN_SF2_BYTES) return SoundFontValidationError.FileTooSmall
        if (size > maxBytes) return SoundFontValidationError.FileTooLarge(size, maxBytes)

        val isRiff = bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        val isSfbk = bytes[8] == 's'.code.toByte() &&
            bytes[9] == 'f'.code.toByte() &&
            bytes[10] == 'b'.code.toByte() &&
            bytes[11] == 'k'.code.toByte()

        return if (isRiff && isSfbk) null else SoundFontValidationError.InvalidRiffHeader
    }
}

/**
 * Gestionnaire des SoundFonts personnalisées (`.sf2`) dans le stockage privé de l'application.
 * Toutes les opérations d'E/S s'exécutent impérativement sur [Dispatchers.IO].
 */
class SoundFontStorage(
    private val context: Context
) {
    private val soundFontsDir: File
        get() = File(context.filesDir, DIRECTORY_NAME).apply { mkdirs() }

    /** Liste la banque embarquée par défaut ainsi que toutes les `.sf2` importées. */
    suspend fun listSoundFonts(): List<SoundFontEntry> = withContext(Dispatchers.IO) {
        val builtIn = SoundFontEntry(
            id = BUILT_IN_ID,
            displayName = BUILT_IN_DISPLAY_NAME,
            fileName = BUILT_IN_ASSET_PATH,
            sizeBytes = 0L,
            isBuiltIn = true
        )
        val custom = soundFontsDir.listFiles { file ->
            file.isFile && file.extension.equals("sf2", ignoreCase = true)
        }?.sortedBy { it.name.lowercase() }?.map { file ->
            SoundFontEntry(
                id = file.name,
                displayName = file.nameWithoutExtension.substringAfter("__", file.nameWithoutExtension),
                fileName = file.name,
                sizeBytes = file.length(),
                isBuiltIn = false
            )
        }.orEmpty()
        listOf(builtIn) + custom
    }

    /**
     * Valide la signature binaire RIFF `sfbk` et copie la SoundFont `.sf2` dans l'espace privé.
     */
    suspend fun importSoundFont(displayName: String, bytes: ByteArray): SoundFontImportResult =
        withContext(Dispatchers.IO) {
            val validationError = SoundFontValidator.validate(bytes)
            if (validationError != null) {
                return@withContext SoundFontImportResult.Failure(validationError)
            }

            runCatching {
                val safeLabel = displayName
                    .substringBeforeLast('.')
                    .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                    .trim()
                    .ifEmpty { "CustomSoundFont" }
                    .take(48)
                val storedName = "${UUID.randomUUID().toString().take(8)}__$safeLabel.sf2"
                val target = File(soundFontsDir, storedName)
                val canonicalDir = soundFontsDir.canonicalPath
                check(target.canonicalPath.startsWith(canonicalDir)) { "Invalid destination path" }
                target.writeBytes(bytes)
                SoundFontImportResult.Success(
                    entry = SoundFontEntry(
                        id = storedName,
                        displayName = safeLabel,
                        fileName = storedName,
                        sizeBytes = bytes.size.toLong(),
                        isBuiltIn = false
                    ),
                    bytes = bytes
                )
            }.getOrElse { err ->
                SoundFontImportResult.Failure(
                    SoundFontValidationError.IoFailure(err.message ?: "Failed to save SoundFont")
                )
            }
        }

    /** Charge les octets de la SoundFont sélectionnée (ou la banque embarquée par défaut). */
    suspend fun loadSoundFontBytes(entryId: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            if (entryId == BUILT_IN_ID) {
                context.assets.open(BUILT_IN_ASSET_PATH).use { it.readBytes() }
            } else {
                val file = File(soundFontsDir, entryId)
                val canonicalDir = soundFontsDir.canonicalPath
                require(file.canonicalPath.startsWith(canonicalDir)) { "Invalid SoundFont path" }
                require(file.exists() && file.isFile) { "SoundFont not found: $entryId" }
                val bytes = file.readBytes()
                val err = SoundFontValidator.validate(bytes)
                require(err == null) { "Corrupted SoundFont: $err" }
                bytes
            }
        }
    }

    /** Supprime une SoundFont personnalisée importée (refuse la suppression de la banque embarquée). */
    suspend fun deleteCustomSoundFont(entryId: String): Boolean = withContext(Dispatchers.IO) {
        if (entryId == BUILT_IN_ID) return@withContext false
        val file = File(soundFontsDir, entryId)
        val canonicalDir = soundFontsDir.canonicalPath
        if (!file.canonicalPath.startsWith(canonicalDir)) return@withContext false
        file.exists() && file.delete()
    }

    companion object {
        const val DIRECTORY_NAME = "soundfonts"
        const val BUILT_IN_ID = "builtin_timgm6mb"
        const val BUILT_IN_DISPLAY_NAME = "TimGM6mb (GM)"
        const val BUILT_IN_ASSET_PATH = "soundfonts/TimGM6mb.sf2"
    }
}

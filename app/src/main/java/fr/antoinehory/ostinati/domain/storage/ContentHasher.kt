package fr.antoinehory.ostinati.domain.storage

import java.security.MessageDigest

/**
 * Utilitaire pur Kotlin/JVM pour calculer l'empreinte SHA-256 hexadécimale d'un fichier partition
 * afin d'assurer une déduplication fiable dans la bibliothèque locale.
 */
object ContentHasher {

    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    /** Retourne l'empreinte SHA-256 en minuscules (64 caractères hexadécimaux). */
    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val out = CharArray(digest.size * 2)
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            out[i * 2] = HEX_CHARS[v ushr 4]
            out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(out)
    }
}

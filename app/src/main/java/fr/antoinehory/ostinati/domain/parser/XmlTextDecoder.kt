package fr.antoinehory.ostinati.domain.parser

import java.nio.charset.Charset

/**
 * Décodeur texte XML pur Kotlin gérant les BOM UTF-8, UTF-16 LE et UTF-16 BE
 * afin d'éviter `SAXParseException: Content is not allowed in prolog` sur Android Expat.
 */
object XmlTextDecoder {

    fun decode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val text = when {
            bytes.size >= 3 &&
                bytes[0] == 0xEF.toByte() &&
                bytes[1] == 0xBB.toByte() &&
                bytes[2] == 0xBF.toByte() -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            bytes.size >= 2 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xFE.toByte() -> String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16LE"))
            bytes.size >= 2 &&
                bytes[0] == 0xFE.toByte() &&
                bytes[1] == 0xFF.toByte() -> String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16BE"))
            else -> String(bytes, Charsets.UTF_8)
        }
        return text.trimStart('\uFEFF')
    }
}

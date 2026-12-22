package fr.antoinehory.ostina.domain.music

import fr.antoinehory.ostina.domain.parser.childElements
import fr.antoinehory.ostina.domain.parser.firstChildElement
import fr.antoinehory.ostina.domain.parser.firstChildText
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.io.StringWriter
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/** Métadonnées d'affichage d'une partie MusicXML (nombre de portées détectées). */
data class PartStaffInfo(
    val partId: String,
    val name: String,
    val staffCount: Int
)

/**
 * Filtre DOM MusicXML **in-place** pur Kotlin (zéro `android.*`).
 *
 * Permet de n'afficher qu'un sous-ensemble de `<part>` (et de `<staff>` pour les partitions
 * piano 2 portées) dans le SVG Verovio, tout en laissant le document complet intact pour
 * la synthèse MIDI et le mode Focus 1 clic.
 */
object MusicXmlPartFilter {

    /** Retourne les parties et leur nombre de portées (1-based) dans l'ordre du `<part-list>`. */
    fun inspectPartStaves(xml: String): List<PartStaffInfo> {
        val doc = parseDom(xml)
        val root = doc.documentElement ?: return emptyList()
        val namesById = mutableMapOf<String, String>()
        root.firstChildElement("part-list")?.childElements("score-part")?.forEach { sp ->
            val id = sp.getAttribute("id")
            if (id.isNotBlank()) {
                namesById[id] = sp.firstChildText("part-name")?.trim().orEmpty()
            }
        }
        return root.childElements("part").map { part ->
            val id = part.getAttribute("id")
            val staffCount = detectStaffCount(part)
            PartStaffInfo(
                partId = id,
                name = namesById[id].orEmpty().ifBlank { id },
                staffCount = staffCount
            )
        }
    }

    /**
     * Filtre le MusicXML pour ne conserver que les `<part>` présents dans [visiblePartIds]
     * et, pour chaque partie figurant dans [visibleStavesByPartId], uniquement les numéros de
     * portée (1-based) spécifiés.
     *
     * Garde-fous :
     * - si aucun `<part>` ne correspond à [visiblePartIds], retourne [xml] inchangé (jamais de partition vide) ;
     * - si toutes les parties et portées sont visibles, retourne [xml] inchangé (chemin rapide zéro allocation DOM).
     */
    fun filter(
        xml: String,
        visiblePartIds: Set<String>,
        visibleStavesByPartId: Map<String, Set<Int>> = emptyMap()
    ): String {
        if (visiblePartIds.isEmpty()) return xml

        val doc = parseDom(xml)
        val root = doc.documentElement ?: return xml
        val parts = root.childElements("part")
        if (parts.isEmpty()) return xml

        val allPartIds = parts.map { it.getAttribute("id") }.filter { it.isNotBlank() }.toSet()
        val keptPartIds = allPartIds.intersect(visiblePartIds)
        if (keptPartIds.isEmpty()) return xml

        val needsPartFiltering = keptPartIds.size < allPartIds.size
        val needsStaffFiltering = visibleStavesByPartId.any { (partId, staves) ->
            partId in keptPartIds && staves.isNotEmpty()
        }
        if (!needsPartFiltering && !needsStaffFiltering) {
            return xml
        }

        // 1. Filtrer <part-list>
        root.firstChildElement("part-list")?.let { partList ->
            val toRemove = partList.childElements("score-part")
                .filter { it.getAttribute("id") !in keptPartIds }
            toRemove.forEach { partList.removeChild(it) }
            pruneEmptyPartGroups(partList)
        }

        // 2. Filtrer les <part> masquées
        parts.filter { it.getAttribute("id") !in keptPartIds }
            .forEach { root.removeChild(it) }

        // 3. Filtrer les <staff> pour les parties multi-portées (ex. piano 2 portées)
        for (part in root.childElements("part")) {
            val partId = part.getAttribute("id")
            val requestedStaves = visibleStavesByPartId[partId] ?: continue
            if (requestedStaves.isEmpty()) continue
            val totalStaves = detectStaffCount(part)
            if (totalStaves <= 1) continue
            val keptStaves = (1..totalStaves).filter { it in requestedStaves }
            if (keptStaves.isEmpty() || keptStaves.size == totalStaves) continue
            filterPartStavesInPlace(doc, part, keptStaves)
        }

        return serializeDom(doc)
    }

    private fun detectStaffCount(partElem: Element): Int {
        var maxStaff = 1
        for (measure in partElem.childElements("measure")) {
            measure.firstChildElement("attributes")?.firstChildText("staves")?.trim()?.toIntOrNull()?.let {
                if (it > maxStaff) maxStaff = it
            }
            for (note in measure.childElements("note")) {
                note.firstChildText("staff")?.trim()?.toIntOrNull()?.let {
                    if (it > maxStaff) maxStaff = it
                }
            }
        }
        return maxStaff
    }

    private fun filterPartStavesInPlace(
        doc: Document,
        partElem: Element,
        keptStaves: List<Int>
    ) {
        val remap = keptStaves.withIndex().associate { (idx, orig) -> orig to (idx + 1) }
        val singleStaff = keptStaves.size == 1

        for (measure in partElem.childElements("measure")) {
            // Met à jour <attributes>: <staves> et <clef number="...">
            measure.firstChildElement("attributes")?.let { attrs ->
                attrs.firstChildElement("staves")?.let { stavesEl ->
                    if (singleStaff) {
                        attrs.removeChild(stavesEl)
                    } else {
                        stavesEl.textContent = keptStaves.size.toString()
                    }
                }
                val clefs = attrs.childElements("clef")
                if (clefs.isNotEmpty()) {
                    for (clef in clefs) {
                        val origNum = clef.getAttribute("number").toIntOrNull() ?: 1
                        val newNum = remap[origNum]
                        if (newNum == null) {
                            attrs.removeChild(clef)
                        } else if (singleStaff) {
                            clef.removeAttribute("number")
                        } else {
                            clef.setAttribute("number", newNum.toString())
                        }
                    }
                }
            }

            // Recompose le contenu temporel de la mesure en supprimant proprement les portées masquées
            val children = mutableListOf<Element>()
            val nodes = measure.childNodes
            for (i in 0 until nodes.length) {
                val n = nodes.item(i)
                if (n is Element) children.add(n)
            }

            val toRemove = mutableListOf<Element>()
            var lastKeptNoteWasOnKeptStaff = true
            var cursor = 0
            var keptCursor = 0
            val pendingBackups = mutableListOf<Element>()

            for (el in children) {
                when (el.tagName) {
                    "note" -> {
                        val isChord = el.firstChildElement("chord") != null
                        val staffNum = el.firstChildText("staff")?.trim()?.toIntOrNull()
                        val duration = el.firstChildText("duration")?.trim()?.toIntOrNull() ?: 0
                        val keepNote = when {
                            isChord -> lastKeptNoteWasOnKeptStaff
                            staffNum == null -> 1 in remap
                            else -> staffNum in remap
                        }
                        if (!keepNote) {
                            toRemove.add(el)
                            if (!isChord) {
                                lastKeptNoteWasOnKeptStaff = false
                                cursor += duration
                            }
                        } else {
                            if (!isChord) {
                                lastKeptNoteWasOnKeptStaff = true
                                // Emit a single clean <backup> if we crossed back to an earlier voice position
                                if (pendingBackups.isNotEmpty()) {
                                    val delta = keptCursor - cursor
                                    if (delta > 0) {
                                        val backupEl = doc.createElement("backup")
                                        val durEl = doc.createElement("duration")
                                        durEl.textContent = delta.toString()
                                        backupEl.appendChild(durEl)
                                        measure.insertBefore(backupEl, el)
                                        keptCursor = cursor
                                    } else if (delta < 0) {
                                        val fwdEl = doc.createElement("forward")
                                        val durEl = doc.createElement("duration")
                                        durEl.textContent = (-delta).toString()
                                        fwdEl.appendChild(durEl)
                                        measure.insertBefore(fwdEl, el)
                                        keptCursor = cursor
                                    }
                                    pendingBackups.clear()
                                } else if (cursor > keptCursor) {
                                    val fwdEl = doc.createElement("forward")
                                    val durEl = doc.createElement("duration")
                                    durEl.textContent = (cursor - keptCursor).toString()
                                    fwdEl.appendChild(durEl)
                                    measure.insertBefore(fwdEl, el)
                                    keptCursor = cursor
                                }
                                cursor += duration
                                keptCursor += duration
                            }
                            el.firstChildElement("staff")?.let { staffEl ->
                                val orig = staffEl.textContent.trim().toIntOrNull() ?: 1
                                val mapped = remap[orig] ?: 1
                                if (singleStaff) {
                                    el.removeChild(staffEl)
                                } else {
                                    staffEl.textContent = mapped.toString()
                                }
                            }
                        }
                    }

                    "backup" -> {
                        val duration = el.firstChildText("duration")?.trim()?.toIntOrNull() ?: 0
                        cursor = (cursor - duration).coerceAtLeast(0)
                        pendingBackups.add(el)
                        toRemove.add(el)
                    }

                    "forward" -> {
                        val duration = el.firstChildText("duration")?.trim()?.toIntOrNull() ?: 0
                        cursor += duration
                        toRemove.add(el)
                    }

                    "direction" -> {
                        val staffNum = el.firstChildText("staff")?.trim()?.toIntOrNull()
                        if (staffNum != null && staffNum !in remap) {
                            toRemove.add(el)
                        } else if (staffNum != null) {
                            el.firstChildElement("staff")?.let { staffEl ->
                                if (singleStaff) {
                                    el.removeChild(staffEl)
                                } else {
                                    staffEl.textContent = (remap[staffNum] ?: 1).toString()
                                }
                            }
                        }
                    }
                }
            }

            toRemove.forEach { if (it.parentNode === measure) measure.removeChild(it) }
        }
    }

    /** Supprime les paires `<part-group type="start"/> ... <part-group type="stop"/>` devenues vides. */
    private fun pruneEmptyPartGroups(partList: Element) {
        var changed = true
        while (changed) {
            changed = false
            val kids = mutableListOf<Element>()
            val nodes = partList.childNodes
            for (i in 0 until nodes.length) {
                val n = nodes.item(i)
                if (n is Element) kids.add(n)
            }
            val startStack = ArrayDeque<Pair<String, Element>>()
            for (el in kids) {
                if (el.tagName == "part-group") {
                    val type = el.getAttribute("type").lowercase()
                    val num = el.getAttribute("number").ifBlank { "1" }
                    if (type == "start") {
                        startStack.addLast(num to el)
                    } else if (type == "stop") {
                        val matchIdx = startStack.indexOfLast { it.first == num }
                        if (matchIdx >= 0) {
                            val (_, startEl) = startStack.removeAt(matchIdx)
                            val startPos = kids.indexOf(startEl)
                            val stopPos = kids.indexOf(el)
                            val hasPartBetween = (startPos + 1 until stopPos).any { kids[it].tagName == "score-part" }
                            if (!hasPartBetween) {
                                partList.removeChild(startEl)
                                partList.removeChild(el)
                                changed = true
                                break
                            }
                        }
                    }
                }
            }
        }
    }

    private fun parseDom(xml: String): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        return factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
    }

    private fun serializeDom(doc: Document): String {
        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no")
            setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            setOutputProperty(OutputKeys.INDENT, "no")
        }
        val writer = StringWriter()
        transformer.transform(DOMSource(doc), StreamResult(writer))
        return writer.toString()
    }
}

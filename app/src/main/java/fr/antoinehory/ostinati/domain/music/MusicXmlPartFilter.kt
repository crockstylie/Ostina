package fr.antoinehory.ostinati.domain.music

import fr.antoinehory.ostinati.domain.model.StaffLabelsMode
import fr.antoinehory.ostinati.domain.parser.childElements
import fr.antoinehory.ostinati.domain.parser.firstChildElement
import fr.antoinehory.ostinati.domain.parser.firstChildText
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
        visibleStavesByPartId: Map<String, Set<Int>> = emptyMap(),
        staffLabelsMode: StaffLabelsMode = StaffLabelsMode.ALL_SYSTEMS
    ): String {
        val needsLabelFiltering = staffLabelsMode != StaffLabelsMode.ALL_SYSTEMS
        if (visiblePartIds.isEmpty() && !needsLabelFiltering) return xml

        val doc = parseDom(xml)
        val root = doc.documentElement ?: return xml
        val parts = root.childElements("part")
        if (parts.isEmpty()) return xml

        val allPartIds = parts.map { it.getAttribute("id") }.filter { it.isNotBlank() }.toSet()
        val keptPartIds = if (visiblePartIds.isEmpty()) allPartIds else allPartIds.intersect(visiblePartIds)
        if (keptPartIds.isEmpty()) return xml

        val needsPartFiltering = keptPartIds.size < allPartIds.size
        val needsStaffFiltering = visibleStavesByPartId.any { (partId, staves) ->
            partId in keptPartIds && staves.isNotEmpty()
        }
        if (!needsPartFiltering && !needsStaffFiltering && !needsLabelFiltering) {
            return xml
        }

        // 1. Filtrer <part-list>
        root.firstChildElement("part-list")?.let { partList ->
            val toRemove = partList.childElements("score-part")
                .filter { it.getAttribute("id") !in keptPartIds }
            toRemove.forEach { partList.removeChild(it) }
            if (needsLabelFiltering) {
                applyStaffLabelsMode(partList, staffLabelsMode)
            }
            pruneEmptyPartGroups(partList)
        }

        // 2. Migrer sans doublon les marqueurs système des <part> masquées vers la nouvelle 1re <part> visible
        val keptParts = parts.filter { it.getAttribute("id") in keptPartIds }
        val hiddenParts = parts.filter { it.getAttribute("id") !in keptPartIds }
        val newFirstVisiblePart = keptParts.firstOrNull()
        if (newFirstVisiblePart != null && hiddenParts.isNotEmpty()) {
            migrateSystemMarkers(doc, hiddenParts, newFirstVisiblePart)
        }

        // 3. Filtrer les <part> masquées
        hiddenParts.forEach { root.removeChild(it) }

        // 4. Filtrer les <staff> pour les parties multi-portées (ex. piano 2 portées)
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
                        val isSharedSystemDir = isSystemDirection(el)
                        if (staffNum != null && staffNum !in remap && !isSharedSystemDir) {
                            toRemove.add(el)
                        } else if (staffNum != null) {
                            el.firstChildElement("staff")?.let { staffEl ->
                                if (singleStaff || isSharedSystemDir && staffNum !in remap) {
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

    /**
     * Migre sans doublon les marqueurs de niveau système (reprises, voltas, bar-style spéciaux,
     * repères, tempo/métronome, Segno/Coda/D.C./D.S./Fine) des parties masquées vers la nouvelle
     * première partie visible (`ADR-018`). Les `<dynamics>` ne sont pas dupliquées.
     */
    private fun migrateSystemMarkers(
        doc: Document,
        hiddenParts: List<Element>,
        targetPart: Element
    ) {
        val targetMeasures = targetPart.childElements("measure")
        if (targetMeasures.isEmpty()) return

        for (hiddenPart in hiddenParts) {
            val sourceMeasures = hiddenPart.childElements("measure")
            val count = minOf(sourceMeasures.size, targetMeasures.size)
            for (mIdx in 0 until count) {
                val srcM = sourceMeasures[mIdx]
                val dstM = targetMeasures[mIdx]

                // A. Barlines système (repeat, ending, bar-style spécial)
                for (srcBl in srcM.childElements("barline")) {
                    val hasRepeat = srcBl.firstChildElement("repeat") != null
                    val hasEnding = srcBl.firstChildElement("ending") != null
                    val barStyle = srcBl.firstChildText("bar-style")?.trim()?.lowercase()
                    val hasSpecialStyle = barStyle == "light-heavy" || barStyle == "light-light"
                    if (!hasRepeat && !hasEnding && !hasSpecialStyle) continue

                    val loc = srcBl.getAttribute("location").ifBlank { "right" }
                    val existingBl = dstM.childElements("barline").firstOrNull {
                        it.getAttribute("location").ifBlank { "right" } == loc
                    }
                    if (existingBl == null) {
                        val imported = doc.importNode(srcBl, true) as Element
                        if (loc == "left") {
                            dstM.insertBefore(imported, dstM.firstChild)
                        } else {
                            dstM.appendChild(imported)
                        }
                    } else {
                        if (hasRepeat && existingBl.firstChildElement("repeat") == null) {
                            existingBl.appendChild(doc.importNode(srcBl.firstChildElement("repeat")!!, true))
                        }
                        if (hasEnding && existingBl.firstChildElement("ending") == null) {
                            existingBl.appendChild(doc.importNode(srcBl.firstChildElement("ending")!!, true))
                        }
                        if (hasSpecialStyle && existingBl.firstChildElement("bar-style") == null) {
                            existingBl.appendChild(doc.importNode(srcBl.firstChildElement("bar-style")!!, true))
                        }
                    }
                }

                // B. Directions de niveau système (sans dupliquer ni écraser les <dynamics> propres à la partie cible)
                val existingDirKeys = dstM.childElements("direction")
                    .mapNotNull { systemDirectionKey(it) }
                    .toMutableSet()
                val insertionAnchor = dstM.firstChildElement("note")
                for (srcDir in srcM.childElements("direction")) {
                    val key = systemDirectionKey(srcDir) ?: continue
                    if (key in existingDirKeys) continue
                    val clone = doc.importNode(srcDir, true) as Element
                    clone.firstChildElement("staff")?.let { clone.removeChild(it) }
                    if (insertionAnchor != null) {
                        dstM.insertBefore(clone, insertionAnchor)
                    } else {
                        dstM.appendChild(clone)
                    }
                    existingDirKeys.add(key)
                }
            }
        }
    }

    private fun isSystemDirection(dirElem: Element): Boolean = systemDirectionKey(dirElem) != null

    /**
     * Retourne une clé de déduplication si la `<direction>` est de niveau système, ou `null`
     * sinon (ex. `<dynamics>` individuelles non migrées pour éviter tout doublon).
     */
    private fun systemDirectionKey(dirElem: Element): String? {
        val dirType = dirElem.firstChildElement("direction-type")
        dirType?.firstChildText("rehearsal")?.trim()?.takeIf { it.isNotEmpty() }?.let {
            return "rehearsal:$it"
        }
        dirType?.firstChildElement("metronome")?.let {
            return "metronome:${it.textContent?.trim().orEmpty()}"
        }
        dirElem.firstChildElement("sound")?.getAttribute("tempo")?.trim()?.takeIf { it.isNotEmpty() }?.let {
            return "tempo:$it"
        }
        if (dirType?.firstChildElement("segno") != null) return "segno"
        if (dirType?.firstChildElement("coda") != null) return "coda"
        dirType?.firstChildText("words")?.trim()?.takeIf { it.isNotEmpty() }?.let { words ->
            val lw = words.lowercase()
            if (lw.contains("d.c.") || lw.contains("da capo") ||
                lw.contains("d.s.") || lw.contains("dal segno") ||
                lw == "fine" || lw.contains("to coda") || lw.contains("al coda")
            ) {
                return "nav:$lw"
            }
        }
        return null
    }

    /**
     * Applique [StaffLabelsMode] aux `<score-part>` dans `displayMusicXml` (sans altérer le MIDI).
     * - [StaffLabelsMode.FIRST_SYSTEM_ONLY] : supprime/vide `<part-abbreviation>` et `<part-abbreviation-display>`.
     * - [StaffLabelsMode.HIDDEN] : supprime/vide `<part-name>`, `<part-name-display>`, `<part-abbreviation>`, `<part-abbreviation-display>`.
     */
    private fun applyStaffLabelsMode(partList: Element, mode: StaffLabelsMode) {
        if (mode == StaffLabelsMode.ALL_SYSTEMS) return
        val tagsToStrip = when (mode) {
            StaffLabelsMode.FIRST_SYSTEM_ONLY -> listOf("part-abbreviation", "part-abbreviation-display")
            StaffLabelsMode.HIDDEN -> listOf(
                "part-name",
                "part-name-display",
                "part-abbreviation",
                "part-abbreviation-display"
            )
            StaffLabelsMode.ALL_SYSTEMS -> emptyList()
        }
        for (sp in partList.childElements("score-part")) {
            for (tag in tagsToStrip) {
                for (el in sp.childElements(tag)) {
                    if (tag == "part-name") {
                        // Conserve la balise <part-name/> vide (requise par la DTD MusicXML) pour compatibilité Verovio
                        el.textContent = ""
                    } else {
                        sp.removeChild(el)
                    }
                }
            }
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

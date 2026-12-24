package fr.antoinehory.ostinati.domain.storage

/** Fichier brut en attente d'import dans un lot (ex. SAF multiple, dossier, `.zip`). */
data class BatchImportEntry(
    val fileName: String,
    val bytes: ByteArray
)

/** Options configurables avant de lancer un import en lot (ou unitaire depuis la Bibliothèque). */
data class BatchImportOptions(
    val groupTag: String = "",
    val createSetlist: Boolean = false,
    val setlistName: String = "",
    /** Identifiant d'une Setlist existante dans laquelle ajouter les partitions importées (Lot 10.6). */
    val targetPlaylistId: String? = null
)

/** Progression temps réel de l'importeur en lot (`Import X / N…`). */
data class BatchImportProgress(
    val currentIndex: Int,
    val totalCount: Int,
    val currentFileName: String
) {
    val fraction: Float
        get() = if (totalCount <= 0) 0f else (currentIndex.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
}

/** Détail d'un fichier en erreur ou doublon ignoré lors d'un import en lot. */
data class BatchImportDetail(
    val fileName: String,
    val reason: String
)

/** Rapport récapitulatif affiché à la fin d'un import en lot. */
data class BatchImportReport(
    val importedCount: Int,
    val duplicateCount: Int,
    val ignoredCount: Int,
    val errorCount: Int,
    val createdSetlistName: String? = null,
    val importedScoreIds: List<String> = emptyList(),
    val duplicates: List<BatchImportDetail> = emptyList(),
    val errors: List<BatchImportDetail> = emptyList()
) {
    val hasIssues: Boolean get() = errorCount > 0 || duplicateCount > 0
}

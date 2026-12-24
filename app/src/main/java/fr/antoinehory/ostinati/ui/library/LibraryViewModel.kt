package fr.antoinehory.ostinati.ui.library

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.antoinehory.ostinati.data.repository.LibraryImportResult
import fr.antoinehory.ostinati.data.repository.LibraryRepository
import fr.antoinehory.ostinati.domain.model.LibraryScore
import fr.antoinehory.ostinati.domain.model.LibrarySortMode
import fr.antoinehory.ostinati.domain.model.Setlist
import fr.antoinehory.ostinati.domain.storage.BatchImportDetail
import fr.antoinehory.ostinati.domain.storage.BatchImportEntry
import fr.antoinehory.ostinati.domain.storage.BatchImportOptions
import fr.antoinehory.ostinati.domain.storage.BatchImportProgress
import fr.antoinehory.ostinati.domain.storage.BatchImportReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Source paresseuse pour l'import en lot (ne charge les octets qu'un fichier à la fois).
 * Évite de bloquer l'UI et de saturer la RAM lors de l'import d'un dossier Google Drive (99+ fichiers).
 */
data class BatchImportSource(
    val fileName: String,
    val readBytes: suspend () -> Result<ByteArray>
)

/** État immuable de la Bibliothèque & des Setlists (Room Single Source of Truth). */
data class LibraryUiState(
    val allScores: List<LibraryScore> = emptyList(),
    val filteredScores: List<LibraryScore> = emptyList(),
    val groupTags: List<String> = emptyList(),
    val selectedGroupTag: String? = null,
    val favoritesOnly: Boolean = false,
    val searchQuery: String = "",
    val sortMode: LibrarySortMode = LibrarySortMode.RECENT,
    val resumeScore: LibraryScore? = null,
    val setlists: List<Setlist> = emptyList(),
    val selectedPlaylistGroupTag: String? = null,
    val filteredSetlists: List<Setlist> = emptyList(),
    val selectedScoreIds: Set<String> = emptySet(),
    val isImporting: Boolean = false,
    val pendingBatchSources: List<BatchImportSource>? = null,
    val pendingBatchDefaultSetlistName: String = "",
    val batchImportProgress: BatchImportProgress? = null,
    val batchImportReport: BatchImportReport? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val isSelectionMode: Boolean get() = selectedScoreIds.isNotEmpty()
}

sealed interface LibraryEvent {
    data class OpenScore(val score: LibraryScore) : LibraryEvent
    data class ShareOstinatiFile(val file: File, val title: String) : LibraryEvent
}

class LibraryViewModel : ViewModel() {

    private var repository: LibraryRepository? = null
    private var batchImportJob: Job? = null

    private val searchQuery = MutableStateFlow("")
    private val selectedGroup = MutableStateFlow<String?>(null)
    private val favoritesOnly = MutableStateFlow(false)
    private val sortMode = MutableStateFlow(LibrarySortMode.RECENT)
    private val selectedPlaylistGroup = MutableStateFlow<String?>(null)
    private val selectedScoreIds = MutableStateFlow<Set<String>>(emptySet())

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<LibraryEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<LibraryEvent> = _events.asSharedFlow()

    fun attachRepository(context: Context) {
        if (repository != null) return
        val repo = LibraryRepository.create(context)
        attachRepository(repo)
    }

    fun attachRepository(repo: LibraryRepository) {
        if (repository != null) return
        repository = repo
        viewModelScope.launch {
            val libraryFiltersFlow = combine(
                searchQuery,
                selectedGroup,
                favoritesOnly,
                selectedPlaylistGroup,
                selectedScoreIds
            ) { query, group, favOnly, plGroup, selectedIds ->
                LibraryFilters(query, group, favOnly, plGroup, selectedIds)
            }

            combine(
                repo.scoresFlow,
                repo.groupTagsFlow,
                repo.setlistsFlow,
                libraryFiltersFlow,
                sortMode
            ) { scores, tags, setlists, filters, activeSort ->
                val normalized = filters.query.trim().lowercase()
                val validIds = scores.map { it.id }.toSet()
                val cleanedSelection = filters.selectedIds.intersect(validIds)
                val filtered = scores.filter { s ->
                    val matchesGroup = filters.group == null || s.groupTag.equals(filters.group, ignoreCase = true)
                    val matchesFav = !filters.favOnly || s.isFavorite
                    val matchesQuery = normalized.isEmpty() ||
                        s.title.lowercase().contains(normalized) ||
                        s.composer.lowercase().contains(normalized) ||
                        s.instrumentsSummary.lowercase().contains(normalized) ||
                        s.groupTag.lowercase().contains(normalized)
                    matchesGroup && matchesFav && matchesQuery
                }
                val sorted = when (activeSort) {
                    LibrarySortMode.RECENT -> filtered.sortedWith(
                        compareByDescending<LibraryScore> { maxOf(it.lastOpenedAtEpochMs, it.lastPlayedAtEpochMs) }
                            .thenByDescending { it.createdAtEpochMs }
                    )
                    LibrarySortMode.MOST_PLAYED -> filtered.sortedWith(
                        compareByDescending<LibraryScore> { it.playCount }
                            .thenByDescending { it.totalPracticeSec }
                            .thenBy { it.title.lowercase() }
                    )
                    LibrarySortMode.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
                }
                val filteredSetlists = setlists.filter { pl ->
                    filters.plGroup == null || pl.groupTag.equals(filters.plGroup, ignoreCase = true)
                }
                val current = _uiState.value
                current.copy(
                    allScores = scores,
                    filteredScores = sorted,
                    groupTags = tags,
                    selectedGroupTag = filters.group,
                    favoritesOnly = filters.favOnly,
                    searchQuery = filters.query,
                    sortMode = activeSort,
                    resumeScore = scores.firstOrNull { it.isFavorite } ?: scores.firstOrNull(),
                    setlists = setlists,
                    selectedPlaylistGroupTag = filters.plGroup,
                    filteredSetlists = filteredSetlists,
                    selectedScoreIds = cleanedSelection
                )
            }.collect { updated ->
                _uiState.value = updated
            }
        }
    }

    private data class LibraryFilters(
        val query: String,
        val group: String?,
        val favOnly: Boolean,
        val plGroup: String?,
        val selectedIds: Set<String>
    )

    fun getRepository(): LibraryRepository? = repository

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onGroupSelected(groupTag: String?) {
        selectedGroup.value = groupTag
    }

    fun onFavoritesFilterToggled() {
        favoritesOnly.value = !favoritesOnly.value
    }

    fun onSortModeSelected(mode: LibrarySortMode) {
        sortMode.value = mode
    }

    fun updateScoreMetadata(
        scoreId: String,
        title: String,
        composer: String,
        groupTag: String,
        instrumentsSummary: String
    ) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.updateScoreMetadata(scoreId, title, composer, groupTag, instrumentsSummary)
        }
    }

    fun resetScoreStats(scoreId: String) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.resetScoreStats(scoreId)
        }
    }

    fun resetScorePreset(scoreId: String) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.resetScorePreset(scoreId)
        }
    }

    /** Importe les partitions d'exemple embarquées dans `assets/sample_scores/` (bibliothèque vide). */
    fun importSampleScores(context: Context, groupTag: String) {
        val repo = repository ?: return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, errorMessage = null, statusMessage = null) }
            val result = runCatching {
                val files = withContext(Dispatchers.IO) {
                    appContext.assets.list("sample_scores")
                        ?.sorted()
                        .orEmpty()
                }
                var importedCount = 0
                for (fileName in files) {
                    val bytes = withContext(Dispatchers.IO) {
                        appContext.assets.open("sample_scores/$fileName").use { it.readBytes() }
                    }
                    when (repo.importFile(fileName, bytes, groupTag = groupTag)) {
                        is LibraryImportResult.SingleScore -> importedCount++
                        is LibraryImportResult.PackageImported -> importedCount++
                        is LibraryImportResult.Duplicate -> Unit
                        is LibraryImportResult.Failure -> Unit
                    }
                }
                importedCount
            }
            result.onSuccess { count ->
                _uiState.update {
                    it.copy(
                        isImporting = false,
                        statusMessage = if (count > 0) {
                            appContext.getString(fr.antoinehory.ostinati.R.string.library_samples_imported, count)
                        } else null
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update {
                    it.copy(
                        isImporting = false,
                        errorMessage = err.message ?: "Sample import failed"
                    )
                }
            }
        }
    }

    fun onPlaylistGroupSelected(groupTag: String?) {
        selectedPlaylistGroup.value = groupTag
    }

    fun onToggleScoreSelection(scoreId: String) {
        selectedScoreIds.update { current ->
            if (scoreId in current) current - scoreId else current + scoreId
        }
    }

    fun onSelectAllFiltered() {
        val visibleIds = _uiState.value.filteredScores.map { it.id }.toSet()
        selectedScoreIds.update { current ->
            if (visibleIds.isNotEmpty() && visibleIds.all { it in current }) {
                emptySet()
            } else {
                visibleIds
            }
        }
    }

    fun onClearSelection() {
        selectedScoreIds.value = emptySet()
    }

    fun toggleScoreFavorite(score: LibraryScore) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.setScoreFavorite(score.id, !score.isFavorite)
        }
    }

    fun toggleSelectedFavorites() {
        val repo = repository ?: return
        val ids = selectedScoreIds.value
        if (ids.isEmpty()) return
        val selectedScores = _uiState.value.allScores.filter { it.id in ids }
        val targetFav = selectedScores.any { !it.isFavorite }
        viewModelScope.launch {
            repo.setScoresFavorite(ids, targetFav)
            selectedScoreIds.value = emptySet()
        }
    }

    fun assignGroupToSelected(groupTag: String) {
        val repo = repository ?: return
        val ids = selectedScoreIds.value
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repo.updateScoresGroupTag(ids, groupTag)
            selectedScoreIds.value = emptySet()
            _uiState.update { it.copy(statusMessage = "${ids.size} score(s) updated") }
        }
    }

    fun addSelectedToPlaylist(playlistId: String) {
        val repo = repository ?: return
        val ids = selectedScoreIds.value
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repo.addScoresToPlaylist(playlistId, ids)
            selectedScoreIds.value = emptySet()
            _uiState.update { it.copy(statusMessage = "Added ${ids.size} score(s) to setlist") }
        }
    }

    fun createPlaylistFromSelected(name: String, groupTag: String) {
        val repo = repository ?: return
        val ids = _uiState.value.filteredScores
            .filter { it.id in selectedScoreIds.value }
            .map { it.id }
            .ifEmpty { selectedScoreIds.value.toList() }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repo.createPlaylist(name, groupTag, ids)
            selectedScoreIds.value = emptySet()
            _uiState.update { it.copy(statusMessage = "Setlist created: ${name.trim()}") }
        }
    }

    fun deleteSelectedScores() {
        val repo = repository ?: return
        val ids = selectedScoreIds.value
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repo.deleteScores(ids)
            selectedScoreIds.value = emptySet()
            _uiState.update { it.copy(statusMessage = "${ids.size} score(s) deleted") }
        }
    }

    fun importFileBytes(fileName: String, bytes: ByteArray, openAfterImport: Boolean = true) {
        val repo = repository ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, errorMessage = null, statusMessage = null) }
            when (val res = repo.importFile(fileName, bytes, groupTag = selectedGroup.value.orEmpty())) {
                is LibraryImportResult.SingleScore -> {
                    _uiState.update { it.copy(isImporting = false, statusMessage = res.score.title) }
                    if (openAfterImport) {
                        _events.emit(LibraryEvent.OpenScore(res.score))
                    }
                }
                is LibraryImportResult.Duplicate -> {
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            statusMessage = "Already in library: ${res.existing.title}"
                        )
                    }
                    if (openAfterImport) {
                        _events.emit(LibraryEvent.OpenScore(res.existing))
                    }
                }
                is LibraryImportResult.PackageImported -> {
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            statusMessage = "${res.scores.size} score(s) imported"
                        )
                    }
                    if (openAfterImport && res.scores.size == 1) {
                        _events.emit(LibraryEvent.OpenScore(res.scores.first()))
                    }
                }
                is LibraryImportResult.Failure -> {
                    _uiState.update { it.copy(isImporting = false, errorMessage = res.message) }
                }
            }
        }
    }

    /**
     * Prépare immédiatement un lot de sources paresseuses (1 fichier, multi-fichiers, dossier ou `.zip`)
     * et ouvre systématiquement [BatchImportOptionsDialog] sans ouvrir automatiquement la partition
     * après import depuis la Bibliothèque (Lot 10.6).
     */
    fun prepareBatchSources(sources: List<BatchImportSource>, defaultSetlistName: String = "") {
        if (sources.isEmpty()) return
        _uiState.update {
            it.copy(
                isImporting = false,
                batchImportProgress = null,
                pendingBatchSources = sources,
                pendingBatchDefaultSetlistName = defaultSetlistName
            )
        }
    }

    fun cancelPendingBatchImport() {
        _uiState.update { it.copy(pendingBatchSources = null, pendingBatchDefaultSetlistName = "") }
    }

    fun cancelActiveBatchImport() {
        batchImportJob?.cancel()
    }

    fun startBatchImport(options: BatchImportOptions) {
        val repo = repository ?: return
        val sources = _uiState.value.pendingBatchSources ?: return
        batchImportJob?.cancel()
        _uiState.update {
            it.copy(
                pendingBatchSources = null,
                pendingBatchDefaultSetlistName = "",
                isImporting = true,
                batchImportProgress = BatchImportProgress(0, sources.size, ""),
                batchImportReport = null,
                errorMessage = null,
                statusMessage = null
            )
        }
        batchImportJob = viewModelScope.launch {
            val importedIds = mutableListOf<String>()
            val duplicates = mutableListOf<BatchImportDetail>()
            val errors = mutableListOf<BatchImportDetail>()
            var ignoredCount = 0
            val normalizedTag = options.groupTag.trim()

            try {
                sources.forEachIndexed { index, source ->
                    _uiState.update {
                        it.copy(
                            batchImportProgress = BatchImportProgress(
                                currentIndex = index + 1,
                                totalCount = sources.size,
                                currentFileName = source.fileName
                            )
                        )
                    }
                    val bytesResult = source.readBytes()
                    val bytes = bytesResult.getOrElse { err ->
                        if (err is CancellationException) throw err
                        errors.add(
                            BatchImportDetail(
                                source.fileName,
                                err.message ?: err.javaClass.simpleName
                            )
                        )
                        return@forEachIndexed
                    }
                    val subReport = repo.importBatch(
                        entries = listOf(BatchImportEntry(source.fileName, bytes)),
                        options = BatchImportOptions(groupTag = normalizedTag, createSetlist = false)
                    )
                    importedIds.addAll(subReport.importedScoreIds)
                    duplicates.addAll(subReport.duplicates)
                    errors.addAll(subReport.errors)
                    ignoredCount += subReport.ignoredCount
                }
            } catch (_: CancellationException) {
                // Annulation volontaire : on affiche tout de même le bilan partiel.
            }

            var createdSetlistName: String? = null
            val targetId = options.targetPlaylistId?.takeIf { it.isNotBlank() }
            if (importedIds.isNotEmpty()) {
                if (targetId != null) {
                    repo.addScoresToPlaylist(targetId, importedIds)
                    createdSetlistName = _uiState.value.setlists.firstOrNull { it.id == targetId }?.name
                } else if (options.createSetlist) {
                    val name = options.setlistName.trim()
                        .ifEmpty { normalizedTag.ifEmpty { "Import (${importedIds.size})" } }
                    repo.createPlaylist(
                        name = name,
                        groupTag = normalizedTag,
                        initialScoreIds = importedIds
                    )
                    createdSetlistName = name
                }
            }

            _uiState.update {
                it.copy(
                    isImporting = false,
                    batchImportProgress = null,
                    batchImportReport = BatchImportReport(
                        importedCount = importedIds.size,
                        duplicateCount = duplicates.size,
                        ignoredCount = ignoredCount,
                        errorCount = errors.size,
                        createdSetlistName = createdSetlistName,
                        importedScoreIds = importedIds,
                        duplicates = duplicates,
                        errors = errors
                    )
                )
            }
        }
    }

    fun dismissBatchReport() {
        _uiState.update { it.copy(batchImportReport = null) }
    }

    /** Affiche une progression d'analyse/lecture SAF (dossier Drive ou sélection multiple). */
    fun updateScanningProgress(current: Int, total: Int, label: String) {
        _uiState.update {
            it.copy(
                isImporting = true,
                batchImportProgress = BatchImportProgress(current, total, label)
            )
        }
    }

    /** Termine l'état d'analyse SAF et affiche éventuellement un message de retour utilisateur. */
    fun finishScanningWithError(message: String) {
        _uiState.update {
            it.copy(
                isImporting = false,
                batchImportProgress = null,
                errorMessage = message
            )
        }
    }

    fun clearScanningState() {
        _uiState.update {
            it.copy(
                isImporting = false,
                batchImportProgress = null
            )
        }
    }

    fun updateScoreGroup(scoreId: String, groupTag: String) {
        val repo = repository ?: return
        viewModelScope.launch { repo.updateScoreGroupTag(scoreId, groupTag) }
    }

    fun renameGroupTag(oldTag: String, newTag: String) {
        val repo = repository ?: return
        val cleanNew = newTag.trim()
        if (oldTag.isBlank() || cleanNew.isEmpty()) return
        viewModelScope.launch {
            repo.renameGroupTag(oldTag, cleanNew)
            if (selectedGroup.value?.equals(oldTag, ignoreCase = true) == true) {
                selectedGroup.value = cleanNew
            }
            if (selectedPlaylistGroup.value?.equals(oldTag, ignoreCase = true) == true) {
                selectedPlaylistGroup.value = cleanNew
            }
            _uiState.update { it.copy(statusMessage = "$oldTag → $cleanNew") }
        }
    }

    fun deleteScore(scoreId: String) {
        val repo = repository ?: return
        viewModelScope.launch { repo.deleteScore(scoreId) }
    }

    fun exportScore(score: LibraryScore) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.exportScorePackage(score.id)
                .onSuccess { file -> _events.emit(LibraryEvent.ShareOstinatiFile(file, score.title)) }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun createPlaylist(name: String, groupTag: String, initialScoreIds: List<String> = emptyList()) {
        val repo = repository ?: return
        viewModelScope.launch { repo.createPlaylist(name, groupTag, initialScoreIds) }
    }

    fun renamePlaylist(playlistId: String, name: String, groupTag: String) {
        val repo = repository ?: return
        viewModelScope.launch { repo.renamePlaylist(playlistId, name, groupTag) }
    }

    fun duplicatePlaylist(playlistId: String) {
        val repo = repository ?: return
        viewModelScope.launch { repo.duplicatePlaylist(playlistId) }
    }

    fun deletePlaylist(playlistId: String) {
        val repo = repository ?: return
        viewModelScope.launch { repo.deletePlaylist(playlistId) }
    }

    fun setPlaylistScores(playlistId: String, orderedScoreIds: List<String>) {
        val repo = repository ?: return
        viewModelScope.launch { repo.setPlaylistScores(playlistId, orderedScoreIds) }
    }

    fun addScoreToPlaylist(playlistId: String, scoreId: String) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.addScoreToPlaylist(playlistId, scoreId)
            _uiState.update { it.copy(statusMessage = "Added to setlist") }
        }
    }

    fun exportPlaylist(setlist: Setlist) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.exportPlaylistPackage(setlist)
                .onSuccess { file -> _events.emit(LibraryEvent.ShareOstinatiFile(file, setlist.name)) }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}

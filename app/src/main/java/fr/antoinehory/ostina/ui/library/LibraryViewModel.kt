package fr.antoinehory.ostina.ui.library

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.antoinehory.ostina.data.repository.LibraryImportResult
import fr.antoinehory.ostina.data.repository.LibraryRepository
import fr.antoinehory.ostina.domain.model.LibraryScore
import fr.antoinehory.ostina.domain.model.Setlist
import fr.antoinehory.ostina.domain.storage.BatchImportEntry
import fr.antoinehory.ostina.domain.storage.BatchImportOptions
import fr.antoinehory.ostina.domain.storage.BatchImportProgress
import fr.antoinehory.ostina.domain.storage.BatchImportReport
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/** État immuable de la Bibliothèque & des Setlists (Room Single Source of Truth). */
data class LibraryUiState(
    val allScores: List<LibraryScore> = emptyList(),
    val filteredScores: List<LibraryScore> = emptyList(),
    val groupTags: List<String> = emptyList(),
    val selectedGroupTag: String? = null,
    val searchQuery: String = "",
    val resumeScore: LibraryScore? = null,
    val setlists: List<Setlist> = emptyList(),
    val isImporting: Boolean = false,
    val pendingBatchEntries: List<BatchImportEntry>? = null,
    val pendingBatchDefaultSetlistName: String = "",
    val batchImportProgress: BatchImportProgress? = null,
    val batchImportReport: BatchImportReport? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

sealed interface LibraryEvent {
    data class OpenScore(val score: LibraryScore) : LibraryEvent
    data class ShareOstinaFile(val file: File, val title: String) : LibraryEvent
}

class LibraryViewModel : ViewModel() {

    private var repository: LibraryRepository? = null

    private val searchQuery = MutableStateFlow("")
    private val selectedGroup = MutableStateFlow<String?>(null)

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
            combine(
                repo.scoresFlow,
                repo.groupTagsFlow,
                repo.setlistsFlow,
                searchQuery,
                selectedGroup
            ) { scores, tags, setlists, query, group ->
                val normalized = query.trim().lowercase()
                val filtered = scores.filter { s ->
                    val matchesGroup = group == null || s.groupTag.equals(group, ignoreCase = true)
                    val matchesQuery = normalized.isEmpty() ||
                        s.title.lowercase().contains(normalized) ||
                        s.composer.lowercase().contains(normalized) ||
                        s.instrumentsSummary.lowercase().contains(normalized) ||
                        s.groupTag.lowercase().contains(normalized)
                    matchesGroup && matchesQuery
                }
                val current = _uiState.value
                current.copy(
                    allScores = scores,
                    filteredScores = filtered,
                    groupTags = tags,
                    selectedGroupTag = group,
                    searchQuery = query,
                    resumeScore = scores.firstOrNull(),
                    setlists = setlists
                )
            }.collect { updated ->
                _uiState.value = updated
            }
        }
    }

    fun getRepository(): LibraryRepository? = repository

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onGroupSelected(groupTag: String?) {
        selectedGroup.value = groupTag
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

    /** Prépare un lot de fichiers et affiche le dialogue d'options (tag commun, nouvelle Setlist). */
    fun prepareBatchImport(entries: List<BatchImportEntry>, defaultSetlistName: String = "") {
        if (entries.isEmpty()) return
        if (entries.size == 1 && !entries.first().fileName.lowercase().endsWith(".zip")) {
            val single = entries.first()
            importFileBytes(single.fileName, single.bytes, openAfterImport = true)
            return
        }
        _uiState.update {
            it.copy(
                pendingBatchEntries = entries,
                pendingBatchDefaultSetlistName = defaultSetlistName
            )
        }
    }

    fun cancelPendingBatchImport() {
        _uiState.update { it.copy(pendingBatchEntries = null, pendingBatchDefaultSetlistName = "") }
    }

    fun startBatchImport(options: BatchImportOptions) {
        val repo = repository ?: return
        val entries = _uiState.value.pendingBatchEntries ?: return
        _uiState.update {
            it.copy(
                pendingBatchEntries = null,
                pendingBatchDefaultSetlistName = "",
                isImporting = true,
                batchImportProgress = BatchImportProgress(0, entries.size, ""),
                batchImportReport = null,
                errorMessage = null,
                statusMessage = null
            )
        }
        viewModelScope.launch {
            val report = repo.importBatch(entries, options) { progress ->
                _uiState.update { it.copy(batchImportProgress = progress) }
            }
            _uiState.update {
                it.copy(
                    isImporting = false,
                    batchImportProgress = null,
                    batchImportReport = report
                )
            }
        }
    }

    fun dismissBatchReport() {
        _uiState.update { it.copy(batchImportReport = null) }
    }

    fun updateScoreGroup(scoreId: String, groupTag: String) {
        val repo = repository ?: return
        viewModelScope.launch { repo.updateScoreGroupTag(scoreId, groupTag) }
    }

    fun deleteScore(scoreId: String) {
        val repo = repository ?: return
        viewModelScope.launch { repo.deleteScore(scoreId) }
    }

    fun exportScore(score: LibraryScore) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.exportScorePackage(score.id)
                .onSuccess { file -> _events.emit(LibraryEvent.ShareOstinaFile(file, score.title)) }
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
                .onSuccess { file -> _events.emit(LibraryEvent.ShareOstinaFile(file, setlist.name)) }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}

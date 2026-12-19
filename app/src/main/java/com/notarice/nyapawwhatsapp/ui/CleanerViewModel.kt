package com.notarice.nyapawwhatsapp.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notarice.nyapawwhatsapp.R
import com.notarice.nyapawwhatsapp.data.AccessPrompt
import com.notarice.nyapawwhatsapp.data.AppLanguage
import com.notarice.nyapawwhatsapp.data.AppearanceMode
import com.notarice.nyapawwhatsapp.data.CategorySummary
import com.notarice.nyapawwhatsapp.data.CleanResult
import com.notarice.nyapawwhatsapp.data.EmptyResultsKind
import com.notarice.nyapawwhatsapp.data.HomePhase
import com.notarice.nyapawwhatsapp.data.MediaCategory
import com.notarice.nyapawwhatsapp.data.MediaDirection
import com.notarice.nyapawwhatsapp.data.MediaItem
import com.notarice.nyapawwhatsapp.data.MediaRepository
import com.notarice.nyapawwhatsapp.data.MediaSource
import com.notarice.nyapawwhatsapp.data.SafAccessLostException
import com.notarice.nyapawwhatsapp.data.SafInvalidFolderException
import com.notarice.nyapawwhatsapp.data.SafMissingMediaFolderException
import com.notarice.nyapawwhatsapp.data.SafScanException
import com.notarice.nyapawwhatsapp.data.ScanSnapshot
import com.notarice.nyapawwhatsapp.data.StorageAccess
import com.notarice.nyapawwhatsapp.data.StorageLocations
import com.notarice.nyapawwhatsapp.data.UiPreferences
import com.notarice.nyapawwhatsapp.data.UiPreferencesStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface CleanerEvent {
    data class RequestLegacyPermissions(val permissions: List<String>) : CleanerEvent

    data class OpenFolderPicker(val initialUri: Uri?) : CleanerEvent

    data object OpenAppSettings : CleanerEvent

    data class ShowMessage(@StringRes val messageRes: Int) : CleanerEvent
}

data class CleanerUiState(
    val phase: HomePhase = HomePhase.READY,
    val selectedTab: HomeTab = HomeTab.SCAN,
    val items: List<MediaItem> = emptyList(),
    val categories: List<CategorySummary> = emptyList(),
    val totalCount: Int = 0,
    val totalBytes: Long = 0,
    val protectedCount: Int = 0,
    val protectedBytes: Long = 0,
    val candidateCount: Int = 0,
    val candidateBytes: Long = 0,
    val emptyResultsKind: EmptyResultsKind? = null,
    val cleanProcessed: Int = 0,
    val cleanTotal: Int = 0,
    val cleanResult: CleanResult? = null,
    val accessPrompt: AccessPrompt? = null,
    val showCleanConfirmation: Boolean = false,
    val sortMode: FileSortMode = FileSortMode.DATE,
)

private class AccessLostException : Exception()

class CleanerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MediaRepository(application)
    private val uiPreferencesStore = UiPreferencesStore(application)
    private val _uiPreferences = MutableStateFlow(uiPreferencesStore.load())
    val uiPreferences: StateFlow<UiPreferences> = _uiPreferences.asStateFlow()
    private val _uiState = MutableStateFlow(CleanerUiState())
    val uiState: StateFlow<CleanerUiState> = _uiState.asStateFlow()

    private val _events = Channel<CleanerEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var scanJob: Job? = null
    private var cleanJob: Job? = null

    /** Stops double-launches while a system permission or folder picker is up. */
    private var accessRequestInFlight = false

    /**
     * Starting a scan is the only input that chooses an access mechanism. A
     * persisted folder grant always wins; Android 8/9 use runtime permission
     * direct access unless the user previously chose a folder.
     */
    fun onScanTapped() {
        val state = _uiState.value
        if (state.showCleanConfirmation) return
        if (scanJob?.isActive == true || cleanJob?.isActive == true) return
        if (state.phase == HomePhase.SCANNING ||
            state.phase == HomePhase.CLEANING ||
            state.phase == HomePhase.CLEANED
        ) {
            return
        }
        if (accessRequestInFlight) return

        when (val access = repository.resolveAccess()) {
            is StorageAccess.Saf -> startScan(access)
            StorageAccess.Direct -> startScan(access)
            is StorageAccess.LegacyPermission -> when (access.denial) {
                null -> requestLegacyPermission()
                else -> _uiState.update {
                    it.copy(
                        accessPrompt = AccessPrompt.LegacyPermission(
                            canAskAgain = access.denial ==
                                com.notarice.nyapawwhatsapp.data.LegacyDenialState.CAN_ASK_AGAIN,
                        ),
                    )
                }
            }
            StorageAccess.ModernFolder -> chooseFolder()
        }
    }

    /**
     * Navigation-only tab selection. Tapping the Scan tab never starts a scan;
     * the centered Scan action remains the only scan trigger.
     */
    fun selectTab(tab: HomeTab) {
        val state = _uiState.value
        val available = when (tab) {
            HomeTab.SCAN -> state.phase == HomePhase.READY ||
                state.phase == HomePhase.SCANNING ||
                state.phase == HomePhase.RESULTS
            HomeTab.CLEAN -> state.phase == HomePhase.RESULTS
        }
        if (!available || state.selectedTab == tab) return
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun setAppearanceMode(mode: AppearanceMode) {
        if (_uiPreferences.value.appearanceMode == mode) return
        uiPreferencesStore.setAppearanceMode(mode)
        _uiPreferences.update { it.copy(appearanceMode = mode) }
    }

    fun setAppLanguage(language: AppLanguage) {
        if (_uiPreferences.value.appLanguage == language) return
        uiPreferencesStore.setAppLanguage(language)
        _uiPreferences.update { it.copy(appLanguage = language) }
    }

    fun onLegacyPermissionResult(granted: Boolean, canAskAgain: Boolean) {
        accessRequestInFlight = false
        if (granted) {
            repository.clearLegacyDenial()
            _uiState.update { it.copy(accessPrompt = null) }
            startScan(StorageAccess.Direct)
        } else {
            repository.recordLegacyDenial(canAskAgain)
            _uiState.update {
                it.copy(accessPrompt = AccessPrompt.LegacyPermission(canAskAgain))
            }
        }
    }

    fun dismissAccessPrompt() {
        _uiState.update { it.copy(accessPrompt = null) }
    }

    fun onAccessPrimaryAction() {
        when (val prompt = _uiState.value.accessPrompt) {
            null -> Unit
            AccessPrompt.ModernFolder -> chooseFolder()
            is AccessPrompt.LegacyPermission -> {
                if (prompt.canAskAgain) {
                    requestLegacyPermission()
                } else {
                    openSettings()
                }
            }
        }
    }

    fun onAccessChooseFolder() {
        chooseFolder()
    }

    fun onChooseFolderFromEmptyState() {
        if (accessRequestInFlight) return
        chooseFolder()
    }

    fun onFolderPicked(uri: Uri?, grantedFlags: Int) {
        accessRequestInFlight = false
        if (uri == null) return
        if (!repository.saveFolderAccess(uri, grantedFlags)) {
            _events.trySend(CleanerEvent.ShowMessage(R.string.access_permission_failed))
            return
        }
        _uiState.update { it.copy(accessPrompt = null) }
        startScan(StorageAccess.Saf(uri))
    }

    fun onFolderPickCanceled() {
        accessRequestInFlight = false
    }

    fun onFolderPickFailed() {
        accessRequestInFlight = false
        _events.trySend(CleanerEvent.ShowMessage(R.string.access_permission_failed))
    }

    fun onFolderPickerUnavailable() {
        accessRequestInFlight = false
        _events.trySend(CleanerEvent.ShowMessage(R.string.access_picker_unavailable))
    }

    private fun chooseFolder() {
        _uiState.update { it.copy(accessPrompt = null) }
        accessRequestInFlight = true
        _events.trySend(CleanerEvent.OpenFolderPicker(repository.folderPickerInitialUri()))
    }

    private fun requestLegacyPermission() {
        _uiState.update { it.copy(accessPrompt = null) }
        accessRequestInFlight = true
        _events.trySend(
            CleanerEvent.RequestLegacyPermissions(
                StorageLocations.legacyStoragePermissions.toList(),
            ),
        )
    }

    private fun openSettings() {
        _uiState.update { it.copy(accessPrompt = null) }
        accessRequestInFlight = false
        _events.trySend(CleanerEvent.OpenAppSettings)
    }

    private fun startScan(access: StorageAccess) {
        if (scanJob?.isActive == true) return

        _uiState.update {
            it.copy(
                phase = HomePhase.SCANNING,
                selectedTab = HomeTab.SCAN,
                accessPrompt = null,
                showCleanConfirmation = false,
                cleanResult = null,
                cleanProcessed = 0,
                cleanTotal = 0,
                emptyResultsKind = null,
            )
        }

        scanJob = viewModelScope.launch {
            try {
                val snapshot = withContext(Dispatchers.IO) {
                    when (access) {
                        is StorageAccess.Saf -> repository.scanSaf(access.treeUri)
                        StorageAccess.Direct -> repository.scanDirect()
                        else -> error("Scan started without usable storage access.")
                    }
                }
                _uiState.update { state ->
                    state.withSnapshot(snapshot).copy(
                        phase = HomePhase.RESULTS,
                        selectedTab = HomeTab.CLEAN,
                        emptyResultsKind = if (snapshot.totalCount == 0) {
                            EmptyResultsKind.SCAN
                        } else {
                            null
                        },
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: SafAccessLostException) {
                Log.w(TAG, "Folder access was lost while scanning", error)
                repository.clearFolderAccess()
                resetToReady(R.string.access_lost)
            } catch (error: SafInvalidFolderException) {
                Log.w(TAG, "The selected folder is not a WhatsApp media location", error)
                repository.clearFolderAccess()
                resetToReady(R.string.access_invalid_folder)
            } catch (error: SafMissingMediaFolderException) {
                Log.w(TAG, "WhatsApp Media was not found inside the selected folder", error)
                repository.clearFolderAccess()
                resetToReady(R.string.access_media_folder_missing)
            } catch (error: SafScanException) {
                Log.w(TAG, "The system folder provider could not be read", error)
                resetToReady(R.string.access_scan_failed)
            } catch (error: Exception) {
                Log.w(TAG, "Scan failed", error)
                resetToReady(R.string.scan_failed)
            }
        }
    }

    private fun resetToReady(@StringRes messageRes: Int) {
        _uiState.update {
            it.copy(
                phase = HomePhase.READY,
                selectedTab = HomeTab.SCAN,
                items = emptyList(),
                categories = emptyList(),
                totalCount = 0,
                totalBytes = 0,
                protectedCount = 0,
                protectedBytes = 0,
                candidateCount = 0,
                candidateBytes = 0,
                emptyResultsKind = null,
                cleanProcessed = 0,
                cleanTotal = 0,
                cleanResult = null,
                showCleanConfirmation = false,
            )
        }
        _events.trySend(CleanerEvent.ShowMessage(messageRes))
    }

    /**
     * The checkbox selects a file for deletion, while the Rust core stores the
     * inverse (`protected`) so cleanup can only remove unprotected files.
     * Toggling the checkbox therefore flips the core's keep flag.
     */
    fun toggleSelection(itemId: String) {
        val state = _uiState.value
        if (state.phase != HomePhase.RESULTS) return
        val current = state.items.firstOrNull { it.id == itemId } ?: return
        val keep = !current.protected
        val applied = try {
            repository.setProtected(itemId, keep)
        } catch (error: Exception) {
            Log.w(TAG, "Could not update selection for $itemId", error)
            false
        }
        if (!applied) {
            _events.trySend(CleanerEvent.ShowMessage(R.string.generic_error))
            return
        }

        _uiState.update { previous ->
            val updatedItems = previous.items.map { item ->
                if (item.id == itemId) item.copy(protected = keep) else item
            }
            val protectedCount = updatedItems.count { it.protected }
            val protectedBytes = updatedItems.sumOf { if (it.protected) it.size else 0L }
            previous.copy(
                items = updatedItems,
                protectedCount = protectedCount,
                protectedBytes = protectedBytes,
                candidateCount = previous.totalCount - protectedCount,
                candidateBytes = previous.totalBytes - protectedBytes,
            )
        }
    }

    /**
     * Select or clear every file in the visible category group for deletion.
     * The selected flag is the UI concept; Rust receives the inverted keep
     * flag and answers with a fresh snapshot, so other groups and counts stay
     * in sync. A null direction targets the whole folder (Stickers, Backup
     * Excluded Stickers and Statuses).
     */
    fun setGroupSelection(
        category: MediaCategory,
        direction: MediaDirection?,
        selected: Boolean,
    ) {
        if (_uiState.value.phase != HomePhase.RESULTS) return
        val snapshot = try {
            repository.setGroupProtected(category, direction, keep = !selected)
        } catch (error: Exception) {
            Log.w(TAG, "Could not update the $category selection", error)
            null
        }
        if (snapshot == null) {
            _events.trySend(CleanerEvent.ShowMessage(R.string.generic_error))
            return
        }
        _uiState.update { previous ->
            if (previous.phase == HomePhase.RESULTS) {
                previous.withSnapshot(snapshot)
            } else {
                previous
            }
        }
    }

    /**
     * Global Select All. It reuses the existing Rust category-selection API
     * for every category in the results, so the existing `protected` items and
     * counts remain the single source of truth. Selecting again clears all.
     */
    fun toggleAllSelection() {
        val state = _uiState.value
        if (state.phase != HomePhase.RESULTS || state.totalCount == 0) return

        val selectAll = state.candidateCount < state.totalCount
        val categoriesNeedingChange = if (selectAll) {
            state.items.asSequence()
                .filter { it.protected }
                .map { it.category }
                .toSet()
        } else {
            state.items.asSequence()
                .filter { !it.protected }
                .map { it.category }
                .toSet()
        }
        val targetCategories = state.categories
            .filter { it.count > 0 && it.category in categoriesNeedingChange }
            .map { it.category }
        if (targetCategories.isEmpty()) return

        var snapshot: ScanSnapshot? = null
        try {
            for (category in targetCategories) {
                snapshot = repository.setGroupProtected(
                    category = category,
                    direction = null,
                    keep = !selectAll,
                )
            }
        } catch (error: Exception) {
            Log.w(TAG, "Could not update all category selections", error)
            snapshot = null
        }

        val finalSnapshot = snapshot
        if (finalSnapshot == null) {
            _events.trySend(CleanerEvent.ShowMessage(R.string.generic_error))
            viewModelScope.launch {
                val current = runCatching { repository.getState() }.getOrNull()
                if (current != null) {
                    _uiState.update { previous ->
                        if (previous.phase == HomePhase.RESULTS) {
                            previous.withSnapshot(current)
                        } else {
                            previous
                        }
                    }
                }
            }
            return
        }

        _uiState.update { previous ->
            if (previous.phase == HomePhase.RESULTS) {
                previous.withSnapshot(finalSnapshot)
            } else {
                previous
            }
        }
    }

    fun setSortMode(mode: FileSortMode) {
        _uiState.update { current ->
            if (current.sortMode == mode) current else current.copy(sortMode = mode)
        }
    }

    fun onCleanTapped() {
        val state = _uiState.value
        if (state.phase != HomePhase.RESULTS || state.showCleanConfirmation) return
        if (state.candidateCount == 0) return
        _uiState.update {
            it.copy(
                selectedTab = HomeTab.CLEAN,
                showCleanConfirmation = true,
            )
        }
    }

    fun dismissCleanConfirmation() {
        _uiState.update { it.copy(showCleanConfirmation = false) }
    }

    fun confirmClean() {
        val state = _uiState.value
        if (state.phase != HomePhase.RESULTS || !state.showCleanConfirmation) return
        if (cleanJob?.isActive == true) return
        if (state.candidateCount == 0) {
            _uiState.update { it.copy(showCleanConfirmation = false) }
            return
        }

        _uiState.update {
            it.copy(
                phase = HomePhase.CLEANING,
                selectedTab = HomeTab.CLEAN,
                showCleanConfirmation = false,
                cleanProcessed = 0,
                cleanTotal = state.candidateCount,
                cleanResult = null,
                accessPrompt = null,
            )
        }
        cleanJob = viewModelScope.launch {
            performClean()
        }
    }

    private suspend fun performClean() {
        var deleted = 0
        var failed = 0
        var freed = 0L
        var total = _uiState.value.cleanTotal

        try {
            val plan = repository.getCleanupPlan()
            total = plan.candidates.size
            if (total == 0) {
                val finalSnapshot = repository.getState()
                _uiState.update { state ->
                    state.withSnapshot(finalSnapshot).copy(
                        phase = HomePhase.RESULTS,
                        selectedTab = HomeTab.CLEAN,
                        cleanProcessed = 0,
                        cleanTotal = 0,
                        cleanResult = null,
                        emptyResultsKind = if (finalSnapshot.totalCount == 0) {
                            EmptyResultsKind.AFTER_CLEAN
                        } else {
                            null
                        },
                    )
                }
                return
            }

            val direct = plan.candidates.filter { it.source == MediaSource.DIRECT }
            val saf = plan.candidates.filter { it.source == MediaSource.SAF }

            // Verify the same access that found these files still allows the
            // cleanup. A missing permission stops the operation before any
            // deletion attempt.
            if (direct.isNotEmpty() && !repository.hasLegacyPermissions()) {
                throw AccessLostException()
            }
            if (saf.isNotEmpty()) {
                val access = repository.resolveAccess()
                if (access !is StorageAccess.Saf ||
                    !repository.hasPersistedAccess(access.treeUri)
                ) {
                    throw AccessLostException()
                }
            }

            _uiState.update { it.copy(cleanTotal = total, cleanProcessed = 0) }

            if (direct.isNotEmpty()) {
                var processed = 0
                for (batch in direct.chunked(DIRECT_BATCH_SIZE)) {
                    val result = repository.deleteDirectBatch(batch.map { it.id })
                    deleted += result.deletedCount
                    failed += result.failed.size
                    freed += result.freedBytes
                    processed += batch.size
                    _uiState.update {
                        it.copy(cleanProcessed = processed, cleanTotal = total)
                    }
                }
            }

            if (saf.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    var processed = direct.size
                    val pendingMarks = ArrayList<String>()

                    for (item in saf) {
                        if (repository.deleteSaf(item)) {
                            deleted += 1
                            freed += item.size
                            pendingMarks.add(item.id)
                        } else {
                            failed += 1
                        }
                        processed += 1

                        if (pendingMarks.size >= SAF_MARK_BATCH_SIZE) {
                            repository.markSafDeleted(ArrayList(pendingMarks))
                            pendingMarks.clear()
                        }
                        if (processed % PROGRESS_UPDATE_STEP == 0 || processed == total) {
                            _uiState.update {
                                it.copy(cleanProcessed = processed, cleanTotal = total)
                            }
                        }
                    }
                    if (pendingMarks.isNotEmpty()) {
                        repository.markSafDeleted(ArrayList(pendingMarks))
                    }
                }
            }

            val finalSnapshot = repository.getState()
            _uiState.update { state ->
                state.withSnapshot(finalSnapshot).copy(
                    phase = HomePhase.CLEANED,
                    selectedTab = HomeTab.CLEAN,
                    cleanProcessed = total,
                    cleanTotal = total,
                    cleanResult = CleanResult(
                        freedBytes = freed,
                        deletedCount = deleted,
                        failedCount = failed,
                        protectedRemainingCount = finalSnapshot.protectedCount,
                    ),
                    emptyResultsKind = null,
                    showCleanConfirmation = false,
                    accessPrompt = null,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Clean failed", error)
            if (error is AccessLostException) {
                repository.clearFolderAccess()
                resetToReady(R.string.access_lost)
            } else {
                val finalSnapshot = runCatching { repository.getState() }.getOrNull()
                _uiState.update { state ->
                    val base = if (finalSnapshot != null) {
                        state.withSnapshot(finalSnapshot)
                    } else {
                        state
                    }
                    base.copy(
                        phase = HomePhase.RESULTS,
                        selectedTab = HomeTab.CLEAN,
                        cleanProcessed = 0,
                        cleanTotal = 0,
                        cleanResult = null,
                        emptyResultsKind = if (base.totalCount == 0) {
                            EmptyResultsKind.AFTER_CLEAN
                        } else {
                            null
                        },
                    )
                }
                _events.trySend(CleanerEvent.ShowMessage(R.string.clean_failed))
            }
        }
    }

    fun onDoneAfterClean() {
        if (_uiState.value.phase != HomePhase.CLEANED) return
        _uiState.update {
            it.copy(
                phase = HomePhase.RESULTS,
                selectedTab = HomeTab.CLEAN,
                cleanResult = null,
                cleanProcessed = 0,
                cleanTotal = 0,
                emptyResultsKind = if (it.totalCount == 0) {
                    EmptyResultsKind.AFTER_CLEAN
                } else {
                    null
                },
            )
        }
    }

    private fun CleanerUiState.withSnapshot(snapshot: ScanSnapshot): CleanerUiState =
        copy(
            items = snapshot.items,
            categories = snapshot.categories,
            totalCount = snapshot.totalCount,
            totalBytes = snapshot.totalBytes,
            protectedCount = snapshot.protectedCount,
            protectedBytes = snapshot.protectedBytes,
            candidateCount = snapshot.candidateCount,
            candidateBytes = snapshot.candidateBytes,
        )

    private companion object {
        const val TAG = "CleanerViewModel"
        const val DIRECT_BATCH_SIZE = 24
        const val SAF_MARK_BATCH_SIZE = 24
        const val PROGRESS_UPDATE_STEP = 5
    }
}

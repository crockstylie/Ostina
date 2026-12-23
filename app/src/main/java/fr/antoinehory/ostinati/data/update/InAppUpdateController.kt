package fr.antoinehory.ostinati.data.update

import android.content.Context
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "OstinatiUpdate"

/** État UI de la modale Google Play In-App Update (flexible, zéro permission INTERNET). */
sealed interface InAppUpdateUiState {
    data object None : InAppUpdateUiState
    data class Available(val availableVersionCode: Int) : InAppUpdateUiState
    data object Downloaded : InAppUpdateUiState
}

/**
 * Contrôleur dédié aux mises à jour intégrées Google Play (mode Flexible via IPC local Play Store).
 * Ignore silencieusement les erreurs sur builds debug/sideloaded/émulateur ou hors-ligne.
 */
class InAppUpdateController(context: Context) {

    private val appUpdateManager: AppUpdateManager =
        AppUpdateManagerFactory.create(context.applicationContext)

    private val _uiState = MutableStateFlow<InAppUpdateUiState>(InAppUpdateUiState.None)
    val uiState: StateFlow<InAppUpdateUiState> = _uiState.asStateFlow()

    private var pendingUpdateInfo: AppUpdateInfo? = null
    private var dismissedForSession: Boolean = false

    private val installStateListener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) {
            _uiState.value = InAppUpdateUiState.Downloaded
        }
    }

    init {
        runCatching {
            appUpdateManager.registerListener(installStateListener)
        }.onFailure { err ->
            Log.d(TAG, "Unable to register In-App Update listener: ${err.message}")
        }
    }

    fun checkForUpdate() {
        runCatching {
            appUpdateManager.appUpdateInfo
                .addOnSuccessListener { info ->
                    when {
                        info.installStatus() == InstallStatus.DOWNLOADED -> {
                            _uiState.value = InAppUpdateUiState.Downloaded
                        }
                        !dismissedForSession &&
                            info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> {
                            pendingUpdateInfo = info
                            _uiState.value = InAppUpdateUiState.Available(info.availableVersionCode())
                        }
                    }
                }
                .addOnFailureListener { err ->
                    // Normal sur APK debug/sideloadé ou sans Google Play Store / réseau.
                    Log.d(TAG, "In-App Update check skipped: ${err.message}")
                }
        }.onFailure { err ->
            Log.d(TAG, "In-App Update check failed: ${err.message}")
        }
    }

    fun startFlexibleUpdate(launcher: ActivityResultLauncher<IntentSenderRequest>) {
        val info = pendingUpdateInfo ?: return
        _uiState.value = InAppUpdateUiState.None
        runCatching {
            appUpdateManager.startUpdateFlowForResult(
                info,
                launcher,
                AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to start flexible update flow: ${err.message}")
        }
    }

    fun completeUpdate() {
        _uiState.value = InAppUpdateUiState.None
        runCatching {
            appUpdateManager.completeUpdate()
        }.onFailure { err ->
            Log.w(TAG, "Failed to complete update: ${err.message}")
        }
    }

    fun dismissForSession() {
        dismissedForSession = true
        _uiState.value = InAppUpdateUiState.None
    }

    fun dispose() {
        runCatching {
            appUpdateManager.unregisterListener(installStateListener)
        }
    }
}

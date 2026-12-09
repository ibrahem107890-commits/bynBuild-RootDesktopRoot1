package com.rootdesktop.controller.ui

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rootdesktop.controller.desktop.DesktopDpiPreset
import com.rootdesktop.controller.desktop.DesktopModeManager
import com.rootdesktop.controller.desktop.DesktopModeState
import com.rootdesktop.controller.display.DisplayCastManager
import com.rootdesktop.controller.display.ExternalDisplayInfo
import com.rootdesktop.controller.input.InputController
import com.rootdesktop.controller.input.InputPeripheralsState
import com.rootdesktop.controller.input.TrackpadOverlayService
import com.rootdesktop.controller.root.CommandLogEntry
import com.rootdesktop.controller.root.RootManager
import com.rootdesktop.controller.root.RootStatus
import com.rootdesktop.controller.safety.StateSnapshotManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val rootStatus: RootStatus = RootStatus(),
    val desktopState: DesktopModeState = DesktopModeState(),
    val displays: List<ExternalDisplayInfo> = emptyList(),
    val selectedDisplayId: Int? = null,
    val inputState: InputPeripheralsState = InputPeripheralsState(),
    val hasSafetySnapshot: Boolean = false,
    val logs: List<CommandLogEntry> = emptyList(),
    val bannerMessage: String? = null,
    val isBusy: Boolean = false
)

private data class CoreBundle(
    val rootStatus: RootStatus,
    val desktopState: DesktopModeState,
    val displays: List<ExternalDisplayInfo>,
    val selectedDisplayId: Int?,
    val inputState: InputPeripheralsState
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val rootManager = RootManager()
    val snapshotManager = StateSnapshotManager(application, rootManager)
    val desktopManager = DesktopModeManager(rootManager, snapshotManager)
    val displayCastManager = DisplayCastManager(application, rootManager)
    val inputController = InputController(application)

    private val _rootStatus = MutableStateFlow(RootStatus())
    private val _bannerMessage = MutableStateFlow<String?>(null)
    private val _isBusy = MutableStateFlow(false)

    private val coreFlow = combine(
        _rootStatus,
        desktopManager.state,
        displayCastManager.displays,
        displayCastManager.selectedDisplayId,
        inputController.state
    ) { root, desktop, displays, selectedId, input ->
        CoreBundle(root, desktop, displays, selectedId, input)
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        coreFlow,
        snapshotManager.hasSnapshot,
        rootManager.logs,
        _bannerMessage,
        _isBusy
    ) { core, hasSnap, logs, banner, busy ->
        DashboardUiState(
            rootStatus = core.rootStatus,
            desktopState = core.desktopState,
            displays = core.displays,
            selectedDisplayId = core.selectedDisplayId,
            inputState = core.inputState,
            hasSafetySnapshot = hasSnap,
            logs = logs,
            bannerMessage = banner,
            isBusy = busy
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardUiState()
    )

    init {
        displayCastManager.startListening()
        inputController.startListening()
        checkRootAndRefresh()
    }

    override fun onCleared() {
        displayCastManager.stopListening()
        inputController.stopListening()
        super.onCleared()
    }

    fun checkRootAndRefresh() {
        viewModelScope.launch {
            _isBusy.value = true
            val status = rootManager.verifyRootAccess()
            _rootStatus.value = status
            if (status.isRooted) {
                desktopManager.refreshCurrentMetrics()
            }
            _isBusy.value = false
        }
    }

    fun toggleDesktopMode(enable: Boolean) {
        if (!_rootStatus.value.isRooted) {
            _bannerMessage.value = "Root access is required to toggle Desktop Mode."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = if (enable) {
                desktopManager.enableDesktopMode()
            } else {
                desktopManager.disableDesktopMode()
            }
            _bannerMessage.value = result.fold(
                onSuccess = { it },
                onFailure = { "Error: ${it.message}" }
            )
            _isBusy.value = false
        }
    }

    fun selectDpiPreset(preset: DesktopDpiPreset) {
        desktopManager.selectPreset(preset)
        if (desktopManager.state.value.isEnabled) {
            toggleDesktopMode(true)
        }
    }

    fun emergencyRestoreStock() {
        if (!_rootStatus.value.isRooted) {
            _bannerMessage.value = "Root access required to restore stock settings."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = desktopManager.disableDesktopMode()
            displayCastManager.dismissPresentation()
            _bannerMessage.value = res.fold(
                onSuccess = { it },
                onFailure = { "Emergency restore issue: ${it.message}" }
            )
            _isBusy.value = false
        }
    }

    fun openWirelessCastSettings() {
        displayCastManager.openCastSettings()
    }

    fun selectExternalDisplay(displayId: Int) {
        displayCastManager.selectDisplay(displayId)
    }

    fun enableExternalDesktopRouting() {
        if (!_rootStatus.value.isRooted) return
        viewModelScope.launch {
            val res = displayCastManager.enableExternalDesktopRouting()
            _bannerMessage.value = res.fold(onSuccess = { it }, onFailure = { it.message })
        }
    }

    fun moveTopTaskToSelectedDisplay() {
        val targetId = displayCastManager.selectedDisplayId.value
        if (targetId == null) {
            _bannerMessage.value = "No external display selected."
            return
        }
        viewModelScope.launch {
            val res = displayCastManager.moveTopTaskToDisplay(targetId)
            _bannerMessage.value = res.fold(onSuccess = { it }, onFailure = { it.message })
        }
    }

    fun showPresentationOnSelectedDisplay() {
        val targetId = displayCastManager.selectedDisplayId.value ?: return
        val ok = displayCastManager.showPresentationOnDisplay(targetId)
        _bannerMessage.value = if (ok) {
            "Desktop canvas active on Display #$targetId."
        } else {
            "Display #$targetId unavailable."
        }
    }

    fun toggleTrackpadOverlay(enable: Boolean) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            if (enable) {
                if (!Settings.canDrawOverlays(app) && _rootStatus.value.isRooted) {
                    rootManager.execute("appops set ${app.packageName} SYSTEM_ALERT_WINDOW allow")
                }
                if (Settings.canDrawOverlays(app)) {
                    app.startForegroundService(Intent(app, TrackpadOverlayService::class.java))
                    inputController.setOverlayRunning(true)
                } else {
                    _bannerMessage.value = "Grant 'Display over other apps' permission for Trackpad Overlay."
                }
            } else {
                app.stopService(Intent(app, TrackpadOverlayService::class.java))
                inputController.setOverlayRunning(false)
            }
        }
    }

    fun clearLogs() = rootManager.clearLogs()
    fun dismissBanner() {
        _bannerMessage.value = null
    }
}

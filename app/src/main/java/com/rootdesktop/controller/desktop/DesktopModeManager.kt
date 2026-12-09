package com.rootdesktop.controller.desktop

import com.rootdesktop.controller.root.RootManager
import com.rootdesktop.controller.safety.StateSnapshotManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DesktopDpiPreset(val label: String, val targetDpi: Int) {
    COMPACT("Compact (320 DPI)", 320),
    BALANCED("Balanced (280 DPI)", 280),
    WORKSTATION("Workstation (240 DPI)", 240)
}

data class DesktopModeState(
    val isEnabled: Boolean = false,
    val selectedPreset: DesktopDpiPreset = DesktopDpiPreset.BALANCED,
    val currentSize: String = "Unknown",
    val currentDensity: String = "Unknown",
    val freeformEnabled: Boolean = false,
    val statusMessage: String? = null
)

class DesktopModeManager(
    private val rootManager: RootManager,
    private val snapshotManager: StateSnapshotManager
) {
    private val _state = MutableStateFlow(DesktopModeState())
    val state: StateFlow<DesktopModeState> = _state.asStateFlow()

    suspend fun refreshCurrentMetrics() {
        val sizeOut = rootManager.execute("wm size", recordLog = false).stdout
        val densityOut = rootManager.execute("wm density", recordLog = false).stdout
        val freeformOut = rootManager.execute(
            "settings get global enable_freeform_support",
            recordLog = false
        ).stdout.trim()

        val activeSize = sizeOut.lineSequence()
            .firstOrNull { it.contains("Override size:") }
            ?: sizeOut.lineSequence().firstOrNull { it.contains("Physical size:") }
            ?: "Unknown"

        val activeDensity = densityOut.lineSequence()
            .firstOrNull { it.contains("Override density:") }
            ?: densityOut.lineSequence().firstOrNull { it.contains("Physical density:") }
            ?: "Unknown"

        val isFreeform = freeformOut == "1"
        val hasOverrideDensity = densityOut.contains("Override density:")

        _state.value = _state.value.copy(
            isEnabled = isFreeform && hasOverrideDensity,
            currentSize = activeSize.substringAfter(":").trim(),
            currentDensity = activeDensity.substringAfter(":").trim(),
            freeformEnabled = isFreeform
        )
    }

    suspend fun enableDesktopMode(preset: DesktopDpiPreset = _state.value.selectedPreset): Result<String> {
        val safeDpi = preset.targetDpi.coerceIn(180, 600)

        return try {
            snapshotManager.captureSnapshotIfNeeded()

            val commands = listOf(
                "settings put global enable_freeform_support 1",
                "settings put global force_resizable_activities 1",
                "settings put global force_desktop_mode_on_external_displays 1",
                "settings put global development_enable_freeform_windows_support 1",
                "wm density $safeDpi"
            )

            for (cmd in commands) {
                val res = rootManager.execute(cmd)
                if (!res.isSuccess) {
                    snapshotManager.restoreStockState()
                    refreshCurrentMetrics()
                    return Result.failure(
                        IllegalStateException("Command failed ($cmd): ${res.stderr}. Rolled back.")
                    )
                }
            }

            _state.value = _state.value.copy(
                isEnabled = true,
                selectedPreset = preset,
                statusMessage = "Desktop Mode active at $safeDpi DPI with freeform windows enabled."
            )
            refreshCurrentMetrics()
            Result.success("Desktop Mode enabled ($safeDpi DPI).")
        } catch (e: Exception) {
            snapshotManager.restoreStockState()
            refreshCurrentMetrics()
            Result.failure(e)
        }
    }

    suspend fun disableDesktopMode(): Result<String> {
        val restoreResult = snapshotManager.restoreStockState()
        refreshCurrentMetrics()
        _state.value = _state.value.copy(
            isEnabled = false,
            statusMessage = restoreResult.getOrElse { "Restore warning: ${it.message}" }
        )
        return restoreResult
    }

    suspend fun launchAppInFreeform(packageName: String, activityName: String? = null): Result<String> {
        val component = if (activityName != null) "$packageName/$activityName" else null
        val cmd = if (component != null) {
            "am start --windowingMode 5 -n $component"
        } else {
            "monkey -p $packageName -c android.intent.category.LAUNCHER 1"
        }
        val res = rootManager.execute(cmd)
        return if (res.isSuccess) {
            Result.success("Launched $packageName")
        } else {
            Result.failure(IllegalStateException(res.stderr.ifBlank { res.stdout }))
        }
    }

    fun selectPreset(preset: DesktopDpiPreset) {
        _state.value = _state.value.copy(selectedPreset = preset)
    }
}

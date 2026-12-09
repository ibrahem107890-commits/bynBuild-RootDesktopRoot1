package com.rootdesktop.controller.safety

import android.content.Context
import android.content.SharedPreferences
import com.rootdesktop.controller.root.RootManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DisplayStateSnapshot(
    val capturedAtMs: Long,
    val physicalSize: String?,
    val overrideSize: String?,
    val physicalDensity: Int?,
    val overrideDensity: Int?,
    val enableFreeformSupport: String?,
    val forceDesktopModeOnExternalDisplays: String?,
    val forceResizableActivities: String?,
    val devFreeformWindowsSupport: String?
)

class StateSnapshotManager(
    context: Context,
    private val rootManager: RootManager
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("desktop_safety_snapshot", Context.MODE_PRIVATE)

    private val _hasSnapshot = MutableStateFlow(prefs.getBoolean(KEY_HAS_SNAPSHOT, false))
    val hasSnapshot: StateFlow<Boolean> = _hasSnapshot.asStateFlow()

    suspend fun captureSnapshotIfNeeded(): DisplayStateSnapshot {
        getSavedSnapshot()?.let { return it }
        return captureFreshSnapshot()
    }

    suspend fun captureFreshSnapshot(): DisplayStateSnapshot {
        val sizeOut = rootManager.execute("wm size").stdout
        val densityOut = rootManager.execute("wm density").stdout

        val physicalSize = parseWmValue(sizeOut, "Physical size:")
        val overrideSize = parseWmValue(sizeOut, "Override size:")
        val physicalDensity = parseWmValue(densityOut, "Physical density:")?.toIntOrNull()
        val overrideDensity = parseWmValue(densityOut, "Override density:")?.toIntOrNull()

        val freeform = readGlobalSetting("enable_freeform_support")
        val forceDesktop = readGlobalSetting("force_desktop_mode_on_external_displays")
        val forceResizable = readGlobalSetting("force_resizable_activities")
        val devFreeform = readGlobalSetting("development_enable_freeform_windows_support")

        val snapshot = DisplayStateSnapshot(
            capturedAtMs = System.currentTimeMillis(),
            physicalSize = physicalSize,
            overrideSize = overrideSize,
            physicalDensity = physicalDensity,
            overrideDensity = overrideDensity,
            enableFreeformSupport = freeform,
            forceDesktopModeOnExternalDisplays = forceDesktop,
            forceResizableActivities = forceResizable,
            devFreeformWindowsSupport = devFreeform
        )

        prefs.edit().apply {
            putBoolean(KEY_HAS_SNAPSHOT, true)
            putLong(KEY_CAPTURED_AT, snapshot.capturedAtMs)
            putString(KEY_PHYS_SIZE, snapshot.physicalSize)
            putString(KEY_OVER_SIZE, snapshot.overrideSize)
            putInt(KEY_PHYS_DENSITY, snapshot.physicalDensity ?: -1)
            putInt(KEY_OVER_DENSITY, snapshot.overrideDensity ?: -1)
            putString(KEY_FREEFORM, snapshot.enableFreeformSupport)
            putString(KEY_FORCE_DESKTOP, snapshot.forceDesktopModeOnExternalDisplays)
            putString(KEY_FORCE_RESIZABLE, snapshot.forceResizableActivities)
            putString(KEY_DEV_FREEFORM, snapshot.devFreeformWindowsSupport)
        }.commit()

        _hasSnapshot.value = true
        return snapshot
    }

    fun getSavedSnapshot(): DisplayStateSnapshot? {
        if (!prefs.getBoolean(KEY_HAS_SNAPSHOT, false)) return null
        val physDensity = prefs.getInt(KEY_PHYS_DENSITY, -1).takeIf { it > 0 }
        val overDensity = prefs.getInt(KEY_OVER_DENSITY, -1).takeIf { it > 0 }
        return DisplayStateSnapshot(
            capturedAtMs = prefs.getLong(KEY_CAPTURED_AT, 0L),
            physicalSize = prefs.getString(KEY_PHYS_SIZE, null),
            overrideSize = prefs.getString(KEY_OVER_SIZE, null),
            physicalDensity = physDensity,
            overrideDensity = overDensity,
            enableFreeformSupport = prefs.getString(KEY_FREEFORM, null),
            forceDesktopModeOnExternalDisplays = prefs.getString(KEY_FORCE_DESKTOP, null),
            forceResizableActivities = prefs.getString(KEY_FORCE_RESIZABLE, null),
            devFreeformWindowsSupport = prefs.getString(KEY_DEV_FREEFORM, null)
        )
    }

    suspend fun restoreStockState(): Result<String> {
        val snapshot = getSavedSnapshot()
        val errors = mutableListOf<String>()

        if (snapshot?.overrideSize != null) {
            val res = rootManager.execute("wm size ${snapshot.overrideSize}")
            if (!res.isSuccess) errors.add("wm size restore failed: ${res.stderr}")
        } else {
            val res = rootManager.execute("wm size reset")
            if (!res.isSuccess) errors.add("wm size reset failed: ${res.stderr}")
        }

        if (snapshot?.overrideDensity != null) {
            val res = rootManager.execute("wm density ${snapshot.overrideDensity}")
            if (!res.isSuccess) errors.add("wm density restore failed: ${res.stderr}")
        } else {
            val res = rootManager.execute("wm density reset")
            if (!res.isSuccess) errors.add("wm density reset failed: ${res.stderr}")
        }

        restoreGlobalSetting("enable_freeform_support", snapshot?.enableFreeformSupport, errors)
        restoreGlobalSetting(
            "force_desktop_mode_on_external_displays",
            snapshot?.forceDesktopModeOnExternalDisplays,
            errors
        )
        restoreGlobalSetting("force_resizable_activities", snapshot?.forceResizableActivities, errors)
        restoreGlobalSetting(
            "development_enable_freeform_windows_support",
            snapshot?.devFreeformWindowsSupport,
            errors
        )

        clearSnapshot()

        return if (errors.isEmpty()) {
            Result.success("Restored stock phone display metrics and windowing flags.")
        } else {
            Result.failure(IllegalStateException(errors.joinToString("; ")))
        }
    }

    private suspend fun readGlobalSetting(key: String): String? {
        val res = rootManager.execute("settings get global $key", recordLog = false)
        if (!res.isSuccess) return null
        val value = res.stdout.trim()
        return if (value.isEmpty() || value == "null") null else value
    }

    private suspend fun restoreGlobalSetting(
        key: String,
        originalValue: String?,
        errors: MutableList<String>
    ) {
        val cmd = if (originalValue == null) {
            "settings delete global $key"
        } else {
            "settings put global $key $originalValue"
        }
        val res = rootManager.execute(cmd)
        if (!res.isSuccess) {
            errors.add("Failed restoring $key: ${res.stderr}")
        }
    }

    private fun parseWmValue(output: String, prefix: String): String? {
        return output.lineSequence()
            .firstOrNull { it.trim().startsWith(prefix) }
            ?.substringAfter(prefix)
            ?.trim()
    }

    private fun clearSnapshot() {
        prefs.edit().clear().commit()
        _hasSnapshot.value = false
    }

    companion object {
        private const val KEY_HAS_SNAPSHOT = "has_snapshot"
        private const val KEY_CAPTURED_AT = "captured_at"
        private const val KEY_PHYS_SIZE = "phys_size"
        private const val KEY_OVER_SIZE = "over_size"
        private const val KEY_PHYS_DENSITY = "phys_density"
        private const val KEY_OVER_DENSITY = "over_density"
        private const val KEY_FREEFORM = "enable_freeform_support"
        private const val KEY_FORCE_DESKTOP = "force_desktop_mode"
        private const val KEY_FORCE_RESIZABLE = "force_resizable"
        private const val KEY_DEV_FREEFORM = "dev_freeform"
    }
}

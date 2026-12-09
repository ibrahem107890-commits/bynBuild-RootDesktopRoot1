package com.rootdesktop.controller.display

import android.app.Presentation
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.rootdesktop.controller.root.RootManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ExternalDisplayInfo(
    val displayId: Int,
    val name: String,
    val width: Int,
    val height: Int,
    val refreshRate: Float,
    val isBuiltIn: Boolean
)

class DisplayCastManager(
    private val context: Context,
    private val rootManager: RootManager
) {
    private val displayManager = context.getSystemService(DisplayManager::class.java)

    private val _displays = MutableStateFlow<List<ExternalDisplayInfo>>(emptyList())
    val displays: StateFlow<List<ExternalDisplayInfo>> = _displays.asStateFlow()

    private val _selectedDisplayId = MutableStateFlow<Int?>(null)
    val selectedDisplayId: StateFlow<Int?> = _selectedDisplayId.asStateFlow()

    private var activePresentation: DesktopCanvasPresentation? = null

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshDisplays()
        override fun onDisplayRemoved(displayId: Int) {
            if (_selectedDisplayId.value == displayId) {
                dismissPresentation()
                _selectedDisplayId.value = null
            }
            refreshDisplays()
        }
        override fun onDisplayChanged(displayId: Int) = refreshDisplays()
    }

    fun startListening() {
        displayManager.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        refreshDisplays()
    }

    fun stopListening() {
        displayManager.unregisterDisplayListener(displayListener)
        dismissPresentation()
    }

    fun refreshDisplays() {
        val list = displayManager.displays.map { d ->
            val mode = d.mode
            ExternalDisplayInfo(
                displayId = d.displayId,
                name = d.name ?: "Display ${d.displayId}",
                width = mode.physicalWidth,
                height = mode.physicalHeight,
                refreshRate = mode.refreshRate,
                isBuiltIn = d.displayId == Display.DEFAULT_DISPLAY
            )
        }
        _displays.value = list
        if (_selectedDisplayId.value == null) {
            _selectedDisplayId.value = list.firstOrNull { !it.isBuiltIn }?.displayId
        }
    }

    fun selectDisplay(displayId: Int) {
        _selectedDisplayId.value = displayId
    }

    fun openCastSettings() {
        val intent = Intent(Settings.ACTION_CAST_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    suspend fun enableExternalDesktopRouting(): Result<String> {
        val r1 = rootManager.execute("settings put global force_desktop_mode_on_external_displays 1")
        val r2 = rootManager.execute("settings put global enable_freeform_support 1")
        return if (r1.isSuccess && r2.isSuccess) {
            Result.success("External Desktop routing flags enabled.")
        } else {
            Result.failure(IllegalStateException("Failed to set external desktop flags."))
        }
    }

    suspend fun moveTopTaskToDisplay(targetDisplayId: Int): Result<String> {
        val dump = rootManager.execute(
            "dumpsys activity activities | grep -E 'Task\{|topResumedActivity' | head -n 10"
        )
        val taskIdRegex = Regex("""Task\{[a-fA-F0-9]+ #(\d+)""")
        val match = taskIdRegex.find(dump.stdout)
        val taskId = match?.groupValues?.getOrNull(1)
            ?: return Result.failure(IllegalStateException("Could not resolve active Task ID from dumpsys."))

        val moveRes = rootManager.execute("am display-move $taskId $targetDisplayId")
        return if (moveRes.isSuccess) {
            Result.success("Moved task #$taskId to Display $targetDisplayId")
        } else {
            Result.failure(IllegalStateException(moveRes.stderr.ifBlank { moveRes.stdout }))
        }
    }

    suspend fun launchSettingsOnDisplay(targetDisplayId: Int): Result<String> {
        val res = rootManager.execute(
            "am start --display $targetDisplayId --windowingMode 5 -n com.android.settings/.Settings"
        )
        return if (res.isSuccess) {
            Result.success("Launched freeform Settings on Display $targetDisplayId")
        } else {
            Result.failure(IllegalStateException(res.stderr.ifBlank { res.stdout }))
        }
    }

    fun showPresentationOnDisplay(targetDisplayId: Int): Boolean {
        val display = displayManager.getDisplay(targetDisplayId) ?: return false
        dismissPresentation()
        activePresentation = DesktopCanvasPresentation(context, display).apply {
            show()
        }
        return true
    }

    fun dismissPresentation() {
        activePresentation?.dismiss()
        activePresentation = null
    }
}

class DesktopCanvasPresentation(
    outerContext: Context,
    display: Display
) : Presentation(outerContext, display) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(64, 64, 64, 64)
        }
        val title = TextView(context).apply {
            text = "Root Desktop Output Active"
            textSize = 26f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(context).apply {
            text = "Display #${display.displayId} • ${display.mode.physicalWidth}x${display.mode.physicalHeight}\nUse 'Move Top App' or launch apps onto this display."
            textSize = 15f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 0)
        }
        container.addView(title)
        container.addView(subtitle)
        setContentView(container)
    }
}

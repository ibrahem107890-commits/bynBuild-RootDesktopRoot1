package com.rootdesktop.controller

import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.rootdesktop.controller.ui.DashboardScreen
import com.rootdesktop.controller.ui.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val state by viewModel.uiState.collectAsState()
            MaterialTheme(colorScheme = darkColorScheme()) {
                DashboardScreen(
                    state = state,
                    onRetryRoot = viewModel::checkRootAndRefresh,
                    onToggleDesktop = viewModel::toggleDesktopMode,
                    onSelectPreset = viewModel::selectDpiPreset,
                    onOpenCastSettings = viewModel::openWirelessCastSettings,
                    onEnableExternalFlags = viewModel::enableExternalDesktopRouting,
                    onSelectDisplay = viewModel::selectExternalDisplay,
                    onMoveTopTask = viewModel::moveTopTaskToSelectedDisplay,
                    onShowPresentation = viewModel::showPresentationOnSelectedDisplay,
                    onToggleTrackpad = viewModel::toggleTrackpadOverlay,
                    onEmergencyRestore = viewModel::emergencyRestoreStock,
                    onClearLogs = viewModel::clearLogs,
                    onDismissBanner = viewModel::dismissBanner
                )
            }
        }
    }

    override fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        if (event != null && viewModel.inputController.handleGenericMotion(event)) {
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event != null) {
            viewModel.inputController.handleKeyEvent(event)
        }
        return super.onKeyDown(keyCode, event)
    }
}

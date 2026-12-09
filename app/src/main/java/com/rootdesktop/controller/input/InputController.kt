package com.rootdesktop.controller.input

import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class InputPeripheralsState(
    val connectedKeyboards: List<String> = emptyList(),
    val connectedMice: List<String> = emptyList(),
    val lastEventSummary: String = "No pointer or keyboard events captured yet",
    val trackpadOverlayRunning: Boolean = false
) {
    val hasPhysicalKeyboard: Boolean get() = connectedKeyboards.isNotEmpty()
    val hasPhysicalMouse: Boolean get() = connectedMice.isNotEmpty()
}

class InputController(context: Context) {

    private val inputManager = context.getSystemService(InputManager::class.java)

    private val _state = MutableStateFlow(InputPeripheralsState())
    val state: StateFlow<InputPeripheralsState> = _state.asStateFlow()

    private val deviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = refreshDevices()
        override fun onInputDeviceRemoved(deviceId: Int) = refreshDevices()
        override fun onInputDeviceChanged(deviceId: Int) = refreshDevices()
    }

    fun startListening() {
        inputManager.registerInputDeviceListener(deviceListener, Handler(Looper.getMainLooper()))
        refreshDevices()
    }

    fun stopListening() {
        inputManager.unregisterInputDeviceListener(deviceListener)
    }

    fun refreshDevices() {
        val keyboards = mutableListOf<String>()
        val mice = mutableListOf<String>()

        for (id in inputManager.inputDeviceIds) {
            val device = inputManager.getInputDevice(id) ?: continue
            if (device.isVirtual) continue

            val sources = device.sources
            val isKeyboard = (sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD &&
                device.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
            val isMouse = (sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE ||
                (sources and InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD

            if (isKeyboard) keyboards.add(device.name)
            if (isMouse) mice.add(device.name)
        }

        _state.value = _state.value.copy(
            connectedKeyboards = keyboards.distinct(),
            connectedMice = mice.distinct()
        )
    }

    fun handleGenericMotion(event: MotionEvent): Boolean {
        val isMouse = event.isFromSource(InputDevice.SOURCE_MOUSE) ||
            event.isFromSource(InputDevice.SOURCE_TOUCHPAD)
        if (!isMouse) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_SCROLL -> {
                val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                val hScroll = event.getAxisValue(MotionEvent.AXIS_HSCROLL)
                updateSummary("Mouse Scroll (V=%.2f, H=%.2f)".format(vScroll, hScroll))
                return true
            }
            MotionEvent.ACTION_BUTTON_PRESS -> {
                val btn = when (event.actionButton) {
                    MotionEvent.BUTTON_PRIMARY -> "Left Click"
                    MotionEvent.BUTTON_SECONDARY -> "Right Click (Context)"
                    MotionEvent.BUTTON_TERTIARY -> "Middle Click"
                    else -> "Button ${event.actionButton}"
                }
                updateSummary("$btn at (${event.x.toInt()}, ${event.y.toInt()})")
                return true
            }
            MotionEvent.ACTION_HOVER_MOVE -> {
                updateSummary("Hover (${event.x.toInt()}, ${event.y.toInt()})")
            }
        }
        return false
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val modifiers = buildList {
            if (event.isCtrlPressed) add("Ctrl")
            if (event.isAltPressed) add("Alt")
            if (event.isShiftPressed) add("Shift")
            if (event.isMetaPressed) add("Super")
        }
        val keyName = KeyEvent.keyCodeToString(event.keyCode).removePrefix("KEYCODE_")
        val combo = if (modifiers.isEmpty()) keyName else "${modifiers.joinToString("+")}+$keyName"
        updateSummary("Key: $combo")
        return false
    }

    fun setOverlayRunning(running: Boolean) {
        _state.value = _state.value.copy(trackpadOverlayRunning = running)
    }

    private fun updateSummary(text: String) {
        _state.value = _state.value.copy(lastEventSummary = text)
    }
}

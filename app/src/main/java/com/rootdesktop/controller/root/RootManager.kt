package com.rootdesktop.controller.root

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.File
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class RootStatus(
    val isRooted: Boolean = false,
    val suBinaryPath: String? = null,
    val providerName: String = "Unknown",
    val uid: Int? = null,
    val checked: Boolean = false,
    val errorMessage: String? = null
)

data class RootResult(
    val command: String,
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val durationMs: Long,
    val timedOut: Boolean = false
) {
    val isSuccess: Boolean get() = !timedOut && exitCode == 0
}

data class CommandLogEntry(
    val timestamp: String,
    val command: String,
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val durationMs: Long,
    val timedOut: Boolean
)

class RootManager {

    private val _logs = MutableStateFlow<List<CommandLogEntry>>(emptyList())
    val logs: StateFlow<List<CommandLogEntry>> = _logs.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    suspend fun verifyRootAccess(): RootStatus = withContext(Dispatchers.IO) {
        val suPath = findSuBinary()
        val idResult = execute("id", timeoutMs = 4000L, recordLog = true)

        if (!idResult.isSuccess || !idResult.stdout.contains("uid=0")) {
            return@withContext RootStatus(
                isRooted = false,
                suBinaryPath = suPath,
                providerName = "Not Granted / Unavailable",
                checked = true,
                errorMessage = if (idResult.timedOut) {
                    "Root prompt timed out."
                } else {
                    "Root access denied or device is not rooted."
                }
            )
        }

        val provider = detectRootProvider()
        RootStatus(
            isRooted = true,
            suBinaryPath = suPath ?: "su",
            providerName = provider,
            uid = 0,
            checked = true,
            errorMessage = null
        )
    }

    private fun findSuBinary(): String? {
        val candidates = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/vendor/bin/su",
            "/su/bin/su",
            "/data/adb/ksu/bin/su",
            "/data/adb/ap/bin/su"
        )
        return candidates.firstOrNull { File(it).exists() }
    }

    private suspend fun detectRootProvider(): String {
        val magisk = execute("magisk -v 2>/dev/null", timeoutMs = 2000L, recordLog = false)
        if (magisk.isSuccess && magisk.stdout.isNotBlank()) {
            return "Magisk (${magisk.stdout.trim()})"
        }
        val suVer = execute("su -v 2>/dev/null", timeoutMs = 2000L, recordLog = false)
        val verText = suVer.stdout.trim()
        return when {
            verText.contains("KernelSU", ignoreCase = true) -> "KernelSU ($verText)"
            verText.contains("APatch", ignoreCase = true) -> "APatch ($verText)"
            verText.contains("SUPERSU", ignoreCase = true) -> "SuperSU ($verText)"
            verText.isNotBlank() -> verText
            else -> "Standard su (uid=0)"
        }
    }

    suspend fun execute(
        command: String,
        timeoutMs: Long = 8000L,
        recordLog: Boolean = true
    ): RootResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        var process: Process? = null

        try {
            process = ProcessBuilder("su")
                .redirectErrorStream(false)
                .start()

            val os = DataOutputStream(process.outputStream)
            os.writeBytes("$command\n")
            os.writeBytes("exit\n")
            os.flush()
            os.close()

            val result = withTimeoutOrNull(timeoutMs) {
                coroutineScope {
                    val outDeferred = async {
                        BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
                    }
                    val errDeferred = async {
                        BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
                    }
                    val exitCode = process.waitFor()
                    Triple(exitCode, outDeferred.await().trim(), errDeferred.await().trim())
                }
            }

            val elapsed = System.currentTimeMillis() - startMs
            if (result == null) {
                process.destroyForcibly()
                process.waitFor(500, TimeUnit.MILLISECONDS)
                val timedOutResult = RootResult(
                    command = command,
                    exitCode = -1,
                    stdout = "",
                    stderr = "Command timed out after ${timeoutMs}ms",
                    durationMs = elapsed,
                    timedOut = true
                )
                if (recordLog) appendLog(timedOutResult)
                return@withContext timedOutResult
            }

            val rootResult = RootResult(
                command = command,
                exitCode = result.first,
                stdout = result.second,
                stderr = result.third,
                durationMs = elapsed,
                timedOut = false
            )
            if (recordLog) appendLog(rootResult)
            rootResult
        } catch (e: Exception) {
            process?.destroyForcibly()
            val elapsed = System.currentTimeMillis() - startMs
            val errorResult = RootResult(
                command = command,
                exitCode = -1,
                stdout = "",
                stderr = e.message ?: "Failed to spawn su process",
                durationMs = elapsed,
                timedOut = false
            )
            if (recordLog) appendLog(errorResult)
            errorResult
        }
    }

    private fun appendLog(result: RootResult) {
        val entry = CommandLogEntry(
            timestamp = timeFormat.format(Date()),
            command = result.command,
            exitCode = result.exitCode,
            stdout = result.stdout,
            stderr = result.stderr,
            durationMs = result.durationMs,
            timedOut = result.timedOut
        )
        _logs.update { current ->
            (listOf(entry) + current).take(100)
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}

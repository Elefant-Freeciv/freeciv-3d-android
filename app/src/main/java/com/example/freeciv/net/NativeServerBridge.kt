package com.example.freeciv.net

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * JNI Bridge to the official upstream Freeciv 3.2.7 C server (libfreeciv_server.so)
 * compiled natively for Android via NDK/CMake.
 */
object NativeServerBridge {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _consoleLines = MutableStateFlow<List<String>>(emptyList())
    val consoleLines: StateFlow<List<String>> = _consoleLines.asStateFlow()

    @Volatile
    private var libsLoaded = false

    fun ensureNativeLoaded(): Boolean {
        if (libsLoaded) return true
        return try {
            System.loadLibrary("freeciv_server")
            libsLoaded = true
            true
        } catch (t: Throwable) {
            appendLog("[JNI] Failed loading libfreeciv_server.so: ${t.message}")
            false
        }
    }

    /**
     * Extracts bundled upstream Freeciv 3.2.7 data/ rulesets and nations to app internal storage
     * once so freeciv-server can read them via FREECIV_DATA_PATH.
     */
    suspend fun prepareServerDataDir(context: Context): File = withContext(Dispatchers.IO) {
        val dataRoot = File(context.filesDir, "freeciv_data")
        val savesDir = File(context.filesDir, "freeciv_saves")
        savesDir.mkdirs()

        val marker = File(dataRoot, ".r3_2_7_ready")
        if (!marker.exists()) {
            dataRoot.mkdirs()
            copyAssetDir(context, "freeciv-data", dataRoot)
            marker.writeText("R3_2_7")
        }
        dataRoot
    }

    private fun copyAssetDir(context: Context, assetPath: String, destDir: File) {
        val entries = context.assets.list(assetPath) ?: return
        if (entries.isEmpty()) {
            // File leaf
            destDir.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                FileOutputStream(destDir).use { output ->
                    input.copyTo(output)
                }
            }
        } else {
            destDir.mkdirs()
            for (child in entries) {
                copyAssetDir(context, "$assetPath/$child", File(destDir, child))
            }
        }
    }

    fun startEmbeddedServer(
        dataDir: File,
        savesDir: File,
        port: Int = 5556,
        ruleset: String = "civ2civ3",
        saveFileToLoad: File? = null,
        initScriptFile: File? = null
    ): Boolean {
        if (!ensureNativeLoaded()) return false
        if (_isRunning.value) {
            stopEmbeddedServer()
        }
        _consoleLines.value = listOf("[Freeciv 3.2.7 Server] Starting on 127.0.0.1:$port (ruleset=$ruleset)...")
        val ok = nativeStartServer(
            dataDir.absolutePath,
            savesDir.absolutePath,
            port,
            ruleset,
            saveFileToLoad?.absolutePath ?: "",
            initScriptFile?.absolutePath ?: ""
        )
        _isRunning.value = ok
        return ok
    }

    fun sendCommand(command: String) {
        if (_isRunning.value) {
            appendLog("> $command")
            nativeSendCommand(command)
        }
    }

    fun stopEmbeddedServer() {
        if (_isRunning.value) {
            nativeStopServer()
            _isRunning.value = false
            appendLog("[Freeciv 3.2.7 Server] Stopped.")
        }
    }

    @JvmStatic
    fun onNativeLog(line: String) {
        appendLog(line)
    }

    @JvmStatic
    fun onNativeServerExited(code: Int) {
        _isRunning.value = false
        appendLog("[Freeciv 3.2.7 Server] Exited with code $code")
    }

    private fun appendLog(line: String) {
        _consoleLines.update { prev -> (prev + line).takeLast(150) }
    }

    private external fun nativeStartServer(
        dataPath: String,
        savesPath: String,
        port: Int,
        ruleset: String,
        loadSavePath: String,
        initScriptPath: String
    ): Boolean

    private external fun nativeSendCommand(command: String)
    private external fun nativeStopServer()
}

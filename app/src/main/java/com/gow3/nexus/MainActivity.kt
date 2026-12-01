package com.gow3.nexus

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.gow3.nexus.data.GameFolderManager
import com.gow3.nexus.data.GameSfo
import com.gow3.nexus.data.LaunchParams
import com.gow3.nexus.data.NexusConfig
import com.gow3.nexus.game.GameActivity
import com.gow3.nexus.nativebridge.NativeBridge
import com.gow3.nexus.ui.AboutDialog
import com.gow3.nexus.ui.HomeUiState
import com.gow3.nexus.ui.LauncherScreen
import com.gow3.nexus.ui.SettingsDialog
import com.gow3.nexus.ui.theme.Gow3NexusTheme
import java.io.File

/**
 * Launcher entry point.
 *
 * Responsibilities:
 *  - resolve and validate the user's game folder
 *  - keep `gow3.ini` in sync through [NexusConfig]
 *  - gate the Launch action on a loaded runtime core
 *  - hand control to [GameActivity]
 */
class MainActivity : ComponentActivity() {

    private var uiState by mutableStateOf(HomeUiState())
    private var showSettings by mutableStateOf(false)
    private var showAbout by mutableStateOf(false)
    private var settingsValues by mutableStateOf<Map<String, String>>(emptyMap())

    private var gameDir: File? = null

    private val requestLegacyStorage =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshState()
        }

    private val pickFolder =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
            if (uri != null) onFolderPicked(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)

        requestStorageAccessIfNeeded()
        refreshState()

        setContent {
            Gow3NexusTheme {
                LauncherScreen(
                    state = uiState,
                    onSelectFolder = { pickFolder.launch(null) },
                    onLaunch = ::launchGame,
                    onSettings = ::openSettings,
                    onAbout = { showAbout = true },
                )

                if (showSettings) {
                    SettingsDialog(
                        values = settingsValues,
                        onDismiss = { showSettings = false },
                        onSave = ::saveSettings,
                        onReset = ::resetSettings,
                    )
                }

                if (showAbout) {
                    AboutDialog(
                        coreVersion = NativeBridge.coreVersion(),
                        onDismiss = { showAbout = false },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The user may have granted all-files access while we were backgrounded.
        refreshState()
    }

    // -------------------------------------------------------------- storage

    private fun requestStorageAccessIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                runCatching {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.fromParts("package", packageName, null),
                        ),
                    )
                }
            }
            return
        }

        val missing = buildList {
            if (ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        if (missing.isNotEmpty()) requestLegacyStorage.launch(missing.toTypedArray())
    }

    private fun onFolderPicked(uri: Uri) {
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        GameFolderManager.rememberTreeUri(this, uri)

        val mapped = GameFolderManager.pathFromTreeUri(this, uri)
        if (mapped == null) {
            toast(getString(R.string.folder_expected))
            refreshState()
            return
        }

        GameFolderManager.rememberGameDir(this, mapped)
        refreshState()
        GameFolderManager.ensureConfig(this)
    }

    // ---------------------------------------------------------------- state

    private fun refreshState() {
        val dir = GameFolderManager.resolve(this)
        gameDir = dir

        if (dir == null) {
            uiState = HomeUiState(
                gameReady = false,
                statusLabel = getString(R.string.home_status_missing),
                statusDetail = getString(R.string.folder_expected),
                coreAvailable = NativeBridge.isCoreAvailable,
            )
            return
        }

        uiState = when (val validation = GameFolderManager.validate(dir)) {
            is GameFolderManager.Validation.Valid -> {
                val sfo = GameSfo.readFrom(dir)
                HomeUiState(
                    gameReady = true,
                    statusLabel = getString(R.string.home_status_ready),
                    statusDetail = dir.absolutePath,
                    title = sfo?.title ?: validation.title ?: dir.name,
                    titleId = sfo?.titleId ?: validation.titleId,
                    coreAvailable = NativeBridge.isCoreAvailable,
                ).also { GameFolderManager.ensureConfig(this) }
            }

            is GameFolderManager.Validation.Incomplete -> HomeUiState(
                gameReady = false,
                statusLabel = getString(R.string.home_status_invalid),
                statusDetail = GameFolderManager.describe(validation),
                coreAvailable = NativeBridge.isCoreAvailable,
            )

            is GameFolderManager.Validation.Invalid -> HomeUiState(
                gameReady = false,
                statusLabel = getString(R.string.home_status_invalid),
                statusDetail = validation.reason,
                coreAvailable = NativeBridge.isCoreAvailable,
            )
        }
    }

    // ------------------------------------------------------------- settings

    private fun openSettings() {
        val dir = gameDir ?: return
        settingsValues = LaunchParams.resolve(NexusConfig.load(dir))
        showSettings = true
    }

    private fun saveSettings(values: Map<String, String>) {
        val dir = gameDir
        if (dir == null) {
            showSettings = false
            return
        }
        val ok = NexusConfig.save(dir, values)
        toast(getString(if (ok) R.string.settings_saved else R.string.settings_save_failed))
        showSettings = false
    }

    private fun resetSettings() {
        val dir = gameDir ?: return
        NexusConfig.reset(dir)
        settingsValues = LaunchParams.resolve(emptyMap())
        NexusConfig.save(dir, settingsValues)
        toast(getString(R.string.settings_saved))
    }

    // --------------------------------------------------------------- launch

    private fun launchGame() {
        val dir = gameDir ?: run {
            toast(getString(R.string.home_status_missing))
            return
        }
        if (!NativeBridge.isCoreAvailable) {
            // Surface the exact reason instead of a silent no-op.
            toast(NativeBridge.loadError ?: getString(R.string.game_core_missing))
            return
        }
        startActivity(
            Intent(this, GameActivity::class.java)
                .putExtra(GameActivity.EXTRA_GAME_DIR, dir.absolutePath),
        )
    }

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}

package fr.antoinehory.ostina

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import fr.antoinehory.ostina.data.engine.tsf.TsfNativeAudioEngine
import fr.antoinehory.ostina.data.storage.SoundFontStorage
import fr.antoinehory.ostina.ui.reader.ScoreReaderRoute
import fr.antoinehory.ostina.ui.reader.ScoreReaderViewModel
import fr.antoinehory.ostina.ui.theme.OstinaTheme

class MainActivity : ComponentActivity() {

    private val readerViewModel: ScoreReaderViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        (readerViewModel.audioEngine as? TsfNativeAudioEngine)
            ?.attachContext(applicationContext)
        readerViewModel.attachSoundFontStorage(SoundFontStorage(applicationContext))

        intent?.data?.let(::handleIncomingUri)

        setContent {
            val importLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) handleIncomingUri(uri)
            }
            val sf2ImportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) handleSoundFontImportUri(uri)
            }

            OstinaTheme(darkTheme = true) {
                ScoreReaderRoute(
                    viewModel = readerViewModel,
                    onImportClick = { importLauncher.launch(arrayOf("*/*")) },
                    onImportSoundFontClick = { sf2ImportLauncher.launch(arrayOf("*/*")) }
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            readerViewModel.onBackgrounded()
        }
    }

    private fun handleIncomingUri(uri: Uri) {
        val fileName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "score.musicxml"
        val bytes = runCatching {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return
        readerViewModel.importFileBytes(fileName, bytes)
    }

    private fun handleSoundFontImportUri(uri: Uri) {
        val fileName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "custom.sf2"
        val bytes = runCatching {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return
        readerViewModel.importSoundFont(fileName, bytes)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }
}

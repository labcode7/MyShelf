package com.localcine.player

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.localcine.player.domain.model.AppSettings
import com.localcine.player.domain.repository.SettingsRepository
import com.localcine.player.domain.repository.TraktRepository
import com.localcine.player.ui.components.MyShelfSplashOverlay
import com.localcine.player.ui.navigation.LocalCineNavHost
import com.localcine.player.ui.theme.LocalCineTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var traktRepository: TraktRepository

    private var isPlayerActive = false
    private var isInPipModeState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleTraktIntent(intent)

        setContent {
            val settings by settingsRepository.observeSettings()
                .collectAsStateWithLifecycle(initialValue = AppSettings())

            LocalCineTheme(
                themeMode = settings.themeMode,
                glassIntensity = settings.glassIntensity
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LocalCineNavHost(
                        isInPipMode = isInPipModeState,
                        onPlayerScreenActiveChanged = { active ->
                            isPlayerActive = active
                            updateAutoPipParams(active)
                        },
                        onEnterPipMode = { triggerPictureInPicture() }
                    )
                    MyShelfSplashOverlay()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTraktIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isPlayerActive) {
            triggerPictureInPicture()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }

    private fun updateAutoPipParams(enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .setAutoEnterEnabled(enabled)
                .setSeamlessResizeEnabled(true)
                .build()
            runCatching { setPictureInPictureParams(params) }
        }
    }

    private fun triggerPictureInPicture() {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setSeamlessResizeEnabled(true)
        }
        enterPictureInPictureMode(builder.build())
    }

    private fun handleTraktIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "localcine" && data.host == "trakt-callback") {
            lifecycleScope.launch {
                traktRepository.handleOAuthCallback(data)
                    .onSuccess { auth ->
                        val name = auth.username?.let { "@$it" } ?: "Trakt"
                        Toast.makeText(this@MainActivity, "Connected to $name", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { ex ->
                        Toast.makeText(
                            this@MainActivity,
                            ex.message ?: "Trakt OAuth failed",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
        }
    }
}

package mxtune.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import mxtune.app.language.setLocalizedContent
import mxtune.app.player.PlayerPrefs
import mxtune.app.sharing.PlaylistSharing
import mxtune.app.sharing.PlaylistInvitation
import mxtune.app.sharing.parsePlaylistInvitation
import mxtune.app.theme.Effects
import mxtune.app.theme.MxTuneTheme
import mxtune.app.theme.ThemePrefs
import mxtune.app.ui.MxTuneApp
import mxtune.app.ui.nav.NavbarPrefs

class MainActivity : ComponentActivity() {
    private val playlistSharing by lazy { PlaylistSharing.get(this) }
    private var playlistInvitation by mutableStateOf<PlaylistInvitation?>(null)
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onStart() {
        super.onStart()
        playlistSharing.activityStarted()
    }

    override fun onStop() {
        playlistSharing.activityStopped()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) readPlaylistInvitation(intent)
        Effects.load(this, NavbarPrefs(this).loadAppearance().blurDp)
        enableEdgeToEdge()
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setLocalizedContent {
            val context = LocalContext.current
            val prefs = remember { ThemePrefs(context) }
            val playerPrefs = remember { PlayerPrefs(context) }
            val navbarPrefs = remember { NavbarPrefs(context) }
            var themeSettings by remember { mutableStateOf(prefs.load()) }
            var playerSettings by remember { mutableStateOf(playerPrefs.load()) }
            var activeTrackSettings by remember { mutableStateOf(navbarPrefs.loadActiveTrack()) }
            var navbarLayout by remember { mutableStateOf(navbarPrefs.loadLayout()) }
            var navbarAppearance by remember { mutableStateOf(navbarPrefs.loadAppearance()) }
            MxTuneTheme(settings = themeSettings) {
                MxTuneApp(
                    playlistInvitation = playlistInvitation,
                    onPlaylistInvitationHandled = { playlistInvitation = null },
                    themeSettings = themeSettings,
                    onThemeSettingsChange = { updated ->
                        themeSettings = updated
                        prefs.save(updated)
                    },
                    playerSettings = playerSettings,
                    onPlayerSettingsChange = { updated ->
                        playerSettings = updated
                        playerPrefs.save(updated)
                    },
                    activeTrackSettings = activeTrackSettings,
                    onActiveTrackSettingsChange = { settings ->
                        activeTrackSettings = settings
                        navbarPrefs.saveActiveTrack(settings)
                    },
                    navbarAppearance = navbarAppearance,
                    onNavbarAppearanceChange = { appearance ->
                        if (appearance.blurDp != Effects.blur.navbar) Effects.update(Effects.blur.copy(navbar = appearance.blurDp))
                        navbarAppearance = appearance
                        navbarPrefs.saveAppearance(appearance)
                    },
                    navbarLayout = navbarLayout,
                    onNavbarLayoutChange = { settings ->
                        navbarLayout = settings
                        navbarPrefs.saveLayout(settings)
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readPlaylistInvitation(intent)
    }

    private fun readPlaylistInvitation(intent: Intent) {
        if (intent.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        val invitation = parsePlaylistInvitation(uri, getString(R.string.playlist_share_host)) ?: return
        playlistInvitation = invitation
    }
}

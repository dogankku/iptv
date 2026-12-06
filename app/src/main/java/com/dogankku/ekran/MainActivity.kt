package com.dogankku.ekran

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dogankku.ekran.ui.AddPlaylistScreen
import com.dogankku.ekran.ui.AppViewModel
import com.dogankku.ekran.ui.BrowseScreen
import com.dogankku.ekran.ui.EkranTheme
import com.dogankku.ekran.ui.EpisodesScreen
import com.dogankku.ekran.ui.GuideScreen
import com.dogankku.ekran.ui.PaywallDialog
import com.dogankku.ekran.ui.PlaylistsScreen
import com.dogankku.ekran.ui.ProfilesScreen
import com.dogankku.ekran.ui.RecordingsScreen
import com.dogankku.ekran.ui.SettingsScreen
import com.dogankku.ekran.ui.Screen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openRecordings = intent?.getBooleanExtra("openRecordings", false) == true
        setContent { AppRoot(openRecordings) }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("openRecordings", false)) {
            setContent { AppRoot(openRecordings = true) }
        }
    }
}

@Composable
private fun AppRoot(openRecordings: Boolean, vm: AppViewModel = viewModel()) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    BackHandler(enabled = screen !is Screen.Playlists) { vm.back() }
    LaunchedEffect(openRecordings) { if (openRecordings && screen != Screen.Recordings) vm.openRecordings() }

    // Android 13+: kayıt bildirimi için izin
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(screen) {
        if (screen == Screen.Recordings && Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    EkranTheme(accent = profile.accent, amoled = profile.amoled) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (val s = screen) {
            Screen.Playlists -> PlaylistsScreen(vm)
            Screen.AddPlaylist -> AddPlaylistScreen(vm)
            Screen.Browse -> BrowseScreen(vm)
            Screen.Guide -> GuideScreen(vm)
            is Screen.Episodes -> EpisodesScreen(vm, s.series)
            Screen.Profiles -> ProfilesScreen(vm)
            Screen.Settings -> SettingsScreen(vm)
            Screen.Recordings -> RecordingsScreen(vm)
        }
        PaywallDialog(vm)
    }
    }
}

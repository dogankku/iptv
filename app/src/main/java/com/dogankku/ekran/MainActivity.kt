package com.dogankku.ekran

import android.os.Bundle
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
import com.dogankku.ekran.ui.PlaylistsScreen
import com.dogankku.ekran.ui.Screen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { EkranTheme { AppRoot() } }
    }
}

@Composable
private fun AppRoot(vm: AppViewModel = viewModel()) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    BackHandler(enabled = screen !is Screen.Playlists) { vm.back() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (val s = screen) {
            Screen.Playlists -> PlaylistsScreen(vm)
            Screen.AddPlaylist -> AddPlaylistScreen(vm)
            Screen.Browse -> BrowseScreen(vm)
            Screen.Guide -> GuideScreen(vm)
            is Screen.Episodes -> EpisodesScreen(vm, s.series)
        }
    }
}

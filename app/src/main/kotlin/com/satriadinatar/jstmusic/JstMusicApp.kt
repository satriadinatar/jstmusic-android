package com.satriadinatar.jstmusic

import androidx.compose.material3.Scaffold
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.feature.player.MiniPlayer
import com.satriadinatar.jstmusic.feature.search.SearchScreen
import com.satriadinatar.jstmusic.feature.search.SearchViewModel

private const val SEARCH = "search"

@Composable
fun JstMusicApp(catalog: MusicCatalog, player: PlayerController) {
    val navigation = rememberNavController()
    Scaffold(bottomBar = { MiniPlayer(player, onOpen = {}, Modifier.navigationBarsPadding()) }) { padding ->
        NavHost(navigation, startDestination = SEARCH) {
            composable(SEARCH) {
                SearchScreen(viewModel { SearchViewModel(catalog) }, onPlay = player::playWithRadio, contentPadding = padding)
            }
        }
    }
}

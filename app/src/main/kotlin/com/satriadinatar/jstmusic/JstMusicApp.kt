package com.satriadinatar.jstmusic

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.feature.library.LibraryScreen
import com.satriadinatar.jstmusic.feature.player.MiniPlayer
import com.satriadinatar.jstmusic.feature.search.SearchScreen
import com.satriadinatar.jstmusic.feature.search.SearchViewModel

private enum class Tab(val route: String, @param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    SEARCH("search", R.string.tab_search, R.drawable.ic_search),
    LIBRARY("library", R.string.tab_library, R.drawable.ic_library),
}

@Composable
fun JstMusicApp(catalog: MusicCatalog, player: PlayerController) {
    val navigation = rememberNavController()
    val entry by navigation.currentBackStackEntryAsState()
    Scaffold(
        bottomBar = {
            Column {
                MiniPlayer(player, onOpen = {})
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = entry?.destination?.route == tab.route,
                            onClick = {
                                navigation.navigate(tab.route) {
                                    popUpTo(navigation.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                            label = { Text(stringResource(tab.label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(navigation, startDestination = Tab.SEARCH.route) {
            composable(Tab.SEARCH.route) {
                SearchScreen(viewModel { SearchViewModel(catalog) }, onPlay = player::playWithRadio, contentPadding = padding)
            }
            composable(Tab.LIBRARY.route) { LibraryScreen(contentPadding = padding) }
        }
    }
}

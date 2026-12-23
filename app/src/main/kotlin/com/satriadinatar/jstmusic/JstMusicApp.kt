package com.satriadinatar.jstmusic

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.satriadinatar.jstmusic.core.model.LyricsRepository
import com.satriadinatar.jstmusic.core.model.MusicCatalog
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.feature.collection.CollectionScreen
import com.satriadinatar.jstmusic.feature.collection.CollectionViewModel
import com.satriadinatar.jstmusic.feature.player.LyricsViewModel
import com.satriadinatar.jstmusic.feature.player.MiniPlayer
import com.satriadinatar.jstmusic.feature.player.NowPlayingScreen
import com.satriadinatar.jstmusic.feature.search.SearchScreen
import com.satriadinatar.jstmusic.feature.search.SearchViewModel
import kotlinx.serialization.Serializable

@Serializable
private data object SearchRoute

@Serializable
private data object NowPlayingRoute

@Serializable
private data class CollectionRoute(
    val browseId: String,
    /** A [SearchHit.Kind] by name; navigation cannot restore enums in minified builds. */
    val kind: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
) {
    constructor(card: SearchHit.Card) : this(card.browseId, card.kind.name, card.title, card.subtitle, card.artworkUrl)

    fun toCard() = SearchHit.Card(browseId, SearchHit.Kind.valueOf(kind), title, subtitle, artworkUrl)
}

@Serializable
private data object AboutRoute

@Serializable
private data class LicenseRoute(val name: String)

@Composable
fun JstMusicApp(catalog: MusicCatalog, lyrics: LyricsRepository, player: PlayerController) {
    val navigation = rememberNavController()
    val entry by navigation.currentBackStackEntryAsState()
    val isNowPlaying = entry?.destination?.hasRoute<NowPlayingRoute>() == true
    Scaffold(
        bottomBar = {
            if (!isNowPlaying) {
                MiniPlayer(player, onOpen = { navigation.navigate(NowPlayingRoute) { launchSingleTop = true } })
            }
        },
        // Every screen keeps clear of the system bars itself.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        NavHost(
            navigation,
            startDestination = SearchRoute,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
        ) {
            composable<SearchRoute> {
                SearchScreen(
                    viewModel { SearchViewModel(catalog) },
                    onPlay = player::playWithRadio,
                    contentPadding = padding,
                    onOpen = { navigation.navigate(CollectionRoute(it)) { launchSingleTop = true } },
                    player = player,
                    onAbout = { navigation.navigate(AboutRoute) { launchSingleTop = true } },
                )
            }
            composable<AboutRoute> {
                AboutScreen(
                    onOpenLicense = { navigation.navigate(LicenseRoute(it.name)) { launchSingleTop = true } },
                    contentPadding = padding,
                )
            }
            composable<LicenseRoute> { route ->
                LicenseScreen(License.valueOf(route.toRoute<LicenseRoute>().name), contentPadding = padding)
            }
            composable<CollectionRoute> { route ->
                val card = route.toRoute<CollectionRoute>().toCard()
                CollectionScreen(
                    viewModel { CollectionViewModel(catalog, card) },
                    player,
                    onBack = { navigation.popBackStack() },
                    contentPadding = padding,
                )
            }
            composable<NowPlayingRoute>(
                enterTransition = { slideInVertically { it } },
                popExitTransition = { slideOutVertically { it } },
            ) {
                NowPlayingScreen(
                    player,
                    viewModel { LyricsViewModel(player, lyrics) },
                    onClose = { navigation.popBackStack() },
                )
            }
        }
    }
}

package com.satriadinatar.jstmusic.core.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What the menu of one song does. */
@Immutable
class SongActions(
    val playNext: () -> Unit,
    val addToQueue: () -> Unit,
    val startRadio: () -> Unit,
)

/**
 * A song, artist, album or playlist. With [menu] it gets a "more" button, and a long press opens the
 * same menu. [trailing] goes before that button.
 */
@Composable
fun TrackRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    artworkSize: Dp = 48.dp,
    isRound: Boolean = false,
    isExplicit: Boolean = false,
    isCurrent: Boolean = false,
    menu: SongActions? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    ListItem(
        onClick = onClick,
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        onLongClick = if (menu == null) null else ({ isMenuOpen = true }),
        onLongClickLabel = if (menu == null) null else stringResource(R.string.ui_more_options, title),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Box(contentAlignment = Alignment.Center) {
                Artwork(artworkUrl, artworkSize, isRound = isRound)
                if (isCurrent) NowPlayingMark()
            }
        },
        supportingContent = {
            // Two different baselines would make ListItem take this for two lines and grow.
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isExplicit) ExplicitBadge(Modifier.alignByBaseline())
                Text(subtitle, Modifier.alignByBaseline(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        trailingContent = if (menu == null) {
            trailing
        } else {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    trailing?.invoke()
                    Box {
                        IconButton(onClick = { isMenuOpen = true }) {
                            Icon(painterResource(R.drawable.ic_more), stringResource(R.string.ui_more_options, title))
                        }
                        SongMenu(isMenuOpen, menu, onDismiss = { isMenuOpen = false })
                    }
                }
            }
        },
    ) {
        Text(
            title,
            color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.Unspecified,
            fontWeight = if (isCurrent) FontWeight.Bold else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SongMenu(isOpen: Boolean, actions: SongActions, onDismiss: () -> Unit) {
    val context = LocalContext.current
    // Queue changes are not visible from a list, so they need a word of confirmation.
    fun confirm(message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    DropdownMenu(expanded = isOpen, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ui_play_next)) },
            onClick = {
                onDismiss()
                actions.playNext()
                confirm(R.string.ui_will_play_next)
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ui_add_to_queue)) },
            onClick = {
                onDismiss()
                actions.addToQueue()
                confirm(R.string.ui_added_to_queue)
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ui_start_radio)) },
            onClick = {
                onDismiss()
                actions.startRadio()
            },
        )
    }
}

@Composable
private fun NowPlayingMark() {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
        Icon(
            painterResource(R.drawable.ic_volume),
            stringResource(R.string.ui_now_playing),
            Modifier.padding(4.dp).size(18.dp),
        )
    }
}

@Composable
fun ExplicitBadge(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.ui_explicit)
    Surface(
        modifier.clearAndSetSemantics { contentDescription = label },
        shape = RoundedCornerShape(3.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            stringResource(R.string.ui_explicit_badge),
            Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

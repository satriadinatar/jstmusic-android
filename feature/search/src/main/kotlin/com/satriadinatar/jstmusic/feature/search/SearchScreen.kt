package com.satriadinatar.jstmusic.feature.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.SearchFilter
import com.satriadinatar.jstmusic.core.model.SearchHit
import com.satriadinatar.jstmusic.core.model.Track
import com.satriadinatar.jstmusic.core.ui.LoadingIndicator
import com.satriadinatar.jstmusic.core.ui.StatusMessage
import com.satriadinatar.jstmusic.core.ui.screenPadding
import com.satriadinatar.jstmusic.core.ui.R as UiR

/**
 * @param onOpen an artist, album or playlist was tapped
 * @param player adds the song menu and marks the current song; without it, songs have no menu
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onPlay: (Track) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    onOpen: (SearchHit.Card) -> Unit = {},
    player: PlayerController? = null,
    onAbout: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Kept here as well because a text field that waits for a flow drops letters during fast typing.
    var field by remember { mutableStateOf(viewModel.state.value.query.asField()) }
    val fieldFocus = remember { FocusRequester() }
    val resultsFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    fun closeKeyboard() {
        // With a hardware key, merely clearing the focus gives it straight back to the text field,
        // which reopens the keyboard. The results take it instead.
        resultsFocus.requestFocus()
        keyboard?.hide()
    }

    fun search(query: String) {
        if (query.isBlank()) return
        field = query.asField()
        closeKeyboard()
        viewModel.search(query)
    }

    fun edit(value: TextFieldValue) {
        field = value
        viewModel.setQuery(value.text)
    }

    val rows = rememberResultRows(
        player,
        onPlay = {
            closeKeyboard()
            onPlay(it)
        },
        onOpen = {
            closeKeyboard()
            onOpen(it)
        },
    )

    Column(modifier.fillMaxSize().screenPadding(contentPadding)) {
        SearchField(
            field,
            onChange = ::edit,
            onSearch = { search(field.text) },
            onClear = {
                edit(TextFieldValue())
                fieldFocus.requestFocus()
                keyboard?.show()
            },
            Modifier.focusRequester(fieldFocus),
        )
        Column(Modifier.fillMaxSize().focusRequester(resultsFocus).focusTarget()) {
            when {
                state.isSuggesting -> Suggestions(
                    state,
                    rows,
                    onSearch = ::search,
                    onFillIn = {
                        edit(it.asField())
                        fieldFocus.requestFocus()
                    },
                )
                state.submittedQuery.isEmpty() -> Idle(onAbout)
                else -> {
                    FilterChips(state.filter, viewModel::selectFilter)
                    Results(state, rows, viewModel, onSearch = ::search)
                }
            }
        }
    }
}

private fun String.asField() = TextFieldValue(this, TextRange(length))

@Composable
private fun SearchField(
    value: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .onPreviewKeyEvent { event ->
                val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
                if (isEnter && event.type == KeyEventType.KeyDown) onSearch()
                isEnter
            },
        placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
        trailingIcon = if (value.text.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = onClear) {
                    Icon(painterResource(UiR.drawable.ic_close), stringResource(R.string.search_clear))
                }
            }
        },
        singleLine = true,
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
    )
}

@Composable
private fun Results(
    state: SearchUiState,
    rows: ResultRows,
    viewModel: SearchViewModel,
    onSearch: (String) -> Unit,
) {
    when {
        state.isLoading -> LoadingIndicator()
        state.hasFailed -> Message(stringResource(R.string.search_failed), viewModel::retry)
        state.isEmpty && state.continuation == null ->
            Message(stringResource(R.string.search_no_results, state.submittedQuery))
        // A new list for every search, so it starts at the top.
        else -> key(state.submittedQuery, state.filter) {
            if (state.filter == SearchFilter.ALL) {
                Overview(state.overview, rows, onSearch, viewModel::selectFilter)
            } else {
                Hits(state, rows, viewModel::loadMore)
            }
        }
    }
}

/** Scrolls, because large text in landscape does not fit. */
@Composable
private fun Idle(onAbout: () -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    StatusMessage(stringResource(R.string.search_idle))
    TextButton(onAbout) { Text(stringResource(R.string.search_about)) }
}

@Composable
private fun Message(text: String, onRetry: (() -> Unit)? = null) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        StatusMessage(text, onRetry = onRetry)
    }
}

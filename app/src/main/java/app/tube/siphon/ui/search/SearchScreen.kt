package app.tube.siphon.ui.search

import app.tube.siphon.ui.LocalOnTop
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.data.SearchDao
import app.tube.siphon.data.mergeSuggestions
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.SearchFilter
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.VideoSource
import app.tube.siphon.ui.components.EmptyState
import app.tube.siphon.ui.components.ErrorState
import app.tube.siphon.ui.components.ListItemRow
import app.tube.siphon.ui.theme.searchBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Searching YouTube. The field opens focused; while typing, past searches that match come first
 * (with a button to forget each), then YouTube's own suggestions. Submitting shows results under
 * filter chips (All, Videos, Channels, Playlists), loading more as the list nears its end.
 * Tapping the field again brings the suggestions back; Back puts the results back.
 */
@Composable
fun SearchScreen(source: VideoSource, history: SearchDao, onBack: () -> Unit, onOpen: (ListItem) -> Unit) {
    val scope = rememberCoroutineScope()
    val state = remember { SearchState(source, history, scope) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(SearchFilter.All) }
    var submitted by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf(true) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    // Opening fresh focuses the field. Coming back after the app was closed in the background
    // re-runs the search that was showing, since results aren't saved.
    LaunchedEffect(Unit) {
        val last = submitted
        if (last == null) focus.requestFocus() else if (state.current == null) state.search(last, filter)
    }

    fun submit(text: String) {
        if (text.isBlank()) return
        query = text.trim()
        submitted = query
        editing = false
        focusManager.clearFocus()
        state.search(query, filter)
    }

    BackHandler(enabled = editing && submitted != null && LocalOnTop.current) {
        editing = false
        query = submitted.orEmpty()
        focusManager.clearFocus()
    }

    Scaffold(
        topBar = {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
                SearchField(
                    query = query,
                    onQueryChange = {
                        query = it
                        editing = true
                    },
                    onBack = onBack,
                    onSearch = { submit(query) },
                    onFocused = { editing = true },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus),
                )
                if (!editing && submitted != null) {
                    FilterChips(filter) {
                        filter = it
                        state.search(submitted.orEmpty(), it)
                    }
                }
            }
        },
    ) { padding ->
        val body = Modifier.padding(padding).imePadding()
        if (editing || submitted == null) {
            Suggestions(
                source = source,
                history = history,
                query = query,
                onPick = ::submit,
                onFill = { query = "$it " },
                modifier = body,
            )
        } else {
            Results(state, onOpen, body)
        }
    }
}

/** The search field: back arrow, text, and a clear button once something is typed. */
@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier,
) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.searchBar, modifier = modifier.height(56.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.padding(start = 4.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
            }
            TextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(R.string.search_youtube)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f).onFocusChanged { if (it.isFocused) onFocused() },
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.padding(end = 4.dp)) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.clear_search))
                }
            }
        }
    }
}

/** YouTube's search filters as a row of chips; choosing one searches again. */
@Composable
private fun FilterChips(selected: SearchFilter, onSelect: (SearchFilter) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SearchFilter.entries.forEach { entry ->
            FilterChip(
                selected = entry == selected,
                onClick = { if (entry != selected) onSelect(entry) },
                label = {
                    Text(
                        stringResource(
                            when (entry) {
                                SearchFilter.All -> R.string.filter_all
                                SearchFilter.Videos -> R.string.filter_videos
                                SearchFilter.Channels -> R.string.filter_channels
                                SearchFilter.Playlists -> R.string.filter_playlists
                            },
                        ),
                    )
                },
            )
        }
    }
}

/**
 * Suggestions while typing. YouTube is asked a moment after typing pauses, so each keystroke
 * doesn't send a request; if it can't be reached, past searches still show.
 */
@Composable
private fun Suggestions(
    source: VideoSource,
    history: SearchDao,
    query: String,
    onPick: (String) -> Unit,
    onFill: (String) -> Unit,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    val trimmed = query.trim()
    val pastFlow = remember(trimmed) { history.observeMatching(trimmed, 8) }
    val past by pastFlow.collectAsState(initial = emptyList())
    var remote by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(trimmed) {
        if (trimmed.isEmpty()) {
            remote = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        remote = try {
            source.suggestions(trimmed)
        } catch (_: SourceException) {
            emptyList()
        }
    }
    val entries = mergeSuggestions(past.map { it.query }, remote, maxPast = if (trimmed.isEmpty()) 12 else 4)

    LazyColumn(modifier.fillMaxSize()) {
        items(entries, key = { (text, isPast) -> "$isPast:$text" }) { (text, isPast) ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick(text) }.padding(start = 24.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (isPast) Icons.Rounded.History else Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    text,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(vertical = 14.dp),
                )
                if (isPast) {
                    IconButton(onClick = { scope.launch { history.delete(text) } }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.forget_search), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = { onFill(text) }) {
                    Icon(Icons.Rounded.NorthWest, stringResource(R.string.fill_search), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (trimmed.isEmpty() && entries.isNotEmpty()) {
            item(key = "clear") {
                Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.CenterEnd) {
                    TextButton(onClick = { scope.launch { history.clear() } }) { Text(stringResource(R.string.clear_history)) }
                }
            }
        }
    }
}

/** The results list, with loading, empty and error states, loading more near the end. */
@Composable
private fun Results(state: SearchState, onOpen: (ListItem) -> Unit, modifier: Modifier) {
    val error = state.error
    when {
        state.loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        error != null && state.results.isEmpty() -> ErrorState(error, state::retry, modifier)
        state.results.isEmpty() -> EmptyState(
            Icons.Rounded.SearchOff,
            stringResource(R.string.search_no_results_title),
            stringResource(R.string.search_no_results_body, state.current?.first.orEmpty()),
            modifier,
        )
        else -> {
            val list = rememberLazyListState()
            // Start loading the next part a few rows before the end, so scrolling rarely waits.
            LaunchedEffect(list, state) {
                snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                    .distinctUntilChanged()
                    .collect { last -> if (last >= state.results.size - 5 && state.error == null) state.loadMore() }
            }
            // A new search or filter starts back at the top.
            LaunchedEffect(state.current) { list.scrollToItem(0) }
            LazyColumn(modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(vertical = 8.dp)) {
                items(state.results, key = { it.url }) { item ->
                    ListItemRow(item, onClick = { onOpen(item) })
                }
                if (state.loadingMore) {
                    item(key = "more") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                    }
                } else if (error != null) {
                    item(key = "error") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            TextButton(onClick = state::retry) { Text(stringResource(R.string.load_more_failed)) }
                        }
                    }
                }
            }
        }
    }
}

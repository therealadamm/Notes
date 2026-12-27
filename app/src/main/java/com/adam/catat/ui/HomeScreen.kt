package com.adam.catat.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.adam.catat.data.NoteStore
import com.adam.catat.sync.Sync
import com.adam.catat.sync.SyncState
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adam.catat.R
import com.adam.catat.Updater
import com.adam.catat.data.Kind
import com.adam.catat.data.Note
import com.adam.catat.data.cardText
import com.adam.catat.data.matches
import com.adam.catat.data.searchText
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    notes: List<Note>,
    onHome: Set<Long>,
    update: Updater.Release?,
    filter: String?,
    onFilter: (String?) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    grid: LazyGridState,
    onGetUpdate: () -> Unit,
    onOpen: (Long) -> Unit,
    onNew: (Kind, String?) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val glassState = remember { HazeState() }
    var confirm by remember { mutableStateOf<Note?>(null) }
    var showAccount by remember { mutableStateOf(false) }
    val syncState by Sync.state.collectAsState()
    val scope = rememberCoroutineScope()
    val chipScroll = rememberScrollState()
    val labels = remember(notes) { NoteStore.allLabels(notes) }
    val colors = remember(notes) { labelColors(notes) }
    val label = labels.firstOrNull { it.equals(filter, ignoreCase = true) }
    val q = query.trim()
    val inLabel = remember(notes, label) {
        notes.filter { n -> label == null || n.labels.any { it.equals(label, ignoreCase = true) } }
            .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updated })
    }
    val shown = remember(inLabel, q) { if (q.isEmpty()) inLabel else inLabel.filter { matches(it, q) } }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val pick = { l: String? ->
        onFilter(l)
        grid.requestScrollToItem(0)
        scope.launch { chipScroll.scrollTo(0) }
        Unit
    }
    val search = { s: String ->
        onQuery(s)
        grid.requestScrollToItem(0)
    }
    // The update card lands above the first row, so bring it into view if the list is at the top
    LaunchedEffect(update) { if (update != null && grid.firstVisibleItemIndex <= 1) grid.scrollToItem(0) }
    BackHandler(enabled = query.isNotEmpty() || label != null) { if (query.isNotEmpty()) search("") else pick(null) }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().haze(glassState)) {
            Backdrop()
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                state = grid,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = top + 128.dp, bottom = bottom + 108.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (update != null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "update") { UpdateCard(update, onGetUpdate) }
                }
                if (labels.isNotEmpty() && q.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "labels") {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(chipScroll).padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            LabelChip("All", label == null) { pick(null) }
                            // The open label moves to the front so it is always in view
                            (listOfNotNull(label) + labels.filter { it != label }).forEach { l ->
                                LabelChip(l, l == label, colors[l.lowercase()]) { pick(if (l == label) null else l) }
                            }
                        }
                    }
                }
                val urgent = if (q.isNotEmpty()) emptyList()
                else inLabel.flatMap { n -> n.items.filter { it.urgent && !it.done }.map { n to it } }
                if (urgent.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "urgent") { UrgentPanel(urgent, onOpen) }
                }
                if (shown.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
                        SectionTitle(if (q.isEmpty()) "Notes" else "Found", shown.size)
                    }
                }
                items(shown, key = { it.id }) { n ->
                    NoteCard(n, q, label, colors, n.id in onHome, Modifier.animateItem(), { onOpen(n.id) }, { confirm = n })
                }
                if (shown.isEmpty() && q.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "none") {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 48.dp, start = 24.dp, end = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                if (label == null) "No note matches \"$q\"" else "Nothing in $label matches \"$q\"",
                                color = C.Secondary, fontSize = 16.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
                            )
                            if (label != null) QuietButton("Search all notes", Modifier.width(200.dp)) { pick(null) }
                        }
                    }
                }
            }
            if (notes.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 40.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Nothing jotted yet", color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Tap Take a note for a quick idea, or the green button for a checklist",
                        color = C.Muted, fontSize = 15.sp, lineHeight = 21.sp,
                    )
                }
            }
        }

        // Top glass bar
        Column(
            Modifier.fillMaxWidth().glassBar(glassState, RoundedCornerShape(0.dp))
                .statusBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        ) {
            Row(Modifier.height(60.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label ?: "Notes", color = C.Text, fontSize = 28.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (label != null) {
                    Text(if (inLabel.size == 1) "1 note" else "${inLabel.size} notes", color = C.Muted, fontSize = 14.sp)
                }
                Box(
                    Modifier.offset(x = 11.dp).size(44.dp).clip(CircleShape)
                        .clickable(onClickLabel = "Sync and account") { showAccount = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_cloud), contentDescription = "Sync and account",
                        tint = when (syncState) {
                            SyncState.Off -> C.Muted
                            SyncState.Working -> C.Secondary
                            is SyncState.Done -> C.Accent
                            is SyncState.Failed -> C.Danger
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            SearchField(query, if (label != null) "Search in $label" else if (notes.isEmpty()) "Search" else "Search ${notes.size} notes", search)
        }
        if (showAccount) AccountDialog { showAccount = false }

        // Floating glass capture bar
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp).fillMaxWidth()
                .glassBar(glassState, RoundedCornerShape(30.dp)).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(22.dp))
                    .clickable(onClickLabel = "New note") { onNew(Kind.TEXT, label) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text("Take a note", color = C.Secondary, fontSize = 16.sp)
            }
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(22.dp)).background(C.Accent)
                    .clickable(onClickLabel = "New checklist") { onNew(Kind.LIST, label) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_checklist), contentDescription = "New checklist",
                    tint = C.OnAccent, modifier = Modifier.size(24.dp),
                )
            }
        }

        confirm?.let { n ->
            DeleteDialog(cardText(n).title, onConfirm = { onDelete(n.id); confirm = null }, onDismiss = { confirm = null })
        }
    }
}

@Composable
private fun SearchField(value: String, hint: String, onChange: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(14.dp)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = TextStyle(color = C.Text, fontSize = 16.sp),
        cursorBrush = SolidColor(C.Accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(44.dp).clip(shape).background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, if (value.isEmpty()) Color.White.copy(alpha = 0.10f) else C.Accent.copy(alpha = 0.6f), shape)
                    .padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = C.Secondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(hint, color = C.Secondary, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
                if (value.isNotEmpty()) {
                    RoundIconButton(Icons.Filled.Close, "Clear search") { onChange("") }
                }
            }
        },
    )
}

/** The text with every match of [q] marked. */
private fun marked(text: String, q: String): AnnotatedString = buildAnnotatedString {
    append(text)
    var at = if (q.isEmpty()) -1 else text.indexOf(q, ignoreCase = true)
    while (at >= 0) {
        addStyle(SpanStyle(color = C.Text, background = C.Accent.copy(alpha = 0.24f)), at, at + q.length)
        at = text.indexOf(q, at + q.length, ignoreCase = true)
    }
}

/** Every card is the same size: heading, two lines of preview, then the label. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(
    note: Note,
    q: String,
    openLabel: String?,
    colors: Map<String, Color>,
    onHome: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val card = remember(note, q) { if (q.isEmpty()) cardText(note) else searchText(note, q) }
    // Inside a label its own name would be on every card, so only the others are shown
    val labels = note.labels.distinctBy { it.lowercase() }.filterNot { it.equals(openLabel, ignoreCase = true) }
    Column(
        modifier.fillMaxWidth().height(144.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))
            .glass(RoundedCornerShape(18.dp), 0.05f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Delete")
            .padding(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                marked(card.title, q), color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                lineHeight = 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (onHome) CardIcon(R.drawable.ic_widget, "On home screen")
            if (note.pinned) CardIcon(R.drawable.ic_pin, "Pinned")
        }
        Text(
            marked(card.preview, q), color = C.Secondary, fontSize = 14.sp, lineHeight = 19.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (labels.isNotEmpty() || openLabel == null) {
                Row(
                    Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (labels.isEmpty()) Dot(C.Secondary)
                    labels.take(3).forEach { Dot(colors[it.lowercase()] ?: C.Secondary) }
                    Text(
                        labels.firstOrNull() ?: "No label", color = C.Soft, fontSize = 13.sp, lineHeight = 18.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 3.dp).weight(1f, fill = false),
                    )
                    if (labels.size > 1) Text("+${labels.size - 1}", color = C.Muted, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
            if (note.items.isNotEmpty() && note.kind == Kind.LIST) {
                val left = note.openItems.size
                Text(if (left == 0) "Done" else "$left left", color = C.Muted, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CardIcon(icon: Int, label: String) = Icon(
    painterResource(icon), contentDescription = label, tint = C.Secondary, modifier = Modifier.padding(top = 3.dp).size(16.dp),
)

@Composable
private fun Dot(color: Color) = Box(Modifier.size(8.dp).clip(CircleShape).background(color))

@Composable
private fun UrgentPanel(rows: List<Pair<Note, com.adam.catat.data.Item>>, onOpen: (Long) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 4.dp)) {
        Text("Urgent", color = Color(0xFFF0958F), fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
        rows.forEach { (n, item) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp, 44.dp).clip(CircleShape).clickable {
                        NoteStore.toggleItem(ctx, n.id, item.id)
                    }.semantics { contentDescription = "Done: ${item.text}" },
                    contentAlignment = Alignment.CenterStart,
                ) { CheckBox(false, C.Danger) }
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onOpen(n.id) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        item.text, color = C.Text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (n.title.isNotBlank()) {
                        Text(
                            n.title, color = C.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp).widthIn(max = 130.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, count: Int) {
    Row(Modifier.padding(start = 6.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text, color = C.Secondary, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
        Text("$count", color = C.Muted, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@Composable
fun LabelChip(text: String, selected: Boolean, color: Color? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.height(36.dp).clip(shape)
            .background(if (selected) color ?: C.Text else Color.White.copy(alpha = 0.06f))
            .border(1.dp, if (selected) Color.Transparent else Color.White.copy(alpha = 0.10f), shape)
            .clickable(onClick = onClick).semantics { this.selected = selected }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (color != null && !selected) Dot(color)
        Text(text, color = if (selected) C.Bg else C.Soft, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun UpdateCard(update: Updater.Release, onGet: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), 0.08f).padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("New version ready", color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(update.tag, color = C.Muted, fontSize = 12.sp)
        }
        AccentButton("Get it", Modifier.width(96.dp), onGet)
    }
}

@Composable
fun DeleteDialog(title: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.Sheet,
        titleContentColor = C.Text,
        textContentColor = C.Secondary,
        title = { Text("Delete this note?") },
        text = { Text(if (title.isBlank()) "It will be gone for good." else "\"$title\" will be gone for good.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Delete", color = C.Danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = C.Text) } },
    )
}

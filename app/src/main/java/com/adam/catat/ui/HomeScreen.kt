package com.adam.catat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adam.catat.R
import com.adam.catat.Updater
import com.adam.catat.data.Item
import com.adam.catat.data.Kind
import com.adam.catat.data.Note
import com.adam.catat.data.NoteStore
import com.adam.catat.data.cardText
import com.adam.catat.data.dateGroup
import com.adam.catat.data.matches
import com.adam.catat.data.searchText
import com.adam.catat.data.whenText
import com.adam.catat.sync.Sync
import com.adam.catat.sync.SyncState
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    notes: List<Note>,
    binCount: Int,
    update: Updater.Release?,
    filter: String?,
    onFilter: (String?) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    list: LazyListState,
    onGetUpdate: () -> Unit,
    onOpen: (Long) -> Unit,
    onNew: (Kind, String?) -> Unit,
    onPin: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    onBin: () -> Unit,
) {
    val ctx = LocalContext.current
    val glassState = remember { HazeState() }
    val scope = rememberCoroutineScope()
    val labels = remember(notes) { NoteStore.allLabels(notes) }
    val colors = remember(notes) { labelColors(notes) }
    val label = labels.firstOrNull { it.equals(filter, ignoreCase = true) }
    val q = query.trim()

    // Ticking here counts as an edit. Notes ticked on this visit keep their place, and the ticked
    // item stays a moment, so nothing jumps under your finger.
    val held = remember { HashMap<Long, Long>() }
    val justTicked = remember { mutableStateListOf<Long>() }
    fun at(n: Note) = held[n.id] ?: n.updated
    val tick = { n: Note, item: Item ->
        held.putIfAbsent(n.id, n.updated)
        if (item.done) justTicked.remove(item.id) else {
            justTicked.add(item.id)
            scope.launch {
                delay(800)
                justTicked.remove(item.id)
            }
        }
        NoteStore.toggleItem(ctx, n.id, item.id)
    }

    val shown = notes.filter { n -> label == null || n.labels.any { it.equals(label, ignoreCase = true) } }
        .filter { q.isEmpty() || matches(it, q) }
        .sortedByDescending { at(it) }
    val groups: Map<String, List<Note>> = when {
        shown.isEmpty() -> emptyMap()
        q.isNotEmpty() -> mapOf("${shown.size} found" to shown)
        else -> shown.sortedByDescending { it.pinned }.groupBy { if (it.pinned) "Pinned" else dateGroup(at(it)) }
    }
    val urgent = if (q.isNotEmpty()) emptyList()
    else shown.flatMap { n -> n.items.filter { it.urgent && (!it.done || it.id in justTicked) }.map { n to it } }

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pick = { l: String? ->
        onFilter(l)
        list.requestScrollToItem(0)
    }
    val search = { s: String ->
        onQuery(s)
        list.requestScrollToItem(0)
    }
    LaunchedEffect(update) { if (update != null && list.firstVisibleItemIndex <= 1) list.scrollToItem(0) }
    BackHandler(enabled = query.isNotEmpty() || label != null) { if (query.isNotEmpty()) search("") else pick(null) }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().haze(glassState)) {
            Backdrop()
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 16.dp, bottom = bottom + 112.dp),
            ) {
                item(key = "title") { TitleRow(notes, labels, colors, label, binCount, pick, onBin) }
                if (update != null) item(key = "update") { UpdateCard(update, onGetUpdate) }
                if (urgent.isNotEmpty()) {
                    item(key = "urgent") {
                        Column(Modifier.animateItem()) {
                            GroupTitle("Urgent", C.Coral)
                            urgent.forEach { (n, item) -> UrgentRow(n, item, { tick(n, item) }, { onOpen(n.id) }) }
                        }
                    }
                }
                groups.forEach { (name, rows) ->
                    item(key = "group $name") { GroupTitle(name, modifier = Modifier.animateItem()) }
                    itemsIndexed(rows, key = { _, n -> n.id }) { k, n ->
                        val r = 18.dp
                        val first = k == 0
                        val last = k == rows.lastIndex
                        SwipeRow(
                            Modifier.animateItem().clip(RoundedCornerShape(if (first) r else 0.dp, if (first) r else 0.dp, if (last) r else 0.dp, if (last) r else 0.dp)),
                            C.Group,
                            onLeft = Swipe("Delete") { onDelete(n) },
                            onRight = Swipe(if (n.pinned) "Unpin" else "Pin") { onPin(n) },
                        ) {
                            if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
                            NoteRow(n, q, label, colors, whenText(at(n)), justTicked, { onOpen(n.id) }, { tick(n, it) })
                        }
                    }
                }
                item(key = "foot") {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 28.dp, start = 24.dp, end = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (notes.isEmpty()) Text("Nothing jotted yet", color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            when {
                                notes.isEmpty() -> "Tap the green button to write, or the one beside it for a checklist"
                                shown.isEmpty() -> if (label == null) "No note matches \"$q\"" else "Nothing in $label matches \"$q\""
                                q.isNotEmpty() -> ""
                                else -> "Swipe a note right to pin it, left to delete it"
                            },
                            color = C.Muted, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                        )
                        if (shown.isEmpty() && label != null) QuietButton("Search all notes", Modifier.width(200.dp)) { pick(null) }
                    }
                }
            }
        }
        // Keeps the clock readable while notes scroll under it
        Box(Modifier.fillMaxWidth().height(top).background(C.Bg.copy(alpha = 0.86f)))

        Row(
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(horizontal = 12.dp, vertical = 12.dp).fillMaxWidth()
                .glassBar(glassState, RoundedCornerShape(30.dp)).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchField(query, if (label != null) "Search in $label" else "Search", Modifier.weight(1f), search)
            if (query.isNotEmpty()) {
                BarButton(onClick = { search("") }) { Icon(Icons.Filled.Close, "Clear search", tint = C.Text, modifier = Modifier.size(22.dp)) }
            } else {
                BarButton(onClick = { onNew(Kind.LIST, label) }) {
                    Icon(painterResource(R.drawable.ic_checklist), "New checklist", tint = C.Text, modifier = Modifier.size(24.dp))
                }
                BarButton(C.Accent, { onNew(Kind.TEXT, label) }) {
                    Icon(painterResource(R.drawable.ic_compose), "New note", tint = C.OnAccent, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

/** The title is also the label menu. */
@Composable
private fun TitleRow(
    notes: List<Note>, labels: List<String>, colors: Map<String, Color>, label: String?, binCount: Int,
    onPick: (String?) -> Unit, onBin: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var showAccount by remember { mutableStateOf(false) }
    val syncState by Sync.state.collectAsState()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Choose a label") { menu = true }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label ?: "Notes", color = C.Text, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                )
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = C.Muted, modifier = Modifier.padding(start = 6.dp, end = 4.dp).size(26.dp))
            }
            Menu(menu, { menu = false }) {
                MenuRow("All notes", C.Text, "${notes.size}", label == null) { menu = false; onPick(null) }
                labels.forEach { l ->
                    val count = notes.count { n -> n.labels.any { it.equals(l, ignoreCase = true) } }
                    MenuRow(l, colors[l.lowercase()], "$count", l == label) { menu = false; onPick(l) }
                }
                MenuRow("Recently deleted", C.Faint, "$binCount") { menu = false; onBin() }
            }
        }
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Sync and account") { showAccount = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_cloud), contentDescription = "Sync and account",
                tint = when (syncState) {
                    is SyncState.Failed -> C.Danger
                    SyncState.Off -> C.Muted
                    else -> C.Secondary
                },
                modifier = Modifier.size(22.dp),
            )
        }
    }
    if (showAccount) AccountDialog { showAccount = false }
}

@Composable
fun Menu(open: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) = DropdownMenu(
    open, onClose, Modifier.widthIn(min = 248.dp).padding(horizontal = 8.dp),
    shape = RoundedCornerShape(20.dp), containerColor = C.Menu,
) { content() }

@Composable
fun MenuRow(text: String, dot: Color? = null, end: String = "", on: Boolean = false, ink: Color = C.Text, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(text, color = ink, fontSize = 16.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal) },
    onClick = onClick,
    leadingIcon = dot?.let { { Box(Modifier.size(10.dp).clip(CircleShape).background(it)) } },
    trailingIcon = if (end.isEmpty()) null else { { Text(end, color = C.Secondary, fontSize = 15.sp, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(min = 24.dp, max = 120.dp)) } },
    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) C.Picked else Color.Transparent).semantics { selected = on },
)

@Composable
private fun BarButton(fill: Color = Color.Transparent, onClick: () -> Unit, icon: @Composable () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).background(fill).clickable(onClick = onClick), contentAlignment = Alignment.Center) { icon() }

@Composable
private fun SearchField(value: String, hint: String, modifier: Modifier, onChange: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        singleLine = true,
        textStyle = TextStyle(fontFamily = Sans, color = C.Text, fontSize = 16.sp),
        cursorBrush = SolidColor(C.Accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        decorationBox = { inner ->
            Row(Modifier.height(48.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = C.Secondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(hint, color = C.Muted, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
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
        addStyle(SpanStyle(color = C.OnAccent, background = C.Accent), at, at + q.length)
        at = text.indexOf(q, at + q.length, ignoreCase = true)
    }
}

/** A checklist shows its first items with boxes you can tick. A text note shows its first lines as writing. */
@Composable
private fun NoteRow(
    note: Note, q: String, openLabel: String?, colors: Map<String, Color>, time: String,
    justTicked: List<Long>, onOpen: () -> Unit, onTick: (Item) -> Unit,
) {
    val isList = note.kind == Kind.LIST
    val card = remember(note, q) { if (q.isEmpty()) cardText(note) else searchText(note, q) }
    val live = note.items.filter { !it.done || it.id in justTicked }
    val hits = if (q.isEmpty()) emptyList() else note.items.filter { it.text.contains(q, ignoreCase = true) }
    val items = (hits.ifEmpty { live }).take(3)
    val more = when {
        !isList -> ""
        note.items.isEmpty() -> "Empty list"
        live.isEmpty() -> "All done"
        q.isEmpty() && live.size > items.size -> "${live.size - items.size} more"
        else -> ""
    }
    // Inside a label its own name would be on every note, so only the others are shown
    val labels = note.labels.distinctBy { it.lowercase() }.filterNot { it.equals(openLabel, ignoreCase = true) }

    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val untitledList = isList && note.title.isBlank()
            Text(
                if (untitledList) AnnotatedString("Untitled list") else marked(card.title, q),
                color = if (untitledList) C.Muted else C.Text, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(time, color = C.Muted, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
        }
        if (isList) {
            items.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TickBox(item, labelOf(note, colors), 20.dp) { onTick(item) }
                    Text(
                        marked(item.text, q), color = if (item.done) C.Muted else C.Text, fontSize = 16.sp, lineHeight = 22.sp,
                        textDecoration = if (item.done) TextDecoration.LineThrough else null,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else if (card.preview.isNotEmpty()) {
            Text(
                marked(card.preview, q), color = C.Soft, fontFamily = Serif, fontSize = 17.sp, lineHeight = 24.sp,
                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (labels.isNotEmpty() || more.isNotEmpty()) {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                labels.take(2).forEach { l ->
                    Box(Modifier.size(8.dp).clip(CircleShape).background(colors[l.lowercase()] ?: C.Secondary))
                    Text(l, color = C.Secondary, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                }
                Text(listOf(if (labels.size > 2) "+${labels.size - 2}" else "", more).filter { it.isNotEmpty() }.joinToString("  "), color = C.Muted, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }
}

fun labelOf(note: Note, colors: Map<String, Color>): Color = note.labels.firstOrNull()?.let { colors[it.lowercase()] } ?: C.Muted

/** A box in its label's colour, or coral when urgent, with a full-size touch area. */
@Composable
fun TickBox(item: Item, color: Color, size: Dp, height: Dp = 42.dp, onTick: () -> Unit) = Box(
    Modifier.width(size + 14.dp).heightIn(min = height).clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onTick).semantics { contentDescription = (if (item.done) "Untick " else "Tick ") + item.text },
    contentAlignment = Alignment.CenterStart,
) { CheckBox(item.done, if (item.urgent && !item.done) C.Danger else color, size) }

@Composable
private fun UrgentRow(note: Note, item: Item, onTick: () -> Unit, onOpen: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TickBox(item, C.Danger, 22.dp, 46.dp, onTick)
        Row(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClick = onOpen).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.text, color = if (item.done) C.Muted else C.Text, fontSize = 16.sp, lineHeight = 22.sp,
                textDecoration = if (item.done) TextDecoration.LineThrough else null,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(
                note.title, color = C.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp).widthIn(max = 130.dp),
            )
        }
    }
}

@Composable
private fun GroupTitle(text: String, color: Color = C.Text, modifier: Modifier = Modifier) = Text(
    text, color = color, fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold,
    modifier = modifier.padding(top = 28.dp, bottom = 8.dp).semantics { heading() },
)

@Composable
fun LabelChip(text: String, selected: Boolean, color: Color? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.height(36.dp).clip(shape)
            .background(if (selected) color ?: C.Text else C.Line)
            .clickable(onClick = onClick).semantics { this.selected = selected }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (color != null && !selected) Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text, color = if (selected) C.Bg else C.Soft, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun UpdateCard(update: Updater.Release, onGet: () -> Unit) {
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Group).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("New version ready", color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(update.tag, color = C.Muted, fontSize = 14.sp)
        }
        AccentButton("Get it", Modifier.width(96.dp), onGet)
    }
}

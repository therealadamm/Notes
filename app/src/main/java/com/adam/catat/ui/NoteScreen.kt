package com.adam.catat.ui

import androidx.activity.compose.BackHandler
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import com.adam.catat.data.dateGroup
import com.adam.catat.data.whenText
import kotlin.math.abs
import com.adam.catat.R
import com.adam.catat.data.Item
import com.adam.catat.data.Kind
import com.adam.catat.data.Note
import com.adam.catat.data.NoteStore
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.delay

@Composable
fun NoteScreen(
    note: Note,
    isNew: Boolean,
    onHomeScreen: Boolean,
    onBack: () -> Unit,
    onAddToHome: () -> Unit,
    onDelete: () -> Unit,
    onNotice: (Toast) -> Unit,
) {
    val ctx = LocalContext.current
    val glassState = remember { HazeState() }
    var draft by remember(note.id) { mutableStateOf("") }
    var showTicked by remember(note.id) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var editId by remember(note.id) { mutableStateOf<Long?>(null) }
    val list = rememberLazyListState()
    var showStyle by remember(note.id) { mutableStateOf(false) }
    var busy by remember(note.id) { mutableStateOf(false) }
    var tidyError by remember(note.id) { mutableStateOf<String?>(null) }
    var askKey by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val allNotes by NoteStore.notes.collectAsState()
    val allLabels = remember(allNotes) { NoteStore.allLabels(allNotes) }
    val colors = remember(allNotes) { labelColors(allNotes) }

    fun tidy() {
        val key = Tidy.key(ctx)
        if (key.isBlank()) {
            askKey = true
            return
        }
        val before = note.body
        if (before.isBlank() || busy) return
        busy = true
        tidyError = null
        scope.launch {
            Tidy.run(key, before)
                .onSuccess {
                    NoteStore.setBody(ctx, note.id, it)
                    onNotice(Toast("Tidied up") { NoteStore.setBody(ctx, note.id, before) })
                }
                .onFailure { tidyError = it.message ?: "Something went wrong" }
            busy = false
        }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    val addFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // An item edited down to nothing is removed
    val endEdit = {
        val id = editId
        editId = null
        if (id != null && NoteStore.get(note.id)?.items?.firstOrNull { it.id == id }?.text?.isBlank() == true) NoteStore.removeItem(ctx, note.id, id)
    }
    val removeItem = { item: Item ->
        val at = note.items.indexOfFirst { it.id == item.id }
        if (editId == item.id) editId = null
        NoteStore.removeItem(ctx, note.id, item.id)
        onNotice(Toast("Item deleted") { NoteStore.putItemBack(ctx, note.id, at, item) })
    }
    val addDraft = {
        NoteStore.addItem(ctx, note.id, draft)
        draft = ""
    }
    val drag = remember(note.id) { DragOrder(list) { id, dir -> NoteStore.moveItem(ctx, note.id, id, dir) } }
    LaunchedEffect(drag.id) { if (drag.id != null) drag.scrollAtEdges() }

    val leave = {
        endEdit()
        if (draft.isNotBlank()) NoteStore.addItem(ctx, note.id, draft)
        draft = ""
        keyboard?.hide()
        onBack()
    }
    BackHandler(onBack = leave)

    LaunchedEffect(note.id) {
        if (isNew) {
            delay(250)
            runCatching { if (note.kind == Kind.LIST) addFocus.requestFocus() else bodyFocus.requestFocus() }
        }
    }

    val textStyle = TextStyle(fontFamily = Sans, color = C.Text, fontSize = 17.sp, lineHeight = 24.sp)

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().haze(glassState)) {
            Backdrop()
            LazyColumn(
                Modifier.fillMaxSize().imePadding(),
                state = list,
                contentPadding = PaddingValues(top = top + 64.dp, bottom = bottom + 96.dp),
            ) {
                item(key = "title") {
                    BasicTextField(
                        value = note.title,
                        onValueChange = { NoteStore.setTitle(ctx, note.id, it) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        textStyle = TextStyle(fontFamily = Sans, color = C.Text, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 34.sp),
                        cursorBrush = SolidColor(C.Accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = {
                            runCatching { if (note.kind == Kind.LIST) addFocus.requestFocus() else bodyFocus.requestFocus() }
                        }),
                        decorationBox = { inner ->
                            Box {
                                if (note.title.isEmpty()) {
                                    Text("Title", color = C.Faint, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                                }
                                inner()
                            }
                        },
                    )
                }

                item(key = "meta") {
                    Row(
                        Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp).clip(RoundedCornerShape(12.dp))
                            .clickable(onClickLabel = "Labels") { showStyle = !showStyle }.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        note.labels.forEach { l ->
                            Box(Modifier.size(8.dp).clip(CircleShape).background(colors[l.lowercase()] ?: C.Secondary))
                            Text(l, color = C.Soft, fontSize = 14.sp)
                        }
                        val at = whenText(note.updated)
                        Text(if (dateGroup(note.updated) == "Today") "Edited today, $at" else "Edited $at", color = C.Muted, fontSize = 14.sp)
                    }
                }
                if (showStyle) item(key = "style") { LabelPanel(note, allLabels, colors) }

                if (busy || tidyError != null) {
                    item(key = "tidy") {
                        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
                            Text(tidyError ?: "Tidying up...", color = if (busy) C.Secondary else C.Danger, fontSize = 14.sp, lineHeight = 20.sp)
                            if (!busy) Text(
                                "Change AI key", color = C.Accent, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable { askKey = true }.padding(vertical = 10.dp),
                            )
                        }
                    }
                }

                if (note.kind == Kind.LIST) {
                    val openList = note.openItems
                    items(openList, key = { it.id }) { item ->
                        val held = drag.id == item.id
                        SwipeRow(
                            // The held row follows the finger itself, so it skips the glide the others get
                            Modifier.animateItem(placementSpec = if (held) null else spring(stiffness = Spring.StiffnessMediumLow))
                                .zIndex(if (held) 1f else 0f)
                                .graphicsLayer { if (held) { translationY = drag.dy; shadowElevation = 12.dp.toPx() } }
                                .pointerInput(item.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            endEdit()
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            drag.start(item.id)
                                        },
                                        onDragEnd = drag::stop, onDragCancel = drag::stop,
                                    ) { change, by -> change.consume(); drag.by(by.y) }
                                },
                            if (held) C.Picked else if (editId == item.id) C.Group else C.Bg,
                            onLeft = Swipe("Delete") { removeItem(item) },
                        ) {
                            ItemRow(
                                note, item, colors, editing = editId == item.id,
                                onEdit = { if (drag.id == null) { endEdit(); editId = item.id } },
                                onDone = endEdit, onDelete = { removeItem(item) },
                            )
                        }
                    }
                    item(key = "add") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = C.Accent, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(14.dp))
                            BasicTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                modifier = Modifier.weight(1f).focusRequester(addFocus).onFocusChanged { if (it.isFocused) endEdit() }.padding(vertical = 12.dp),
                                textStyle = textStyle,
                                singleLine = true,
                                cursorBrush = SolidColor(C.Accent),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { addDraft() }),
                                decorationBox = { inner ->
                                    Box {
                                        if (draft.isEmpty()) Text("Add item", color = C.Muted, fontSize = 17.sp)
                                        inner()
                                    }
                                },
                            )
                            if (draft.isNotBlank()) {
                                Text(
                                    "Add", color = C.Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { addDraft() }.padding(start = 12.dp, top = 12.dp, bottom = 12.dp),
                                )
                            }
                        }
                    }
                    val ticked = note.tickedItems
                    if (ticked.isNotEmpty()) {
                        item(key = "tickedHeader") {
                            val angle by animateFloatAsState(if (showTicked) 90f else 0f, label = "chev")
                            Row(
                                Modifier.padding(top = 8.dp, start = 12.dp).height(48.dp).clip(RoundedCornerShape(12.dp))
                                    .clickable { showTicked = !showTicked }.padding(start = 8.dp, end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Filled.KeyboardArrowRight, contentDescription = null, tint = C.Muted,
                                    modifier = Modifier.size(24.dp).rotate(angle),
                                )
                                Spacer(Modifier.width(14.dp))
                                Text("${ticked.size} ticked", color = C.Secondary, fontSize = 16.sp)
                            }
                        }
                        if (showTicked) {
                            items(ticked, key = { it.id }) { item ->
                                SwipeRow(Modifier.animateItem(), C.Bg, onLeft = Swipe("Delete") { removeItem(item) }) {
                                    Row(
                                        Modifier.fillMaxWidth().clickable { NoteStore.toggleItem(ctx, note.id, item.id) }.padding(horizontal = 20.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Box(Modifier.size(38.dp, 48.dp), contentAlignment = Alignment.CenterStart) { CheckBox(true, C.Faint, 24.dp) }
                                        Text(
                                            item.text, color = C.Muted, fontSize = 17.sp, lineHeight = 24.sp, textDecoration = TextDecoration.LineThrough,
                                            modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item(key = "body") {
                        var bodyValue by remember(note.id) { mutableStateOf(TextFieldValue(note.body)) }
                        LaunchedEffect(note.body) {
                            if (note.body != bodyValue.text) bodyValue = TextFieldValue(note.body, TextRange(note.body.length))
                        }
                        BasicTextField(
                            value = bodyValue,
                            onValueChange = { v ->
                                val next = continueList(bodyValue, v)
                                bodyValue = next
                                if (next.text != note.body) NoteStore.setBody(ctx, note.id, next.text)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp).padding(horizontal = 20.dp).focusRequester(bodyFocus),
                            textStyle = TextStyle(fontFamily = Serif, color = C.Text, fontSize = 19.sp, lineHeight = 30.sp),
                            cursorBrush = SolidColor(C.Accent),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            decorationBox = { inner ->
                                Box {
                                    if (bodyValue.text.isEmpty()) Text("Start writing", color = C.Muted, fontFamily = Serif, fontSize = 19.sp, lineHeight = 30.sp)
                                    inner()
                                }
                            },
                        )
                    }
                }
            }
        }

        // Top glass bar
        Row(
            Modifier.fillMaxWidth().glassBar(glassState, RoundedCornerShape(0.dp))
                .statusBarsPadding().height(60.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", C.Text, leave)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .clickable(onClickLabel = if (note.pinned) "Unpin" else "Pin") { NoteStore.togglePin(ctx, note.id) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (note.pinned) R.drawable.ic_pin_filled else R.drawable.ic_pin),
                    contentDescription = if (note.pinned) "Unpin" else "Pin",
                    tint = if (note.pinned) C.Accent else C.Secondary, modifier = Modifier.size(22.dp),
                )
            }
            Box {
                RoundIconButton(Icons.Filled.MoreVert, "More", C.Text) { menu = true }
                Menu(menu, { menu = false }) {
                    MenuRow(if (onHomeScreen) "On home screen" else "Add to home screen", on = onHomeScreen) { menu = false; onAddToHome() }
                    MenuRow("Labels", end = note.labels.joinToString().ifEmpty { "None" }) { menu = false; showStyle = true }
                    if (note.kind == Kind.TEXT) MenuRow("Tidy up") { menu = false; tidy() }
                    MenuRow("Delete note", ink = C.Coral) { menu = false; onDelete() }
                }
            }
        }

        if (askKey) {
            KeyDialog(onDone = { saved -> askKey = false; if (saved) tidy() })
        }
    }
}

/** Box and text only. The tools show up under the one item being edited. */
@Composable
private fun ItemRow(
    note: Note, item: Item, colors: Map<String, Color>, editing: Boolean,
    onEdit: () -> Unit, onDone: () -> Unit, onDelete: () -> Unit,
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            TickBox(item, labelOf(note, colors), 24.dp, 48.dp) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (editing) onDone()
                NoteStore.toggleItem(ctx, note.id, item.id)
            }
            if (editing) {
                val focus = remember { FocusRequester() }
                var value by remember { mutableStateOf(TextFieldValue(item.text, TextRange(item.text.length))) }
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                BasicTextField(
                    value = value,
                    onValueChange = { v ->
                        // Enter finishes the item. Long items still wrap.
                        if ('\n' in v.text && '\n' !in value.text) onDone() else {
                            value = v
                            if (v.text != item.text) NoteStore.setItemText(ctx, note.id, item.id, v.text)
                        }
                    },
                    modifier = Modifier.weight(1f).focusRequester(focus)
                        // A keyboard that sends Enter as a key press: finish on release, or the release lands on the Back button
                        .onPreviewKeyEvent { e ->
                            (e.key == Key.Enter).also { if (it && e.type == KeyEventType.KeyUp) onDone() }
                        }
                        .padding(vertical = 12.dp),
                    textStyle = TextStyle(fontFamily = Sans, color = C.Text, fontSize = 17.sp, lineHeight = 24.sp),
                    cursorBrush = SolidColor(C.Accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            } else {
                Text(
                    item.text, color = C.Text, fontSize = 17.sp, lineHeight = 24.sp,
                    modifier = Modifier.weight(1f).clickable(onClickLabel = "Edit", onClick = onEdit).padding(vertical = 12.dp),
                )
                if (item.urgent) Icon(
                    painterResource(R.drawable.ic_flag_filled), contentDescription = "Urgent", tint = C.Danger,
                    modifier = Modifier.padding(top = 15.dp, start = 8.dp).size(18.dp),
                )
            }
        }
        if (editing) {
            Row(Modifier.padding(start = 30.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val ink = if (item.urgent) C.Coral else C.Soft
                Row(
                    Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (item.urgent) C.Danger.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDone()
                            NoteStore.toggleUrgent(ctx, note.id, item.id)
                        }.padding(start = 8.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(painterResource(if (item.urgent) R.drawable.ic_flag_filled else R.drawable.ic_flag), null, tint = ink, modifier = Modifier.size(18.dp))
                    Text("Urgent", color = ink, fontSize = 15.sp)
                }
                ToolButton(painterResource(R.drawable.ic_up), "Move up") { NoteStore.moveItem(ctx, note.id, item.id, -1) }
                ToolButton(painterResource(R.drawable.ic_down), "Move down") { NoteStore.moveItem(ctx, note.id, item.id, 1) }
                ToolButton(rememberVectorPainter(Icons.Filled.Delete), "Delete item", onDelete)
                Spacer(Modifier.weight(1f))
                Text(
                    "Done", color = C.Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onDone).padding(start = 8.dp, top = 11.dp, bottom = 11.dp),
                )
            }
        }
    }
}

@Composable
private fun ToolButton(painter: Painter, label: String, onClick: () -> Unit) = Box(
    Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center,
) { Icon(painter, contentDescription = label, tint = C.Soft, modifier = Modifier.size(20.dp)) }

/** Hold an item and drag it. It swaps with a neighbour once it is over half way across, one step at a time. */
private class DragOrder(private val list: LazyListState, private val move: (Long, Int) -> Unit) {
    var id by mutableStateOf<Long?>(null)
        private set
    var dy by mutableFloatStateOf(0f)
        private set
    private val open get() = NoteStore.notes.value.firstOrNull { n -> n.items.any { it.id == id } }?.openItems.orEmpty().map { it.id }
    private fun row(key: Long) = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    fun start(item: Long) {
        dy = 0f
        id = item
    }

    fun stop() {
        id = null
        dy = 0f
    }

    fun by(pixels: Float) {
        val me = id ?: return
        dy += pixels
        while (true) {
            val ids = open
            val dir = if (dy > 0) 1 else -1
            val size = row(ids.getOrNull(ids.indexOf(me) + dir) ?: return)?.size ?: return
            if (abs(dy) < size * 0.6f) return
            // Without this the list scrolls along when its first visible row is part of the swap
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
            move(me, dir)
            dy -= dir * size
        }
    }

    /** Near the top or bottom of the screen the list scrolls by itself, so long lists can be crossed in one go. */
    suspend fun scrollAtEdges() {
        while (id != null) {
            withFrameNanos { }
            val r = id?.let(::row) ?: continue
            val info = list.layoutInfo
            val y = r.offset + dy
            val step = if (dy < 0 && y < info.viewportStartOffset + info.beforeContentPadding) -14f
            else if (dy > 0 && y + r.size > info.viewportEndOffset - info.afterContentPadding) 14f else 0f
            if (step != 0f) by(list.dispatchRawDelta(step)) // not scrollBy: a swap cancels that, and this loop with it
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelPanel(note: Note, allLabels: List<String>, colors: Map<String, Color>) {
    val ctx = LocalContext.current
    var adding by remember { mutableStateOf(false) }
    var newLabel by remember { mutableStateOf("") }
    val addFocus = remember { FocusRequester() }
    val shown = (allLabels + note.labels).distinctBy { it.lowercase() }

    Column(
        Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp).fillMaxWidth()
            .clip(RoundedCornerShape(18.dp)).background(C.Group).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Labels", color = C.Muted, fontSize = 13.sp)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            shown.forEach { l ->
                LabelChip(l, note.labels.any { it.equals(l, ignoreCase = true) }, colors[l.lowercase()]) {
                    NoteStore.toggleLabel(ctx, note.id, l)
                }
            }
            if (!adding) LabelChip("+ New label", false) { adding = true }
        }
        if (adding) {
            LaunchedEffect(Unit) { runCatching { addFocus.requestFocus() } }
            val shape = RoundedCornerShape(14.dp)
            BasicTextField(
                value = newLabel,
                onValueChange = { newLabel = it },
                modifier = Modifier.fillMaxWidth().focusRequester(addFocus).clip(shape)
                    .background(Color.Black.copy(alpha = 0.25f)).border(1.dp, C.Accent.copy(alpha = 0.5f), shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                textStyle = TextStyle(fontFamily = Sans, color = C.Text, fontSize = 16.sp),
                singleLine = true,
                cursorBrush = SolidColor(C.Accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (newLabel.isNotBlank() && note.labels.none { it.equals(newLabel.trim(), ignoreCase = true) }) {
                        NoteStore.toggleLabel(ctx, note.id, newLabel)
                    }
                    newLabel = ""
                    adding = false
                }),
                decorationBox = { inner ->
                    Box {
                        if (newLabel.isEmpty()) Text("Label name, then Enter", color = C.Muted, fontSize = 16.sp)
                        inner()
                    }
                },
            )
        }
    }
}

@Composable
private fun KeyDialog(onDone: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    var key by remember { mutableStateOf(Tidy.key(ctx)) }
    AlertDialog(
        onDismissRequest = { onDone(false) },
        containerColor = C.Sheet,
        titleContentColor = C.Text,
        textContentColor = C.Secondary,
        title = { Text("Free Gemini key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Tidy up uses Google's free Gemini AI. Make a key at aistudio.google.com/apikey and paste it here. It stays on this phone.")
                Text(
                    "Open AI Studio", color = C.Accent, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
                    }.padding(vertical = 6.dp),
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    singleLine = true,
                    placeholder = { Text("Paste key") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Tidy.saveKey(ctx, key)
                onDone(key.isNotBlank())
            }) { Text("Save", color = C.Accent) }
        },
        dismissButton = { TextButton(onClick = { onDone(false) }) { Text("Cancel", color = C.Text) } },
    )
}

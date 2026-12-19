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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    pinned: Boolean,
    onBack: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
) {
    val ctx = LocalContext.current
    val glassState = remember { HazeState() }
    var draft by remember(note.id) { mutableStateOf("") }
    var showTicked by remember(note.id) { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var showStyle by remember(note.id) { mutableStateOf(false) }
    var busy by remember(note.id) { mutableStateOf(false) }
    var undoBody by remember(note.id) { mutableStateOf<String?>(null) }
    var tidyError by remember(note.id) { mutableStateOf<String?>(null) }
    var askKey by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val allNotes by NoteStore.notes.collectAsState()
    val allLabels = remember(allNotes) { NoteStore.allLabels(allNotes) }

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
                    undoBody = before
                }
                .onFailure { tidyError = it.message ?: "Something went wrong" }
            busy = false
        }
    }
    val addFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val leave = {
        if (draft.isNotBlank()) NoteStore.addItem(ctx, note.id, draft)
        draft = ""
        onBack()
    }
    BackHandler(onBack = leave)

    LaunchedEffect(note.id) {
        if (isNew) {
            delay(250)
            runCatching { if (note.kind == Kind.LIST) addFocus.requestFocus() else bodyFocus.requestFocus() }
        }
    }

    val textStyle = TextStyle(color = C.Text, fontSize = 17.sp, lineHeight = 24.sp)

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().haze(glassState)) {
            Backdrop(tint = noteColor(note.color))
            LazyColumn(
                Modifier.fillMaxSize().imePadding(),
                contentPadding = PaddingValues(start = 20.dp, end = 12.dp, top = top + 72.dp, bottom = bottom + 48.dp),
            ) {
                item(key = "title") {
                    BasicTextField(
                        value = note.title,
                        onValueChange = { NoteStore.setTitle(ctx, note.id, it) },
                        modifier = Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 12.dp),
                        textStyle = TextStyle(color = C.Text, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 34.sp),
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

                if (!showStyle && note.labels.isNotEmpty()) {
                    item(key = "labelsRow") {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 12.dp).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            note.labels.forEach { l -> LabelChip(l, false) { showStyle = true } }
                        }
                    }
                }
                if (showStyle) {
                    item(key = "style") { StylePanel(note, allLabels) }
                }

                if (note.kind == Kind.TEXT) {
                    item(key = "tidy") {
                        Column(Modifier.padding(bottom = 10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill(
                                    text = if (busy) "Tidying..." else "Tidy up",
                                    painter = painterResource(R.drawable.ic_tidy),
                                    active = busy,
                                    onClick = { tidy() },
                                )
                                if (undoBody != null && !busy) {
                                    Pill("Undo tidy", null, false) {
                                        undoBody?.let { NoteStore.setBody(ctx, note.id, it) }
                                        undoBody = null
                                    }
                                }
                            }
                            tidyError?.let { err ->
                                Text(
                                    err, color = C.Danger, fontSize = 13.sp, lineHeight = 18.sp,
                                    modifier = Modifier.padding(top = 8.dp, end = 8.dp),
                                )
                                Text(
                                    "Change AI key", color = C.Secondary, fontSize = 13.sp,
                                    modifier = Modifier.padding(top = 4.dp).clickable { askKey = true }.padding(vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                if (note.kind == Kind.LIST) {
                    val openList = note.openItems
                    items(openList, key = { it.id }) { item ->
                        ItemRow(note.id, item, Modifier.animateItem(), first = item.id == openList.first().id, last = item.id == openList.last().id)
                    }
                    item(key = "add") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = C.Accent, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            BasicTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                modifier = Modifier.weight(1f).focusRequester(addFocus).padding(vertical = 10.dp),
                                textStyle = textStyle,
                                singleLine = true,
                                cursorBrush = SolidColor(C.Accent),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    NoteStore.addItem(ctx, note.id, draft)
                                    draft = ""
                                }),
                                decorationBox = { inner ->
                                    Box {
                                        if (draft.isEmpty()) Text("Add item", color = C.Muted, fontSize = 17.sp)
                                        inner()
                                    }
                                },
                            )
                        }
                    }
                    val ticked = note.tickedItems
                    if (ticked.isNotEmpty()) {
                        item(key = "tickedHeader") {
                            val angle by animateFloatAsState(if (showTicked) 90f else 0f, label = "chev")
                            Row(
                                Modifier.padding(top = 16.dp).height(44.dp).clip(RoundedCornerShape(12.dp))
                                    .clickable { showTicked = !showTicked }.padding(end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.KeyboardArrowRight, contentDescription = null, tint = C.Muted,
                                        modifier = Modifier.size(20.dp).rotate(angle),
                                    )
                                }
                                Text("${ticked.size} ticked", color = C.Muted, fontSize = 15.sp)
                            }
                        }
                        if (showTicked) {
                            items(ticked, key = { it.id }) { item ->
                                ItemRow(note.id, item, Modifier.animateItem())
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
                            modifier = Modifier.fillMaxWidth().heightIn(min = 420.dp).padding(end = 8.dp).focusRequester(bodyFocus),
                            textStyle = textStyle.copy(lineHeight = 26.sp),
                            cursorBrush = SolidColor(C.Accent),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            decorationBox = { inner ->
                                Box {
                                    if (bodyValue.text.isEmpty()) Text("Note", color = C.Muted, fontSize = 17.sp)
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
            Pill(
                text = if (pinned) "On home screen" else "Add to home screen",
                painter = painterResource(R.drawable.ic_widget),
                active = pinned,
                onClick = onPin,
            )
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
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .clickable(onClickLabel = "Colour and labels") { showStyle = !showStyle },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_palette), contentDescription = "Colour and labels",
                    tint = if (showStyle) C.Accent else C.Secondary, modifier = Modifier.size(22.dp),
                )
            }
            RoundIconButton(Icons.Filled.Delete, "Delete note", C.Secondary) { confirm = true }
        }

        if (askKey) {
            KeyDialog(onDone = { saved -> askKey = false; if (saved) tidy() })
        }
        if (confirm) {
            DeleteDialog(note.title, onConfirm = { confirm = false; onDelete() }, onDismiss = { confirm = false })
        }
    }
}

@Composable
private fun ItemRow(noteId: Long, item: Item, modifier: Modifier, first: Boolean = true, last: Boolean = true) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = if (item.done) "Untick" else "Tick") {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                NoteStore.toggleItem(ctx, noteId, item.id)
            },
            contentAlignment = Alignment.Center,
        ) {
            CheckBox(item.done)
        }
        Spacer(Modifier.width(6.dp))
        BasicTextField(
            value = item.text,
            onValueChange = { NoteStore.setItemText(ctx, noteId, item.id, it) },
            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
            textStyle = TextStyle(
                color = if (item.done) C.Muted else if (item.urgent) Color(0xFFFFD9D4) else C.Text,
                fontWeight = if (item.urgent && !item.done) FontWeight.Medium else FontWeight.Normal,
                fontSize = 17.sp,
                lineHeight = 24.sp,
                textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
            ),
            cursorBrush = SolidColor(C.Accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        if (!item.done) {
            ToolButton(
                painterResource(if (item.urgent) R.drawable.ic_flag_filled else R.drawable.ic_flag),
                if (item.urgent) "Unmark urgent" else "Mark urgent",
                if (item.urgent) C.Danger else C.Faint,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                NoteStore.toggleUrgent(ctx, noteId, item.id)
            }
            ToolButton(painterResource(R.drawable.ic_up), "Move up", if (first) C.Faint.copy(alpha = 0.3f) else C.Faint, enabled = !first) {
                NoteStore.moveItem(ctx, noteId, item.id, -1)
            }
            ToolButton(painterResource(R.drawable.ic_down), "Move down", if (last) C.Faint.copy(alpha = 0.3f) else C.Faint, enabled = !last) {
                NoteStore.moveItem(ctx, noteId, item.id, 1)
            }
        }
        Box(
            Modifier.size(36.dp, 44.dp).clip(CircleShape).clickable(onClickLabel = "Remove") {
                NoteStore.removeItem(ctx, noteId, item.id)
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Remove ${item.text}", tint = C.Faint, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ToolButton(
    painter: androidx.compose.ui.graphics.painter.Painter,
    label: String,
    tint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(36.dp, 44.dp).clip(CircleShape).clickable(enabled = enabled, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painter, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StylePanel(note: Note, allLabels: List<String>) {
    val ctx = LocalContext.current
    var adding by remember { mutableStateOf(false) }
    var newLabel by remember { mutableStateOf("") }
    val addFocus = remember { FocusRequester() }
    val shown = (allLabels + note.labels).distinctBy { it.lowercase() }

    Column(
        Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 16.dp)
            .glass(RoundedCornerShape(20.dp), 0.07f).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Colour", color = C.Muted, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            NoteColors.forEachIndexed { i, c ->
                val selected = note.color == i
                Box(
                    Modifier.size(36.dp).clip(CircleShape)
                        .background(if (i == 0) Color.White.copy(alpha = 0.08f) else c.copy(alpha = 0.9f))
                        .border(if (selected) 2.dp else 1.dp, if (selected) C.Text else Color.White.copy(alpha = 0.15f), CircleShape)
                        .clickable(onClickLabel = NoteColorNames[i]) { NoteStore.setColor(ctx, note.id, i) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            Icons.Filled.Check, contentDescription = NoteColorNames[i],
                            tint = if (i == 0) C.Text else C.Bg, modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        Text("Labels", color = C.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            shown.forEach { l ->
                LabelChip(l, note.labels.any { it.equals(l, ignoreCase = true) }) {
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
                textStyle = TextStyle(color = C.Text, fontSize = 16.sp),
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

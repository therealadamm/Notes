package com.adam.catat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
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
            Backdrop()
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

                if (note.kind == Kind.LIST) {
                    items(note.openItems, key = { it.id }) { item ->
                        ItemRow(note.id, item, Modifier.animateItem())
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
                        BasicTextField(
                            value = note.body,
                            onValueChange = { NoteStore.setBody(ctx, note.id, it) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 420.dp).padding(end = 8.dp).focusRequester(bodyFocus),
                            textStyle = textStyle.copy(lineHeight = 26.sp),
                            cursorBrush = SolidColor(C.Accent),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            decorationBox = { inner ->
                                Box {
                                    if (note.body.isEmpty()) Text("Note", color = C.Muted, fontSize = 17.sp)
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
            Spacer(Modifier.width(4.dp))
            RoundIconButton(Icons.Filled.Delete, "Delete note", C.Secondary) { confirm = true }
        }

        if (confirm) {
            DeleteDialog(note.title, onConfirm = { confirm = false; onDelete() }, onDismiss = { confirm = false })
        }
    }
}

@Composable
private fun ItemRow(noteId: Long, item: Item, modifier: Modifier) {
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
                color = if (item.done) C.Muted else C.Text,
                fontSize = 17.sp,
                lineHeight = 24.sp,
                textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
            ),
            cursorBrush = SolidColor(C.Accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Remove") {
                NoteStore.removeItem(ctx, noteId, item.id)
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Remove ${item.text}", tint = C.Faint, modifier = Modifier.size(18.dp))
        }
    }
}

package com.adam.catat.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

@Composable
fun HomeScreen(
    notes: List<Note>,
    onHome: Set<Long>,
    update: Updater.Release?,
    onGetUpdate: () -> Unit,
    onOpen: (Long) -> Unit,
    onNew: (Kind) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val glassState = remember { HazeState() }
    var confirm by remember { mutableStateOf<Note?>(null) }
    var showAccount by remember { mutableStateOf(false) }
    val syncState by Sync.state.collectAsState()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val labels = remember(notes) { NoteStore.allLabels(notes) }
    if (filter != null && labels.none { it.equals(filter, ignoreCase = true) }) filter = null
    val sorted = remember(notes, filter) {
        notes.filter { n -> filter == null || n.labels.any { it.equals(filter, ignoreCase = true) } }
            .sortedByDescending { it.updated }
    }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().haze(glassState)) {
            Backdrop()
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = top + 76.dp, bottom = bottom + 108.dp),
                verticalItemSpacing = 10.dp,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (update != null) {
                    item(span = StaggeredGridItemSpan.FullLine, key = "update") {
                        UpdateCard(update, onGetUpdate)
                    }
                }
                if (labels.isNotEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine, key = "labels") {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            LabelChip("All", filter == null) { filter = null }
                            labels.forEach { l ->
                                LabelChip(l, filter.equals(l, ignoreCase = true)) {
                                    filter = if (filter.equals(l, ignoreCase = true)) null else l
                                }
                            }
                        }
                    }
                }
                val urgent = sorted.flatMap { n -> n.items.filter { it.urgent && !it.done }.map { n to it } }
                if (urgent.isNotEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine, key = "urgent") { UrgentPanel(urgent, onOpen) }
                }
                val pinnedNotes = sorted.filter { it.pinned }
                val otherNotes = sorted.filter { !it.pinned }
                if (pinnedNotes.isNotEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine, key = "pinnedHeader") { SectionTitle("Pinned") }
                    items(pinnedNotes, key = { it.id }) { n ->
                        NoteCard(n, n.id in onHome, Modifier.animateItem(), { onOpen(n.id) }, { confirm = n })
                    }
                    if (otherNotes.isNotEmpty()) {
                        item(span = StaggeredGridItemSpan.FullLine, key = "otherHeader") { SectionTitle("Others") }
                    }
                }
                items(otherNotes, key = { it.id }) { n ->
                    NoteCard(n, n.id in onHome, Modifier.animateItem(), { onOpen(n.id) }, { confirm = n })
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
                        "Tap Take a note for a quick idea, or the yellow button for a checklist",
                        color = C.Muted, fontSize = 15.sp, lineHeight = 21.sp,
                    )
                }
            }
        }

        // Top glass bar
        Row(
            Modifier.fillMaxWidth().glassBar(glassState, RoundedCornerShape(0.dp))
                .statusBarsPadding().height(64.dp).padding(start = 22.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Notes", color = C.Text, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            if (notes.isNotEmpty()) {
                Text(
                    if (notes.size == 1) "1 note" else "${notes.size} notes",
                    color = C.Muted, fontSize = 13.sp,
                )
            }
            Box(
                Modifier.padding(start = 6.dp).size(44.dp).clip(CircleShape)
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
                    .clickable(onClickLabel = "New note") { onNew(Kind.TEXT) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text("Take a note", color = C.Muted, fontSize = 16.sp)
            }
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(22.dp)).background(C.Accent)
                    .clickable(onClickLabel = "New checklist") { onNew(Kind.LIST) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_checklist), contentDescription = "New checklist",
                    tint = C.OnAccent, modifier = Modifier.size(24.dp),
                )
            }
        }

        confirm?.let { n ->
            DeleteDialog(n.title, onConfirm = { onDelete(n.id); confirm = null }, onDismiss = { confirm = null })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(note: Note, pinned: Boolean, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), tint = noteColor(note.color))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Delete")
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (note.title.isNotBlank()) {
            Text(
                note.title, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        when (note.kind) {
            Kind.LIST -> {
                val open = note.openItems
                (open.filter { it.urgent } + open.filter { !it.urgent }).take(6).forEach { item ->
                    Row(verticalAlignment = Alignment.Top) {
                        if (item.urgent) {
                            Box(
                                Modifier.padding(start = 2.dp, top = 5.dp, end = 2.dp).size(9.dp)
                                    .clip(CircleShape).background(C.Danger),
                            )
                        } else {
                            Box(
                                Modifier.padding(top = 3.dp).size(13.dp)
                                    .border(1.5.dp, C.Faint, RoundedCornerShape(4.dp)),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            item.text, color = if (item.urgent) Color(0xFFFFD9D4) else C.Soft,
                            fontSize = 14.sp, lineHeight = 19.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val more = open.size - 6
                val ticked = note.tickedItems.size
                val foot = listOfNotNull(
                    if (more > 0) "+$more more" else null,
                    if (ticked > 0) "$ticked ticked" else null,
                ).joinToString(" · ")
                if (open.isEmpty() && ticked == 0) {
                    Text("Empty list", color = C.Muted, fontSize = 14.sp)
                } else if (foot.isNotEmpty()) {
                    Text(foot, color = C.Muted, fontSize = 12.sp)
                }
            }
            Kind.TEXT -> Text(
                note.body.ifBlank { "Empty note" },
                color = if (note.body.isBlank()) C.Muted else C.Soft,
                fontSize = 14.sp, lineHeight = 20.sp, maxLines = 9, overflow = TextOverflow.Ellipsis,
            )
        }
        if (note.labels.isNotEmpty()) {
            Text(
                note.labels.joinToString("  ·  "), color = C.Secondary, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (pinned) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(C.Accent))
                Spacer(Modifier.width(6.dp))
                Text("On home screen", color = C.Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun UrgentPanel(rows: List<Pair<Note, com.adam.catat.data.Item>>, onOpen: (Long) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.verticalGradient(listOf(C.Danger.copy(alpha = 0.18f), C.Danger.copy(alpha = 0.07f))))
            .border(1.dp, C.Danger.copy(alpha = 0.35f), shape)
            .padding(start = 8.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
    ) {
        Row(Modifier.padding(start = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(C.Danger))
            Spacer(Modifier.width(8.dp))
            Text("Urgent · do today", color = Color(0xFFFFD9D4), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Text("${rows.size}", color = C.Muted, fontSize = 14.sp)
        }
        rows.forEach { (n, item) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Done") {
                        NoteStore.toggleItem(ctx, n.id, item.id)
                    },
                    contentAlignment = Alignment.Center,
                ) { CheckBox(false) }
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onOpen(n.id) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        item.text, color = C.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(n.title.ifBlank { "Untitled" }, color = C.Muted, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, color = C.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp),
    )
}

@Composable
fun LabelChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.height(36.dp).clip(shape)
            .background(if (selected) C.Text else Color.White.copy(alpha = 0.07f))
            .border(1.dp, if (selected) Color.Transparent else Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (selected) C.Bg else C.Secondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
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

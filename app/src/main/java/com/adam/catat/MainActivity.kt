package com.adam.catat

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.adam.catat.data.Kind
import com.adam.catat.data.Note
import com.adam.catat.data.NoteStore
import com.adam.catat.sync.Sync
import com.adam.catat.ui.BinScreen
import com.adam.catat.ui.CatatTheme
import com.adam.catat.ui.HomeScreen
import com.adam.catat.ui.NoteScreen
import com.adam.catat.ui.Toast as Notice
import com.adam.catat.ui.UndoBar
import com.adam.catat.widget.WidgetPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    private val openRequest = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Always a dark app, so always light clock and battery icons
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        NoteStore.init(this)
        // A rotated or restored screen already has its note open, so a "new note" tap isn't repeated
        openRequest.value = intent.noteId().takeUnless { it == NEW_NOTE && savedInstanceState != null }
        setContent { CatatTheme { CatatApp(openRequest) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.noteId()?.let { openRequest.value = it }
    }

    override fun onResume() {
        super.onResume()
        Sync.refreshState(this)
        Sync.schedule(this, 0)
    }

    override fun onPause() {
        super.onPause()
        NoteStore.flush()
    }
}

private const val NEW_NOTE = -2L

private fun Intent?.noteId(): Long? = if (this?.action == ACTION_NEW_NOTE) NEW_NOTE else this?.getLongExtra(EXTRA_NOTE, -1L)?.takeIf { it >= 0 }

@Composable
private fun CatatApp(openRequest: MutableState<Long?>) {
    val ctx = LocalContext.current
    val notes by NoteStore.notes.collectAsState()
    val widgetVersion by WidgetPrefs.version.collectAsState()
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var newId by rememberSaveable { mutableStateOf<Long?>(null) }
    var update by remember { mutableStateOf<Updater.Release?>(null) }
    // Kept here so opening a note and coming back lands on the same label, search and scroll position
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val bin by NoteStore.bin.collectAsState()
    var showBin by rememberSaveable { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val onHome = remember(notes, widgetVersion) { WidgetPrefs.notesOnHome(ctx) }

    val close = {
        val n = NoteStore.get(openId)
        if (n != null && n.isEmpty) NoteStore.purge(ctx, listOf(n.id))
        openId = null
        newId = null
    }
    val open = { id: Long ->
        if (id != openId) close()
        showBin = false
        notice = null
        openId = id
    }
    val create = { kind: Kind, label: String? ->
        val id = NoteStore.create(ctx, kind, label)
        open(id)
        newId = id
    }
    val delete = { n: Note ->
        openId = null
        newId = null
        NoteStore.delete(ctx, n.id)
        notice = Notice("Note moved to Recently deleted") { NoteStore.restore(ctx, n.id) }
    }

    LaunchedEffect(openRequest.value) {
        val id = openRequest.value ?: return@LaunchedEffect
        if (id == NEW_NOTE) create(Kind.TEXT, null) else if (NoteStore.get(id) != null) open(id)
        openRequest.value = null
    }
    LaunchedEffect(Unit) { update = Updater.check(ctx) }

    Box(Modifier.fillMaxSize()) {
        Crossfade(targetState = if (showBin) BIN else openId, animationSpec = tween(220), label = "screen") { id ->
            val note = notes.firstOrNull { it.id == id }
            if (id == BIN) {
                BinScreen(bin, onBack = { showBin = false }, onRestore = {
                    NoteStore.restore(ctx, it.id)
                    notice = Notice("Note restored")
                })
            } else if (note == null) {
                HomeScreen(
                    notes = notes,
                    binCount = bin.size,
                    update = update,
                    filter = filter,
                    onFilter = { filter = it },
                    query = query,
                    onQuery = { query = it },
                    list = list,
                    onGetUpdate = { update?.let { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.url))) } },
                    onOpen = { open(it) },
                    onNew = create,
                    onPin = {
                        NoteStore.togglePin(ctx, it.id)
                        notice = Notice(if (it.pinned) "Unpinned" else "Pinned to the top")
                    },
                    onDelete = delete,
                    onBin = { notice = null; showBin = true },
                )
            } else {
                NoteScreen(
                    note = note,
                    isNew = newId == note.id,
                    onHomeScreen = note.id in onHome,
                    onBack = close,
                    onAddToHome = {
                        if (!requestPinWidget(ctx, note.id)) {
                            Toast.makeText(ctx, "Long-press your home screen, tap Widgets, then Notes", Toast.LENGTH_LONG).show()
                        }
                    },
                    onDelete = { delete(note) },
                    onNotice = { notice = it },
                )
            }
        }
        notice?.let {
            val aboveBar = !showBin && openId == null
            UndoBar(
                it,
                Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(start = 12.dp, end = 12.dp, bottom = if (aboveBar) 84.dp else 12.dp),
            ) { notice = null }
        }
    }
}

private const val BIN = -3L

/** Checks GitHub for a newer build than the one installed. */
object Updater {
    private const val REPO = "therealadamm/Notes"

    data class Release(val tag: String, val url: String)

    suspend fun check(context: Context): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
            conn.connectTimeout = 6000
            conn.readTimeout = 6000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.getString("tag_name")
            val latest = tag.substringAfterLast('.').toLongOrNull() ?: 0L
            val current = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
            if (latest > current) Release(tag, "https://github.com/$REPO/releases/latest/download/Notes.apk") else null
        }.getOrNull()
    }
}

package com.adam.catat

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.adam.catat.data.Kind
import com.adam.catat.data.NoteStore
import com.adam.catat.sync.Sync
import com.adam.catat.ui.CatatTheme
import com.adam.catat.ui.HomeScreen
import com.adam.catat.ui.NoteScreen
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
        enableEdgeToEdge()
        NoteStore.init(this)
        openRequest.value = intent.noteId()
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

private fun Intent?.noteId(): Long? = this?.getLongExtra(EXTRA_NOTE, -1L)?.takeIf { it >= 0 }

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
    val grid = rememberLazyGridState()
    val onHome = remember(notes, widgetVersion) { WidgetPrefs.notesOnHome(ctx) }

    LaunchedEffect(openRequest.value) {
        val id = openRequest.value ?: return@LaunchedEffect
        if (NoteStore.get(id) != null) {
            openId = id
            newId = null
        }
        openRequest.value = null
    }
    LaunchedEffect(Unit) { update = Updater.check(ctx) }

    val close = {
        val n = NoteStore.get(openId)
        if (n != null && n.isEmpty) NoteStore.delete(ctx, n.id)
        openId = null
        newId = null
    }

    Crossfade(targetState = openId, animationSpec = tween(220), label = "screen") { id ->
        val note = notes.firstOrNull { it.id == id }
        if (note == null) {
            HomeScreen(
                notes = notes,
                onHome = onHome,
                update = update,
                filter = filter,
                onFilter = { filter = it },
                query = query,
                onQuery = { query = it },
                grid = grid,
                onGetUpdate = { update?.let { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.url))) } },
                onOpen = { openId = it; newId = null },
                onNew = { kind: Kind, label: String? ->
                    val created = NoteStore.create(ctx, kind, label)
                    newId = created
                    openId = created
                },
                onDelete = { NoteStore.delete(ctx, it) },
            )
        } else {
            NoteScreen(
                note = note,
                isNew = newId == note.id,
                pinned = note.id in onHome,
                onBack = close,
                onPin = {
                    if (!requestPinWidget(ctx, note.id)) {
                        Toast.makeText(ctx, "Long-press your home screen, tap Widgets, then Notes", Toast.LENGTH_LONG).show()
                    }
                },
                onDelete = {
                    NoteStore.delete(ctx, note.id)
                    openId = null
                    newId = null
                },
            )
        }
    }
}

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

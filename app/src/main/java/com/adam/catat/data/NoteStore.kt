package com.adam.catat.data

import android.content.Context
import com.adam.catat.sync.Sync
import com.adam.catat.widget.NoteWidget
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class Kind { LIST, TEXT }

data class Item(val id: Long, val text: String, val done: Boolean = false, val urgent: Boolean = false)

data class Note(
    val id: Long,
    val kind: Kind,
    val title: String = "",
    val items: List<Item> = emptyList(),
    val body: String = "",
    val updated: Long = System.currentTimeMillis(),
    /** Colour picked by hand before labels had colours. Not shown any more, but kept and synced as it was. */
    val color: Int = 0,
    val labels: List<String> = emptyList(),
    val pinned: Boolean = false,
    /** In Recently deleted. `updated` is then when it was deleted. */
    val deleted: Boolean = false,
) {
    val isEmpty: Boolean get() = title.isBlank() && items.isEmpty() && body.isBlank()
    val openItems: List<Item> get() = items.filter { !it.done }
    val tickedItems: List<Item> get() = items.filter { it.done }
}

/**
 * All notes live in one JSON file on the phone. The app, the widgets and the
 * quick-add sheet all read and write through here.
 */
object NoteStore {
    const val KEEP_DELETED_MS = 30L * 24 * 60 * 60 * 1000

    /** Everything saved, deleted notes included. [notes] and [bin] are the two halves of it. */
    private var all: List<Note> = emptyList()
        set(value) {
            field = value
            val (gone, live) = value.partition { it.deleted }
            _notes.value = live
            _bin.value = gone.sortedByDescending { it.updated }
        }
    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()
    private val _bin = MutableStateFlow<List<Note>>(emptyList())
    val bin: StateFlow<List<Note>> = _bin.asStateFlow()

    private var file: File? = null
    private var appContext: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null
    private var widgetJob: Job? = null
    private var lastId = 0L

    /** Notes deleted on this phone that the cloud hasn't heard about yet: id -> when. */
    private val tombstones = HashMap<Long, Long>()

    /** Notes changed on this phone that haven't been sent to the cloud yet. */
    private val dirty = HashSet<Long>()

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val app = context.applicationContext
        appContext = app
        val f = File(app.filesDir, "notes.json")
        file = f
        all = runCatching { if (f.exists()) parse(f.readText()) else emptyList() }
            .getOrElse {
                // Never write over a file that couldn't be read
                f.copyTo(File(app.filesDir, "notes-unreadable-${System.currentTimeMillis()}.json"))
                emptyList()
            }
        purge(app, _bin.value.filter { it.updated < System.currentTimeMillis() - KEEP_DELETED_MS }.map { it.id })
    }

    @Synchronized
    fun newId(): Long {
        val t = System.currentTimeMillis()
        lastId = if (t > lastId) t else lastId + 1
        return lastId
    }

    /** Every label in use, A to Z. */
    fun allLabels(list: List<Note>): List<String> =
        list.flatMap { it.labels }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }

    fun get(id: Long?): Note? = id?.let { i -> _notes.value.firstOrNull { it.id == i } }

    /** now = write to disk straight away (taps). Otherwise wait a moment (typing). */
    @Synchronized
    private fun update(
        context: Context,
        now: Boolean,
        fromSync: Boolean = false,
        transform: (List<Note>) -> List<Note>,
    ) {
        init(context)
        val before = all
        val next = transform(before)
        if (!fromSync) {
            val old = before.associateBy { it.id }
            next.forEach { n -> if (old[n.id] != n) dirty.add(n.id) }
        }
        all = next
        saveJob?.cancel()
        if (now) {
            writeNow(next)
        } else {
            saveJob = scope.launch {
                delay(400)
                writeNow(all)
            }
        }
        widgetJob?.cancel()
        widgetJob = scope.launch {
            delay(if (now) 50 else 700)
            appContext?.let { ctx -> runCatching { NoteWidget().updateAll(ctx) } }
        }
        if (!fromSync) appContext?.let { Sync.schedule(it) }
    }

    /** What sync needs: the notes and the pending deletions. */
    data class Snapshot(val notes: List<Note>, val tombstones: Map<Long, Long>, val dirty: Set<Long>)

    @Synchronized
    fun snapshot(): Snapshot = Snapshot(all, HashMap(tombstones), HashSet(dirty))

    /** Bring in cloud changes. Notes changed on the phone since the last sync are left alone. */
    @Synchronized
    fun applyRemote(context: Context, upserts: List<Note>, removals: Set<Long>) {
        if (upserts.isEmpty() && removals.isEmpty()) return
        update(context, now = true, fromSync = true) { list ->
            val byId = LinkedHashMap<Long, Note>()
            list.forEach { byId[it.id] = it }
            removals.forEach { id -> if (id !in dirty) byId.remove(id) }
            upserts.forEach { r -> if (r.id !in dirty && r.id !in tombstones) byId[r.id] = r }
            byId.values.toList()
        }
    }

    /** After a push: keep the server's timestamps, and stop tracking notes that haven't changed since. */
    @Synchronized
    fun confirmPushed(context: Context, pushed: List<Note>, serverUpdated: Map<Long, Long>, tombIds: Collection<Long>) {
        tombIds.forEach { tombstones.remove(it) }
        val sent = pushed.associateBy { it.id }
        val done = HashSet<Long>()
        update(context, now = true, fromSync = true) { list ->
            list.map { n ->
                val p = sent[n.id]
                val stamp = serverUpdated[n.id]
                if (p != null && p == n && stamp != null) {
                    done.add(n.id)
                    n.copy(updated = stamp)
                } else n
            }
        }
        dirty.removeAll(done)
        writeNow(all)
    }

    @Synchronized
    fun flush() {
        saveJob?.cancel()
        writeNow(all)
    }

    private fun edit(context: Context, id: Long, now: Boolean = false, change: (Note) -> Note) =
        update(context, now) { list ->
            list.map { if (it.id == id) change(it).copy(updated = System.currentTimeMillis()) else it }
        }

    fun create(context: Context, kind: Kind, label: String? = null): Long {
        val id = newId()
        update(context, true) { listOf(Note(id = id, kind = kind, labels = listOfNotNull(label))) + it }
        return id
    }

    /** To Recently deleted, where it stays for 30 days. */
    fun delete(context: Context, id: Long) = edit(context, id, true) { it.copy(deleted = true) }

    fun restore(context: Context, id: Long) = edit(context, id, true) { it.copy(deleted = false) }

    /** Gone for good, here and in the cloud. */
    @Synchronized
    fun purge(context: Context, ids: Collection<Long>) {
        if (ids.isEmpty()) return
        ids.forEach { tombstones[it] = System.currentTimeMillis() }
        dirty.removeAll(ids.toSet())
        update(context, true) { list -> list.filter { it.id !in ids } }
    }

    fun setTitle(context: Context, id: Long, title: String) = edit(context, id) { it.copy(title = title) }

    fun setBody(context: Context, id: Long, body: String) = edit(context, id) { it.copy(body = body) }

    fun togglePin(context: Context, id: Long) = edit(context, id, true) { it.copy(pinned = !it.pinned) }

    fun toggleLabel(context: Context, id: Long, label: String) {
        val l = label.trim()
        if (l.isEmpty()) return
        edit(context, id, true) { n ->
            val has = n.labels.any { it.equals(l, ignoreCase = true) }
            n.copy(labels = if (has) n.labels.filterNot { it.equals(l, ignoreCase = true) } else n.labels + l)
        }
    }

    fun appendBody(context: Context, id: Long, text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        edit(context, id, true) { n ->
            n.copy(body = if (n.body.isBlank()) t else n.body.trimEnd() + "\n\n" + t)
        }
    }

    fun addItem(context: Context, id: Long, text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val itemId = newId()
        edit(context, id, true) { n -> n.copy(items = n.items + Item(itemId, t)) }
    }

    fun setItemText(context: Context, id: Long, itemId: Long, text: String) =
        edit(context, id) { n -> n.copy(items = n.items.map { if (it.id == itemId) it.copy(text = text) else it }) }

    fun toggleItem(context: Context, id: Long, itemId: Long) =
        edit(context, id, true) { n ->
            n.copy(items = n.items.map { if (it.id == itemId) it.copy(done = !it.done) else it })
        }

    /** Flagging an item sends it to the top; unflagging drops it just below the flagged group. */
    fun toggleUrgent(context: Context, id: Long, itemId: Long) = edit(context, id, true) { n ->
        val item = n.items.firstOrNull { it.id == itemId } ?: return@edit n
        val flipped = item.copy(urgent = !item.urgent)
        val rest = n.items.filter { it.id != itemId }.toMutableList()
        if (flipped.urgent) rest.add(0, flipped) else rest.add(rest.indexOfLast { it.urgent && !it.done } + 1, flipped)
        n.copy(items = rest)
    }

    /** Move an open item up (-1) or down (+1) among the open items. */
    fun moveItem(context: Context, id: Long, itemId: Long, dir: Int) = edit(context, id, true) { n ->
        val openIds = n.items.filter { !it.done }.map { it.id }
        val k = openIds.indexOf(itemId)
        val j = k + dir
        if (k < 0 || j < 0 || j >= openIds.size) return@edit n
        val list = n.items.toMutableList()
        val a = list.indexOfFirst { it.id == openIds[k] }
        val b = list.indexOfFirst { it.id == openIds[j] }
        val t = list[a]; list[a] = list[b]; list[b] = t
        n.copy(items = list)
    }

    /** Undo for [removeItem]. */
    fun putItemBack(context: Context, id: Long, index: Int, item: Item) = edit(context, id, true) { n ->
        n.copy(items = n.items.toMutableList().apply { add(index.coerceIn(0, size), item) })
    }

    fun removeItem(context: Context, id: Long, itemId: Long) =
        edit(context, id, true) { n -> n.copy(items = n.items.filter { it.id != itemId }) }

    @Synchronized
    private fun writeNow(list: List<Note>) {
        val f = file ?: return
        runCatching {
            val tmp = File(f.parentFile, "notes.tmp")
            tmp.writeText(serialize(list))
            if (!tmp.renameTo(f)) {
                f.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    private fun serialize(list: List<Note>): String {
        val arr = JSONArray()
        for (n in list) {
            val items = JSONArray()
            for (i in n.items) {
                val io = JSONObject()
                io.put("id", i.id)
                io.put("text", i.text)
                io.put("done", i.done)
                io.put("urgent", i.urgent)
                items.put(io)
            }
            val o = JSONObject()
            o.put("id", n.id)
            o.put("kind", n.kind.name)
            o.put("title", n.title)
            o.put("body", n.body)
            o.put("updated", n.updated)
            o.put("items", items)
            o.put("color", n.color)
            o.put("labels", JSONArray(n.labels))
            o.put("pinned", n.pinned)
            o.put("deleted", n.deleted)
            arr.put(o)
        }
        val root = JSONObject()
        root.put("version", 1)
        root.put("notes", arr)
        val dead = JSONArray()
        tombstones.forEach { (id, at) -> dead.put(JSONObject().put("id", id).put("at", at)) }
        root.put("deleted", dead)
        root.put("dirty", JSONArray(dirty.toList()))
        return root.toString()
    }

    private fun parse(text: String): List<Note> {
        val rootObj = JSONObject(text)
        rootObj.optJSONArray("deleted")?.let { d ->
            for (k in 0 until d.length()) {
                val o = d.getJSONObject(k)
                tombstones[o.getLong("id")] = o.getLong("at")
            }
        }
        rootObj.optJSONArray("dirty")?.let { d -> for (k in 0 until d.length()) dirty.add(d.getLong(k)) }
        val arr = rootObj.optJSONArray("notes") ?: return emptyList()
        val out = ArrayList<Note>()
        for (k in 0 until arr.length()) {
            val o = arr.getJSONObject(k)
            val itemsArr = o.optJSONArray("items")
            val items = ArrayList<Item>()
            if (itemsArr != null) {
                for (j in 0 until itemsArr.length()) {
                    val io = itemsArr.getJSONObject(j)
                    items.add(Item(io.getLong("id"), io.optString("text"), io.optBoolean("done"), io.optBoolean("urgent")))
                }
            }
            out.add(
                Note(
                    id = o.getLong("id"),
                    kind = runCatching { Kind.valueOf(o.optString("kind")) }.getOrDefault(Kind.TEXT),
                    title = o.optString("title"),
                    items = items,
                    body = o.optString("body"),
                    updated = o.optLong("updated"),
                    color = o.optInt("color", 0),
                    labels = o.optJSONArray("labels")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                    pinned = o.optBoolean("pinned"),
                    deleted = o.optBoolean("deleted"),
                )
            )
        }
        return out
    }
}

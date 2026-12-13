package com.adam.catat.sync

import android.content.Context
import com.adam.catat.data.Item
import com.adam.catat.data.Kind
import com.adam.catat.data.Note
import com.adam.catat.data.NoteStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Your Supabase project (shared with Pocket Reader). The publishable key is safe to ship in an app. */
private const val BASE = "https://ruiswtdduencfkbhobmh.supabase.co"
private const val PUBLISHABLE_KEY = "sb_publishable_aejaLtlTh0B4R7dGgif_Yw_pvzDBG8J"

/** The signed-in session, kept in the app's private storage (excluded from backups). */
object Session {
    private fun prefs(c: Context) = c.getSharedPreferences("session", Context.MODE_PRIVATE)

    fun email(c: Context): String? = prefs(c).getString("email", null)
    fun userId(c: Context): String? = prefs(c).getString("user", null)
    fun signedIn(c: Context): Boolean = !prefs(c).getString("refresh", null).isNullOrBlank()

    internal fun save(c: Context, json: JSONObject) {
        val user = json.optJSONObject("user")
        prefs(c).edit()
            .putString("access", json.getString("access_token"))
            .putString("refresh", json.getString("refresh_token"))
            .putLong("expires", System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000)
            .apply {
                if (user != null) {
                    putString("user", user.getString("id"))
                    putString("email", user.optString("email"))
                }
            }
            .commit()
    }

    fun clear(c: Context) {
        prefs(c).edit().clear().commit()
    }

    internal fun access(c: Context): String? = prefs(c).getString("access", null)
    internal fun refresh(c: Context): String? = prefs(c).getString("refresh", null)
    internal fun expiresAt(c: Context): Long = prefs(c).getLong("expires", 0L)
}

sealed interface SyncState {
    data object Off : SyncState
    data object Working : SyncState
    data class Done(val at: Long) : SyncState
    data class Failed(val message: String) : SyncState
}

object Sync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var job: Job? = null

    private val _state = MutableStateFlow<SyncState>(SyncState.Off)
    val state: StateFlow<SyncState> = _state.asStateFlow()

    fun refreshState(c: Context) {
        if (!Session.signedIn(c)) _state.value = SyncState.Off
        else if (_state.value == SyncState.Off) _state.value = SyncState.Done(0)
    }

    /** Sync a moment after the last change, so typing doesn't cause a request per letter. */
    fun schedule(c: Context, delayMs: Long = 1500) {
        val app = c.applicationContext
        if (!Session.signedIn(app)) return
        job?.cancel()
        job = scope.launch {
            delay(delayMs)
            syncNow(app)
        }
    }

    suspend fun signIn(c: Context, email: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().put("email", email.trim()).put("password", password)
            val (code, raw) = http("POST", "/auth/v1/token?grant_type=password", null, body.toString())
            if (code !in 200..299) throw Exception(authError(raw, code))
            Session.save(c, JSONObject(raw))
            syncNow(c)
            Unit
        }
    }

    fun signOut(c: Context) {
        val token = Session.access(c)
        Session.clear(c)
        _state.value = SyncState.Off
        if (token != null) scope.launch { runCatching { http("POST", "/auth/v1/logout", token, "{}") } }
    }

    suspend fun syncNow(c: Context) {
        if (!Session.signedIn(c)) return
        lock.withLock {
            _state.value = SyncState.Working
            _state.value = try {
                runSync(c)
                SyncState.Done(System.currentTimeMillis())
            } catch (e: SignedOut) {
                Session.clear(c)
                SyncState.Failed("Signed out. Please sign in again")
            } catch (e: Exception) {
                SyncState.Failed(e.message ?: "Couldn't sync")
            }
        }
    }

    private class SignedOut : Exception()

    private fun token(c: Context, forceRefresh: Boolean = false): String {
        val access = Session.access(c)
        if (!forceRefresh && access != null && Session.expiresAt(c) - 60_000 > System.currentTimeMillis()) return access
        val refresh = Session.refresh(c) ?: throw SignedOut()
        val (code, raw) = http(
            "POST", "/auth/v1/token?grant_type=refresh_token", null,
            JSONObject().put("refresh_token", refresh).toString(),
        )
        if (code == 400 || code == 401) throw SignedOut()
        if (code !in 200..299) throw Exception("Couldn't reach the server")
        Session.save(c, JSONObject(raw))
        return Session.access(c) ?: throw SignedOut()
    }

    private fun authed(c: Context, method: String, path: String, body: String?, prefer: String? = null): String {
        var (code, raw) = http(method, path, token(c), body, prefer)
        if (code == 401) {
            val r = http(method, path, token(c, forceRefresh = true), body, prefer)
            code = r.first
            raw = r.second
        }
        if (code !in 200..299) throw Exception("Sync error $code")
        return raw
    }

    private fun runSync(c: Context) {
        val userId = Session.userId(c) ?: throw SignedOut()

        // 1. What the cloud has
        val rows = JSONArray(authed(c, "GET", "/rest/v1/notes_app?select=*", null))
        data class Remote(val note: Note, val deleted: Boolean)
        val remote = HashMap<Long, Remote>()
        for (i in 0 until rows.length()) {
            val o = rows.getJSONObject(i)
            val n = fromRow(o)
            remote[n.id] = Remote(n, o.optBoolean("deleted"))
        }

        // 2. Bring newer cloud changes onto the phone
        val (local, tombs) = NoteStore.snapshot()
        val localById = local.associateBy { it.id }
        val upserts = ArrayList<Note>()
        val removals = HashMap<Long, Long>()
        for ((id, r) in remote) {
            val l = localById[id]
            if (r.deleted) {
                if (l != null && l.updated <= r.note.updated) removals[id] = r.note.updated
            } else {
                val deletedAt = tombs[id]
                if (deletedAt != null && deletedAt >= r.note.updated) continue
                if (l == null || r.note.updated > l.updated) upserts.add(r.note)
            }
        }
        NoteStore.applyRemote(c, upserts, removals)

        // 3. Send phone changes the cloud doesn't have yet
        val push = JSONArray()
        for (l in local) {
            val r = remote[l.id]
            if (r == null || l.updated > r.note.updated) push.put(toRow(l, userId, deleted = false))
        }
        for ((id, at) in tombs) {
            val r = remote[id]
            if (r == null || (!r.deleted && at >= r.note.updated)) {
                push.put(toRow(Note(id = id, kind = Kind.TEXT, updated = at), userId, deleted = true))
            }
        }
        if (push.length() > 0) {
            authed(
                c, "POST", "/rest/v1/notes_app?on_conflict=" + URLEncoder.encode("user_id,id", "UTF-8"),
                push.toString(), "resolution=merge-duplicates,return=minimal",
            )
        }
        NoteStore.clearTombstones(tombs.keys)
    }

    private fun toRow(n: Note, userId: String, deleted: Boolean): JSONObject {
        val items = JSONArray()
        n.items.forEach { items.put(JSONObject().put("id", it.id).put("text", it.text).put("done", it.done)) }
        return JSONObject()
            .put("user_id", userId)
            .put("id", n.id)
            .put("kind", n.kind.name)
            .put("title", n.title)
            .put("body", n.body)
            .put("items", items)
            .put("color", n.color)
            .put("labels", JSONArray(n.labels))
            .put("updated", n.updated)
            .put("deleted", deleted)
    }

    private fun fromRow(o: JSONObject): Note {
        val items = ArrayList<Item>()
        o.optJSONArray("items")?.let { a ->
            for (j in 0 until a.length()) {
                val io = a.getJSONObject(j)
                items.add(Item(io.getLong("id"), io.optString("text"), io.optBoolean("done")))
            }
        }
        val labels = ArrayList<String>()
        o.optJSONArray("labels")?.let { a -> for (j in 0 until a.length()) labels.add(a.getString(j)) }
        return Note(
            id = o.getLong("id"),
            kind = if (o.optString("kind") == "LIST") Kind.LIST else Kind.TEXT,
            title = o.optString("title"),
            items = items,
            body = o.optString("body"),
            updated = o.optLong("updated"),
            color = o.optInt("color"),
            labels = labels,
        )
    }

    private fun authError(raw: String, code: Int): String {
        val msg = runCatching {
            val j = JSONObject(raw)
            j.optString("msg").ifBlank { j.optString("error_description") }.ifBlank { j.optString("message") }
        }.getOrDefault("")
        return when {
            msg.contains("Invalid login", ignoreCase = true) -> "Wrong email or password"
            msg.isNotBlank() -> msg
            else -> "Couldn't sign in (error $code)"
        }
    }

    private fun http(method: String, path: String, bearer: String?, body: String?, prefer: String? = null): Pair<Int, String> {
        val conn = URL(BASE + path).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("apikey", PUBLISHABLE_KEY)
        if (bearer != null) conn.setRequestProperty("Authorization", "Bearer $bearer")
        conn.setRequestProperty("Content-Type", "application/json")
        if (prefer != null) conn.setRequestProperty("Prefer", prefer)
        if (body != null) {
            conn.doOutput = true
            conn.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        return code to text
    }
}

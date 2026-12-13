package com.adam.catat.ui

import android.content.Context
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val numbered = Regex("""^(\s*)(\d+)([.)])\s+(.*)$""")
private val lettered = Regex("""^(\s*)([a-zA-Z])([.)])\s+(.*)$""")
private val bulleted = Regex("""^(\s*)([-•*])\s+(.*)$""")

/**
 * When Enter is pressed at the end of "1. something", start the next line with "2. ".
 * Same for "a) " -> "b) " and "- " bullets. Enter on an empty item ends the list.
 */
fun continueList(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val t = new.text
    val cur = new.selection.start
    if (t.length != old.text.length + 1 || !new.selection.collapsed || cur < 1 || t[cur - 1] != '\n') return new
    if (t.removeRange(cur - 1, cur) != old.text) return new
    val lineStart = t.lastIndexOf('\n', cur - 2) + 1
    val prev = t.substring(lineStart, cur - 1)

    val next: String
    val rest: String
    val n = numbered.matchEntire(prev)
    val l = lettered.matchEntire(prev)
    val b = bulleted.matchEntire(prev)
    when {
        n != null -> {
            val (indent, num, sep, body) = n.destructured
            next = indent + (num.toLong() + 1) + sep + " "
            rest = body
        }
        l != null -> {
            val (indent, letter, sep, body) = l.destructured
            val c = letter[0]
            if (c == 'z' || c == 'Z') return new
            next = indent + (c + 1) + sep + " "
            rest = body
        }
        b != null -> {
            val (indent, mark, body) = b.destructured
            next = "$indent$mark "
            rest = body
        }
        else -> return new
    }

    if (rest.isBlank()) {
        // Empty item: drop its marker and stop the list.
        val text = t.substring(0, lineStart) + t.substring(cur)
        return TextFieldValue(text, TextRange(lineStart))
    }
    val text = t.substring(0, cur) + next + t.substring(cur)
    return TextFieldValue(text, TextRange(cur + next.length))
}

/** One-tap AI tidy-up using Google's free Gemini API. The key stays on the phone. */
object Tidy {
    private const val PREFS = "settings"
    private const val KEY = "gemini_key"

    fun key(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: ""

    fun saveKey(context: Context, key: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, key.trim()).apply()
    }

    private const val INSTRUCTIONS = """You tidy up a person's own messy notes.
Rewrite the note so it is organised and easy to scan:
- fix typos, grammar and spacing
- group related points together and put them in a sensible order
- use a short heading line ending with a colon when there are clear groups
- use "- " for bullet points and "1. " for steps or ordered items
Rules:
- keep every idea, fact, name, number, date and link; nothing may be lost
- do not add new information, advice or opinions
- keep the writer's language (English, Malay or a mix) and their tone
- plain text only: no markdown such as ** or #
Reply with the tidied note only, nothing before or after it."""

    private val models = listOf("gemini-flash-latest", "gemini-flash-lite-latest")

    suspend fun run(key: String, text: String): Result<String> = withContext(Dispatchers.IO) {
        var lastError = "Couldn't reach Gemini"
        for (model in models) {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 15000
                conn.readTimeout = 60000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", key)
                val body = JSONObject()
                    .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", INSTRUCTIONS))))
                    .put(
                        "contents",
                        JSONArray().put(
                            JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", text)))
                        )
                    )
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) {
                    val msg = runCatching { JSONObject(raw).getJSONObject("error").getString("message") }.getOrDefault("Error $code")
                    lastError = msg
                    if (code == 400 && msg.contains("API key", ignoreCase = true)) break
                    if (code == 401 || code == 403) break
                    continue
                }
                val parts = JSONObject(raw).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                val out = StringBuilder()
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    if (!p.optBoolean("thought", false)) out.append(p.optString("text"))
                }
                val result = out.toString().trim()
                if (result.isNotEmpty()) return@withContext Result.success(result)
                lastError = "Gemini sent back an empty answer"
            } catch (e: Exception) {
                lastError = e.message ?: lastError
            }
        }
        Result.failure(Exception(lastError))
    }
}

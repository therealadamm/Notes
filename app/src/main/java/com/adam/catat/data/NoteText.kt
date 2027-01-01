package com.adam.catat.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/*
 * What a card on the home screen says about a note. Display only: nothing here is written back.
 * web/index.html has the same rules in JavaScript. Change both together, or the two will disagree.
 */

data class CardText(val title: String, val preview: String)

private val marker = Regex("""^\s*(?:[-•*]|\d+[.)])\s+""")
private val spaces = Regex("""\s+""")
private val sentenceEnd = Regex("""[.!?]\s""")
private val doubleStop = Regex("""([?!.,;:]), """)

private fun flat(s: String) = s.take(400).replace(spaces, " ").trim()

/** A note without a title borrows its first item, first line, or first sentence if that line is long. */
fun cardText(n: Note): CardText {
    val named = n.title.isNotBlank()
    if (n.kind == Kind.LIST) {
        val rows = n.openItems.sortedByDescending { it.urgent }.map { it.text.trim() }.filter { it.isNotEmpty() }
        fun join(l: List<String>) = flat(l.joinToString(", ").replace(doubleStop, "$1 "))
        if (named) return CardText(n.title.trim(), if (n.items.isEmpty()) "Empty list" else join(rows))
        val first = rows.firstOrNull() ?: n.tickedItems.firstOrNull { it.text.isNotBlank() }?.text?.trim()
        return CardText(first ?: "Empty list", join(rows.drop(1)))
    }
    val body = n.body.trim()
    if (named) return CardText(n.title.trim(), flat(body).ifEmpty { "Empty note" })
    if (body.isEmpty()) return CardText("Empty note", "")
    val raw = body.substringBefore('\n')
    val line = raw.replace(marker, "").trim().ifEmpty { raw.trim() }
    val rest = body.substringAfter('\n', "")
    val end = if (line.length > 80) sentenceEnd.find(line, 15)?.range?.first else null
    return if (end == null) CardText(line, flat(rest))
    else CardText(line.substring(0, end + 1).removeSuffix("."), flat(line.substring(end + 1) + " " + rest))
}

fun matches(n: Note, q: String): Boolean =
    (listOf(n.title, n.body) + n.items.map { it.text } + n.labels).any { it.contains(q, ignoreCase = true) }

/** For search results: swap the preview for the line that matched, unless the heading already shows the match. */
fun searchText(n: Note, q: String): CardText {
    val card = cardText(n)
    if (card.title.contains(q, ignoreCase = true)) return card
    val lines = if (n.kind == Kind.LIST) (n.openItems + n.tickedItems).map { it.text } else n.body.lines()
    val hit = lines.firstOrNull { it.contains(q, ignoreCase = true) }?.trim() ?: return card
    val at = hit.indexOf(q, ignoreCase = true)
    val cut = if (at > 24) hit.lastIndexOf(' ', at - 12) else -1
    return card.copy(preview = if (cut < 0) hit.take(400) else "…" + hit.substring(cut + 1).take(400))
}

/**
 * One colour slot per label (lower-cased name to slot). The name picks the slot, and when two names want
 * the same one, the label with the oldest note keeps it. So the phone and the website agree without storing
 * anything, and colours only repeat once there are more labels than slots.
 */
fun labelSlots(notes: List<Note>, count: Int): Map<String, Int> {
    val oldest = HashMap<String, Long>()
    notes.forEach { n -> n.labels.forEach { l -> l.lowercase().let { oldest[it] = minOf(oldest[it] ?: n.id, n.id) } } }
    val out = LinkedHashMap<String, Int>()
    oldest.entries.sortedWith(compareBy({ it.value }, { it.key })).forEach { (label, _) ->
        var slot = Math.floorMod(label.hashCode(), count)
        if (out.size < count) while (slot in out.values) slot = (slot + 1) % count
        out[label] = slot
    }
    return out
}

private fun day(at: Long, zone: ZoneId): ZonedDateTime = Instant.ofEpochMilli(at).atZone(zone)
private fun ZonedDateTime.show(pattern: String) = format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))

/** The heading a note sits under: Today, Previous 7 days, then its month. */
fun dateGroup(at: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val d = day(at, zone)
    val ago = ChronoUnit.DAYS.between(d.toLocalDate(), today)
    return when {
        ago <= 0 -> "Today"
        ago <= 7 -> "Previous 7 days"
        else -> d.show(if (d.year == today.year) "MMMM" else "MMMM yyyy")
    }
}

/** 16:20 today, Wed this week, 21 Dec before that. */
fun whenText(at: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val d = day(at, zone)
    return d.show(
        when (dateGroup(at, today, zone)) {
            "Today" -> "HH:mm"
            "Previous 7 days" -> "EEE"
            else -> "d MMM"
        }
    )
}

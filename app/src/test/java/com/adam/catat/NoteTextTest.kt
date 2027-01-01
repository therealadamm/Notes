package com.adam.catat

import com.adam.catat.data.CardText
import com.adam.catat.data.Item
import com.adam.catat.data.Kind
import com.adam.catat.data.Note
import com.adam.catat.data.cardText
import com.adam.catat.data.dateGroup
import com.adam.catat.data.labelSlots
import com.adam.catat.data.matches
import com.adam.catat.data.searchText
import com.adam.catat.data.whenText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class NoteTextTest {
    private fun text(body: String, title: String = "") = Note(1, Kind.TEXT, title = title, body = body)
    private fun list(vararg items: Item, title: String = "") = Note(1, Kind.LIST, title = title, items = items.toList())

    @Test fun headings() {
        assertEquals(CardText("Umbrella is in the boot.", ""), cardText(text("Umbrella is in the boot.")))
        assertEquals(CardText("eggs", "milk"), cardText(text("- eggs\nmilk")))
        assertEquals(
            CardText("Ask why the board shows low power after the fibre swap", "Maybe the cable is bent near the tray. Check."),
            cardText(text("Ask why the board shows low power after the fibre swap. Maybe the cable is bent near the tray.\nCheck.")),
        )
        assertEquals(CardText("Empty note", ""), cardText(text(" \n ")))
        assertEquals(CardText("T", "Empty note"), cardText(text("", "T")))
        assertEquals(CardText("b", "a? c"), cardText(list(Item(1, "a?"), Item(2, "b", urgent = true), Item(3, "c"), Item(4, "d", done = true))))
        assertEquals(CardText("d", ""), cardText(list(Item(4, "d", done = true))))
    }

    @Test fun search() {
        val n = text("Ask why the board shows low power after the fibre swap. Maybe the CABLE is bent. Check it first.")
        assertTrue(matches(n, "cable"))
        assertFalse(matches(n, "guitar"))
        assertEquals("…swap. Maybe the CABLE is bent. Check it first.", searchText(n, "cable").preview)
    }

    /** web/index.html must give the same slots, or label colours differ between phone and website. */
    @Test fun labelSlotsMatchTheWebsite() {
        val names = listOf("Work", "Home", "Apps", "Guitar", "Blog", "Café", "Ideas", "Travel", "work")
        val notes = names.mapIndexed { i, l -> Note(100L + i, Kind.TEXT, labels = listOf(l)) }
        assertEquals(SLOTS, labelSlots(notes.shuffled(), 7).entries.joinToString { "${it.key}=${it.value}" })
    }

    @Test fun dates() {
        val kl = ZoneId.of("Asia/Kuala_Lumpur")
        val today = LocalDate.of(2027, 1, 9)
        fun at(y: Int, m: Int, d: Int) = ZonedDateTime.of(y, m, d, 0, 5, 0, 0, kl).toInstant().toEpochMilli()
        fun both(t: Long) = dateGroup(t, today, kl) + " / " + whenText(t, today, kl)
        assertEquals("Today / 00:05", both(at(2027, 1, 9)))
        assertEquals("Previous 7 days / Fri", both(at(2027, 1, 8)))
        assertEquals("Previous 7 days / Sat", both(at(2027, 1, 2)))
        assertEquals("January / 1 Jan", both(at(2027, 1, 1)))
        assertEquals("December 2026 / 31 Dec", both(at(2026, 12, 31)))
    }

    private companion object {
        const val SLOTS = "work=6, home=0, apps=4, guitar=1, blog=2, café=5, ideas=3, travel=0"
    }
}

package com.adam.catat.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.adam.catat.EXTRA_NOTE
import com.adam.catat.R
import com.adam.catat.data.Kind
import com.adam.catat.data.Note
import com.adam.catat.data.NoteStore
import com.adam.catat.openNoteIntent
import com.adam.catat.quickAddIntent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private val TextColor = ColorProvider(Color(0xFFEEF1F6))
private val SoftColor = ColorProvider(Color(0xFFC9CFD9))
private val MutedColor = ColorProvider(Color(0xFF8A93A3))

val NoteKey = ActionParameters.Key<Long>("note")
val ItemKey = ActionParameters.Key<Long>("item")

/** Which note each widget on the home screen shows. */
object WidgetPrefs {
    /** Bumps whenever a widget is linked, so the app can refresh "On home screen". */
    val version = MutableStateFlow(0)

    private fun prefs(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun noteFor(c: Context, widgetId: Int): Long = prefs(c).getLong("w$widgetId", -1L)

    fun link(c: Context, widgetId: Int, noteId: Long) {
        prefs(c).edit().putLong("w$widgetId", noteId).commit()
        version.value = version.value + 1
    }

    fun unlink(c: Context, widgetId: Int) {
        prefs(c).edit().remove("w$widgetId").commit()
        version.value = version.value + 1
    }

    fun notesOnHome(c: Context): Set<Long> {
        val ids = AppWidgetManager.getInstance(c)
            .getAppWidgetIds(ComponentName(c, NoteWidgetReceiver::class.java))
        return ids.map { noteFor(c, it) }.filter { it >= 0 }.toSet()
    }
}

class NoteWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        NoteStore.init(context)
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val notes by NoteStore.notes.collectAsState()
            val noteId = WidgetPrefs.noteFor(context, widgetId)
            WidgetContent(context, notes.firstOrNull { it.id == noteId }, widgetId)
        }
    }
}

@Composable
private fun WidgetContent(context: Context, note: Note?, widgetId: Int) {
    val base = GlanceModifier
        .fillMaxSize()
        .cornerRadius(24.dp)
        .background(ImageProvider(R.drawable.widget_bg))

    if (note == null) {
        val pick = Intent(context, ConfigureActivity::class.java)
            .setData(Uri.parse("catat://configure/$widgetId"))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        Box(base.clickable(actionStartActivity(pick)), contentAlignment = Alignment.Center) {
            Text("Tap to pick a note", style = TextStyle(color = MutedColor, fontSize = 14.sp))
        }
        return
    }

    val open = actionStartActivity(openNoteIntent(context, note.id))
    val quick = actionStartActivity(quickAddIntent(context, note.id))

    Column(base.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 6.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = note.title.ifBlank { "Untitled" },
                modifier = GlanceModifier.defaultWeight().clickable(open),
                style = TextStyle(color = TextColor, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            if (note.kind == Kind.LIST) {
                Text(
                    text = "${note.openItems.size} left",
                    modifier = GlanceModifier.padding(end = 10.dp),
                    style = TextStyle(color = MutedColor, fontSize = 12.sp),
                )
            }
            Box(
                GlanceModifier.size(40.dp).cornerRadius(13.dp)
                    .background(ImageProvider(R.drawable.widget_add_bg))
                    .clickable(quick),
                contentAlignment = Alignment.Center,
            ) {
                Image(ImageProvider(R.drawable.ic_add_dark), "Add", GlanceModifier.size(20.dp))
            }
        }

        if (note.kind == Kind.LIST) {
            val rows = note.openItems + note.tickedItems
            if (rows.isEmpty()) {
                Text(
                    "Tap + to add the first item",
                    modifier = GlanceModifier.padding(top = 8.dp).clickable(quick),
                    style = TextStyle(color = MutedColor, fontSize = 14.sp),
                )
            } else {
                LazyColumn(GlanceModifier.fillMaxSize().padding(top = 2.dp)) {
                    items(rows, itemId = { it.id }) { item ->
                        Row(
                            GlanceModifier.fillMaxWidth().padding(top = 7.dp, bottom = 7.dp)
                                .clickable(
                                    actionRunCallback<ToggleItemAction>(
                                        actionParametersOf(NoteKey to note.id, ItemKey to item.id)
                                    )
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                ImageProvider(if (item.done) R.drawable.ic_box_checked else R.drawable.ic_box),
                                if (item.done) "Ticked" else "Not ticked",
                                GlanceModifier.size(18.dp),
                            )
                            Spacer(GlanceModifier.width(12.dp))
                            Text(
                                text = item.text,
                                style = if (item.done) {
                                    TextStyle(color = MutedColor, fontSize = 14.sp, textDecoration = TextDecoration.LineThrough)
                                } else {
                                    TextStyle(color = TextColor, fontSize = 14.sp)
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        } else {
            Text(
                text = note.body.ifBlank { "Tap + to start writing" },
                modifier = GlanceModifier.fillMaxSize().padding(top = 6.dp, end = 6.dp).clickable(quick),
                style = TextStyle(color = if (note.body.isBlank()) MutedColor else SoftColor, fontSize = 14.sp),
                maxLines = 12,
            )
        }
    }
}

class ToggleItemAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val noteId = parameters[NoteKey] ?: return
        val itemId = parameters[ItemKey] ?: return
        NoteStore.toggleItem(context, noteId, itemId)
        NoteWidget().update(context, glanceId)
    }
}

class NoteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NoteWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { WidgetPrefs.unlink(context, it) }
    }
}

/** Called by the launcher after "Add to home screen" from inside the app. */
class PinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val noteId = intent.getLongExtra(EXTRA_NOTE, -1L)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || noteId < 0) return
        WidgetPrefs.link(context, widgetId, noteId)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(widgetId)
                NoteWidget().update(context, glanceId)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}

package com.adam.catat.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import com.adam.catat.data.Kind
import com.adam.catat.data.NoteStore
import com.adam.catat.data.cardText
import com.adam.catat.ui.AccentButton
import com.adam.catat.ui.Backdrop
import com.adam.catat.ui.C
import com.adam.catat.ui.CatatTheme
import com.adam.catat.ui.QuietButton
import com.adam.catat.ui.glass
import kotlinx.coroutines.launch

/** Shown when a widget is added from the launcher's widget list: pick which note it shows. */
class ConfigureActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        NoteStore.init(this)

        setContent {
            CatatTheme {
                val notes by NoteStore.notes.collectAsState()
                Box(Modifier.fillMaxSize()) {
                    Backdrop()
                    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
                        Text(
                            "Which note goes on this widget?",
                            color = C.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 6.dp, top = 24.dp, bottom = 16.dp),
                        )
                        LazyColumn(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 16.dp),
                        ) {
                            items(notes.sortedByDescending { it.updated }, key = { it.id }) { n ->
                                Column(
                                    Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp))
                                        .clickable { bind(n.id) }.padding(16.dp),
                                ) {
                                    Text(
                                        cardText(n).title, color = C.Text, fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        if (n.kind == Kind.LIST) "Checklist · ${n.openItems.size} left" else "Note",
                                        color = C.Muted, fontSize = 13.sp,
                                    )
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QuietButton("New note", Modifier.weight(1f)) { bind(NoteStore.create(this@ConfigureActivity, Kind.TEXT)) }
                            AccentButton("New checklist", Modifier.weight(1f)) { bind(NoteStore.create(this@ConfigureActivity, Kind.LIST)) }
                        }
                    }
                }
            }
        }
    }

    private fun bind(noteId: Long) {
        WidgetPrefs.link(this, widgetId, noteId)
        lifecycleScope.launch {
            runCatching {
                val glanceId = GlanceAppWidgetManager(this@ConfigureActivity).getGlanceIdBy(widgetId)
                NoteWidget().update(this@ConfigureActivity, glanceId)
            }
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}

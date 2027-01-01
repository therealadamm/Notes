package com.adam.catat

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adam.catat.data.Kind
import com.adam.catat.data.NoteStore
import com.adam.catat.data.cardText
import com.adam.catat.ui.AccentButton
import com.adam.catat.ui.C
import com.adam.catat.ui.CatatTheme
import com.adam.catat.ui.QuietButton
import com.adam.catat.ui.Sans
import com.adam.catat.ui.glass
import kotlinx.coroutines.delay

/** The sheet that pops up over the home screen when you tap + on a widget. */
class QuickAddActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Frosts the home screen behind the sheet.
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.also {
                it.blurBehindRadius = (36 * resources.displayMetrics.density).toInt()
            }
        }
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        NoteStore.init(this)
        val noteId = intent.getLongExtra(EXTRA_NOTE, -1L)
        if (NoteStore.get(noteId) == null) {
            finish()
            return
        }
        setContent {
            CatatTheme {
                QuickAddSheet(
                    noteId = noteId,
                    onClose = { finish() },
                    onOpenNote = {
                        startActivity(openNoteIntent(this, noteId))
                        finish()
                    },
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
        NoteStore.flush()
    }
}

@Composable
private fun QuickAddSheet(noteId: Long, onClose: () -> Unit, onOpenNote: () -> Unit) {
    val ctx = LocalContext.current
    val notes by NoteStore.notes.collectAsState()
    val note = notes.firstOrNull { it.id == noteId } ?: return
    val isList = note.kind == Kind.LIST
    var text by remember { mutableStateOf("") }
    val added = remember { mutableStateListOf<String>() }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val noRipple = remember { MutableInteractionSource() }
    val sheetTaps = remember { MutableInteractionSource() }

    LaunchedEffect(Unit) {
        delay(60)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }

    fun commit() {
        if (text.isBlank()) return
        if (isList) {
            NoteStore.addItem(ctx, noteId, text)
            added.add(text.trim())
        } else {
            NoteStore.appendBody(ctx, noteId, text)
        }
        text = ""
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.30f))
            .clickable(interactionSource = noRipple, indication = null) { commit(); onClose() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(10.dp)
                .glass(RoundedCornerShape(28.dp), 0.10f)
                .background(C.Bg.copy(alpha = 0.35f))
                .clickable(interactionSource = sheetTaps, indication = null) {}
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Add to ${cardText(note).title}", color = C.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

            if (isList && added.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    added.takeLast(4).forEach { line ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(15.dp).border(1.5.dp, C.Faint, RoundedCornerShape(4.dp)))
                            Spacer(Modifier.width(10.dp))
                            Text(line, color = C.Soft, fontSize = 15.sp)
                        }
                    }
                }
            }

            val fieldShape = RoundedCornerShape(16.dp)
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
                    .clip(fieldShape).background(Color.Black.copy(alpha = 0.28f))
                    .border(1.dp, C.Accent.copy(alpha = 0.5f), fieldShape)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                textStyle = TextStyle(fontFamily = Sans, color = C.Text, fontSize = 17.sp, lineHeight = 24.sp),
                cursorBrush = SolidColor(C.Accent),
                singleLine = isList,
                minLines = if (isList) 1 else 4,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = if (isList) ImeAction.Done else ImeAction.Default,
                ),
                keyboardActions = KeyboardActions(onDone = { commit() }),
                decorationBox = { inner ->
                    Box {
                        if (text.isEmpty()) {
                            Text(
                                if (isList) "New item, then Enter for the next" else "Type the idea",
                                color = C.Muted, fontSize = 17.sp,
                            )
                        }
                        inner()
                    }
                },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietButton("Open note", Modifier.weight(1f)) { commit(); onOpenNote() }
                AccentButton(if (isList) "Done" else "Save", Modifier.weight(1f)) { commit(); onClose() }
            }
        }
    }
}

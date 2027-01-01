package com.adam.catat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adam.catat.data.Note
import com.adam.catat.data.NoteStore
import com.adam.catat.data.cardText

@Composable
fun BinScreen(bin: List<Note>, onBack: () -> Unit, onRestore: (Note) -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(C.Bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.height(60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", C.Text, onBack)
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                Text("Recently deleted", color = C.Text, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (bin.isEmpty()) "Nothing here. Deleted notes stay for 30 days" else "Notes stay here for 30 days, then they are removed",
                    color = C.Secondary, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
                )
            }
            items(bin, key = { it.id }) { n ->
                val left = (n.updated + NoteStore.KEEP_DELETED_MS - System.currentTimeMillis()) / 86_400_000 + 1
                Box(Modifier.animateItem().fillMaxWidth().height(1.dp).background(C.Line))
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            cardText(n).title, color = C.Text, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(if (left <= 1) "Last day" else "${left.coerceAtMost(30)} days left", color = C.Muted, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                    Spacer(Modifier.padding(6.dp))
                    Text(
                        "Restore", color = C.Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onRestore(n) }.padding(horizontal = 8.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

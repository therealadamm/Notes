package com.adam.catat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class Toast(val text: String, val undo: (() -> Unit)? = null)

/** Says what just happened for a few seconds, with Undo when it can be taken back. */
@Composable
fun UndoBar(toast: Toast, modifier: Modifier, onGone: () -> Unit) {
    LaunchedEffect(toast) {
        delay(5000)
        onGone()
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).background(C.Text)
            .semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 18.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(toast.text, color = C.Bg, fontSize = 16.sp, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        if (toast.undo != null) {
            Text(
                "Undo", color = C.UndoInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { toast.undo.invoke(); onGone() }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            )
        }
    }
}

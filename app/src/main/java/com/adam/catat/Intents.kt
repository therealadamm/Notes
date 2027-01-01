package com.adam.catat

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.adam.catat.widget.NoteWidgetReceiver
import com.adam.catat.widget.PinReceiver

const val EXTRA_NOTE = "com.adam.catat.NOTE_ID"
const val ACTION_NEW_NOTE = "com.adam.catat.NEW_NOTE"

fun openNoteIntent(context: Context, noteId: Long): Intent =
    Intent(context, MainActivity::class.java)
        .setData(Uri.parse("catat://open/$noteId"))
        .putExtra(EXTRA_NOTE, noteId)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

fun quickAddIntent(context: Context, noteId: Long): Intent =
    Intent(context, QuickAddActivity::class.java)
        .setData(Uri.parse("catat://quick/$noteId"))
        .putExtra(EXTRA_NOTE, noteId)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

/** Asks the launcher to drop a widget for this note on the home screen. */
fun requestPinWidget(context: Context, noteId: Long): Boolean {
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) return false
    val callback = Intent(context, PinReceiver::class.java).putExtra(EXTRA_NOTE, noteId)
    val pending = PendingIntent.getBroadcast(
        context,
        noteId.hashCode(),
        callback,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )
    return manager.requestPinAppWidget(ComponentName(context, NoteWidgetReceiver::class.java), null, pending)
}

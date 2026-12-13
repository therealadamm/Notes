package com.adam.catat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.adam.catat.sync.Session
import com.adam.catat.sync.Sync
import com.adam.catat.sync.SyncState
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun AccountDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Sync.state.collectAsState()
    var email by remember { mutableStateOf(Session.email(ctx) ?: "") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val signedIn = Session.signedIn(ctx) && state != SyncState.Off

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.Sheet,
        titleContentColor = C.Text,
        textContentColor = C.Secondary,
        title = { Text(if (signedIn) "Sync" else "Sign in to sync") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (signedIn) {
                    Text("Signed in as ${Session.email(ctx) ?: "you"}. Notes stay in sync with the website.")
                    val s = state
                    Text(
                        when (s) {
                            is SyncState.Working -> "Syncing..."
                            is SyncState.Failed -> s.message
                            is SyncState.Done -> if (s.at == 0L) "Not synced yet" else
                                "Last synced " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(s.at))
                            SyncState.Off -> ""
                        },
                        color = if (s is SyncState.Failed) C.Danger else C.Muted,
                    )
                } else {
                    Text("Use the same email and password as Pocket Reader. Your notes on this phone are kept and uploaded.")
                    OutlinedTextField(
                        value = email, onValueChange = { email = it }, singleLine = true,
                        label = { Text("Email") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password, onValueChange = { password = it }, singleLine = true,
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    error?.let { Text(it, color = C.Danger) }
                }
            }
        },
        confirmButton = {
            if (signedIn) {
                TextButton(onClick = { scope.launch { Sync.syncNow(ctx) } }) { Text("Sync now", color = C.Accent) }
            } else {
                TextButton(
                    enabled = !busy && email.isNotBlank() && password.isNotBlank(),
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            Sync.signIn(ctx, email, password)
                                .onSuccess { password = ""; onDismiss() }
                                .onFailure { error = it.message }
                            busy = false
                        }
                    },
                ) { Text(if (busy) "Signing in..." else "Sign in", color = C.Accent) }
            }
        },
        dismissButton = {
            if (signedIn) {
                TextButton(onClick = { Sync.signOut(ctx); onDismiss() }) { Text("Sign out", color = C.Text) }
            } else {
                TextButton(onClick = onDismiss) { Text("Not now", color = C.Text) }
            }
        },
    )
}

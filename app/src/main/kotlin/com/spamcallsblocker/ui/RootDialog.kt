package com.spamcallsblocker.ui

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.spamcallsblocker.R

@Composable
fun RootDialog(onContinue: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val command = Setup.adbCommand(context).removePrefix("adb shell ")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.root_dialog_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.root_dialog_trust), style = MaterialTheme.typography.bodyMedium)
                Part(stringResource(R.string.root_dialog_why_label), stringResource(if (modern) R.string.root_dialog_why_new else R.string.root_dialog_why_old))
                Part(
                    stringResource(R.string.root_dialog_what_label),
                    if (modern) stringResource(R.string.root_dialog_what_new, command) else stringResource(R.string.root_dialog_what_old),
                )
                Part(stringResource(R.string.root_dialog_undo_label), stringResource(if (modern) R.string.root_dialog_undo_new else R.string.root_dialog_undo_old))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.root_dialog_magisk), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onContinue) { Text(stringResource(R.string.root_dialog_continue)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.root_dialog_cancel)) } },
    )
}

@Composable
private fun Part(label: String, body: String) {
    Spacer(Modifier.height(12.dp))
    Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Text(body, style = MaterialTheme.typography.bodyMedium)
}

package com.spamcallsblocker.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spamcallsblocker.R
import com.spamcallsblocker.Updater
import com.spamcallsblocker.Updater.State

@Composable
fun UpdateCard(onlyWhenNew: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by Updater.state.collectAsStateWithLifecycle()
    val hasNew = state is State.Available || state is State.Downloading || (state as? State.Failed)?.release != null
    if (onlyWhenNew && !hasNew) return
    SectionCard(modifier = modifier, title = stringResource(R.string.update_title)) {
        val current = state
        val text = when (current) {
            State.Idle -> stringResource(R.string.update_idle)
            State.Checking -> stringResource(R.string.update_checking)
            State.UpToDate -> stringResource(R.string.update_latest)
            is State.Available -> stringResource(R.string.update_available)
            is State.Downloading ->
                if (current.percent >= 100) stringResource(R.string.update_installing)
                else stringResource(R.string.update_downloading, current.percent)
            is State.Failed -> stringResource(current.message)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        when (current) {
            is State.Downloading -> LinearProgressIndicator(progress = { current.percent / 100f }, modifier = Modifier.fillMaxWidth())
            is State.Available -> Button(onClick = { Updater.install(context, current.release) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Icon(painterResource(R.drawable.ic_download), null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.update_install), fontWeight = FontWeight.SemiBold)
            }
            is State.Failed -> {
                val release = current.release
                OutlinedButton(
                    onClick = { if (release != null) Updater.install(context, release) else Updater.check(context, force = true) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_update), null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.update_retry), fontWeight = FontWeight.SemiBold)
                }
            }
            else -> OutlinedButton(
                onClick = { Updater.check(context, force = true) },
                enabled = current != State.Checking,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(painterResource(R.drawable.ic_update), null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.update_check), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

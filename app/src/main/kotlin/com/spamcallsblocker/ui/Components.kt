package com.spamcallsblocker.ui

import android.app.Activity
import android.content.Intent
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.spamcallsblocker.Lang
import com.spamcallsblocker.R
import com.spamcallsblocker.ShizukuInstaller
import java.util.Date

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.padding(top = 8.dp))
            }
            content()
        }
    }
}

@Composable
fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipEditor(
    items: List<String>,
    placeholder: String,
    onChange: (List<String>) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    var input by remember { mutableStateOf("") }
    fun commit() {
        val value = input.trim()
        if (value.isNotEmpty() && items.none { it.equals(value, ignoreCase = true) }) onChange(items + value)
        input = ""
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            InputChip(
                selected = false,
                onClick = { onChange(items - item) },
                label = { Text(item) },
                trailingIcon = { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.remove), Modifier.size(16.dp)) },
            )
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            placeholder = { Text(placeholder) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit() }),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        FilledTonalButton(onClick = { commit() }) { Text(stringResource(R.string.add)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageSelector(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = context as? Activity
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val current = Lang.current(context)
    val options = listOf(Lang.RUSSIAN to "Русский", Lang.KAZAKH to "Қазақша", Lang.ENGLISH to "English")
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (tag, label) ->
            SegmentedButton(
                selected = current == tag,
                onClick = {
                    if (tag != current) {
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                        activity?.let { Lang.set(it, tag) }
                    }
                },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                icon = {},
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) {
                Text(
                    label,
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize),
                )
            }
        }
    }
}

private val BrandBadgeGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF0F766E), Color(0xFF064E3B)),
)

/** Renders the CallGuard owl mark inside a circular emerald badge matching the launcher icon. */
@Composable
fun AppBrandBadge(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .background(BrandBadgeGradient, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_owl_icon),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Renders active Shizuku download/install progress if in flight; returns true when active. */
@Composable
fun ShizukuProgress(state: ShizukuInstaller.State): Boolean {
    val label = when (state) {
        ShizukuInstaller.State.Checking -> stringResource(R.string.shizuku_install_checking)
        is ShizukuInstaller.State.Downloading ->
            if (state.percent >= 0) stringResource(R.string.shizuku_install_downloading, state.tag, state.percent)
            else stringResource(R.string.shizuku_install_downloading_unknown, state.tag)
        ShizukuInstaller.State.Installing -> stringResource(R.string.shizuku_install_installing)
        else -> return false
    }
    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    val percent = (state as? ShizukuInstaller.State.Downloading)?.percent ?: -1
    if (percent >= 0) {
        LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
    return true
}

/** Shows the quick step-by-step Shizuku guide and opens the illustrated GitHub guide. */
@Composable
fun SetupGuideDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val noBrowser = stringResource(R.string.no_browser)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.setup_guide_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.setup_guide_body), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Setup.setupGuideUrl(context).toUri())) }
                    .onFailure { Toast.makeText(context, noBrowser, Toast.LENGTH_SHORT).show() }
                onDismiss()
            }) { Text(stringResource(R.string.setup_guide_open_web)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.setup_guide_close)) }
        },
    )
}

fun formatDateTime(time: Long): String = DateFormat.format("dd.MM HH:mm", Date(time)).toString()

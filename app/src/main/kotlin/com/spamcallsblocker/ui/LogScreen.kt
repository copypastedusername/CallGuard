package com.spamcallsblocker.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spamcallsblocker.CnapRules
import com.spamcallsblocker.LogEntry
import com.spamcallsblocker.R
import com.spamcallsblocker.RuleConfig

@Composable
fun LogScreen(
    logs: List<LogEntry>,
    config: RuleConfig,
    onChange: ((RuleConfig) -> RuleConfig) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allowedNumbers = remember(config.allowNumbers) {
        config.allowNumbers.map { CnapRules.digitsKey(it) }.filter { it.isNotEmpty() }.toSet()
    }
    val allowedNames = remember(config.allowNames, config.enabledPresets) { config.allAllowNames() }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.calls_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                if (logs.isNotEmpty()) TextButton(onClick = onClear) { Text(stringResource(R.string.clear)) }
            }
        }
        if (logs.isEmpty()) {
            item {
                SectionCard {
                    Text(stringResource(R.string.calls_empty))
                }
            }
        }
        itemsIndexed(logs, key = { index, it -> "${it.time}:${it.number}:$index" }) { _, entry ->
            LogCard(entry, allowedNumbers, allowedNames, config.blockUnmarkedPlaceholder, onChange)
        }
    }
}

@Composable
private fun LogCard(
    entry: LogEntry,
    allowedNumbers: Set<String>,
    allowedNames: List<String>,
    blockUnmarked: Boolean,
    onChange: ((RuleConfig) -> RuleConfig) -> Unit,
) {
    val context = LocalContext.current
    val blocked = entry.verdict.blocks
    val color = if (blocked) ShieldColors.Blocked else ShieldColors.Active
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(entry.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Badge(stringResource(if (blocked) R.string.badge_blocked else R.string.badge_rang), color)
        }
        Text(
            "${entry.number} · ${formatDateTime(entry.time)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(top = 2.dp),
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = MaterialTheme.typography.bodyMedium.fontSize),
        )
        Text(
            stringResource(entry.verdict.label) + (entry.matched?.let { " «$it»" } ?: ""),
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (blocked) {
            val numberKey = CnapRules.digitsKey(entry.number)
            val numberAllowed = numberKey.isNotEmpty() && numberKey in allowedNumbers
            val name = entry.label.substringBefore(':').trim()
            val isUnmarked = CnapRules.isUnmarkedPlaceholder(entry.label)
            val nameAllowed = when {
                isUnmarked -> !blockUnmarked
                name.isNotEmpty() -> allowedNames.any { CnapRules.matches(name, it) }
                else -> false
            }
            val toastNumber = stringResource(R.string.toast_number_allowed, entry.number)
            val toastName = stringResource(R.string.toast_name_allowed, name)
            val toastUnmarked = stringResource(R.string.toast_unmarked_allowed)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LogActionButton(
                    text = stringResource(if (numberAllowed) R.string.allow_number_done else R.string.allow_number),
                    enabled = !numberAllowed && numberKey.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    onChange { c ->
                        if (c.allowNumbers.any { CnapRules.digitsKey(it) == numberKey }) c
                        else c.copy(allowNumbers = c.allowNumbers + entry.number)
                    }
                    Toast.makeText(context, toastNumber, Toast.LENGTH_SHORT).show()
                }
                if (name.isNotEmpty()) {
                    LogActionButton(
                        text = stringResource(
                            when {
                                isUnmarked && nameAllowed -> R.string.allow_unmarked_done
                                isUnmarked -> R.string.allow_unmarked
                                nameAllowed -> R.string.allow_name_done
                                else -> R.string.allow_name
                            },
                        ),
                        enabled = !nameAllowed,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (isUnmarked) {
                            onChange { it.copy(blockUnmarkedPlaceholder = false) }
                            Toast.makeText(context, toastUnmarked, Toast.LENGTH_SHORT).show()
                        } else {
                            onChange { c ->
                                if (c.allowNames.any { it.equals(name, true) }) c else c.copy(allowNames = c.allowNames + name)
                            }
                            Toast.makeText(context, toastName, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogActionButton(
    text: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(36.dp),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
    ) {
        Text(
            text = text,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize),
        )
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    Box(
        modifier = Modifier.background(color.copy(alpha = 0.15f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text, color = color, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

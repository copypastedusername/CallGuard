package com.spamcallsblocker.ui

import android.Manifest
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spamcallsblocker.CallInput
import com.spamcallsblocker.CallLogCleaner
import com.spamcallsblocker.CnapRules
import com.spamcallsblocker.PhoneBlockList
import com.spamcallsblocker.Presets
import com.spamcallsblocker.R
import com.spamcallsblocker.Root
import com.spamcallsblocker.RuleConfig

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RulesScreen(
    config: RuleConfig,
    onChange: ((RuleConfig) -> RuleConfig) -> Unit,
    onNeedCallLog: () -> Unit,
    onOpenQuickSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { initialFocus.requestFocus() }
    var showSetupGuide by remember { mutableStateOf(false) }
    if (showSetupGuide) SetupGuideDialog(onDismiss = { showSetupGuide = false })
    LazyColumn(
        modifier = modifier.fillMaxWidth().focusRequester(initialFocus).focusable(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 8.dp)) }
        item {
            SectionCard(title = stringResource(R.string.language)) {
                LanguageSelector()
            }
        }
        item { ThemePicker() }
        item {
            SectionCard(title = stringResource(R.string.quick_setup_title), subtitle = stringResource(R.string.quick_setup_detail)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = onOpenQuickSetup) { Text(stringResource(R.string.quick_setup_action)) }
                    OutlinedButton(onClick = { showSetupGuide = true }) { Text(stringResource(R.string.setup_guide_action)) }
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.how_it_works)) {
                Text(stringResource(R.string.how_it_works_text), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (Root.isAvailable()) {
            item {
                SectionCard(title = stringResource(R.string.how_root_title)) {
                    Text(stringResource(R.string.how_root_text), style = MaterialTheme.typography.bodyMedium)
                    PhoneBlockSwitch(config, onChange, onNeedCallLog)
                }
            }
        }
        item { RuleTester(config) }
        item {
            SectionCard(title = stringResource(R.string.allowed_orgs), subtitle = stringResource(R.string.allowed_orgs_subtitle)) {
                Presets.groups.forEachIndexed { index, group ->
                    if (index == 0 || Presets.groups[index - 1].region != group.region) {
                        Text(
                            stringResource(group.region),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = if (index == 0) 0.dp else 12.dp, bottom = 2.dp),
                        )
                    }
                    var expanded by remember { mutableStateOf(false) }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 6.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(group.title), style = MaterialTheme.typography.bodyLarge)
                                Text(pluralStringResource(R.plurals.names_count, group.names.size, group.names.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = group.id in config.enabledPresets,
                                onCheckedChange = { on ->
                                    onChange { c -> c.copy(enabledPresets = if (on) c.enabledPresets + group.id else c.enabledPresets - group.id) }
                                },
                            )
                        }
                        AnimatedVisibility(expanded) {
                            Text(
                                group.names.joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                    }
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.your_names), subtitle = stringResource(R.string.your_names_subtitle)) {
                ChipEditor(config.allowNames, stringResource(R.string.add_name), { list -> onChange { it.copy(allowNames = list) } })
            }
        }
        item {
            SectionCard(title = stringResource(R.string.block_words), subtitle = stringResource(R.string.block_words_subtitle)) {
                ChipEditor(config.forceBlockWords, stringResource(R.string.add_word), { list -> onChange { it.copy(forceBlockWords = list) } })
                val suggestions = Presets.suggestedBlockWords.filter { s -> config.forceBlockWords.none { it.equals(s, true) } }
                if (suggestions.isNotEmpty()) {
                    Text(stringResource(R.string.suggestions), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.forEach { word ->
                            SuggestionChip(onClick = { onChange { it.copy(forceBlockWords = it.forceBlockWords + word) } }, label = { Text("+ $word") })
                        }
                    }
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.allowed_numbers), subtitle = stringResource(R.string.allowed_numbers_subtitle)) {
                ChipEditor(config.allowNumbers, "+7…", { list -> onChange { it.copy(allowNumbers = list) } }, KeyboardType.Phone)
            }
        }
        item {
            SectionCard(title = stringResource(R.string.extra_filters)) {
                SwitchRow(
                    stringResource(R.string.filter_unmarked),
                    stringResource(R.string.filter_unmarked_detail),
                    config.blockUnmarkedPlaceholder,
                ) { on -> onChange { it.copy(blockUnmarkedPlaceholder = on) } }
                SwitchRow(
                    stringResource(R.string.filter_repeat),
                    stringResource(R.string.filter_repeat_detail),
                    config.allowRepeatCallers,
                ) { on -> onChange { it.copy(allowRepeatCallers = on) } }
                SwitchRow(
                    stringResource(R.string.filter_called),
                    stringResource(R.string.filter_called_detail),
                    config.allowCalledNumbers,
                ) { on ->
                    if (on && !Setup.granted(context, Manifest.permission.READ_CALL_LOG)) onNeedCallLog()
                    onChange { it.copy(allowCalledNumbers = on) }
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.call_history_title)) {
                SwitchRow(
                    stringResource(R.string.clean_call_log),
                    stringResource(R.string.clean_call_log_detail),
                    config.cleanCallLog,
                ) { on ->
                    if (on && !CallLogCleaner.canClean(context)) onNeedCallLog()
                    onChange { it.copy(cleanCallLog = on) }
                }
            }
        }
    }
}

@Composable
private fun RuleTester(config: RuleConfig) {
    var label by remember { mutableStateOf("") }
    SectionCard(title = stringResource(R.string.try_label), subtitle = stringResource(R.string.try_label_subtitle)) {
        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            placeholder = { Text(stringResource(R.string.try_label_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        val text = label.trim()
        if (text.isNotEmpty()) {
            val decision = CnapRules.decide(
                CallInput(CnapRules.extractLabel(text, CnapRules.PRESENTATION_ALLOWED), "0"),
                config.copy(enabled = true, pausedUntil = 0L),
                System.currentTimeMillis(),
            )
            val blocked = decision.verdict.blocks
            Text(
                stringResource(
                    if (blocked) R.string.would_block else R.string.would_ring,
                    stringResource(decision.verdict.label) + (decision.matched?.let { " «$it»" } ?: ""),
                ),
                color = if (blocked) ShieldColors.Blocked else ShieldColors.Active,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemePicker() {
    val context = LocalContext.current
    val options = listOf(
        ThemeMode.SYSTEM to R.string.theme_system,
        ThemeMode.LIGHT to R.string.theme_light,
        ThemeMode.DARK to R.string.theme_dark,
    )
    SectionCard(title = stringResource(R.string.theme)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (mode, label) ->
                SegmentedButton(
                    selected = ThemeMode.current == mode,
                    onClick = { ThemeMode.set(context, mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    icon = {},
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) {
                    Text(
                        stringResource(label),
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize),
                    )
                }
            }
        }
    }
}

@Composable
private fun PhoneBlockSwitch(
    config: RuleConfig,
    onChange: ((RuleConfig) -> RuleConfig) -> Unit,
    onNeedCallLog: () -> Unit,
) {
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    SwitchRow(
        stringResource(R.string.block_on_phone),
        stringResource(R.string.block_on_phone_detail),
        config.blockOnPhone,
    ) { on ->
        if (busy) return@SwitchRow
        busy = true
        Toast.makeText(context, R.string.root_asking, Toast.LENGTH_SHORT).show()
        if (on) {
            Root.allowPhoneBlockList(context) { outcome ->
                busy = false
                val works = outcome == Root.Outcome.GRANTED && PhoneBlockList.canWrite(context)
                if (works) {
                    onChange { it.copy(blockOnPhone = true) }
                    if (!CallLogCleaner.canRead(context)) onNeedCallLog()
                }
                val message = if (works) R.string.block_on_phone_on else R.string.root_denied
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        } else {
            Root.resetPhoneBlockList(context) { _ ->
                busy = false
                onChange { it.copy(blockOnPhone = false) }
                Toast.makeText(context, R.string.block_on_phone_off, Toast.LENGTH_LONG).show()
            }
        }
    }
}

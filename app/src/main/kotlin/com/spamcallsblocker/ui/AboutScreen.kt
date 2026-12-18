package com.spamcallsblocker.ui

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.spamcallsblocker.R
import com.spamcallsblocker.Updater

private const val GITHUB_URL = "https://github.com/copypastedusername/CallGuard"
private const val ISSUES_URL = "https://github.com/copypastedusername/CallGuard/issues/new"
private const val KOFI_URL = "https://ko-fi.com/copypastedusername"
private val KofiBlue = Color(0xFF29ABE0)

@Composable
fun AboutScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val noBrowser = stringResource(R.string.no_browser)
    val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    var showSetupGuide by remember { mutableStateOf(false) }
    if (showSetupGuide) SetupGuideDialog(onDismiss = { showSetupGuide = false })
    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
            .onFailure { Toast.makeText(context, noBrowser, Toast.LENGTH_SHORT).show() }
    }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item { Text(stringResource(R.string.about_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) }
        item {
            SectionCard {
                AppBrandBadge(size = 72.dp, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, modifier = Modifier.align(Alignment.CenterHorizontally))
                Text(
                    stringResource(R.string.version, version),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.about_text),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (Updater.enabled) item { UpdateCard(onlyWhenNew = false) }
        item {
            OutlinedButton(onClick = { showSetupGuide = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(painterResource(R.drawable.ic_info), null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.setup_guide_action), fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            OutlinedButton(onClick = { open(GITHUB_URL) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(painterResource(R.drawable.ic_github), null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.github), fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            OutlinedButton(onClick = { open(bugReportUrl(version)) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(painterResource(R.drawable.ic_bug), null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.report_bug), fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            Button(
                onClick = { open(KOFI_URL) },
                colors = ButtonDefaults.buttonColors(containerColor = KofiBlue, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(painterResource(R.drawable.ic_kofi_cup), null, tint = Color.Unspecified, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.buy_coffee), fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun bugReportUrl(version: String): String {
    val body = """
        **What happened**


        **What you expected**


        **Steps to reproduce**
        1.

        ---
        App: $version
        Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
        Phone: ${Build.MANUFACTURER} ${Build.MODEL}
    """.trimIndent()
    return ISSUES_URL.toUri().buildUpon()
        .appendQueryParameter("labels", "bug")
        .appendQueryParameter("body", body)
        .build()
        .toString()
}

package com.ziaee.frenchreader.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ziaee.frenchreader.R

internal const val ANNOUNCEMENT_PREFS = "zabankhan_announcement"

/** Store-independent: Bazaar installs must see this notice too. */
@Composable
fun ZabankhanAnnouncementHost(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(ANNOUNCEMENT_PREFS, Context.MODE_PRIVATE) }
    var dismissed by remember { mutableStateOf(prefs.getBoolean("dismissed", false)) }
    if (dismissed) content()
    else ZabankhanAnnouncementDialog {
        prefs.edit().putBoolean("dismissed", true).apply()
        dismissed = true
    }
}

@Composable
fun ZabankhanAnnouncementEntry() {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(
        onClick = { open = true },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Icon(Icons.Default.AutoStories, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.zabankhan_title))
    }
    if (open) ZabankhanAnnouncementDialog { open = false }
}

@Composable
internal fun ZabankhanAnnouncementDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var showGuide by rememberSaveable { mutableStateOf(false) }
    fun openStore(packageName: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://cafebazaar.ir/app/$packageName")))
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(context, R.string.zabankhan_link_failed, Toast.LENGTH_LONG).show()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.zabankhan_title)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.zabankhan_message))
                Spacer(Modifier.height(12.dp))
                Button(onClick = { openStore("com.ziaee.zabankhan") }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.zabankhan_download))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { openStore("com.ziaee.zabankhan.dict") }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.zabankhan_dictionary_download))
                }
                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                TextButton(onClick = { showGuide = !showGuide }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(if (showGuide) R.string.zabankhan_migration_hide else R.string.zabankhan_migration_title),
                            modifier = Modifier.weight(1f)
                        )
                        Icon(if (showGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                    }
                }
                if (showGuide) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            stringResource(R.string.zabankhan_migration_steps),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.zabankhan_close)) }
        }
    )
}

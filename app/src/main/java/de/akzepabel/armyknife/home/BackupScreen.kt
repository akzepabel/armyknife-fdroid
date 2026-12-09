package de.akzepabel.armyknife.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.LocalActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private enum class BackupPage { Export, Import }
private enum class ImportMode { Add, Replace }

@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val repository = remember(context) { BackupRepository(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(BackupPage.Export) }
    var mode by remember { mutableStateOf(ImportMode.Add) }
    var chosen by remember { mutableStateOf(BackupFormat.groups.map { it.id }.toSet()) }
    var imported by remember { mutableStateOf<Map<String, Map<String, Map<String, Any>>>?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            status = runCatching {
                val json = repository.snapshot().let { BackupFormat.export(it, chosen) }
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) } ?: error("Cannot open document") }
                R.string.backup_saved
            }.getOrElse { R.string.backup_write_error }
            busy = false
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            imported = null
            status = runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader -> reader.readText().take(10_000_001) } ?: error("Cannot open document")
                }
                val parsed = withContext(Dispatchers.Default) { BackupFormat.parse(text) }
                imported = parsed
                chosen = parsed.keys
                null
            }.getOrElse { R.string.backup_invalid }
            busy = false
        }
    }
    val performImport: () -> Unit = {
        val file = imported
        if (file != null && chosen.isNotEmpty()) scope.launch {
            busy = true
            status = runCatching { repository.apply(file, chosen, mode == ImportMode.Replace); R.string.backup_imported }
                .getOrElse { R.string.backup_import_error }
            if (status == R.string.backup_imported) {
                imported = null
                if ("appearance" in chosen && Build.VERSION.SDK_INT < 33) activity?.recreate()
            }
            busy = false
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.backup_replace)) },
        text = { Text(stringResource(R.string.backup_replace_confirm)) },
        confirmButton = { TextButton(onClick = { confirm = false; performImport() }) { Text(stringResource(R.string.backup_replace)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.backup_cancel)) } },
    )
    val title = stringResource(R.string.backup_title)
    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Column(Modifier.weight(1f).padding(top = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Segmented(BackupPage.entries, page, { page = it; chosen = if (it == BackupPage.Export) BackupFormat.groups.map { g -> g.id }.toSet() else imported?.keys.orEmpty(); status = null },
                label = { stringResource(if (it == BackupPage.Export) R.string.backup_export else R.string.backup_import) }, modifier = Modifier.fillMaxWidth())
            if (page == BackupPage.Import) {
                PillButton(stringResource(R.string.backup_choose_file), { open.launch(arrayOf("application/json", "text/plain", "*/*")) }, height = 48.dp)
            }
            if (page == BackupPage.Export || imported != null) {
                val available = if (page == BackupPage.Export) BackupFormat.groups else BackupFormat.groups.filter { it.id in imported.orEmpty() }
                Column(Modifier.fillMaxWidth().background(appColors.surface)) {
                    available.forEach { group ->
                        val label = stringResource(group.title)
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { chosen = if (group.id in chosen) chosen - group.id else chosen + group.id }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(group.id in chosen, onCheckedChange = { checked -> chosen = if (checked) chosen + group.id else chosen - group.id })
                            Text(label, Modifier.padding(start = 8.dp), style = AppType.body, color = appColors.text)
                        }
                    }
                }
            }
            status?.let { Text(stringResource(it), style = AppType.body, color = appColors.text) }
        }
        // Below the list, not in it: Add or Replace stays in sight next to the button it changes.
        if (page == BackupPage.Export) {
            PillButton(stringResource(R.string.backup_export), { if (chosen.isNotEmpty() && !busy) save.launch("armyknife-${LocalDate.now()}.json") }, Modifier.padding(top = 12.dp), height = 56.dp)
        } else if (imported != null) {
            Segmented(ImportMode.entries, mode, { mode = it },
                label = { stringResource(if (it == ImportMode.Add) R.string.backup_add else R.string.backup_replace) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            PillButton(stringResource(R.string.backup_import), { if (chosen.isNotEmpty() && !busy) { if (mode == ImportMode.Replace) confirm = true else performImport() } }, Modifier.padding(top = 12.dp), height = 56.dp)
        }
    }
}

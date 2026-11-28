package com.vinionon.mario64

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vinionon.mario64.ar.ArScreen
import com.vinionon.mario64.arcore.ArCoreStatus
import com.vinionon.mario64.arcore.rememberArCoreAvailability
import com.vinionon.mario64.model.Candidate
import com.vinionon.mario64.model.ImportResult
import com.vinionon.mario64.model.SelectedModel
import com.vinionon.mario64.model.chooseModel
import com.vinionon.mario64.model.importFromUri
import com.vinionon.mario64.model.listModelCandidates
import com.vinionon.mario64.model.rememberSelectedModel
import com.vinionon.mario64.model.removeImported
import com.vinionon.mario64.viewer.ViewerScreen
import java.util.Locale

private enum class Screen { Home, Ar, Viewer }

@Composable
fun AppRoot() {
    var screen by remember { mutableStateOf(Screen.Home) }
    var modelRefreshKey by remember { mutableIntStateOf(0) }
    val selectedModel = rememberSelectedModel(modelRefreshKey)

    when (screen) {
        Screen.Home -> HomeScreen(
            selectedModel = selectedModel,
            onModelChanged = { modelRefreshKey++ },
            onOpenAr = { screen = Screen.Ar },
            onOpenViewer = { screen = Screen.Viewer }
        )
        Screen.Ar -> ArScreen(
            onBack = { screen = Screen.Home },
            onOpenViewer = { screen = Screen.Viewer },
            selectedModel = selectedModel
        )
        Screen.Viewer -> ViewerScreen(
            onBack = { screen = Screen.Home },
            onUseInAr = { screen = Screen.Ar },
            selectedModel = selectedModel
        )
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> String.format(Locale.getDefault(), "%.0f KB", bytes / 1_000.0)
    else -> "$bytes B"
}

private fun candidateSummary(candidate: Candidate): String {
    val info = candidate.info
    return if (info == null) {
        candidate.displayName
    } else {
        val anims = if (info.animationNames.isEmpty()) {
            "sem animações glTF"
        } else {
            "animações: ${info.animationNames.take(6).joinToString(", ")}"
        }
        "${candidate.displayName} • ${info.format}, ${formatBytes(info.fileSizeBytes)}, " +
            "${info.meshCount} malhas, ${info.textureCount} texturas, $anims"
    }
}

@Composable
private fun HomeScreen(
    selectedModel: SelectedModel,
    onModelChanged: () -> Unit,
    onOpenAr: () -> Unit,
    onOpenViewer: () -> Unit
) {
    val arStatus = rememberArCoreAvailability()
    val context = LocalContext.current

    var chooserCandidates by remember { mutableStateOf<List<Candidate>?>(null) }
    var fbxNotice by remember { mutableStateOf<String?>(null) }
    var failureNotice by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            when (val result = importFromUri(context, uri)) {
                is ImportResult.Single -> {
                    onModelChanged()
                    Toast.makeText(
                        context,
                        context.getString(R.string.home_import_ok, result.candidate.displayName),
                        Toast.LENGTH_LONG
                    ).show()
                }
                is ImportResult.ZipMultiple -> {
                    onModelChanged()
                    chooserCandidates = result.candidates
                    if (result.fbxFiles.isNotEmpty()) {
                        fbxNotice = result.fbxFiles.joinToString(", ")
                    }
                }
                is ImportResult.FbxUnsupported -> {
                    fbxNotice = result.fileName
                }
                is ImportResult.Unsupported -> {
                    failureNotice = context.getString(
                        R.string.home_import_unsupported, result.detected
                    )
                }
                is ImportResult.Failure -> {
                    failureNotice = result.reason
                    onModelChanged()
                }
            }
        }
    }

    if (chooserCandidates != null) {
        var selectedPath by remember(chooserCandidates) {
            mutableStateOf(
                chooserCandidates!!.firstOrNull()?.file?.absolutePath ?: ""
            )
        }
        AlertDialog(
            onDismissRequest = { chooserCandidates = null },
            title = { Text(stringResource(R.string.home_choose_model)) },
            text = {
                Column {
                    chooserCandidates!!.forEach { candidate ->
                        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedPath == candidate.file.absolutePath,
                                onClick = { selectedPath = candidate.file.absolutePath }
                            )
                            Text(
                                candidateSummary(candidate),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = chooserCandidates!!.firstOrNull {
                        it.file.absolutePath == selectedPath
                    }
                    if (chosen != null && chooseModel(context, chosen)) {
                        onModelChanged()
                    }
                    chooserCandidates = null
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { chooserCandidates = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    if (fbxNotice != null) {
        AlertDialog(
            onDismissRequest = { fbxNotice = null },
            title = { Text(stringResource(R.string.home_fbx_title)) },
            text = { Text(stringResource(R.string.home_fbx_message, fbxNotice!!)) },
            confirmButton = {
                TextButton(onClick = { fbxNotice = null }) { Text(stringResource(android.R.string.ok)) }
            }
        )
    }

    if (failureNotice != null) {
        AlertDialog(
            onDismissRequest = { failureNotice = null },
            title = { Text(stringResource(R.string.home_import_fail_title)) },
            text = { Text(failureNotice!!) },
            confirmButton = {
                TextButton(onClick = { failureNotice = null }) { Text(stringResource(android.R.string.ok)) }
            }
        )
    }

    val arEnabled: Boolean
    val statusText: String
    when (arStatus) {
        ArCoreStatus.Checking -> {
            arEnabled = false
            statusText = stringResource(R.string.home_arcore_checking)
        }
        ArCoreStatus.SupportedInstalled -> {
            arEnabled = true
            statusText = stringResource(R.string.home_arcore_installed)
        }
        is ArCoreStatus.SupportedNeedsInstall -> {
            arEnabled = true
            statusText = stringResource(R.string.home_arcore_needs_install)
        }
        ArCoreStatus.Unsupported -> {
            arEnabled = false
            statusText = stringResource(R.string.home_arcore_unsupported)
        }
        ArCoreStatus.Unknown -> {
            arEnabled = true
            statusText = stringResource(R.string.home_arcore_unknown)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.home_title),
            style = MaterialTheme.typography.headlineLarge
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.home_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onOpenAr, enabled = arEnabled) {
            Text(stringResource(R.string.home_open_ar))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onOpenViewer) {
            Text(
                if (selectedModel.isImported) stringResource(R.string.home_open_preview)
                else stringResource(R.string.home_open_viewer)
            )
        }
        Spacer(Modifier.height(20.dp))

        // Personagem em uso
        if (selectedModel.isImported && selectedModel.info != null) {
            val info = selectedModel.info
            val anims = if (info.animationNames.isEmpty()) {
                stringResource(R.string.home_no_animations)
            } else {
                info.animationNames.take(8).joinToString(", ")
            }
            Text(
                text = stringResource(
                    R.string.home_model_imported,
                    selectedModel.displayName,
                    info.format,
                    formatBytes(info.fileSizeBytes),
                    info.meshCount,
                    info.textureCount,
                    anims
                ),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (selectedModel.missingExternals.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        R.string.home_missing_textures,
                        selectedModel.missingExternals.size,
                        selectedModel.missingExternals.take(4).joinToString(", ")
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.error
                )
            }
        } else {
            Text(
                text = stringResource(R.string.home_model_default),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { importLauncher.launch(arrayOf("*/*")) }
        ) { Text(stringResource(R.string.home_import)) }
        if (selectedModel.isImported && listModelCandidates(context).size > 1) {
            TextButton(onClick = {
                chooserCandidates = listModelCandidates(context)
            }) { Text(stringResource(R.string.home_choose_model)) }
        }
        if (selectedModel.isImported) {
            TextButton(onClick = {
                removeImported(context)
                onModelChanged()
            }) { Text(stringResource(R.string.home_remove_model)) }
        }
        Text(
            text = stringResource(R.string.home_import_note),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.home_footer),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

package com.vinionon.mario64

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vinionon.mario64.ar.ArScreen
import com.vinionon.mario64.arcore.ArCoreStatus
import com.vinionon.mario64.arcore.rememberArCoreAvailability
import com.vinionon.mario64.viewer.ViewerScreen

private enum class Screen { Home, Ar, Viewer }

@Composable
fun AppRoot() {
    var screen by remember { mutableStateOf(Screen.Home) }
    when (screen) {
        Screen.Home -> HomeScreen(
            onOpenAr = { screen = Screen.Ar },
            onOpenViewer = { screen = Screen.Viewer }
        )
        Screen.Ar -> ArScreen(
            onBack = { screen = Screen.Home },
            onOpenViewer = { screen = Screen.Viewer }
        )
        Screen.Viewer -> ViewerScreen(onBack = { screen = Screen.Home })
    }
}

@Composable
private fun HomeScreen(onOpenAr: () -> Unit, onOpenViewer: () -> Unit) {
    val arStatus by rememberArCoreAvailability()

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
        Spacer(Modifier.height(24.dp))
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
            Text(stringResource(R.string.home_open_viewer))
        }
        Spacer(Modifier.height(40.dp))
        Text(
            text = stringResource(R.string.home_footer),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

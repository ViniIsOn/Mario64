package com.vinionon.mario64.arcore

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.ar.core.ArCoreApk
import kotlinx.coroutines.delay

/** Estado do suporte a ARCore no dispositivo, verificado sem pedir permissão de câmera. */
sealed interface ArCoreStatus {
    data object Checking : ArCoreStatus
    data object SupportedInstalled : ArCoreStatus
    data class SupportedNeedsInstall(val installable: Boolean) : ArCoreStatus
    data object Unsupported : ArCoreStatus
    data object Unknown : ArCoreStatus
}

/**
 * Verifica a disponibilidade do ARCore com [ArCoreApk.checkAvailability].
 *
 * A checagem inicial pode precisar da rede (resultado UNKNOWN_CHECKING); tentamos
 * algumas vezes antes de desistir. Não requer permissão de câmera.
 */
@Composable
fun rememberArCoreAvailability(): ArCoreStatus {
    val context = LocalContext.current
    var status by remember { mutableStateOf<ArCoreStatus>(ArCoreStatus.Checking) }

    LaunchedEffect(Unit) {
        var attempts = 0
        while (attempts < 4) {
            val availability = runCatching { ArCoreApk.getInstance()?.checkAvailability(context) }
                .getOrNull()
            when (availability) {
                ArCoreApk.Availability.SUPPORTED_INSTALLED ->
                    { status = ArCoreStatus.SupportedInstalled; return@LaunchedEffect }
                ArCoreApk.Availability.SUPPORTED_INSTALLED_NOT_ACKNOWLEDGED,
                ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED,
                ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD ->
                    { status = ArCoreStatus.SupportedNeedsInstall(true); return@LaunchedEffect }
                ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE ->
                    { status = ArCoreStatus.Unsupported; return@LaunchedEffect }
                else -> {
                    attempts++
                    delay(700)
                }
            }
        }
        status = ArCoreStatus.Unknown
    }
    return status
}

/** Checagem rápida e síncrona usada antes do fluxo de instalação. */
fun isArCoreSupported(context: Context): Boolean =
    runCatching { ArCoreApk.getInstance()?.checkAvailability(context)?.isSupported }
        .getOrNull() == true

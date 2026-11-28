package com.vinionon.mario64.ar

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.vinionon.mario64.R
import com.vinionon.mario64.robot.RobotController
import com.vinionon.mario64.robot.buildRobotNode
import io.github.sceneview.ar.ARScene
import io.github.sceneview.ar.arcore.createAnchorOrNull
import io.github.sceneview.ar.arcore.isValid
import io.github.sceneview.ar.getDescription
import io.github.sceneview.ar.node.AnchorNode
import io.github.sceneview.ar.rememberARCameraNode
import io.github.sceneview.math.Position
import io.github.sceneview.node.Node
import io.github.sceneview.rememberCollisionSystem
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberNodes
import io.github.sceneview.rememberOnGestureListener
import io.github.sceneview.rememberView

/** Fluxo de instalação/verificação do ARCore depois da permissão de câmera. */
private sealed interface ArCorePhase {
    data object Ready : ArCorePhase
    data object Preparing : ArCorePhase
    data class Error(val message: String) : ArCorePhase
}

@Composable
fun ArScreen(onBack: () -> Unit, onOpenViewer: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity

    // Permissão de câmera: pedida apenas aqui, quando o usuário escolhe o modo AR.
    var hasCameraPermission by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    var phase by remember { mutableStateOf<ArCorePhase>(ArCorePhase.Preparing) }
    var userRequestedInstall by remember { mutableStateOf(true) }
    var attemptTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Quando a Activity volta ao primeiro plano (ex.: após instalar o ARCore pela Play),
    // tentamos de novo.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // Fluxo oficial do ARCore: requestInstall mostra o diálogo de instalação se necessário.
    LaunchedEffect(hasCameraPermission, resumeTick, attemptTick) {
        if (hasCameraPermission && activity != null && phase != ArCorePhase.Ready) {
            try {
                when (
                    ArCoreApk.getInstance()?.requestInstall(activity, userRequestedInstall)
                ) {
                    ArCoreApk.InstallStatus.INSTALLED -> phase = ArCorePhase.Ready
                    ArCoreApk.InstallStatus.INSTALL_REQUESTED -> {
                        userRequestedInstall = false
                        phase = ArCorePhase.Preparing
                    }
                    else ->
                        phase = ArCorePhase.Error(
                            context.getString(R.string.ar_error_generic)
                        )
                }
            } catch (_: UnavailableArcoreNotInstalledException) {
                phase = ArCorePhase.Error(
                    context.getString(R.string.ar_error_needs_install)
                )
            } catch (_: UnavailableDeviceNotCompatibleException) {
                phase = ArCorePhase.Error(
                    context.getString(R.string.ar_error_unsupported)
                )
            } catch (e: Exception) {
                phase = ArCorePhase.Error(
                    e.message ?: context.getString(R.string.ar_error_generic)
                )
            }
        }
    }

    when {
        !hasCameraPermission -> PermissionRationale(
            onRetry = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenViewer = onOpenViewer,
            onBack = onBack
        )
        phase is ArCorePhase.Ready -> ArSceneContent(
            onBack = onBack,
            onOpenViewer = onOpenViewer
        )
        phase is ArCorePhase.Error -> ErrorScreen(
            message = (phase as ArCorePhase.Error).message,
            onRetry = {
                userRequestedInstall = true
                attemptTick++
            },
            onOpenViewer = onOpenViewer,
            onBack = onBack
        )
        else -> PreparingScreen(
            onOpenViewer = onOpenViewer,
            onBack = onBack
        )
    }
}

@Composable
private fun PermissionRationale(
    onRetry: () -> Unit,
    onOpenViewer: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Filled.Videocam,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.ar_permission_title),
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.ar_permission_message),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRetry) { Text(stringResource(R.string.ar_permission_retry)) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onOpenViewer) {
            Text(stringResource(R.string.ar_use_3d))
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onBack) { Text(stringResource(R.string.ar_back)) }
    }
}

@Composable
private fun PreparingScreen(onOpenViewer: () -> Unit, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.ar_preparing),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        OutlinedButton(onClick = onOpenViewer) { Text(stringResource(R.string.ar_use_3d)) }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onBack) { Text(stringResource(R.string.ar_back)) }
    }
}

@Composable
private fun ErrorScreen(
    message: String,
    onRetry: () -> Unit,
    onOpenViewer: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRetry) { Text(stringResource(R.string.ar_error_retry)) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onOpenViewer) { Text(stringResource(R.string.ar_use_3d)) }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onBack) { Text(stringResource(R.string.ar_back)) }
    }
}

@Composable
private fun ArSceneContent(onBack: () -> Unit, onOpenViewer: () -> Unit) {
    val context = LocalContext.current
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val cameraNode = rememberARCameraNode(engine)
    val childNodes = rememberNodes()
    val view = rememberView(engine)
    val collisionSystem = rememberCollisionSystem(view)

    var planeRenderer by remember { mutableStateOf(true) }
    var trackingFailureReason by remember { mutableStateOf<TrackingFailureReason?>(null) }
    var frame by remember { mutableStateOf<Frame?>(null) }
    var robot by remember { mutableStateOf<RobotController?>(null) }
    var walking by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        ARScene(
            modifier = Modifier.fillMaxSize(),
            childNodes = childNodes,
            engine = engine,
            view = view,
            modelLoader = modelLoader,
            collisionSystem = collisionSystem,
            sessionConfiguration = { session, config ->
                config.depthMode =
                    if (session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                        Config.DepthMode.AUTOMATIC
                    } else {
                        Config.DepthMode.DISABLED
                    }
                config.instantPlacementMode = Config.InstantPlacementMode.DISABLED
                config.lightEstimationMode = Config.LightEstimationMode.ENVIRONMENTAL_HDR
            },
            cameraNode = cameraNode,
            planeRenderer = planeRenderer,
            onTrackingFailureChanged = { trackingFailureReason = it },
            onSessionUpdated = { _, updatedFrame ->
                frame = updatedFrame
                robot?.update()
            },
            onGestureListener = rememberOnGestureListener(
                onSingleTapConfirmed = { motionEvent, _ ->
                    if (robot == null) {
                        val hitResults = frame?.hitTest(motionEvent.x, motionEvent.y)
                        hitResults
                            ?.firstOrNull { it.isValid(depthPoint = false, point = false) }
                            ?.createAnchorOrNull()
                            ?.let { anchor ->
                                planeRenderer = false
                                robot = placeRobot(engine, modelLoader, childNodes, anchor)
                            }
                    }
                }
            )
        )

        TextButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp)
        ) { Text(stringResource(R.string.ar_exit), color = Color.White) }

        val statusText = trackingFailureReason?.let { it.getDescription(context) }
            ?: if (robot == null) {
                stringResource(R.string.ar_hint_scan)
            } else {
                stringResource(R.string.ar_hint_placed)
            }
        Text(
            text = statusText,
            color = Color.White,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = 16.dp, start = 72.dp, end = 72.dp)
        )

        if (robot == null) {
            Text(
                text = stringResource(R.string.ar_hint_tap),
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 48.dp)
            )
        } else {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = { walking = robot?.toggleWalk() == true }) {
                    Text(stringResource(if (walking) R.string.control_stop else R.string.control_walk))
                }
                Button(onClick = { robot?.jump() }) {
                    Text(stringResource(R.string.control_jump))
                }
                Button(onClick = { robot?.turn(90.0f) }) {
                    Text(stringResource(R.string.control_turn))
                }
                OutlinedButton(onClick = {
                    childNodes.clear()
                    robot = null
                    walking = false
                    planeRenderer = true
                }) { Text(stringResource(R.string.control_replace)) }
            }
        }
    }
}

/** Cria anchor + wrapper + modelo do robô e devolve o controlador de animação. */
private fun placeRobot(
    engine: com.google.android.filament.Engine,
    modelLoader: io.github.sceneview.loaders.ModelLoader,
    childNodes: MutableList<Node>,
    anchor: com.google.ar.core.Anchor
): RobotController {
    val anchorNode = AnchorNode(engine = engine, anchor = anchor)
    val robotRoot = buildRobotNode(engine, modelLoader)
    anchorNode.addChildNode(robotRoot)
    childNodes += anchorNode
    return RobotController(robotRoot)
}

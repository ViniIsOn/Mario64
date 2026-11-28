package com.vinionon.mario64.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vinionon.mario64.R
import com.vinionon.mario64.model.SelectedModel
import com.vinionon.mario64.robot.RobotController
import com.vinionon.mario64.robot.buildFloorNode
import com.vinionon.mario64.robot.buildRobotVisual
import com.vinionon.mario64.robot.detectRobotClips
import io.github.sceneview.Scene
import io.github.sceneview.math.Position
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMainLightNode
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.rememberModelLoader

/**
 * Prévia 3D sem câmera: serve para conferir o personagem (girar/ampliar) antes
 * de usá-lo no AR, e é o modo alternativo para aparelhos sem ARCore.
 */
@Composable
fun ViewerScreen(onBack: () -> Unit, onUseInAr: () -> Unit, selectedModel: SelectedModel) {
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val materialLoader = rememberMaterialLoader(engine)

    val visual = remember(selectedModel) {
        try {
            buildRobotVisual(engine, modelLoader, selectedModel)
        } catch (e: Exception) {
            // Modelo importado ilegível: volta ao robô padrão para não travar o app.
            buildRobotVisual(engine, modelLoader, SelectedModel.DEFAULT)
        }
    }
    val childNodes = remember(visual) {
        buildList {
            add(visual.root)
            add(buildFloorNode(engine, materialLoader))
        }.toMutableStateList()
    }
    DisposableEffect(visual) {
        onDispose {
            childNodes.forEach { runCatching { it.destroy() } }
            childNodes.clear()
        }
    }
    val robot = remember(visual) {
        RobotController(visual.root, visual.modelNode, detectRobotClips(visual.modelNode))
    }
    var walking by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Scene(
            modifier = Modifier.fillMaxSize(),
            engine = engine,
            modelLoader = modelLoader,
            cameraNode = rememberCameraNode(engine) {
                position = Position(x = 0.9f, y = 0.7f, z = 1.7f)
                lookAt(Position(x = 0.0f, y = 0.35f, z = 0.0f))
            },
            cameraManipulator = rememberCameraManipulator(
                orbitHomePosition = Position(x = 0.9f, y = 0.7f, z = 1.7f),
                targetPosition = Position(x = 0.0f, y = 0.35f, z = 0.0f)
            ),
            childNodes = childNodes,
            mainLightNode = rememberMainLightNode(engine) {
                intensity = 120_000.0f
            },
            onFrame = { robot.update() }
        )

        TextButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp)
        ) { Text(stringResource(R.string.ar_exit)) }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.ar_chip_3d),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .background(
                        Color(0xCC, 0x14, 0x53, 0x53),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        // Nome do personagem + informação de animações
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = selectedModel.displayName,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
            if (selectedModel.isImported && selectedModel.info != null) {
                val anims = selectedModel.info.animationNames
                Text(
                    text = if (anims.isEmpty()) {
                        stringResource(R.string.viewer_no_animations)
                    } else {
                        stringResource(R.string.viewer_animations, anims.take(4).joinToString(", "))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
            if (selectedModel.missingExternals.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.viewer_missing_textures),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFFD48A)
                )
            }
        }

        Text(
            text = stringResource(R.string.viewer_hint),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 44.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = { walking = robot.toggleWalk() }) {
                Text(
                    stringResource(
                        if (walking) R.string.control_stop else R.string.control_walk
                    )
                )
            }
            Button(onClick = { robot.jump() }) {
                Text(stringResource(R.string.control_jump))
            }
            Button(onClick = { robot.turn(90.0f) }) {
                Text(stringResource(R.string.control_turn))
            }
            Button(onClick = onUseInAr) {
                Text(stringResource(R.string.viewer_use_in_ar))
            }
            OutlinedButton(onClick = { robot.turn(-90.0f) }) {
                Text(stringResource(R.string.control_turn_left))
            }
        }
    }
}

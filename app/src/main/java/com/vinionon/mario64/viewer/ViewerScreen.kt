package com.vinionon.mario64.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vinionon.mario64.R
import com.vinionon.mario64.robot.RobotController
import com.vinionon.mario64.robot.buildFloorNode
import com.vinionon.mario64.robot.buildRobotNode
import io.github.sceneview.Scene
import io.github.sceneview.math.Position
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMainLightNode
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberNodes

/**
 * Modo 3D sem câmera: funciona em qualquer aparelho (inclusive os sem ARCore),
 * com os mesmos controles do modo AR.
 */
@Composable
fun ViewerScreen(onBack: () -> Unit) {
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val materialLoader = rememberMaterialLoader(engine)

    val childNodes = rememberNodes {
        add(buildRobotNode(engine, modelLoader))
        add(buildFloorNode(engine, materialLoader))
    }
    val robot = remember(childNodes) { RobotController(childNodes.first()) }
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

        Text(
            text = stringResource(R.string.viewer_title),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
        )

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
                Text(stringResource(if (walking) R.string.control_stop else R.string.control_walk))
            }
            Button(onClick = { robot.jump() }) { Text(stringResource(R.string.control_jump)) }
            Button(onClick = { robot.turn(90.0f) }) {
                Text(stringResource(R.string.control_turn))
            }
        }
    }
}

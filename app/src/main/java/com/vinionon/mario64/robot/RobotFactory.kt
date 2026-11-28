package com.vinionon.mario64.robot

import androidx.compose.ui.graphics.Color
import com.google.android.filament.Engine
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.loaders.ModelLoader
import io.github.sceneview.math.Position
import io.github.sceneview.math.Size
import io.github.sceneview.node.CubeNode
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node

/** GLB original (CC0) gerado por tools/make_robot_glb.py — nenhum asset da Nintendo. */
const val ROBOT_MODEL_FILE = "models/robot.glb"

/** Altura desejada do robô em metros (encaixa numa "caixa" dessa altura). */
const val ROBOT_SIZE_METERS = 0.35f

/**
 * Cria o robô em um nó wrapper: a origem do wrapper fica "nos pés" do modelo,
 * então position.y = 0 é o chão e a animação soma deslocamentos a partir daí.
 */
fun buildRobotNode(engine: Engine, modelLoader: ModelLoader): Node =
    Node(engine = engine).apply {
        addChildNode(
            ModelNode(
                modelInstance = modelLoader.createModelInstance(ROBOT_MODEL_FILE),
                scaleToUnits = ROBOT_SIZE_METERS,
                // Alinha a base do modelo (pés) na origem do wrapper.
                centerOrigin = Position(x = 0.0f, y = -1.0f, z = 0.0f)
            ).apply {
                // Permite arrastar/pinçar o robô diretamente.
                isEditable = true
            }
        )
    }

/** Chão quadriculado simples para o modo 3D (sem AR). */
fun buildFloorNode(engine: Engine, materialLoader: MaterialLoader): Node =
    CubeNode(
        engine = engine,
        size = Size(x = 8.0f, y = 0.04f, z = 8.0f),
        center = Position(x = 0.0f, y = -0.02f, z = 0.0f),
        materialInstance = materialLoader.createColorInstance(
            color = Color(0.14f, 0.46f, 0.30f)
        )
    )

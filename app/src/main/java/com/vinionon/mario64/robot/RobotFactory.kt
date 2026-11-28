package com.vinionon.mario64.robot

import androidx.compose.ui.graphics.Color
import com.google.android.filament.Engine
import com.google.android.filament.gltfio.Animator
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.loaders.ModelLoader
import io.github.sceneview.math.Position
import io.github.sceneview.math.Size
import io.github.sceneview.node.CubeNode
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node
import com.vinionon.mario64.model.SelectedModel
import com.vinionon.mario64.model.resolveResourceFile
import java.nio.ByteBuffer

/** GLB original (CC0) gerado por tools/make_robot_glb.py — nenhum asset da Nintendo. */
const val ROBOT_MODEL_FILE = "models/robot.glb"

/** Altura desejada do personagem padrão em metros. */
const val ROBOT_SIZE_METERS = 0.45f

/** Altura desejada do modelo importado em metros (ajustável por pinça). */
const val IMPORTED_SIZE_METERS = 0.5f

/** Índices das animações glTF encontradas no modelo importado (se houver). */
data class RobotClips(
    val idle: Int?,
    val walk: Int?,
    val jump: Int?
)

data class RobotVisual(
    val root: Node,
    val modelNode: ModelNode
)

/**
 * Cria o personagem em um nó wrapper: a origem do wrapper fica "nos pés" do modelo,
 * então position.y = 0 é o chão e a animação soma deslocamentos a partir daí.
 */
fun buildRobotVisual(
    engine: Engine,
    modelLoader: ModelLoader,
    selected: SelectedModel = SelectedModel.DEFAULT
): RobotVisual {
    val root = Node(engine = engine)
    val useImported = selected.isImported && selected.file != null && selected.dir != null
    val modelNode = if (useImported) {
        // Modelo importado: desliga o autoAnimate para o controlador escolher o clipe.
        // O resolutor lê texturas/.bin relativos à pasta do modelo e devolve null para
        // os que faltam (sem crash: o modelo aparece, a UI avisa sobre as texturas).
        ModelNode(
            modelInstance = modelLoader.createModelInstance(
                selected.file!!
            ) { resourceFileName ->
                resolveResourceFile(selected.dir!!, resourceFileName)?.let { f ->
                    ByteBuffer.wrap(f.readBytes())
                }
            },
            autoAnimate = false,
            scaleToUnits = IMPORTED_SIZE_METERS,
            centerOrigin = Position(x = 0.0f, y = -1.0f, z = 0.0f)
        ).apply { isEditable = true }
    } else {
        ModelNode(
            modelInstance = modelLoader.createModelInstance(ROBOT_MODEL_FILE),
            scaleToUnits = ROBOT_SIZE_METERS,
            centerOrigin = Position(x = 0.0f, y = -1.0f, z = 0.0f)
        ).apply { isEditable = true }
    }
    root.addChildNode(modelNode)
    return RobotVisual(root, modelNode)
}

/** Procura clipes glTF com nomes conhecidos (idle/walk/jump) no modelo. */
fun detectRobotClips(modelNode: ModelNode): RobotClips? {
    val animator = modelNode.animator
    val count = animator.animationCount
    if (count == 0) return null
    fun find(vararg keys: String): Int? = (0 until count).firstOrNull { i ->
        val name = (animator.getAnimationName(i) ?: "").lowercase()
        keys.any { name.contains(it) }
    }
    val idle = find("idle", "stand", "breath", "pose", "normal", "rest")
    val walk = find("walk", "run", "move", "step", "sprint")
    val jump = find("jump", "hop", "leap")
    if (idle == null && walk == null && jump == null) return null
    return RobotClips(idle, walk, jump)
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

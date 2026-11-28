package com.vinionon.mario64.robot

import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Movimento do personagem: anda/gira/pula no espaço do anchor/da cena.
 *
 * Se o modelo importado tiver clipes glTF reconhecidos ([RobotClips]), os botões
 * tocam os clipes reais; o robô padrão (sem animações no GLB) usa a animação
 * procedural (respiração/balanço/pulo em parábola).
 */
class RobotController(
    private val rootNode: Node,
    private val modelNode: ModelNode? = null,
    private val clips: RobotClips? = null
) {

    enum class Mode { IDLE, WALK, JUMP }

    private var mode = Mode.IDLE
    private var modeBeforeJump = Mode.IDLE

    private var currentClipIndex: Int? = null
    private var jumpDuration = PROCEDURAL_JUMP_SECONDS

    init {
        val jumpClip = clips?.jump
        if (jumpClip != null && modelNode != null) {
            runCatching {
                val d = modelNode.modelInstance.asset.animator?.getAnimationDuration(jumpClip)
                if (d != null && d > 0.05f) jumpDuration = d
            }
        }
    }

    /** Direção atual (graus em torno de Y). 0 graus = olhando para +Z. */
    private var headingDegrees = 0.0f
    private var targetHeadingDegrees = 0.0f

    private var jumpProgress = 0.0f
    private var phase = 0.0f
    private var x = 0.0f
    private var z = 0.0f
    private var lastNanos: Long? = null

    val isWalking: Boolean get() = mode == Mode.WALK
    val hasRealWalkClip: Boolean get() = clips?.walk != null && modelNode != null

    private fun playClip(index: Int?, loop: Boolean) {
        val node = modelNode ?: return
        val target = index ?: return
        if (currentClipIndex == target) return
        currentClipIndex?.let { runCatching { node.stopAnimation(it) } }
        runCatching { node.playAnimation(target, 1.0f, loop) }
        currentClipIndex = target
    }

    private fun stopClips() {
        currentClipIndex?.let { idx -> runCatching { modelNode?.stopAnimation(idx) } }
        currentClipIndex = null
    }

    /** Alterna caminhada; retorna true se ficou andando. */
    fun toggleWalk(): Boolean {
        mode = if (mode == Mode.WALK) Mode.IDLE else Mode.WALK
        return mode == Mode.WALK
    }

    fun jump() {
        if (mode != Mode.JUMP) {
            modeBeforeJump = mode
            jumpProgress = 0.0f
            mode = Mode.JUMP
        }
    }

    /** Gira suavemente (graus; positivos giram para a direita vista de cima). */
    fun turn(degrees: Float) {
        targetHeadingDegrees += degrees
    }

    /** Deve ser chamado uma vez por frame (onFrame / onSessionUpdated). */
    fun update() {
        val now = System.nanoTime()
        val last = lastNanos ?: now
        lastNanos = now
        val dt = ((now - last) / 1_000_000_000.0).coerceIn(0.0, 0.05).toFloat()
        phase += dt

        // Curva leve constante enquanto anda: o personagem não "foge" da área visível.
        if (mode == Mode.WALK) targetHeadingDegrees += 20.0f * dt

        // Aproximação suave até o rumo alvo (giro animado).
        val turnDelta = targetHeadingDegrees - headingDegrees
        val maxTurn = 240.0f * dt
        headingDegrees += turnDelta.coerceIn(-maxTurn, maxTurn)

        var y = 0.0f
        var roll = 0.0f
        when (mode) {
            Mode.IDLE -> {
                val idleClip = clips?.idle
                if (idleClip != null) {
                    playClip(idleClip, loop = true)
                } else {
                    y = 0.010f * sin(phase * 2.0f)
                }
            }
            Mode.WALK -> {
                val walkClip = clips?.walk
                if (walkClip != null) {
                    playClip(walkClip, loop = true)
                } else {
                    y = 0.022f * abs(sin(phase * 8.0f))
                    roll = 4.0f * sin(phase * 8.0f)
                }
                val headingRad = Math.toRadians(headingDegrees.toDouble()).toFloat()
                val speed = 0.30f // m/s
                x += speed * dt * sin(headingRad)
                z += speed * dt * cos(headingRad)
            }
            Mode.JUMP -> {
                val jumpClip = clips?.jump
                if (jumpClip != null) {
                    playClip(jumpClip, loop = false)
                } else {
                    y = JUMP_HEIGHT * 4.0f * jumpProgress * (1.0f - jumpProgress)
                }
                jumpProgress += dt / jumpDuration
                if (jumpProgress >= 1.0f) {
                    if (jumpClip != null) stopClips()
                    jumpProgress = 0.0f
                    mode = modeBeforeJump
                }
            }
        }

        rootNode.position = Position(x = x, y = y, z = z)
        rootNode.rotation = Rotation(x = 0.0f, y = headingDegrees, z = roll)
    }

    companion object {
        const val JUMP_HEIGHT = 0.20f // metros
        const val PROCEDURAL_JUMP_SECONDS = 0.8f
    }
}

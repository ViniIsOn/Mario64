package com.vinionon.mario64.robot

import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node
import kotlin.math.atan2
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.cos

/**
 * Controle do personagem por joystick virtual (relativo à câmera) + pulo.
 *
 * O personagem anda no PLANO DA ÂNCORA em que foi posicionado: o movimento é
 * horizontal e não sobe degraus nem acompanha pisos irregulares (isso não está
 * implementado — a altura só muda pelo ajuste manual e pelo pulo).
 *
 * Animações: se o modelo tiver clipes glTF reconhecidos (idle/walk/jump), eles são
 * tocados; troca de clipe é instantânea (a SceneView 2.3.0 não tem crossfade).
 * Sem clipes, usa a animação procedural (respiração/balanço + pulo em parábola,
 * que é deslocamento vertical provisório, não animação corporal).
 */
class RobotController(
    private val rootNode: Node,
    private val modelNode: ModelNode? = null,
    private val clips: RobotClips? = null
) {

    /** Entrada do joystick: -1..1 (forward = para cima no joystick). */
    private var inputForward = 0.0f
    private var inputStrafe = 0.0f

    /** Base da câmera no plano horizontal (vetores normalizados), atualizada por frame. */
    private var camForwardX = 0.0f
    private var camForwardZ = -1.0f
    private var camRightX = 1.0f
    private var camRightZ = 0.0f

    /** Ajuste manual de altura em metros (persiste ao mover/girar; aplicado sempre). */
    var heightOffsetMeters: Float = 0.0f
        set(value) {
            field = value.coerceIn(-1.0f, 1.0f)
        }

    private var mode = Mode.IDLE
    private var currentClipIndex: Int? = null
    private var jumpDuration = PROCEDURAL_JUMP_SECONDS
    private var jumpProgress = -1.0f // <0 = não está pulando

    /** Direção atual (graus em torno de Y). 0 graus = olhando para +Z. */
    private var headingDegrees = 0.0f
    private var targetHeadingDegrees = 0.0f

    private var phase = 0.0f
    private var x = 0.0f
    private var z = 0.0f
    private var lastNanos: Long? = null

    val isWalking: Boolean get() = mode == Mode.WALK
    val hasRealWalkClip: Boolean get() = clips?.walk != null && modelNode != null
    val hasRealJumpClip: Boolean get() = clips?.jump != null && modelNode != null
    val hasRealIdleClip: Boolean get() = clips?.idle != null && modelNode != null

    private enum class Mode { IDLE, WALK }

    init {
        val jumpClip = clips?.jump
        val node = modelNode
        if (jumpClip != null && node != null) {
            val d = runCatching { node.animator.getAnimationDuration(jumpClip) }.getOrNull()
            if (d != null && d > 0.05f) jumpDuration = d
        }
    }

    /** Chamado pelo joystick (valores -1..1; 0,0 = parado). */
    fun setJoystickInput(forward: Float, strafe: Float) {
        inputForward = forward.coerceIn(-1.0f, 1.0f)
        inputStrafe = strafe.coerceIn(-1.0f, 1.0f)
    }

    /** Atualiza a base da câmera (vetores horizontais normalizados) para o frame. */
    fun setCameraBasis(forwardX: Float, forwardZ: Float, rightX: Float, rightZ: Float) {
        camForwardX = forwardX
        camForwardZ = forwardZ
        camRightX = rightX
        camRightZ = rightZ
    }

    private fun playClip(index: Int, loop: Boolean) {
        val node = modelNode ?: return
        if (currentClipIndex == index) return
        currentClipIndex?.let { runCatching { node.stopAnimation(it) } }
        runCatching { node.playAnimation(index, 1.0f, loop) }
        currentClipIndex = index
    }

    private fun stopClips() {
        currentClipIndex?.let { idx -> runCatching { modelNode?.stopAnimation(idx) } }
        currentClipIndex = null
    }

    fun jump() {
        if (jumpProgress < 0.0f) {
            jumpProgress = 0.0f
        }
    }

    /** Deve ser chamado uma vez por frame (onFrame / onSessionUpdated). */
    fun update() {
        val now = System.nanoTime()
        val last = lastNanos ?: now
        lastNanos = now
        val dt = ((now - last) / 1_000_000_000.0).coerceIn(0.0, 0.05).toFloat()
        phase += dt

        val mag = kotlin.math.sqrt(inputForward * inputForward + inputStrafe * inputStrafe)
            .coerceAtMost(1.0f)
        val moving = mag > 0.08f

        var dirX = 0.0f
        var dirZ = 0.0f
        var dirLen = 0.0f
        if (moving) {
            // Direção no mundo = forward*entrada + right*entrada (só plano horizontal).
            dirX = camForwardX * inputForward + camRightX * inputStrafe
            dirZ = camForwardZ * inputForward + camRightZ * inputStrafe
            dirLen = kotlin.math.sqrt(dirX * dirX + dirZ * dirZ)
            if (dirLen > 0.0001f) {
                targetHeadingDegrees = Math.toDegrees(atan2(dirX.toDouble(), dirZ.toDouble()))
                    .toFloat()
            }
            mode = Mode.WALK
        } else {
            mode = Mode.IDLE
        }

        // Aproximação suave até o rumo alvo.
        val turnDelta = targetHeadingDegrees - headingDegrees
        val maxTurn = 300.0f * dt
        headingDegrees += turnDelta.coerceIn(-maxTurn, maxTurn)

        // Movimento proporcional à intensidade do joystick.
        if (moving && dirLen > 0.0001f) {
            val speed = MAX_SPEED * mag
            x += dirX / dirLen * speed * dt
            z += dirZ / dirLen * speed * dt
        }

        // Altura: ajuste manual + pulo (volta exatamente ao chão ajustado).
        var y = heightOffsetMeters
        var roll = 0.0f
        if (jumpProgress >= 0.0f) {
            val jumpClip = clips?.jump
            if (jumpClip != null) {
                playClip(jumpClip, loop = false)
            } else {
                val t = jumpProgress
                y += JUMP_HEIGHT * 4.0f * t * (1.0f - t)
            }
            jumpProgress += dt / jumpDuration
            if (jumpProgress >= 1.0f) {
                if (clips?.jump != null) stopClips()
                jumpProgress = -1.0f
            }
        }

        // Animação de pernas/corpo conforme estado.
        if (jumpProgress < 0.0f) {
            if (mode == Mode.WALK) {
                val walkClip = clips?.walk
                if (walkClip != null) {
                    playClip(walkClip, loop = true)
                } else {
                    y += 0.022f * abs(sin(phase * 8.0f))
                    roll = 4.0f * sin(phase * 8.0f)
                }
            } else {
                val idleClip = clips?.idle
                if (idleClip != null) {
                    playClip(idleClip, loop = true)
                } else {
                    y += 0.010f * sin(phase * 2.0f)
                }
            }
        }

        rootNode.position = Position(x = x, y = y, z = z)
        rootNode.rotation = Rotation(x = 0.0f, y = headingDegrees, z = roll)
    }

    companion object {
        const val JUMP_HEIGHT = 0.22f // metros
        const val PROCEDURAL_JUMP_SECONDS = 0.8f
        const val MAX_SPEED = 0.8f // m/s com joystick no máximo
    }
}

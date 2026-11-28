package com.vinionon.mario64.robot

import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.node.Node
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animação procedural do robô (o GLB não tem animações esqueléticas):
 * idle com "respiração", caminhada com balanço e pulo em parábola.
 *
 * O [RobotController] move o nó "raiz" do robô (wrapper) dentro do espaço do
 * anchor/da cena; o modelo em si fica intocado (gestos de editar continuam
 * funcionando sobre o [io.github.sceneview.node.ModelNode] filho).
 */
class RobotController(private val rootNode: Node) {

    enum class Mode { IDLE, WALK, JUMP }

    private var mode = Mode.IDLE
    private var modeBeforeJump = Mode.IDLE

    /** Direção atual (graus em torno de Y). 0 graus = robô olhando para +Z. */
    private var headingDegrees = 0.0f
    private var targetHeadingDegrees = 0.0f

    private var jumpProgress = 0.0f
    private var phase = 0.0f
    private var x = 0.0f
    private var z = 0.0f
    private var lastNanos: Long? = null

    val isWalking: Boolean get() = mode == Mode.WALK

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

    /** Gira suavemente (graus; valores positivos giram para a direita vista de cima). */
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

        // Curva leve constante enquanto anda: o robô não "foge" da área visível.
        if (mode == Mode.WALK) targetHeadingDegrees += 20.0f * dt

        // Aproximação suave até o rumo alvo (giro animado).
        val turnDelta = targetHeadingDegrees - headingDegrees
        val maxTurn = 240.0f * dt
        headingDegrees += turnDelta.coerceIn(-maxTurn, maxTurn)

        var y = 0.0f
        var roll = 0.0f
        when (mode) {
            Mode.IDLE -> {
                y = 0.010f * sin(phase * 2.0f)
            }
            Mode.WALK -> {
                val headingRad = Math.toRadians(headingDegrees.toDouble()).toFloat()
                val speed = 0.30f // m/s
                x += speed * dt * sin(headingRad)
                z += speed * dt * cos(headingRad)
                y = 0.022f * abs(sin(phase * 8.0f))
                roll = 4.0f * sin(phase * 8.0f)
            }
            Mode.JUMP -> {
                jumpProgress += dt / 0.8f
                if (jumpProgress >= 1.0f) {
                    mode = modeBeforeJump
                    jumpProgress = 0.0f
                } else {
                    val t = jumpProgress
                    // Parábola com pico em t = 0.5.
                    y = JUMP_HEIGHT * 4.0f * t * (1.0f - t)
                }
            }
        }

        rootNode.position = Position(x = x, y = y, z = z)
        rootNode.rotation = Rotation(x = 0.0f, y = headingDegrees, z = roll)
    }

    companion object {
        const val JUMP_HEIGHT = 0.20f // metros
    }
}

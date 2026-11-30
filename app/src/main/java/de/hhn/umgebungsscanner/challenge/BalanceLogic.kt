package de.hhn.umgebungsscanner.challenge

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.math.hypot

/** Zustände der Balance-Challenge. */
sealed interface BalanceState {
    data object Playing : BalanceState
    data class Won(val seconds: Float) : BalanceState
    data object NoSensor : BalanceState
}

/** Momentaufnahme des Spiels. Positionen in dp relativ zur Mitte der Spielfläche. */
data class BalanceSnapshot(
    val x: Float = 0f,
    val y: Float = 0f,
    val inside: Boolean = false,
    val holdTime: Float = 0f,
    val elapsed: Float = 0f,
    val won: Boolean = false,
)

/**
 * Spiellogik der Balance-Challenge, ohne Android-Abhängigkeiten (deshalb per Unit-Test prüfbar).
 *
 * Kette: Gyroskop (ω in rad/s) -> Geschwindigkeit (v += ω · k) -> Wind (v += Zufall)
 *        -> Position (p += v) -> Im Kreis? -> Timer läuft.
 *
 * Achtung: Das Gyroskop misst Drehgeschwindigkeit, nicht Neigung.
 */
class BalanceLogic(
    private val config: ChallengeConfig,
    private val random: Random = Random.Default,
    /** k: Empfindlichkeit. Gern anpassen, bis es sich gut anfühlt. */
    private val sensitivity: Float = 420f,
) {
    private val wind = WindSettings.forLevel(config.windLevel)

    /** Radius der Spielfläche in dp. Wird von der UI gesetzt, sobald die Größe bekannt ist. */
    var arenaRadiusDp: Float = 160f
    var ballRadiusDp: Float = 22f

    private var x = 0f
    private var y = 0f
    private var vx = 0f
    private var vy = 0f
    private var holdTime = 0f
    private var elapsed = 0f
    private var won = false
    private var windTimer = 0f

    init {
        reset()
    }

    /** Startet eine neue Runde. Der Punkt beginnt außerhalb des Ziels, damit man ihn hinsteuern muss. */
    fun reset() {
        val angle = random.nextFloat() * 2f * PI.toFloat()
        val startDistance = (config.targetRadiusDp + arenaRadiusDp) / 2f
        x = cos(angle) * startDistance
        y = sin(angle) * startDistance
        vx = 0f
        vy = 0f
        holdTime = 0f
        elapsed = 0f
        won = false
        windTimer = nextWindInterval()
    }

    /**
     * Neue Messung des Gyroskops.
     *
     * @param omegaX Drehgeschwindigkeit um die x-Achse in rad/s (Kippen nach vorne/hinten)
     * @param omegaY Drehgeschwindigkeit um die y-Achse in rad/s (Kippen nach links/rechts)
     * @param dt Zeit seit der letzten Messung in Sekunden (aus SensorEvent.timestamp)
     */
    fun onRotation(omegaX: Float, omegaY: Float, dt: Float) {
        vx += omegaY * sensitivity * dt
        vy += omegaX * sensitivity * dt
    }

    /**
     * Ein Simulationsschritt, wird einmal pro Frame aufgerufen.
     *
     * @param dtSeconds Zeit seit dem letzten Frame in Sekunden
     */
    fun step(dtSeconds: Float): BalanceSnapshot {
        if (won) return snapshot()
        elapsed += dtSeconds

        windTimer -= dtSeconds
        if (windTimer <= 0f) {
            val angle = random.nextFloat() * 2f * PI.toFloat()
            vx += cos(angle) * wind.impulseDpPerSecond
            vy += sin(angle) * wind.impulseDpPerSecond
            windTimer = nextWindInterval()
        }

        vx *= 0.98f
        vy *= 0.98f

        x += vx * dtSeconds
        y += vy * dtSeconds

        val maxDistance = arenaRadiusDp - ballRadiusDp
        val distance = hypot(x, y)
        if (distance > maxDistance) {
            x = x / distance * maxDistance
            y = y / distance * maxDistance
            vx = 0f
            vy = 0f
        }

        holdTime = if (isInside()) holdTime + dtSeconds else 0f
        if (holdTime >= config.holdSeconds) won = true

        return snapshot()
    }

    private fun isInside(): Boolean = hypot(x, y) < config.targetRadiusDp

    private fun nextWindInterval(): Float =
        wind.minIntervalSeconds + random.nextFloat() * (wind.maxIntervalSeconds - wind.minIntervalSeconds)

    fun snapshot() = BalanceSnapshot(
        x = x,
        y = y,
        inside = isInside(),
        holdTime = holdTime,
        elapsed = elapsed,
        won = won,
    )
}

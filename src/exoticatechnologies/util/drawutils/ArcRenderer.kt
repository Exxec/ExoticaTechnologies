package exoticatechnologies.util.drawutils

import com.fs.starfarer.api.combat.ShipAPI
import org.lazywizard.lazylib.opengl.DrawUtils
import org.lwjgl.opengl.GL11.*
import org.lwjgl.opengl.GL15.GL_ARRAY_BUFFER
import org.lwjgl.opengl.GL15.glBindBuffer
import java.awt.Color
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws the outline of a cone in front of a [ship], with pulses traveling from its inner arc to its outer arc.
 * Based on the renderer from issue #41.
 *
 * [advance] moves the pulses and [render] only draws, so the animation stops when the caller stops advancing it.
 *
 * @param ship the ship the cone is attached to; it follows the ship's location and facing
 * @param arcAngle the whole width of the cone, in degrees
 * @param innerRadius where the cone starts, measured from the ship's center
 * @param outerRadius where the cone ends, measured from the ship's center
 * @param color the color of the lines. Its alpha is used as the full brightness
 * @param pulseSpeed how fast the pulses travel, in units per second
 * @param pulseInterval how many seconds pass between two pulses
 */
class ArcRenderer(
        private val ship: ShipAPI,
        private val arcAngle: Float,
        private val innerRadius: Float,
        private val outerRadius: Float,
        private val color: Color,
        private val pulseSpeed: Float = (outerRadius - innerRadius),
        private val pulseInterval: Float = 0.25f
) {
    // Distance of each pulse from the ship's center
    private var pulses: List<Float> = listOf()
    private var timeSinceLastPulse = 0f

    /**
     * Moves the pulses outwards, drops those that reached the outer arc and starts new ones.
     *
     * @param amount seconds passed since the last call
     */
    fun advance(amount: Float) {
        pulses = pulses
                .map { radius -> radius + pulseSpeed * amount }
                .filter { radius -> radius < outerRadius }

        timeSinceLastPulse += amount
        if (timeSinceLastPulse >= pulseInterval) {
            timeSinceLastPulse = 0f
            pulses = pulses + innerRadius
        }
    }

    /**
     * Draws the cone and its pulses. Has to be called with OpenGL in world coordinates, and changes OpenGL attributes
     * without restoring them.
     *
     * @param alphaMult what to multiply the alpha of everything drawn with
     */
    fun render(alphaMult: Float) {
        val startAngle = ship.facing - arcAngle / 2f

        glDisable(GL_TEXTURE_2D)
        glEnable(GL_BLEND)
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
        glEnable(GL_LINE_SMOOTH)
        glHint(GL_LINE_SMOOTH_HINT, GL_NICEST)
        // DrawUtils reads its vertices from memory, which a still bound buffer would break
        glBindBuffer(GL_ARRAY_BUFFER, 0)

        setColor(alphaMult)
        glLineWidth(THIN_LINE)
        drawSides(startAngle)

        glLineWidth(THICK_LINE)
        drawArc(outerRadius, startAngle)
        drawArc(innerRadius, startAngle)

        glLineWidth(THIN_LINE)
        for (radius in pulses) {
            // Pulses fade out on their way
            setColor(alphaMult * (1f - (radius - innerRadius) / (outerRadius - innerRadius)))
            drawArc(radius, startAngle)
        }
    }

    /**
     * Draws the two straight lines which connect the inner and the outer arc.
     *
     * @param startAngle the angle of the first line, in degrees
     */
    private fun drawSides(startAngle: Float) {
        glBegin(GL_LINES)
        for (angle in listOf(startAngle, startAngle + arcAngle)) {
            val radians = Math.toRadians(angle.toDouble())
            val x = cos(radians).toFloat()
            val y = sin(radians).toFloat()
            glVertex2f(ship.location.x + innerRadius * x, ship.location.y + innerRadius * y)
            glVertex2f(ship.location.x + outerRadius * x, ship.location.y + outerRadius * y)
        }
        glEnd()
    }

    /**
     * Draws one arc as wide as the cone.
     *
     * @param radius the arc's distance from the ship's center
     * @param startAngle where the arc starts, in degrees
     */
    private fun drawArc(radius: Float, startAngle: Float) {
        DrawUtils.drawArc(ship.location.x, ship.location.y, radius, startAngle, arcAngle, ARC_SEGMENTS, false)
    }

    /**
     * Sets [color] as the drawing color.
     *
     * @param alphaMult what to multiply the color's alpha with
     */
    private fun setColor(alphaMult: Float) {
        glColor4f(color.red / 255f, color.green / 255f, color.blue / 255f, color.alpha / 255f * alphaMult)
    }

    companion object {
        private const val THIN_LINE = 2f
        private const val THICK_LINE = 4f
        private const val ARC_SEGMENTS = 60
    }
}

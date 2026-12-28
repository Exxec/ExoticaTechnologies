package exoticatechnologies.combat

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.combat.ShipAPI
import exoticatechnologies.modifications.exotics.RenderExotic
import org.lwjgl.opengl.GL11.GL_ALL_ATTRIB_BITS
import org.lwjgl.opengl.GL11.glPopAttrib
import org.lwjgl.opengl.GL11.glPushAttrib

/**
 * Keeps track of which [RenderExotic]s should be drawn for which ships, and draws them when told so by the
 * [ExoticaEveryFramePlugin].
 *
 * [RenderExotic] registers and unregisters itself, so new render exotics don't need to touch this class.
 */
object RenderExoticDispatcher {

    /**
     * One [exotic] on one [ship]. Exotics are shared between ships, so the exotic alone would not be enough: the first
     * ship to leave combat would stop the rendering for everyone else.
     */
    private data class Registration(val exotic: RenderExotic, val ship: ShipAPI)

    private val registrations: MutableSet<Registration> = linkedSetOf()

    /**
     * Starts calling [RenderExotic.render] of the [exotic] for the [ship]. Registering twice changes nothing.
     *
     * @param exotic the exotic to draw
     * @param ship the ship to draw it for
     */
    fun register(exotic: RenderExotic, ship: ShipAPI) {
        registrations.add(Registration(exotic, ship))
    }

    /**
     * Stops calling [RenderExotic.render] of the [exotic] for the [ship]. Does nothing if it wasn't registered.
     *
     * @param exotic the exotic to stop drawing
     * @param ship the ship to stop drawing it for
     */
    fun unregister(exotic: RenderExotic, ship: ShipAPI) {
        registrations.remove(Registration(exotic, ship))
    }

    /**
     * Forgets every registration. Needed at the start of each combat, since this object outlives the combat and would
     * otherwise keep the previous combat's ships in memory.
     */
    fun clear() {
        registrations.clear()
    }

    /**
     * Calls [RenderExotic.render] for every registered exotic whose ship is still in play.
     *
     * @param alphaMult the viewport's alpha, handed over to the exotics
     */
    fun dispatchToAll(alphaMult: Float) {
        val engine = Global.getCombatEngine() ?: return

        for ((exotic, ship) in registrations.toList()) {
            // The plugin notices removed ships only when the number of ships changes, so a ship can linger for a while
            if (!ship.isAlive || !engine.isEntityInPlay(ship)) continue

            // One exotic's leftover color, line width or blending must not leak into the next one, nor into the game
            glPushAttrib(GL_ALL_ATTRIB_BITS)
            try {
                exotic.render(ship, alphaMult)
            } finally {
                glPopAttrib()
            }
        }
    }
}

package exoticatechnologies.modifications.exotics.impl.haywire

import com.fs.starfarer.api.combat.GuidedMissileAI
import com.fs.starfarer.api.combat.MissileAPI
import com.fs.starfarer.api.combat.ShipAPI
import org.lazywizard.lazylib.MathUtils
import org.lazywizard.lazylib.VectorUtils
import org.lwjgl.util.vector.Vector2f

/**
 * What the [HaywireEffect]s share: giving a missile another owner and another target.
 */
object MissileGuidance {

    /**
     * Makes the [missile] fight for the [ship], with fresh fuel. It still flies the way it did: use [sendTo] for that.
     *
     * @param missile the missile
     * @param ship its new source
     */
    fun changeSides(missile: MissileAPI, ship: ShipAPI) {
        missile.owner = ship.owner
        missile.setSource(ship)
        refuel(missile)
    }

    /**
     * Lets the [missile] fly its full time and range again, counted from where it is now. Without this most missiles
     * would burn out before getting back to where they came from.
     *
     * @param missile the missile
     */
    fun refuel(missile: MissileAPI) {
        missile.flightTime = 0f
        // A copy, because the missile moves its own vector and would never get any further from its start
        missile.start = Vector2f(missile.location)
    }

    /**
     * Sends the [missile] at the [target]. Unguided ones (torpedoes, rockets) have no target to change, so they are
     * pointed at it; if those just flew on they would pass through their new source and hit whoever is behind it.
     *
     * @param missile the missile
     * @param target the ship to go for. Without one a guided missile looks for its own and an unguided one burns out
     * @param speed how fast an unguided missile flies off; a guided one speeds up by itself
     */
    fun sendTo(missile: MissileAPI, target: ShipAPI?, speed: Float = missile.velocity.length()) {
        // Only guided missiles have a target to change; the AI of the others is no GuidedMissileAI
        val guidance = missile.ai as? GuidedMissileAI
        if (guidance != null) {
            guidance.target = target
        } else if (target != null) {
            val angle = VectorUtils.getAngle(missile.location, target.location)
            missile.facing = angle
            missile.velocity.set(MathUtils.getPointOnCircumference(Vector2f(), speed, angle))
        } else {
            missile.flameOut()
        }
    }
}

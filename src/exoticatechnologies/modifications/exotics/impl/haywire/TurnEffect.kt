package exoticatechnologies.modifications.exotics.impl.haywire

import com.fs.starfarer.api.combat.MissileAPI
import com.fs.starfarer.api.combat.ShipAPI
import org.lazywizard.lazylib.combat.AIUtils

/**
 * Turns the missile on the ship that fired it, or on the nearest enemy if that ship is gone.
 *
 * With multipliers above 1 it comes back faster and hits harder. Warheads that split off later are missiles of their
 * own and don't get either.
 *
 * @property speedMult what to multiply the missile's top speed, acceleration and turning with
 * @property damageMult what to multiply its damage with
 */
class TurnEffect(private val speedMult: Float, private val damageMult: Float) : HaywireEffect {

    override fun apply(ship: ShipAPI, missile: MissileAPI) {
        val shooter: ShipAPI? = missile.source
        val target: ShipAPI? = if (shooter != null && shooter.isAlive && shooter.owner != ship.owner) {
            shooter
        } else {
            AIUtils.getNearestEnemy(missile)
        }

        MissileGuidance.changeSides(missile, ship)
        if (speedMult != 1f) speedUp(missile)
        if (damageMult != 1f) missile.damage.modifier.modifyMult(MODIFIER_ID, damageMult)
        MissileGuidance.sendTo(missile, target, missile.velocity.length() * speedMult)
    }

    /**
     * Makes the [missile] faster. Its turning goes up as well, because a faster missile which turns as slowly as before
     * circles around its target.
     *
     * @param missile the missile
     */
    private fun speedUp(missile: MissileAPI) {
        val engine = missile.engineStats
        listOf(engine.maxSpeed, engine.acceleration, engine.maxTurnRate, engine.turnAcceleration)
                .forEach { stat -> stat.modifyMult(MODIFIER_ID, speedMult) }
        // The missile keeps its own copy of this one
        missile.updateMaxSpeed()
    }

    private companion object {
        private const val MODIFIER_ID = "et_haywire_turned"
    }
}

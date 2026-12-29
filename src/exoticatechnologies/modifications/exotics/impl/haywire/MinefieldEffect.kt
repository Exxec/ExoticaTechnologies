package exoticatechnologies.modifications.exotics.impl.haywire

import com.fs.starfarer.api.combat.MissileAIPlugin
import com.fs.starfarer.api.combat.MissileAPI
import com.fs.starfarer.api.combat.ShipAPI
import org.lazywizard.lazylib.combat.AIUtils
import kotlin.math.max

/**
 * Makes the missile change sides and wait where it is, like a mine: it still hits an enemy that runs into it. After a
 * while it goes for the nearest enemy, which may be somebody else than who fired it.
 *
 * @property sleepDuration how long it waits, in seconds
 */
class MinefieldEffect(private val sleepDuration: Float) : HaywireEffect {

    override fun apply(ship: ShipAPI, missile: MissileAPI) {
        MissileGuidance.changeSides(missile, ship)

        val ownAI: MissileAIPlugin? = missile.missileAI
        if (ownAI == null) {
            // Nothing could wake it up again
            missile.flameOut()
            return
        }
        missile.addTag(HaywireEffect.CONFUSED_TAG)
        missile.missileAI = SleepingMissileAI(missile, ownAI, sleepDuration)
    }

    /**
     * Holds the [missile] still for a while and then gives it back to its own AI.
     *
     * All of this is in the missile's AI and not in the ship's subsystem, so that it also wakes up when the ship is gone.
     *
     * @property missile the missile to hold
     * @property ownAI the missile's own AI, from before it was caught
     * @property sleepDuration how long to hold it, in seconds
     */
    class SleepingMissileAI(
            private val missile: MissileAPI,
            private val ownAI: MissileAIPlugin,
            private val sleepDuration: Float
    ) : MissileAIPlugin {
        private val speedBefore = missile.velocity.length()
        private var elapsed = 0f

        override fun advance(amount: Float) {
            elapsed += amount
            if (elapsed >= sleepDuration) {
                wakeUp()
            } else {
                missile.angularVelocity = 0f
                missile.velocity.scale(max(0f, 1f - BRAKING * amount))
                // Waiting costs no fuel
                missile.flightTime = 0f
            }
        }

        /**
         * Sends the missile at the nearest enemy.
         */
        private fun wakeUp() {
            missile.missileAI = ownAI
            missile.removeTag(HaywireEffect.CONFUSED_TAG)
            MissileGuidance.refuel(missile)
            MissileGuidance.sendTo(missile, AIUtils.getNearestEnemy(missile), speedBefore)
        }
    }

    private companion object {
        // The part of its speed the missile loses per second; it stands still after about one
        private const val BRAKING = 4f
    }
}

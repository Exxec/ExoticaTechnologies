package exoticatechnologies.modifications.exotics.impl.haywire

import com.fs.starfarer.api.combat.MissileAIPlugin
import com.fs.starfarer.api.combat.MissileAPI
import com.fs.starfarer.api.combat.ShipAPI
import com.fs.starfarer.api.combat.ShipCommand
import com.fs.starfarer.api.util.IntervalUtil
import org.lazywizard.lazylib.MathUtils
import org.lazywizard.lazylib.VectorUtils

/**
 * Makes the missile lose its target and wander around until it burns out. It doesn't change sides, so it can still hit
 * one of ours that gets in its way.
 */
class ScrambleEffect : HaywireEffect {

    override fun apply(ship: ShipAPI, missile: MissileAPI) {
        missile.addTag(HaywireEffect.CONFUSED_TAG)
        missile.missileAI = WanderingMissileAI(missile)
    }

    /**
     * Flies the [missile] in one random direction after another.
     *
     * It turns the missile itself instead of giving it turn commands, because unguided missiles can't turn.
     *
     * @property missile the missile to fly
     */
    class WanderingMissileAI(private val missile: MissileAPI) : MissileAIPlugin {
        private val newHeadingInterval = IntervalUtil(0.6f, 1.4f)
        private var heading = pickHeading()

        override fun advance(amount: Float) {
            newHeadingInterval.advance(amount)
            if (newHeadingInterval.intervalElapsed()) heading = pickHeading()

            val maxTurn = TURN_RATE * amount
            val turn = MathUtils.getShortestRotation(missile.facing, heading).coerceIn(-maxTurn, maxTurn)
            missile.angularVelocity = 0f
            missile.facing = MathUtils.clampAngle(missile.facing + turn)
            VectorUtils.rotate(missile.velocity, turn)
            missile.giveCommand(ShipCommand.ACCELERATE)
        }

        /**
         * Picks where to fly next. Always well off the current course, so the first one already leads away from the ship
         * the missile was fired at.
         *
         * @return the new heading in degrees
         */
        private fun pickHeading(): Float {
            val side = if (Math.random() < 0.5) { 1f } else { -1f }
            return missile.facing + side * MathUtils.getRandomNumberInRange(MIN_OFF_COURSE, MAX_OFF_COURSE)
        }
    }

    private companion object {
        // Degrees per second; quick enough to miss a ship that is a second of flight away
        private const val TURN_RATE = 150f

        private const val MIN_OFF_COURSE = 80f
        private const val MAX_OFF_COURSE = 170f
    }
}

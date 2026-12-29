package exoticatechnologies.modifications.exotics.impl.haywire

import com.fs.starfarer.api.combat.MissileAPI
import com.fs.starfarer.api.combat.ShipAPI
import exoticatechnologies.modifications.exotics.impl.MissileHaywireSystem
import org.json.JSONObject

/**
 * What [MissileHaywireSystem] does to a missile it caught. This is the part that differs between its marks: finding the
 * missiles, the chance, the limit, the cooldown and the drawing are the same for all of them.
 *
 * An effect belongs to the exotic and is shared by every ship that has it installed, so it must not keep anything about
 * a ship or a missile in a field.
 *
 * @see Type
 */
interface HaywireEffect {

    /**
     * Does its thing to the [missile]. Called once for each missile the system caught.
     *
     * @param ship the ship with the system
     * @param missile the caught missile, still an enemy one
     */
    fun apply(ship: ShipAPI, missile: MissileAPI)

    /**
     * Whether the AI should count this [missile] when it decides to activate the system. Doesn't stop the missile from
     * being caught once the system is active.
     *
     * @param ship the ship with the system
     * @param missile an enemy missile in the cone
     * @return false if catching it could do the ship more harm than good
     */
    fun isWorthCatching(ship: ShipAPI, missile: MissileAPI): Boolean = true

    /**
     * The effects which can be chosen with the "effect" setting in exotics.json.
     */
    enum class Type {
        /** The missile changes sides and goes back to whoever fired it. Settings: "speedMult" and "damageMult". */
        TURN {
            override fun create(settings: JSONObject) = TurnEffect(
                    speedMult = settings.optDouble("speedMult", 1.0).toFloat(),
                    damageMult = settings.optDouble("damageMult", 1.0).toFloat()
            )
        },

        /** The missile loses its target and wanders off. */
        SCRAMBLE {
            override fun create(settings: JSONObject) = ScrambleEffect()
        },

        /** The missile changes sides, waits where it is and then goes for the nearest enemy. Setting: "sleepDuration". */
        MINEFIELD {
            override fun create(settings: JSONObject) = MinefieldEffect(
                    sleepDuration = settings.optDouble("sleepDuration", 4.0).toFloat()
            )
        },

        /** The missile explodes on the spot. Setting: "blastDamageMult". */
        DETONATE {
            override fun create(settings: JSONObject) = DetonateEffect(
                    blastDamageMult = settings.optDouble("blastDamageMult", 0.5).toFloat()
            )
        };

        /**
         * Makes the effect for one exotic.
         *
         * @param settings the exotic's entry in exotics.json
         * @return the effect
         */
        abstract fun create(settings: JSONObject): HaywireEffect
    }

    companion object {
        /**
         * On missiles which have one of our own AIs at the moment. They are left alone: a second effect would work on
         * that AI instead of on the missile's own one.
         */
        const val CONFUSED_TAG = "et_haywire_confused"
    }
}

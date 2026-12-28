package exoticatechnologies.modifications.exotics.impl

import com.fs.starfarer.api.campaign.CampaignFleetAPI
import com.fs.starfarer.api.campaign.econ.MarketAPI
import com.fs.starfarer.api.combat.GuidedMissileAI
import com.fs.starfarer.api.combat.MissileAPI
import com.fs.starfarer.api.combat.ShipAPI
import com.fs.starfarer.api.fleet.FleetMemberAPI
import com.fs.starfarer.api.ui.TooltipMakerAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import com.fs.starfarer.api.util.IntervalUtil
import exoticatechnologies.modifications.ShipModifications
import exoticatechnologies.modifications.exotics.ExoticData
import exoticatechnologies.modifications.exotics.RenderExotic
import exoticatechnologies.util.StringUtils
import exoticatechnologies.util.Utilities
import exoticatechnologies.util.drawutils.ArcRenderer
import org.json.JSONObject
import org.lazywizard.lazylib.MathUtils
import org.lazywizard.lazylib.VectorUtils
import org.lazywizard.lazylib.combat.AIUtils
import org.lwjgl.util.vector.Vector2f
import org.magiclib.subsystems.MagicSubsystem
import org.magiclib.subsystems.MagicSubsystemsManager
import java.awt.Color
import kotlin.math.abs

/**
 * Turns enemy missiles in a cone in front of the ship against their former owners (issue #41).
 *
 * Which of the [HaywireCone]s is used comes from the optional "cone" setting in exotics.json, so the wide and the narrow
 * variant only need their own entry there (plus their texts and icon). The item each one costs is the optional "item"
 * setting. Give them all the same "tag": MagicLib keeps one subsystem of a class per ship, so two variants can't be used
 * together.
 */
class MissileHaywireSystem(key: String, settings: JSONObject) : RenderExotic(key, settings) {
    private val cone: HaywireCone = HaywireCone.valueOf(settings.optString("cone", HaywireCone.NORMAL.name))

    private val item: String = settings.optString("item", ITEM)

    override var color: Color = Color(120, 230, 255)

    override fun canAfford(fleet: CampaignFleetAPI, market: MarketAPI?): Boolean {
        return Utilities.hasItem(fleet.cargo, item)
    }

    override fun removeItemsFromFleet(fleet: CampaignFleetAPI, member: FleetMemberAPI, market: MarketAPI?): Boolean {
        Utilities.takeItemQuantity(fleet.cargo, item, 1f)
        return true
    }

    override fun shouldAffectModule(ship: ShipAPI?, module: ShipAPI?) = false

    override fun modifyToolTip(
            tooltip: TooltipMakerAPI,
            title: UIComponentAPI,
            member: FleetMemberAPI,
            mods: ShipModifications,
            exoticData: ExoticData,
            expand: Boolean
    ) {
        if (expand) {
            StringUtils.getTranslation(key, "longDescription")
                    .formatFloat("arc", cone.arcAngle)
                    .formatFloat("range", cone.range)
                    .formatFloat("chance", getHaywireChance(member, mods, exoticData) * 100f)
                    .formatFloat("duration", ACTIVE_DURATION)
                    .formatFloat("cooldown_time", getCooldown(member, mods, exoticData))
                    .addToTooltip(tooltip, title)
        }
    }

    override fun applyToShip(
            id: String,
            member: FleetMemberAPI,
            ship: ShipAPI,
            mods: ShipModifications,
            exoticData: ExoticData
    ) {
        super.applyToShip(id, member, ship, mods, exoticData)

        val subsystem = HaywireSubsystem(
                ship = ship,
                chance = getHaywireChance(member, mods, exoticData),
                cooldown = getCooldown(member, mods, exoticData)
        )
        // This exotic is shared by all ships, so render() gets the ship's own subsystem back from the ship
        ship.setCustomData(SUBSYSTEM_KEY, subsystem)
        MagicSubsystemsManager.addSubsystemToShip(ship, subsystem)
    }

    override fun render(ship: ShipAPI, alphaMult: Float) {
        // Not there for child modules, which can be registered but never get the subsystem
        val subsystem = ship.customData[SUBSYSTEM_KEY] as? HaywireSubsystem
        subsystem?.render(alphaMult)
    }

    /**
     * The chance for each missile to be turned, scaled with the positive multiplier.
     *
     * @return the chance from 0 to 1
     */
    private fun getHaywireChance(member: FleetMemberAPI, mods: ShipModifications, exoticData: ExoticData): Float {
        return (HAYWIRE_CHANCE * getPositiveMult(member, mods, exoticData)).coerceIn(0f, 1f)
    }

    /**
     * The cooldown, scaled with the negative multiplier.
     *
     * @return the cooldown in seconds
     */
    private fun getCooldown(member: FleetMemberAPI, mods: ShipModifications, exoticData: ExoticData): Float {
        return COOLDOWN_DURATION * getNegativeMult(member, mods, exoticData)
    }

    /**
     * The cone variants from issue #41: the wider the cone, the shorter it is.
     *
     * @property arcAngle the whole width in degrees
     * @property range how far from the ship's collision radius it reaches
     */
    enum class HaywireCone(val arcAngle: Float, val range: Float) {
        WIDE(180f, 700f), NORMAL(60f, 1200f), NARROW(30f, 1800f)
    }

    /**
     * The activated part, one per ship.
     *
     * @param chance the chance for each missile to be turned, from 0 to 1
     * @param cooldown the cooldown in seconds
     */
    inner class HaywireSubsystem(
            ship: ShipAPI,
            private val chance: Float,
            private val cooldown: Float
    ) : MagicSubsystem(ship) {
        private val aiInterval = IntervalUtil(0.25f, 0.35f)
        private var renderer = createRenderer()

        // Each missile gets one roll per activation. Rolling every frame would turn all of them no matter the chance
        private val alreadyRolled: MutableSet<MissileAPI> = mutableSetOf()

        override fun getBaseActiveDuration() = ACTIVE_DURATION

        override fun getBaseCooldownDuration() = cooldown

        override fun getDisplayText() = name

        override fun shouldActivateAI(amount: Float): Boolean {
            aiInterval.advance(amount)
            return aiInterval.intervalElapsed() && getMissilesInCone().size >= MIN_MISSILES_FOR_AI
        }

        override fun onActivate() {
            super.onActivate()
            alreadyRolled.clear()
            renderer = createRenderer()
        }

        override fun advance(amount: Float, isPaused: Boolean) {
            if (isPaused || !isActive) return

            renderer.advance(amount)
            for (missile in getMissilesInCone()) {
                if (alreadyRolled.add(missile) && Math.random() < chance) {
                    turnMissile(missile)
                }
            }
        }

        /**
         * Draws the cone while the system is active.
         *
         * @param alphaMult what to multiply the alpha with
         */
        fun render(alphaMult: Float) {
            if (isActive) renderer.render(alphaMult)
        }

        /**
         * @return a new renderer, without the last activation's pulses
         */
        private fun createRenderer() = ArcRenderer(
                ship = ship,
                arcAngle = cone.arcAngle,
                innerRadius = ship.collisionRadius,
                outerRadius = ship.collisionRadius + cone.range,
                color = color
        )

        /**
         * Finds the missiles this system can turn. Flares are left out since they'd be a waste of an activation, and
         * mines because they don't fly at anyone.
         *
         * @return the enemy missiles in the cone
         */
        private fun getMissilesInCone(): List<MissileAPI> {
            // AIUtils measures from the ship's collision radius already, so this is not the drawn cone's outer radius
            return AIUtils.getNearbyEnemyMissiles(ship, cone.range)
                    .filter { missile -> !missile.isFlare && !missile.isMine && !missile.isFizzling }
                    .filter { missile ->
                        val angleToMissile = VectorUtils.getAngle(ship.location, missile.location)
                        abs(MathUtils.getShortestRotation(ship.facing, angleToMissile)) <= cone.arcAngle / 2f
                    }
        }

        /**
         * Makes the [missile] ours and sends it back at whoever fired it, or at the nearest enemy if that ship is gone.
         *
         * @param missile the missile to turn
         */
        private fun turnMissile(missile: MissileAPI) {
            val shooter: ShipAPI? = missile.source
            val target: ShipAPI? = if (shooter != null && shooter.isAlive && shooter.owner != ship.owner) {
                shooter
            } else {
                AIUtils.getNearestEnemy(missile)
            }

            missile.owner = ship.owner
            missile.setSource(ship)
            // Without fresh fuel most missiles would burn out before getting back to where they came from
            missile.flightTime = 0f
            // A copy, because the missile moves its own vector and would never get any further from its start
            missile.start = Vector2f(missile.location)

            // Only guided missiles have a target to change; the AI of the others (torpedoes, rockets) is no GuidedMissileAI
            val guidance = missile.ai as? GuidedMissileAI
            if (guidance != null) {
                guidance.target = target
            } else if (target != null) {
                aimAt(missile, target)
            } else {
                missile.flameOut()
            }
        }

        /**
         * Points an unguided [missile] at the [target]. It has no target to change, and if it just flew on it would pass
         * through this ship (as its new source) and hit whoever is behind it.
         *
         * @param missile the missile to point
         * @param target the ship to point it at
         */
        private fun aimAt(missile: MissileAPI, target: ShipAPI) {
            val angle = VectorUtils.getAngle(missile.location, target.location)
            missile.facing = angle
            missile.velocity.set(MathUtils.getPointOnCircumference(Vector2f(), missile.velocity.length(), angle))
        }
    }

    companion object {
        private const val ITEM = "et_haywirecore"
        private const val SUBSYSTEM_KEY = "et_missilehaywiresystem"

        private const val HAYWIRE_CHANCE = 0.5f
        private const val ACTIVE_DURATION = 3f
        private const val COOLDOWN_DURATION = 20f

        // Below this many missiles the point defense can handle it
        private const val MIN_MISSILES_FOR_AI = 3
    }
}

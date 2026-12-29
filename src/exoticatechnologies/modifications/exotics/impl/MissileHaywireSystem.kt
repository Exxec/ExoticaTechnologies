package exoticatechnologies.modifications.exotics.impl

import com.fs.starfarer.api.campaign.CampaignFleetAPI
import com.fs.starfarer.api.campaign.econ.MarketAPI
import com.fs.starfarer.api.combat.MissileAPI
import com.fs.starfarer.api.combat.ShipAPI
import com.fs.starfarer.api.fleet.FleetMemberAPI
import com.fs.starfarer.api.ui.TooltipMakerAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import com.fs.starfarer.api.util.IntervalUtil
import exoticatechnologies.modifications.ShipModifications
import exoticatechnologies.modifications.exotics.ExoticData
import exoticatechnologies.modifications.exotics.RenderExotic
import exoticatechnologies.modifications.exotics.impl.haywire.HaywireEffect
import exoticatechnologies.util.StringUtils
import exoticatechnologies.util.Utilities
import exoticatechnologies.util.drawutils.ArcRenderer
import org.json.JSONObject
import org.lazywizard.lazylib.MathUtils
import org.lazywizard.lazylib.VectorUtils
import org.lazywizard.lazylib.combat.AIUtils
import org.magiclib.subsystems.MagicSubsystem
import org.magiclib.subsystems.MagicSubsystemsManager
import java.awt.Color
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Turns enemy missiles in a cone in front of the ship against their former owners (issue #41).
 *
 * This one class is all of its marks: everything they differ in comes from their entry in exotics.json, and what isn't set
 * there is as for the first one. So another mark only needs its own entry there, its texts and its icon:
 * - "cone": one of the [HaywireCone]s. "arcAngle" and "range" change just that part of it
 * - "effect": what happens to a caught missile, one of [HaywireEffect.Type]. Some have settings of their own, see there
 * - "chance": the chance for each missile, from 0 to 1, for a Normal exotic
 * - "maxMissiles": how many missiles one activation can catch, for a Normal exotic
 * - "activeDuration" and "cooldown": in seconds
 * - "hardFluxCost": what an activation costs, as the part of the hull's flux capacity
 * - "item": the item it is installed with
 * - "tag": give them all the same one. MagicLib keeps one subsystem of a class per ship, so two marks can't be used together
 */
class MissileHaywireSystem(key: String, settings: JSONObject) : RenderExotic(key, settings) {
    private val cone: HaywireCone = HaywireCone.valueOf(settings.optString("cone", HaywireCone.NORMAL.name))

    private val item: String = settings.optString("item", ITEM)

    private val effect: HaywireEffect =
            HaywireEffect.Type.valueOf(settings.optString("effect", HaywireEffect.Type.TURN.name)).create(settings)

    // Named unlike anything in MagicSubsystem: inside the subsystem its own range and activeDuration would win over these
    private val coneArc: Float = settings.optDouble("arcAngle", cone.arcAngle.toDouble()).toFloat()

    private val coneRange: Float = settings.optDouble("range", cone.range.toDouble()).toFloat()

    private val normalChance: Float = settings.optDouble("chance", HAYWIRE_CHANCE).toFloat()

    private val normalMaxMissiles: Int = settings.optInt("maxMissiles", MAX_MISSILES)

    private val activeSeconds: Float = settings.optDouble("activeDuration", ACTIVE_DURATION).toFloat()

    private val normalCooldown: Float = settings.optDouble("cooldown", COOLDOWN_DURATION).toFloat()

    private val hardFluxCost: Float = settings.optDouble("hardFluxCost", 0.0).toFloat()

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
                    .formatFloat("arc", coneArc)
                    .formatFloat("range", coneRange)
                    .formatFloat("chance", getHaywireChance(member, mods, exoticData) * 100f)
                    .format("max_missiles", getMaxMissiles(member, mods, exoticData))
                    .formatFloat("duration", activeSeconds)
                    .formatFloat("flux_cost", hardFluxCost * 100f)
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
                maxMissiles = getMaxMissiles(member, mods, exoticData),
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
     * The chance for each missile to be caught: as if it was rolled as many times as the positive multiplier says.
     * Simply multiplying would already catch every missile at 2x, and anything above that would add nothing.
     *
     * With the first mark's 50%: 1x is 50%, 2x (Corrupted) is 75%, 2.5x (the best Pure) is 82% and 4x would be 94%.
     *
     * @return the chance from 0 to 1
     */
    private fun getHaywireChance(member: FleetMemberAPI, mods: ShipModifications, exoticData: ExoticData): Float {
        return 1f - (1f - normalChance).pow(getPositiveMult(member, mods, exoticData))
    }

    /**
     * How many missiles one activation can catch, scaled with the positive multiplier. This is what beats the system: a big
     * enough salvo overwhelms it, but it still gets its share.
     *
     * @return the number of missiles
     */
    private fun getMaxMissiles(member: FleetMemberAPI, mods: ShipModifications, exoticData: ExoticData): Int {
        return (normalMaxMissiles * getPositiveMult(member, mods, exoticData)).roundToInt()
    }

    /**
     * The cooldown, scaled with the negative multiplier.
     *
     * @return the cooldown in seconds
     */
    private fun getCooldown(member: FleetMemberAPI, mods: ShipModifications, exoticData: ExoticData): Float {
        return normalCooldown * getNegativeMult(member, mods, exoticData)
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
     * @param chance the chance for each missile to be caught, from 0 to 1
     * @param maxMissiles how many missiles one activation can catch
     * @param cooldown the cooldown in seconds
     */
    inner class HaywireSubsystem(
            ship: ShipAPI,
            private val chance: Float,
            private val maxMissiles: Int,
            private val cooldown: Float
    ) : MagicSubsystem(ship) {
        private val aiInterval = IntervalUtil(0.25f, 0.35f)
        private var renderer = createRenderer()

        // Each missile gets one roll per activation. Rolling every frame would catch all of them no matter the chance
        private val alreadyRolled: MutableSet<MissileAPI> = mutableSetOf()

        private var caught = 0

        override fun getBaseActiveDuration() = activeSeconds

        override fun getBaseCooldownDuration() = cooldown

        override fun getFluxCostPercentOnActivation() = hardFluxCost

        override fun isHardFluxForActivation() = true

        override fun getDisplayText() = name

        override fun shouldActivateAI(amount: Float): Boolean {
            aiInterval.advance(amount)
            return aiInterval.intervalElapsed()
                    && (hardFluxCost == 0f || ship.fluxLevel + hardFluxCost < MAX_FLUX_LEVEL_FOR_AI)
                    && getMissilesInCone().count { missile -> effect.isWorthCatching(ship, missile) } >= MIN_MISSILES_FOR_AI
        }

        override fun onActivate() {
            super.onActivate()
            alreadyRolled.clear()
            caught = 0
            renderer = createRenderer()
        }

        override fun advance(amount: Float, isPaused: Boolean) {
            if (isPaused || !isActive) return

            renderer.advance(amount)
            for (missile in getMissilesInCone()) {
                if (caught >= maxMissiles) return
                if (alreadyRolled.add(missile) && Math.random() < chance) {
                    effect.apply(ship, missile)
                    caught++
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
                arcAngle = coneArc,
                innerRadius = ship.collisionRadius,
                outerRadius = ship.collisionRadius + coneRange,
                color = color
        )

        /**
         * Finds the missiles this system can catch. Flares are left out since they'd be a waste of an activation, mines
         * because they don't fly at anyone, and those another Missile Haywire is still busy with.
         *
         * @return the enemy missiles in the cone, the nearest first, since those are the ones about to hit
         */
        private fun getMissilesInCone(): List<MissileAPI> {
            // AIUtils measures from the ship's collision radius already, so this is not the drawn cone's outer radius
            return AIUtils.getNearbyEnemyMissiles(ship, coneRange)
                    .filter { missile -> !missile.isFlare && !missile.isMine && !missile.isFizzling }
                    .filter { missile -> !missile.hasTag(HaywireEffect.CONFUSED_TAG) }
                    .filter { missile ->
                        val angleToMissile = VectorUtils.getAngle(ship.location, missile.location)
                        abs(MathUtils.getShortestRotation(ship.facing, angleToMissile)) <= coneArc / 2f
                    }
                    .sortedBy { missile -> MathUtils.getDistanceSquared(ship.location, missile.location) }
        }
    }

    companion object {
        private const val ITEM = "et_haywirecore"
        private const val SUBSYSTEM_KEY = "et_missilehaywiresystem"

        private const val HAYWIRE_CHANCE = 0.5
        private const val MAX_MISSILES = 10
        private const val ACTIVE_DURATION = 3.0
        private const val COOLDOWN_DURATION = 20.0

        // Below this many missiles the point defense can handle it
        private const val MIN_MISSILES_FOR_AI = 3

        // With more flux than this the shields need the rest of it, and a mark that costs flux would make things worse
        private const val MAX_FLUX_LEVEL_FOR_AI = 0.8f
    }
}

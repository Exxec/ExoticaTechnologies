package exoticatechnologies.modifications.exotics

import com.fs.starfarer.api.combat.ShipAPI
import com.fs.starfarer.api.fleet.FleetMemberAPI
import exoticatechnologies.combat.ExoticaEveryFramePlugin
import exoticatechnologies.combat.ExoticaShipRemovalReason
import exoticatechnologies.combat.RenderExoticDispatcher
import exoticatechnologies.modifications.ShipModifications
import org.json.JSONObject

/**
 * Abstract base class for [Exotic] systems which draw their own visuals with OpenGL.
 *
 * Besides having a [render] method, a [RenderExotic] behaves just like any other [Exotic].
 *
 * An exotic is a single object shared by every ship that has it installed, so [render] is given the ship to draw for.
 * Anything that differs between ships (timers, targets, renderers) should be kept per ship and not in a field here.
 *
 * Registration to the [RenderExoticDispatcher] happens when the ship enters combat rather than in [onInstall], because
 * [onInstall] is only called from the shop and the chip screens: a loaded save and an NPC ship never go through it.
 *
 * **NOTE:** when overriding [onOwnerShipEnteredCombat] or [onOwnerShipRemovedFromCombat], remember to call super.
 *
 * @see RenderExoticDispatcher
 */
abstract class RenderExotic(key: String, settings: JSONObject) : Exotic(key, settings) {

    /**
     * Draws this exotic's visuals for one [ship]. Called once per frame for every ship in combat that has this exotic,
     * also while the game is paused, with OpenGL already in world coordinates.
     *
     * Advance animations elsewhere (e.g. in a subsystem's advance() or [advanceInCombatUnpaused]) so they stop on pause.
     * OpenGL attributes changed in here (colors, blending, line widths...) are restored by the [RenderExoticDispatcher]
     * afterwards. Matrices, shaders, buffers and client state are not: put those back yourself.
     *
     * @param ship the ship to draw for
     * @param alphaMult the viewport's alpha, to multiply the drawn alpha with. Goes to 0 as the combat view fades out
     */
    abstract fun render(ship: ShipAPI, alphaMult: Float)

    /**
     * Registers the [ship] for rendering. Called by [ExoticaEveryFramePlugin].
     */
    override fun onOwnerShipEnteredCombat(
            ship: ShipAPI,
            member: FleetMemberAPI,
            mods: ShipModifications,
            exoticData: ExoticData
    ) {
        super.onOwnerShipEnteredCombat(ship, member, mods, exoticData)
        RenderExoticDispatcher.register(this, ship)
    }

    /**
     * Stops rendering for the [ship]. Called by [ExoticaEveryFramePlugin].
     */
    override fun onOwnerShipRemovedFromCombat(
            ship: ShipAPI,
            member: FleetMemberAPI,
            mods: ShipModifications,
            exoticData: ExoticData,
            reason: ExoticaShipRemovalReason
    ) {
        super.onOwnerShipRemovedFromCombat(ship, member, mods, exoticData, reason)
        RenderExoticDispatcher.unregister(this, ship)
    }
}

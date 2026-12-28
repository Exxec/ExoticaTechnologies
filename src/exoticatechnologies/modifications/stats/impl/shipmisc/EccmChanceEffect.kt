package exoticatechnologies.modifications.stats.impl.shipmisc

import com.fs.starfarer.api.combat.MutableShipStatsAPI
import com.fs.starfarer.api.combat.MutableStat
import com.fs.starfarer.api.fleet.FleetMemberAPI
import exoticatechnologies.modifications.ShipModifications
import exoticatechnologies.modifications.stats.UpgradeMutableStatEffect
import exoticatechnologies.modifications.upgrades.Upgrade

/**
 * The chance for the ship's missiles to ignore ECM and flares.
 */
class EccmChanceEffect : UpgradeMutableStatEffect() {
    // The stat is a chance which starts at 0, so there is no base value the percentage would be taken from
    override var hullmodShowsFinalValue: Boolean = false

    override val key: String
        get() = "eccmChance"

    override fun getStat(stats: MutableShipStatsAPI): MutableStat {
        return stats.eccmChance
    }

    /**
     * Adds the percentage as percentage points: a percentage of the stat's base value of 0 would always stay 0.
     * Only made for a positive "scalingEffect" without "flat"; a chance below 0 makes no sense.
     */
    override fun applyToStats(
        stats: MutableShipStatsAPI,
        member: FleetMemberAPI,
        mods: ShipModifications,
        mod: Upgrade
    ) {
        getStat(stats).modifyFlat(mod.key, getCurrentEffect(member, mods, mod))
    }
}

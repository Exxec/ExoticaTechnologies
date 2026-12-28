package exoticatechnologies.modifications.stats.impl.shipmisc

import com.fs.starfarer.api.combat.MutableShipStatsAPI
import com.fs.starfarer.api.combat.StatBonus
import com.fs.starfarer.api.impl.campaign.ids.Stats
import exoticatechnologies.modifications.stats.UpgradeStatBonusEffect

/**
 * The ECM rating the ship gives its side while deployed. Meant to be used with "flat", like the ECM Package hullmod does.
 */
class EcmRatingEffect : UpgradeStatBonusEffect() {
    override val key: String
        get() = "ecmRating"

    override fun getStat(stats: MutableShipStatsAPI): StatBonus {
        return stats.dynamic.getMod(Stats.ELECTRONIC_WARFARE_FLAT)
    }
}

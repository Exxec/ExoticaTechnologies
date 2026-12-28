package exoticatechnologies.modifications.stats.impl.shipmisc

import com.fs.starfarer.api.combat.MutableShipStatsAPI
import com.fs.starfarer.api.combat.StatBonus
import com.fs.starfarer.api.impl.campaign.ids.Stats
import exoticatechnologies.modifications.stats.UpgradeStatBonusEffect

/**
 * How much weapon range the ship loses to a stronger enemy ECM rating.
 */
class EcmPenaltyEffect : UpgradeStatBonusEffect() {
    override var negativeIsBuff: Boolean = true

    override val key: String
        get() = "ecmPenalty"

    override fun getStat(stats: MutableShipStatsAPI): StatBonus {
        return stats.dynamic.getMod(Stats.ELECTRONIC_WARFARE_PENALTY_MOD)
    }
}

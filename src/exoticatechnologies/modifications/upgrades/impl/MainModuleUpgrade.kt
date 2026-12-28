package exoticatechnologies.modifications.upgrades.impl

import com.fs.starfarer.api.combat.ShipAPI
import exoticatechnologies.modifications.upgrades.Upgrade
import org.json.JSONObject

/**
 * An upgrade which can only be installed on the main module, because its stats belong to the whole ship: the game reads
 * sensors and the ECM rating from the main module only. All of the stats are in upgrades.json.
 */
class MainModuleUpgrade(key: String, settings: JSONObject) : Upgrade(key, settings) {
    override fun shouldAffectModule(ship: ShipAPI?, module: ShipAPI?) = false
}

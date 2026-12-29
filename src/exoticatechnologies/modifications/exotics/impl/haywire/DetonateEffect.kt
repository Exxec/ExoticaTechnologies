package exoticatechnologies.modifications.exotics.impl.haywire

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.combat.CollisionClass
import com.fs.starfarer.api.combat.MissileAPI
import com.fs.starfarer.api.combat.ShipAPI
import com.fs.starfarer.api.loading.DamagingExplosionSpec
import org.lazywizard.lazylib.MathUtils
import java.awt.Color
import kotlin.math.min

/**
 * Blows the missile up on the spot. The blast hurts everything near it: enemies, friends and the ship itself.
 *
 * @property blastDamageMult how much of the missile's damage the blast does. Below 1 since it hits everybody around it
 * and can't miss
 */
class DetonateEffect(private val blastDamageMult: Float) : HaywireEffect {

    override fun apply(ship: ShipAPI, missile: MissileAPI) {
        val engine = Global.getCombatEngine()
        engine.spawnDamagingExplosion(createBlast(missile), ship, missile.location, true)
        engine.removeEntity(missile)
    }

    /**
     * Missiles which are already too close would hurt the ship as well.
     */
    override fun isWorthCatching(ship: ShipAPI, missile: MissileAPI): Boolean {
        return MathUtils.getDistance(ship, missile.location) > getBlastRadius(missile) + AI_SAFETY_MARGIN
    }

    /**
     * Creates the blast. The collision class is the one the game's own mines have, which is what makes it hit both sides.
     *
     * @param missile the missile that blows up
     * @return the explosion
     */
    private fun createBlast(missile: MissileAPI): DamagingExplosionSpec {
        val radius = getBlastRadius(missile)
        val damage = getDamage(missile) * blastDamageMult
        val spec = DamagingExplosionSpec(
                0.1f,
                radius,
                radius * 0.5f,
                damage,
                damage * 0.5f,
                CollisionClass.MISSILE_FF,
                CollisionClass.MISSILE_FF,
                3f,
                3f,
                0.8f,
                40,
                BLAST_COLOR,
                BLAST_COLOR
        )
        spec.damageType = if (missile.isMirv) { missile.mirvWarheadDamageType } else { missile.damageType }
        spec.maxEMPDamage = getEmpDamage(missile) * blastDamageMult
        spec.minEMPDamage = spec.maxEMPDamage * 0.5f
        spec.isUseDetailedExplosion = false
        spec.soundSetId = "explosion_missile"
        return spec
    }

    /**
     * @param missile the missile that blows up
     * @return the damage of the whole missile. One which splits up carries it in its warheads
     */
    private fun getDamage(missile: MissileAPI): Float {
        return if (missile.isMirv) { missile.mirvWarheadDamage * missile.mirvNumWarheads } else { missile.damageAmount }
    }

    /**
     * @param missile the missile that blows up
     * @return the EMP damage of the whole missile, see [getDamage]
     */
    private fun getEmpDamage(missile: MissileAPI): Float {
        return if (missile.isMirv) { missile.mirvWarheadEMPDamage * missile.mirvNumWarheads } else { missile.empAmount }
    }

    /**
     * The bigger the missile, the bigger the blast: about 110 for a Harpoon and 250 for a Reaper.
     *
     * @param missile the missile that blows up
     * @return the radius of its blast
     */
    private fun getBlastRadius(missile: MissileAPI): Float {
        return min(MAX_BLAST_RADIUS, MIN_BLAST_RADIUS + getDamage(missile) * BLAST_RADIUS_PER_DAMAGE)
    }

    private companion object {
        private const val MIN_BLAST_RADIUS = 75f
        private const val MAX_BLAST_RADIUS = 250f
        private const val BLAST_RADIUS_PER_DAMAGE = 0.05f
        private const val AI_SAFETY_MARGIN = 100f
        private val BLAST_COLOR = Color(255, 165, 90)
    }
}

package dev.speedom.vermillion.api.utils.math;

import dev.speedom.vermillion.api.utils.combat.CombatUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

public class CrystalDamageUtil {
    public static float calculateDamage(DamageMode mode, Vec3d pos, PlayerEntity player, PlayerEntity predict, float power, boolean terrainIgnore) {
        if (player == null) {
            return 0.0f;
        }

        boolean previousTerrainIgnore = CombatUtil.terrainIgnore;
        try {
            if (terrainIgnore && mode != DamageMode.Astronaut) {
                CombatUtil.terrainIgnore = true;
            }

            return switch (mode) {
                case Astronaut -> ExplosionUtil.calculateDamage(pos, player, predict, power);
                case Meteor -> MeteorExplosionUtil.calculateDamage(player, pos, predict, power);
                case Thunder -> ThunderExplosionUtil.calculateDamage(pos, player, predict, power);
                case OyVey -> OyVeyExplosionUtil.calculateDamage(pos, player, predict, power);
                case EditionHex -> EditionHexExplosionUtil.calculateDamage(pos, player, predict, power);
                case Perish -> PerishExplosionUtil.calculateDamage(player, pos, predict, power);
            };
        } finally {
            CombatUtil.terrainIgnore = previousTerrainIgnore;
        }
    }

    public enum DamageMode {
        Astronaut,
        Meteor,
        Thunder,
        OyVey,
        EditionHex,
        Perish
    }
}

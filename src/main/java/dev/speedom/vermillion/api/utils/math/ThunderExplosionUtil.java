package dev.speedom.vermillion.api.utils.math;

import dev.speedom.vermillion.api.utils.Wrapper;
import net.minecraft.entity.DamageUtil;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.explosion.Explosion;

import java.util.Objects;

public class ThunderExplosionUtil implements Wrapper {
    public static float calculateDamage(Vec3d pos, PlayerEntity player, PlayerEntity predict, float power) {
        if (mc.world == null || player == null || mc.world.getDifficulty() == Difficulty.PEACEFUL) {
            return 0.0f;
        }
        if (DamageUtils.getGameMode(player) == GameMode.CREATIVE) {
            return 0.0f;
        }

        PlayerEntity calculated = predict == null ? player : predict;
        Explosion explosion = new Explosion(mc.world, null, pos.x, pos.y, pos.z, power, false, Explosion.DestructionType.DESTROY);
        double distanceSize = Math.sqrt(calculated.squaredDistanceTo(pos)) / (power * 2.0);
        if (distanceSize > 1.0 || player.isImmuneToExplosion(explosion) || player.isInvulnerable()) {
            return 0.0f;
        }

        double exposure = Explosion.getExposure(pos, calculated);
        double impact = (1.0 - distanceSize) * exposure;
        float damage = (float) Math.floor((impact * impact + impact) / 2.0 * 7.0 * (power * 2.0f) + 1.0);
        if (mc.world.getDifficulty() == Difficulty.EASY) {
            damage = Math.min(damage / 2.0f + 1.0f, damage);
        } else if (mc.world.getDifficulty() == Difficulty.HARD) {
            damage *= 1.5f;
        }

        damage = DamageUtil.getDamageLeft(
                player,
                damage,
                mc.world.getDamageSources().explosion(explosion),
                player.getArmor(),
                (float) Objects.requireNonNull(player.getAttributeInstance(EntityAttributes.GENERIC_ARMOR_TOUGHNESS)).getValue()
        );

        if (player.hasStatusEffect(StatusEffects.RESISTANCE)) {
            int resistance = 25 - (Objects.requireNonNull(player.getStatusEffect(StatusEffects.RESISTANCE)).getAmplifier() + 1) * 5;
            damage = Math.max(damage * resistance / 25.0f, 0.0f);
        }

        float protection = DamageUtils.getProtectionAmount(player.getArmorItems());
        if (protection > 0.0f) {
            damage = DamageUtil.getInflictedDamage(damage, protection);
        }
        return Math.max(damage, 0.0f);
    }
}

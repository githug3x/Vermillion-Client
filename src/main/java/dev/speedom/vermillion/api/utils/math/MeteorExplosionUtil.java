package dev.speedom.vermillion.api.utils.math;

import dev.speedom.vermillion.api.utils.Wrapper;
import net.minecraft.entity.DamageUtil;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.explosion.Explosion;

import java.util.Objects;

public class MeteorExplosionUtil implements Wrapper {
    public static float calculateDamage(PlayerEntity player, Vec3d pos, PlayerEntity predict, float power) {
        if (mc.world == null || player == null) {
            return 0.0f;
        }
        if (DamageUtils.getGameMode(player) == GameMode.CREATIVE) {
            return 0.0f;
        }

        PlayerEntity calculated = predict == null ? player : predict;
        double maxDistance = Math.max(1.0, power * 2.0 - 2.0);
        double distance = Math.sqrt(calculated.squaredDistanceTo(pos));
        if (distance > maxDistance) {
            return 0.0f;
        }

        double exposure = Explosion.getExposure(pos, calculated);
        double impact = (1.0 - distance / maxDistance) * exposure;
        double damage = (impact * impact + impact) / 2.0 * 7.0 * maxDistance + 1.0;
        damage = applyDifficulty(damage);
        damage = applyResistance(player, damage);

        Explosion explosion = new Explosion(mc.world, null, pos.x, pos.y, pos.z, power, false, Explosion.DestructionType.DESTROY);
        damage = DamageUtil.getDamageLeft(
                player,
                (float) damage,
                mc.world.getDamageSources().explosion(explosion),
                player.getArmor(),
                (float) Objects.requireNonNull(player.getAttributeInstance(EntityAttributes.GENERIC_ARMOR_TOUGHNESS)).getValue()
        );

        float protection = Math.min(DamageUtils.getProtectionAmount(player.getArmorItems()), 20.0f);
        damage *= 1.0 - protection / 25.0;
        return Math.max((float) damage, 0.0f);
    }

    private static double applyDifficulty(double damage) {
        return switch (mc.world.getDifficulty()) {
            case PEACEFUL -> 0.0;
            case EASY -> Math.min(damage / 2.0 + 1.0, damage);
            case HARD -> damage * 1.5;
            default -> damage;
        };
    }

    private static double applyResistance(PlayerEntity player, double damage) {
        if (player.hasStatusEffect(StatusEffects.RESISTANCE)) {
            int level = Objects.requireNonNull(player.getStatusEffect(StatusEffects.RESISTANCE)).getAmplifier() + 1;
            damage *= 1.0 - level * 0.2;
        }
        return Math.max(damage, 0.0);
    }
}

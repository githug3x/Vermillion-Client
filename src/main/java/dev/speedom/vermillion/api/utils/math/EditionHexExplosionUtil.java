package dev.speedom.vermillion.api.utils.math;

import dev.speedom.vermillion.api.utils.Wrapper;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

public class EditionHexExplosionUtil implements Wrapper {
    public static float calculateDamage(Vec3d pos, PlayerEntity player, PlayerEntity predict, float power) {
        if (mc.world == null || player == null) {
            return 0.0f;
        }
        if (DamageUtils.getGameMode(player) == GameMode.CREATIVE) {
            return 0.0f;
        }

        PlayerEntity calculated = predict == null ? player : predict;
        float doubleExplosionSize = 2.0f * power;
        double distanceSize = Math.sqrt(calculated.squaredDistanceTo(pos)) / doubleExplosionSize;
        if (distanceSize > 1.0) {
            return 0.0f;
        }

        double exposure = net.minecraft.world.explosion.Explosion.getExposure(pos, calculated);
        double impact = (1.0 - distanceSize) * exposure;
        float damage = (int) ((impact * impact + impact) / 2.0 * 7.0 * doubleExplosionSize + 1.0);
        return getBlastReduction(player, getDamageMultiplied(damage));
    }

    private static float getBlastReduction(PlayerEntity player, float damage) {
        damage = getDamageAfterAbsorb(damage, player.getArmor(), (float) player.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GENERIC_ARMOR_TOUGHNESS));
        float protLevel = Math.min(DamageUtils.getProtectionAmount(player.getArmorItems()), 20.0f);
        damage *= 1.0f - protLevel / 25.0f;
        if (player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.RESISTANCE)) {
            damage -= damage / 4.0f;
        }
        return Math.max(damage, 0.0f);
    }

    private static float getDamageAfterAbsorb(float damage, float totalArmor, float toughnessAttribute) {
        float armorScale = 2.0f + toughnessAttribute / 4.0f;
        float armorReduction = net.minecraft.util.math.MathHelper.clamp(totalArmor - damage / armorScale, totalArmor * 0.2f, 20.0f);
        return damage * (1.0f - armorReduction / 25.0f);
    }

    private static float getDamageMultiplied(float damage) {
        int difficulty = mc.world.getDifficulty().getId();
        return damage * (difficulty == 0 ? 0.0f : (difficulty == 2 ? 1.0f : (difficulty == 1 ? 0.5f : 1.5f)));
    }
}

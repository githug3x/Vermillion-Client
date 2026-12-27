package dev.speedom.vermillion.asm.mixins.spear;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.speedom.vermillion.mod.modules.impl.render.SpearFix;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public abstract class MixinHeldItemRenderer {
    @Inject(
        method = "renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V"
        ),
        require = 0
    )
    private void spearFix$onRenderItem(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        if (SpearFix.INSTANCE != null && hand == Hand.MAIN_HAND && SpearFix.INSTANCE.isFallbackUseActive() && SpearFix.INSTANCE.shouldUseAnimate(item)) {
            SpearFix.INSTANCE.applyFirstPersonUseAnimation(matrices, player, player.getMainArm(), item, SpearFix.INSTANCE.getFallbackUseTicks(tickDelta));
        }
    }

    @WrapOperation(
        method = "renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;translate(FFF)V", ordinal = 12),
        require = 0
    )
    private void spearFix$suppressNormalSwing(MatrixStack matrices, float x, float y, float z, Operation<Void> original, @Local(argsOnly = true) ItemStack item) {
        if (SpearFix.INSTANCE == null || !SpearFix.INSTANCE.shouldAnimateFirstPerson(item)) {
            original.call(matrices, x, y, z);
        }
    }

    @WrapOperation(
        method = "renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/item/HeldItemRenderer;applySwingOffset(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/util/Arm;F)V"
        ),
        require = 0
    )
    private void spearFix$applySwingOffset(HeldItemRenderer instance, MatrixStack matrices, Arm arm, float swingProgress, Operation<Void> original, @Local(argsOnly = true) AbstractClientPlayerEntity player, @Local(argsOnly = true) ItemStack item) {
        if (SpearFix.INSTANCE == null || !SpearFix.INSTANCE.shouldAnimateFirstPerson(item)) {
            original.call(instance, matrices, arm, swingProgress);
        } else if (!player.isUsingItem()) {
            SpearFix.INSTANCE.applyStabAnimation(matrices, swingProgress, item);
        } else {
            original.call(instance, matrices, arm, 0.0F);
        }
    }

    @WrapOperation(
        method = "renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/item/HeldItemRenderer;applyEquipOffset(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/util/Arm;F)V",
            ordinal = 8
        ),
        require = 0
    )
    private void spearFix$applyEquipOffset(HeldItemRenderer instance, MatrixStack matrices, Arm arm, float equipProgress, Operation<Void> original, @Local(argsOnly = true) AbstractClientPlayerEntity player, @Local(argsOnly = true) ItemStack item) {
        if (SpearFix.INSTANCE != null && SpearFix.INSTANCE.isFallbackUseActive() && !player.isUsingItem() && SpearFix.INSTANCE.shouldUseAnimate(item)) {
            original.call(instance, matrices, arm, 0.0F);
        } else if (SpearFix.INSTANCE != null && SpearFix.INSTANCE.shouldSuppressEquip(item, player.handSwingProgress)) {
            original.call(instance, matrices, arm, 0.0F);
        } else {
            original.call(instance, matrices, arm, equipProgress);
        }
    }

    @Inject(
        method = "renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;getUseAction()Lnet/minecraft/util/UseAction;"),
        require = 0
    )
    private void spearFix$useAnimation(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci, @Share("spearFixSuppress") LocalBooleanRef suppress) {
        if (SpearFix.INSTANCE != null && SpearFix.INSTANCE.shouldUseAnimate(item) && SpearFix.INSTANCE.isFallbackUseActive()) {
            suppress.set(true);
        }
    }

    @WrapOperation(
        method = "renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/item/HeldItemRenderer;applyEquipOffset(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/util/Arm;F)V",
            ordinal = 2
        ),
        require = 0
    )
    private void spearFix$suppressEquipOffsetForUseAnimation(HeldItemRenderer instance, MatrixStack matrices, Arm arm, float equipProgress, Operation<Void> original, @Share("spearFixSuppress") LocalBooleanRef suppress) {
        if (!suppress.get()) {
            original.call(instance, matrices, arm, equipProgress);
        }
    }
}

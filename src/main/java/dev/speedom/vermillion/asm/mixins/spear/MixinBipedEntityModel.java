package dev.speedom.vermillion.asm.mixins.spear;

import dev.speedom.vermillion.mod.modules.impl.render.SpearFix;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.AnimalModel;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BipedEntityModel.class)
public abstract class MixinBipedEntityModel<T extends LivingEntity> extends AnimalModel<T> {
    @Shadow
    @Final
    public ModelPart rightArm;

    @Shadow
    @Final
    public ModelPart leftArm;

    @Shadow
    @Final
    public ModelPart body;

    @Shadow
    @Final
    public ModelPart head;

    @Shadow
    protected abstract ModelPart getArm(Arm arm);

    @Inject(method = "positionRightArm(Lnet/minecraft/entity/LivingEntity;)V", at = @At("HEAD"), cancellable = true)
    private void spearFix$positionRightArm(T entity, CallbackInfo ci) {
        if (this.spearFix$handleSpearHold(entity, Arm.RIGHT) && !entity.isUsingItem() && this.handSwingProgress > 0.0F) {
            ci.cancel();
        }
    }

    @Inject(method = "positionLeftArm(Lnet/minecraft/entity/LivingEntity;)V", at = @At("HEAD"), cancellable = true)
    private void spearFix$positionLeftArm(T entity, CallbackInfo ci) {
        if (this.spearFix$handleSpearHold(entity, Arm.LEFT) && !entity.isUsingItem() && this.handSwingProgress > 0.0F) {
            ci.cancel();
        }
    }

    @Inject(
        method = "animateArms(Lnet/minecraft/entity/LivingEntity;F)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/MathHelper;sin(F)F", ordinal = 3),
        cancellable = true
    )
    private void spearFix$animateArms(T entity, float tickDelta, CallbackInfo ci) {
        SpearFix spearFix = SpearFix.INSTANCE;
        if (spearFix != null && spearFix.shouldAnimateThirdPerson(entity.getMainHandStack())) {
            Arm arm = entity.getMainArm();
            this.rightArm.yaw -= this.body.yaw;
            this.leftArm.yaw -= this.body.yaw;
            this.leftArm.pitch -= this.body.yaw;
            ModelPart modelPart = this.getArm(arm);
            modelPart.pitch += spearFix.getThirdPersonSwing(this.handSwingProgress);
            ci.cancel();
        }
    }

    @Unique
    private boolean spearFix$handleSpearHold(T entity, Arm arm) {
        SpearFix spearFix = SpearFix.INSTANCE;
        if (spearFix == null) {
            return false;
        }
        ItemStack stack = entity.getMainArm() == arm ? entity.getMainHandStack() : entity.getOffHandStack();
        if (!spearFix.shouldAnimateThirdPerson(stack)) {
            return false;
        }
        ModelPart modelPart = this.getArm(arm);
        modelPart.yaw = -0.1F * this.head.yaw;
        modelPart.pitch = (float) (-Math.PI / 2) + this.head.pitch + 0.8F;
        if (entity.isFallFlying() || entity.getLeaningPitch(spearFix.getTickDelta()) > 0.0F) {
            modelPart.pitch -= 0.9599311F;
        }
        modelPart.roll += (arm == Arm.RIGHT ? -1.0F : 1.0F) * 0.03F * MathHelper.sin((entity.age + spearFix.getTickDelta()) * 0.15F);
        return true;
    }
}

package dev.speedom.vermillion.asm.mixins.spear;

import dev.speedom.vermillion.mod.modules.impl.render.SpearFix;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class MixinLivingEntity {
    @Inject(method = "getHandSwingDuration()I", at = @At("HEAD"), cancellable = true)
    private void spearFix$getArmSwingAnimationEnd(CallbackInfoReturnable<Integer> cir) {
        if (SpearFix.INSTANCE != null) {
            int ticks = SpearFix.INSTANCE.getSwingTicks((LivingEntity) (Object) this);
            if (ticks > 0) {
                cir.setReturnValue(ticks);
            }
        }
    }
}

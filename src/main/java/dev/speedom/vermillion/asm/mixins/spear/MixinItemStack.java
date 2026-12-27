package dev.speedom.vermillion.asm.mixins.spear;

import dev.speedom.vermillion.mod.modules.impl.render.SpearFix;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 长矛物品（本质是剑 Item + 改名/改材质）的蓄力支持。
 * Forever 的 SpearUseMixin 也做了同样的事情。
 */
@Mixin(ItemStack.class)
public abstract class MixinItemStack {

    /**
     * 给长矛足够长的蓄力时间（72000 tick = 1 小时）。
     * 原版剑 return 0 → 按右键瞬间结束，无法蓄力。
     */
    @Inject(method = "getMaxUseTime(Lnet/minecraft/entity/LivingEntity;)I", at = @At("HEAD"), cancellable = true)
    private void spearFix$setMaxUseTime(LivingEntity user, CallbackInfoReturnable<Integer> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (SpearFix.INSTANCE != null
            && SpearFix.INSTANCE.isOn()
            && SpearFix.INSTANCE.shouldAnimate(self)) {
            cir.setReturnValue(72000);
        }
    }
}

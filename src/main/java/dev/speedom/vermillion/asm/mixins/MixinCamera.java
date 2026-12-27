/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.client.render.Camera
 *  net.minecraft.entity.Entity
 *  net.minecraft.world.BlockView
 *  org.spongepowered.asm.mixin.Mixin
 *  org.spongepowered.asm.mixin.Shadow
 *  org.spongepowered.asm.mixin.injection.At
 *  org.spongepowered.asm.mixin.injection.Inject
 *  org.spongepowered.asm.mixin.injection.ModifyArgs
 *  org.spongepowered.asm.mixin.injection.callback.CallbackInfo
 *  org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable
 *  org.spongepowered.asm.mixin.injection.invoke.arg.Args
 */
package dev.speedom.vermillion.asm.mixins;

import dev.speedom.vermillion.mod.modules.impl.player.FreeLook;
import dev.speedom.vermillion.mod.modules.impl.player.Freecam;
import dev.speedom.vermillion.mod.modules.impl.render.MotionCamera;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value={Camera.class})
public abstract class MixinCamera {
    @Shadow
    private boolean thirdPerson;

    @Inject(method={"update"}, at={@At(value="TAIL")})
    private void updateHook(BlockView area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
        if (Freecam.INSTANCE.isOn()) {
            this.thirdPerson = true;
        }
    }

    @ModifyArgs(method={"update"}, at=@At(value="INVOKE", target="Lnet/minecraft/client/render/Camera;setRotation(FF)V"))
    private void setRotationHook(Args args) {
        if (Freecam.INSTANCE.isOn()) {
            args.setAll(new Object[]{Float.valueOf(Freecam.INSTANCE.getFakeYaw()), Float.valueOf(Freecam.INSTANCE.getFakePitch())});
        } else if (FreeLook.INSTANCE.isOn()) {
            args.setAll(new Object[]{Float.valueOf(FreeLook.INSTANCE.getFakeYaw()), Float.valueOf(FreeLook.INSTANCE.getFakePitch())});
        }
    }

    @ModifyArgs(method={"update"}, at=@At(value="INVOKE", target="Lnet/minecraft/client/render/Camera;setPos(DDD)V"))
    private void setPosHook(Args args) {
        if (Freecam.INSTANCE.isOn()) {
            args.setAll(new Object[]{Freecam.INSTANCE.getFakeX(), Freecam.INSTANCE.getFakeY(), Freecam.INSTANCE.getFakeZ()});
        } else if (MotionCamera.INSTANCE.on()) {
            args.setAll(new Object[]{MotionCamera.INSTANCE.getFakeX(), MotionCamera.INSTANCE.getFakeY(), MotionCamera.INSTANCE.getFakeZ()});
        } else if (dev.speedom.vermillion.mod.modules.impl.mace.TimerMace.INSTANCE != null
                && dev.speedom.vermillion.mod.modules.impl.mace.TimerMace.INSTANCE.shouldLockPacketCamera()) {
            args.setAll(new Object[]{
                dev.speedom.vermillion.mod.modules.impl.mace.TimerMace.INSTANCE.getPacketCameraX(),
                dev.speedom.vermillion.mod.modules.impl.mace.TimerMace.INSTANCE.getPacketCameraY(),
                dev.speedom.vermillion.mod.modules.impl.mace.TimerMace.INSTANCE.getPacketCameraZ()
            });
        }
    }
}


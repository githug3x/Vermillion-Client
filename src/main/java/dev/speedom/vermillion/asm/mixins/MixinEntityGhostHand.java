package dev.speedom.vermillion.asm.mixins;

import dev.speedom.vermillion.api.utils.player.GhostHandRaycastContext;
import dev.speedom.vermillion.mod.modules.impl.player.GhostHand;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {Entity.class})
public class MixinEntityGhostHand {
    @Inject(method = {"raycast"}, at = {@At("HEAD")}, cancellable = true)
    private void vermillion$ghostHandBlocks(double maxDistance, float tickDelta, boolean includeFluids, CallbackInfoReturnable<HitResult> cir) {
        if (!GhostHand.isBlockBypassActive()) {
            return;
        }
        Entity entity = (Entity) (Object) this;
        if (entity != MinecraftClient.getInstance().getCameraEntity()) {
            return;
        }
        Vec3d eye = entity.getCameraPosVec(tickDelta);
        Vec3d rotation = entity.getRotationVec(tickDelta);
        Vec3d end = eye.add(rotation.x * maxDistance, rotation.y * maxDistance, rotation.z * maxDistance);
        cir.setReturnValue(entity.getEntityWorld().raycast(new GhostHandRaycastContext(eye, end, includeFluids, entity)));
    }
}

package dev.speedom.vermillion.asm.mixins.spear;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.speedom.vermillion.api.interfaces.SpearStabMarker;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.21.1 的 PlayerActionC2SPacket$Action 只有 0~6，
 * 新版服务端把 id 7 当作长矛攻击动作。被标记的包这里写出 7。
 */
@Mixin(PlayerActionC2SPacket.class)
public abstract class MixinPlayerActionC2SPacket implements SpearStabMarker {
    @Unique
    private boolean inx$stab;

    @Override
    public void inx$markAsStab() {
        this.inx$stab = true;
    }

    @Override
    public boolean inx$isStab() {
        return this.inx$stab;
    }

    @WrapOperation(
        method = "write",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/PacketByteBuf;writeEnumConstant(Ljava/lang/Enum;)Lnet/minecraft/network/PacketByteBuf;"
        ),
        require = 0
    )
    private PacketByteBuf inx$writeStabAction(PacketByteBuf buf, Enum<?> value, Operation<PacketByteBuf> original) {
        if (this.inx$stab) {
            return buf.writeVarInt(7);
        }

        return original.call(buf, value);
    }
}

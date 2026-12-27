package dev.speedom.vermillion.mod.modules.impl.client;

import dev.speedom.vermillion.api.events.impl.SendImmediatelyEvent;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CommonPongC2SPacket;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.CraftRequestC2SPacket;
import net.minecraft.network.packet.c2s.play.CreativeInventoryActionC2SPacket;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PickFromInventoryC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.TeleportConfirmC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;

/**
 * 移植自 Hachimi 的 PacketCanceler 模块。
 * 在数据包真正发出前按类型取消，保留原有全部配置项与默认值。
 */
public class PacketCanceler extends Module {
    public static PacketCanceler INSTANCE;

    public final BooleanSetting playerMove = this.add(new BooleanSetting("PlayerMove", false));
    public final BooleanSetting playerInput = this.add(new BooleanSetting("PlayerInput", false));
    public final BooleanSetting playerInteractBlock = this.add(new BooleanSetting("PlayerInteractBlock", false));
    public final BooleanSetting playerInteractEntity = this.add(new BooleanSetting("PlayerInteractEntity", false));
    public final BooleanSetting playerInteractItem = this.add(new BooleanSetting("PlayerInteractItem", false));
    public final BooleanSetting craftRequest = this.add(new BooleanSetting("CraftRequest", false));
    public final BooleanSetting updateSelectedSlot = this.add(new BooleanSetting("UpdateSelectedSlot", false));
    public final BooleanSetting clickSlot = this.add(new BooleanSetting("ClickSlot", false));
    public final BooleanSetting pickFromInventory = this.add(new BooleanSetting("PickFromInventory", false));
    public final BooleanSetting creativeInventoryAction = this.add(new BooleanSetting("CreativeInventoryAction", false));
    public final BooleanSetting handSwing = this.add(new BooleanSetting("HandSwing", false));
    public final BooleanSetting teleportConfirm = this.add(new BooleanSetting("TeleportConfirm", false));
    public final BooleanSetting keepAlive = this.add(new BooleanSetting("KeepAlive", false));
    public final BooleanSetting commonPong = this.add(new BooleanSetting("CommonPong", false));

    public PacketCanceler() {
        super("PacketCanceler", Module.Category.Client);
        this.setChinese("数据包取消");
        INSTANCE = this;
    }

    /**
     * 数据包规则适配层：将原模块对数据包类型的判断集中为可枚举、可测试的规则。
     */
    public enum PacketRule {
        PLAYER_MOVE(PlayerMoveC2SPacket.class),
        PLAYER_INPUT(PlayerInputC2SPacket.class),
        PLAYER_INTERACT_BLOCK(PlayerInteractBlockC2SPacket.class),
        PLAYER_INTERACT_ENTITY(PlayerInteractEntityC2SPacket.class),
        PLAYER_INTERACT_ITEM(PlayerInteractItemC2SPacket.class),
        CRAFT_REQUEST(CraftRequestC2SPacket.class),
        UPDATE_SELECTED_SLOT(UpdateSelectedSlotC2SPacket.class),
        CLICK_SLOT(ClickSlotC2SPacket.class),
        PICK_FROM_INVENTORY(PickFromInventoryC2SPacket.class),
        CREATIVE_INVENTORY_ACTION(CreativeInventoryActionC2SPacket.class),
        HAND_SWING(HandSwingC2SPacket.class),
        TELEPORT_CONFIRM(TeleportConfirmC2SPacket.class),
        KEEP_ALIVE(KeepAliveC2SPacket.class),
        COMMON_PONG(CommonPongC2SPacket.class);

        private final Class<? extends Packet<?>> packetClass;

        PacketRule(Class<? extends Packet<?>> packetClass) {
            this.packetClass = packetClass;
        }

        public Class<? extends Packet<?>> getPacketClass() {
            return this.packetClass;
        }

        public boolean matches(Class<?> clazz) {
            return clazz != null && this.packetClass.isAssignableFrom(clazz);
        }
    }

    public static PacketRule ruleForClass(Class<?> packetClass) {
        if (packetClass == null) return null;
        for (PacketRule rule : PacketRule.values()) {
            if (rule.matches(packetClass)) return rule;
        }
        return null;
    }

    public static PacketRule ruleFor(Packet<?> packet) {
        return packet == null ? null : ruleForClass(packet.getClass());
    }

    public BooleanSetting getRuleSetting(PacketRule rule) {
        if (rule == null) return null;
        return switch (rule) {
            case PLAYER_MOVE -> this.playerMove;
            case PLAYER_INPUT -> this.playerInput;
            case PLAYER_INTERACT_BLOCK -> this.playerInteractBlock;
            case PLAYER_INTERACT_ENTITY -> this.playerInteractEntity;
            case PLAYER_INTERACT_ITEM -> this.playerInteractItem;
            case CRAFT_REQUEST -> this.craftRequest;
            case UPDATE_SELECTED_SLOT -> this.updateSelectedSlot;
            case CLICK_SLOT -> this.clickSlot;
            case PICK_FROM_INVENTORY -> this.pickFromInventory;
            case CREATIVE_INVENTORY_ACTION -> this.creativeInventoryAction;
            case HAND_SWING -> this.handSwing;
            case TELEPORT_CONFIRM -> this.teleportConfirm;
            case KEEP_ALIVE -> this.keepAlive;
            case COMMON_PONG -> this.commonPong;
        };
    }

    public boolean isRuleEnabled(PacketRule rule) {
        BooleanSetting setting = this.getRuleSetting(rule);
        return setting != null && setting.getValue();
    }

    public void setRuleEnabled(PacketRule rule, boolean enabled) {
        BooleanSetting setting = this.getRuleSetting(rule);
        if (setting != null) setting.setValue(enabled);
    }

    public boolean shouldCancel(Packet<?> packet) {
        return this.isRuleEnabled(ruleFor(packet));
    }

    @EventListener
    public void onSendImmediately(SendImmediatelyEvent event) {
        if (this.shouldCancel(event.getPacket())) {
            event.cancel();
        }
    }
}

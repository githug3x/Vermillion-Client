package dev.speedom.vermillion.mod.modules.impl.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import dev.speedom.vermillion.api.events.impl.SendImmediatelyEvent;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.Setting;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CommonPongC2SPacket;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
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
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.junit.Test;

/**
 * 覆盖 PacketCanceler 移植后的配置项兼容、数据包规则匹配、事件取消与放行逻辑。
 */
public class PacketCancelerTest {

    @Test
    public void moduleMetadataAndSettingsPreserved() {
        PacketCanceler module = new PacketCanceler();
        assertEquals("PacketCanceler", module.getName());
        assertEquals(Module.Category.Client, module.getCategory());
        assertSame(module, PacketCanceler.INSTANCE);

        String[] expectedNames = {
                "PlayerMove", "PlayerInput", "PlayerInteractBlock", "PlayerInteractEntity",
                "PlayerInteractItem", "CraftRequest", "UpdateSelectedSlot", "ClickSlot",
                "PickFromInventory", "CreativeInventoryAction", "HandSwing", "TeleportConfirm",
                "KeepAlive", "CommonPong"
        };
        Set<String> settingNames = new HashSet<>();
        for (Setting setting : module.getSettings()) {
            settingNames.add(setting.getName());
        }
        for (String expectedName : expectedNames) {
            assertTrue("缺少原配置项: " + expectedName, settingNames.contains(expectedName));
        }

        // 原模块所有开关默认均为 false
        assertFalse(module.playerMove.getValue());
        assertFalse(module.playerInput.getValue());
        assertFalse(module.playerInteractBlock.getValue());
        assertFalse(module.playerInteractEntity.getValue());
        assertFalse(module.playerInteractItem.getValue());
        assertFalse(module.craftRequest.getValue());
        assertFalse(module.updateSelectedSlot.getValue());
        assertFalse(module.clickSlot.getValue());
        assertFalse(module.pickFromInventory.getValue());
        assertFalse(module.creativeInventoryAction.getValue());
        assertFalse(module.handSwing.getValue());
        assertFalse(module.teleportConfirm.getValue());
        assertFalse(module.keepAlive.getValue());
        assertFalse(module.commonPong.getValue());
    }

    @Test
    public void ruleMappingCoversAllOriginalPacketTypes() {
        Map<PacketCanceler.PacketRule, Class<?>> expected = new EnumMap<>(PacketCanceler.PacketRule.class);
        expected.put(PacketCanceler.PacketRule.PLAYER_MOVE, PlayerMoveC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.PLAYER_INPUT, PlayerInputC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.PLAYER_INTERACT_BLOCK, PlayerInteractBlockC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.PLAYER_INTERACT_ENTITY, PlayerInteractEntityC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.PLAYER_INTERACT_ITEM, PlayerInteractItemC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.CRAFT_REQUEST, CraftRequestC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.UPDATE_SELECTED_SLOT, UpdateSelectedSlotC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.CLICK_SLOT, ClickSlotC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.PICK_FROM_INVENTORY, PickFromInventoryC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.CREATIVE_INVENTORY_ACTION, CreativeInventoryActionC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.HAND_SWING, HandSwingC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.TELEPORT_CONFIRM, TeleportConfirmC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.KEEP_ALIVE, KeepAliveC2SPacket.class);
        expected.put(PacketCanceler.PacketRule.COMMON_PONG, CommonPongC2SPacket.class);

        for (PacketCanceler.PacketRule rule : PacketCanceler.PacketRule.values()) {
            assertSame(rule, PacketCanceler.ruleForClass(expected.get(rule)));
            assertTrue(rule.matches(expected.get(rule)));
        }
        // 子类同样匹配 PlayerMove 规则
        assertSame(PacketCanceler.PacketRule.PLAYER_MOVE,
                PacketCanceler.ruleForClass(PlayerMoveC2SPacket.PositionAndOnGround.class));
        // 非目标数据包不匹配任何规则
        assertNull(PacketCanceler.ruleForClass(CloseHandledScreenC2SPacket.class));
        assertNull(PacketCanceler.ruleForClass(null));
        assertNull(PacketCanceler.ruleFor(null));
    }

    @Test
    public void eachRuleToggleOnlyControlsItsOwnPacketType() {
        PacketCanceler module = new PacketCanceler();
        for (PacketCanceler.PacketRule rule : PacketCanceler.PacketRule.values()) {
            module.setRuleEnabled(rule, true);
            assertTrue(module.isRuleEnabled(rule));
            for (PacketCanceler.PacketRule other : PacketCanceler.PacketRule.values()) {
                assertEquals(other == rule, module.isRuleEnabled(other));
            }
            module.setRuleEnabled(rule, false);
            assertFalse(module.isRuleEnabled(rule));
        }
        assertNull(module.getRuleSetting(null));
    }

    @Test
    public void disabledSettingsAllowPackets() {
        PacketCanceler module = new PacketCanceler();
        for (Packet<?> packet : samplePackets()) {
            SendImmediatelyEvent event = new SendImmediatelyEvent(packet);
            module.onSendImmediately(event);
            assertFalse("默认关闭时不应取消: " + packet.getClass().getSimpleName(), event.isCancelled());
        }
    }

    @Test
    public void enabledSettingsCancelMatchingPackets() {
        PacketCanceler module = new PacketCanceler();
        for (PacketCanceler.PacketRule rule : PacketCanceler.PacketRule.values()) {
            module.setRuleEnabled(rule, true);
        }
        for (Packet<?> packet : samplePackets()) {
            SendImmediatelyEvent event = new SendImmediatelyEvent(packet);
            module.onSendImmediately(event);
            assertTrue("开启对应开关后应取消: " + packet.getClass().getSimpleName(), event.isCancelled());
        }
    }

    @Test
    public void onlyEnabledRuleCancelsAndOthersPassThrough() {
        PacketCanceler module = new PacketCanceler();
        module.keepAlive.setValue(true);

        SendImmediatelyEvent cancelled = new SendImmediatelyEvent(new KeepAliveC2SPacket(1L));
        module.onSendImmediately(cancelled);
        assertTrue(cancelled.isCancelled());

        SendImmediatelyEvent passed = new SendImmediatelyEvent(new CommonPongC2SPacket(1));
        module.onSendImmediately(passed);
        assertFalse(passed.isCancelled());
    }

    @Test
    public void nonTargetAndNullPacketsAlwaysPassThrough() {
        PacketCanceler module = new PacketCanceler();
        for (PacketCanceler.PacketRule rule : PacketCanceler.PacketRule.values()) {
            module.setRuleEnabled(rule, true);
        }

        SendImmediatelyEvent nonTarget = new SendImmediatelyEvent(new CloseHandledScreenC2SPacket(0));
        module.onSendImmediately(nonTarget);
        assertFalse(nonTarget.isCancelled());

        SendImmediatelyEvent nullPacket = new SendImmediatelyEvent(null);
        module.onSendImmediately(nullPacket);
        assertFalse(nullPacket.isCancelled());
        assertFalse(module.shouldCancel(null));
    }

    private static Packet<?>[] samplePackets() {
        return new Packet<?>[]{
                new PlayerMoveC2SPacket.PositionAndOnGround(0.0, 0.0, 0.0, false),
                new PlayerInputC2SPacket(0.0f, 0.0f, false, false),
                new PlayerInteractBlockC2SPacket(Hand.MAIN_HAND,
                        new BlockHitResult(Vec3d.ZERO, Direction.UP, BlockPos.ORIGIN, false), 0),
                new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, 0, 0.0f, 0.0f),
                new UpdateSelectedSlotC2SPacket(0),
                new PickFromInventoryC2SPacket(0),
                new HandSwingC2SPacket(Hand.MAIN_HAND),
                new TeleportConfirmC2SPacket(0),
                new KeepAliveC2SPacket(0L),
                new CommonPongC2SPacket(0)
        };
    }
}

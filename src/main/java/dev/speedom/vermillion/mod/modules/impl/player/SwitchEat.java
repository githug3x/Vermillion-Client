package dev.speedom.vermillion.mod.modules.impl.player;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import java.lang.reflect.Field;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.EntityTrackerUpdateS2CPacket;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;

/**
 * 移植自 Lalahack 的 SwitchEat：把当前武器临时切换为快捷栏金苹果进食，并带 Anti-FakeEat 处理。
 */
public class SwitchEat extends Module {
    public static SwitchEat INSTANCE;

    public final BooleanSetting swordSetting = this.add(new BooleanSetting("Sword", true));
    public final BooleanSetting maceSetting = this.add(new BooleanSetting("Mace", true));
    public final BooleanSetting pickAxeSetting = this.add(new BooleanSetting("PickAxe", true));
    public final BooleanSetting crystalSetting = this.add(new BooleanSetting("Crystal", true));
    public final BooleanSetting totemSetting = this.add(new BooleanSetting("Totem", true));
    public final BooleanSetting antiFakeEatSetting = this.add(new BooleanSetting("AntiFakeEat", false));

    private int countValue = -1;
    private boolean flagValue;
    private int previousSlot = -1;
    private int previousItemCount = -1;
    private long timeValue = 0L;
    private static int trackedEntityId = -1;
    private static final long FAKE_EAT_WINDOW = 1000L;

    public SwitchEat() {
        super("SwitchEat", "Temporarily switches selected combat tools to a golden apple with precise Anti-Fake-Eat.", Module.Category.Player);
        this.setChinese("自动进食");
        INSTANCE = this;
    }

    @Override
    public void onDisable() {
        this.stopEating();
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (event.isPost()) return;
        if (nullCheck()) {
            this.stopEating();
            return;
        }
        if (!this.flagValue) return;
        if (mc.player.isUsingItem() && mc.player.getItemUseTime() >= 31) {
            this.timeValue = System.currentTimeMillis();
        }
        this.updateEatingState();
    }

    @EventListener
    public void onPacketReceive(PacketEvent.Receive event) {
        if (nullCheck() || !this.isOn() || !this.antiFakeEatSetting.getValue() || !this.flagValue) return;
        if (!mc.player.isUsingItem()) return;
        if (!(event.getPacket() instanceof EntityTrackerUpdateS2CPacket packet)) return;
        if (packet.id() != mc.player.getId()) return;
        for (DataTracker.SerializedEntry<?> entry : packet.trackedValues()) {
            if (entry.id() != trackedEntityId) continue;
            Object value = entry.value();
            if (!(value instanceof Byte b)) continue;
            boolean using = (b & 1) != 0;
            if (using || !mc.player.isUsingItem()) continue;
            if (System.currentTimeMillis() - this.timeValue < FAKE_EAT_WINDOW) return;

            int count = 0;
            if (this.previousSlot >= 0 && this.previousSlot < 9) {
                ItemStack stack = mc.player.getInventory().getStack(this.previousSlot);
                if (isGoldenApple(stack)) count = stack.getCount();
            }
            if (this.previousItemCount > 0 && count < this.previousItemCount) {
                this.previousItemCount = count;
                return;
            }
            if (mc.player.getItemUseTime() < 28) {
                this.restartFakeEat();
                return;
            }
        }
    }

    private void restartFakeEat() {
        if (this.flagValue && mc.player != null) {
            mc.execute(this::resetFakeEatState);
        }
    }

    public static boolean isFakeEating() {
        return INSTANCE != null && INSTANCE.isOn() && INSTANCE.flagValue;
    }

    public static boolean isSwapEatingActive() {
        SwitchEat module = INSTANCE;
        return module != null && module.isOn() && module.canStartFakeEat();
    }

    private boolean canStartFakeEat() {
        if (nullCheck() || mc.interactionManager == null || mc.interactionManager.isBreakingBlock() || mc.player.isRiding()) {
            return false;
        }
        if (this.flagValue || isGoldenApple(mc.player.getOffHandStack()) || !this.isAllowedWeapon(mc.player.getMainHandStack())) {
            return false;
        }
        int index = findGoldenAppleSlot();
        if (index == -1) return false;
        this.countValue = mc.player.getInventory().selectedSlot;
        this.flagValue = true;
        this.previousSlot = index;
        this.previousItemCount = mc.player.getInventory().getStack(index).getCount();
        this.switchHotbarSlot(index);
        mc.itemUseCooldown = 4;
        mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
        return true;
    }

    private void updateEatingState() {
        if (!mc.options.useKey.isPressed()) {
            this.stopEating();
        } else if (!isGoldenApple(mc.player.getMainHandStack())) {
            int index = findGoldenAppleSlot();
            if (index == -1) {
                this.stopEating();
            } else {
                this.switchHotbarSlot(index);
                this.previousSlot = index;
                this.previousItemCount = mc.player.getInventory().getStack(index).getCount();
            }
        }
    }

    private boolean isAllowedWeapon(ItemStack stack) {
        return this.swordSetting.getValue() && stack.isIn(ItemTags.SWORDS)
                || this.maceSetting.getValue() && stack.isOf(Items.MACE)
                || this.pickAxeSetting.getValue() && stack.isIn(ItemTags.PICKAXES)
                || this.crystalSetting.getValue() && stack.isOf(Items.END_CRYSTAL)
                || this.totemSetting.getValue() && stack.isOf(Items.TOTEM_OF_UNDYING);
    }

    public static int findGoldenAppleSlot() {
        if (mc.player == null) return -1;
        for (int i = 0; i < 9; ++i) {
            if (mc.player.getInventory().getStack(i).isOf(Items.ENCHANTED_GOLDEN_APPLE)) return i;
        }
        for (int i = 0; i < 9; ++i) {
            if (mc.player.getInventory().getStack(i).isOf(Items.GOLDEN_APPLE)) return i;
        }
        return -1;
    }

    public static boolean isGoldenApple(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.isOf(Items.ENCHANTED_GOLDEN_APPLE) || stack.isOf(Items.GOLDEN_APPLE));
    }

    public void switchHotbarSlot(int index) {
        if (mc.player.getInventory().selectedSlot != index) {
            InventoryUtil.switchToSlot(index);
        }
    }

    public void stopEating() {
        if (!this.flagValue) return;
        if (mc.player != null && this.countValue >= 0 && this.countValue < 9) {
            this.switchHotbarSlot(this.countValue);
        }
        this.countValue = -1;
        this.flagValue = false;
        this.previousSlot = -1;
        this.previousItemCount = -1;
    }

    private void resetFakeEatState() {
        if (mc.player == null) return;
        if (mc.inGameHud != null && mc.inGameHud.getChatHud() != null) {
            mc.inGameHud.getChatHud().addMessage(Text.literal("Detected FakeEat! Restart!").formatted(Formatting.RED));
        }
        mc.player.clearActiveItem();
        mc.itemUseCooldown = 0;
        if (!mc.options.useKey.isPressed()) {
            this.stopEating();
        }
    }

    static {
        try {
            for (Field field : LivingEntity.class.getDeclaredFields()) {
                if (field.getType() != TrackedData.class) continue;
                field.setAccessible(true);
                TrackedData<?> data = (TrackedData<?>) field.get(null);
                if (data != null && data.dataType() == TrackedDataHandlerRegistry.BYTE) {
                    trackedEntityId = data.id();
                    break;
                }
            }
        } catch (Throwable t) {
            trackedEntityId = 8;
        }
    }
}

package dev.speedom.vermillion.mod.modules.impl.mace;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PickFromInventoryC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.PositionAndOnGround;
import net.minecraft.util.Hand;

/**
 * 移植自 Lalahack 的 MaceGod：纯发包序列完成瞬移下落、挥击与复位，制造重锤坠落伤害。
 */
public class MaceGod extends Module {
    public static MaceGod INSTANCE;

    public final SliderSetting aPT = this.add(new SliderSetting("APT", 3, 1, 20));
    public final SliderSetting attackRange = this.add(new SliderSetting("AttackRange", 7.5, 1.0, 20.0, 0.1));
    public final SliderSetting attackDelay = this.add(new SliderSetting("AttackDelay", 1800.0, 0.0, 2000.0, 10.0).setSuffix("ms"));
    public final BooleanSetting switchBypass = this.add(new BooleanSetting("SwitchBypass", true));
    public final SliderSetting absorptionHeight = this.add(new SliderSetting("AbsorptionHeight", 64.0, 1.0, 500.0, 1.0));
    public final SliderSetting normalHeight = this.add(new SliderSetting("NormalHeight", 40.0, 1.0, 500.0, 1.0));
    public final BooleanSetting stepDrop = this.add(new BooleanSetting("StepDrop", false).setParent());
    public final SliderSetting stepHeight = this.add(new SliderSetting("StepHeight", 28.0, 1.0, 100.0, 1.0, this.stepDrop::isOpen));

    private long timeValue = 0L;
    /** 静默切换状态：-1 无、0 快捷栏切槽、1 背包 Pick 交换。 */
    private int swapType = -1;
    private int swapSlot = -1;
    private int swapOriginal = -1;

    public MaceGod() {
        super("MaceGod", "Pure packet sequence Mace instant smash.", Module.Category.Mace);
        this.setChinese("重锤之神");
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        this.timeValue = 0L;
        this.swapType = -1;
        this.swapSlot = -1;
        this.swapOriginal = -1;
    }

    @Override
    public void onDisable() {
        this.revertMace();
        this.timeValue = 0L;
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (event.isPost() || nullCheck() || mc.getNetworkHandler() == null) return;
        if (System.currentTimeMillis() - this.timeValue < this.attackDelay.getValueInt()) return;
        Entity target = this.findTarget();
        if (target == null) return;

        boolean bypass = this.switchBypass.getValue();
        boolean swapped = false;
        try {
            if (bypass) {
                swapped = this.swapToMace();
                if (!swapped) return;
            } else if (mc.player.getMainHandStack().getItem() != Items.MACE) {
                return;
            }
            this.attackTarget(target);
            this.timeValue = System.currentTimeMillis();
        } finally {
            if (swapped) this.revertMace();
        }
    }

    /**
     * 静默切换重锤：快捷栏物品只改选中槽，背包物品用 PickFromInventory 服务端交换，
     * 不使用 clickSlot，不需要打开背包，也不会在物品栏里留下可见位移。
     */
    private boolean swapToMace() {
        if (mc.player.getMainHandStack().getItem() == Items.MACE) return true;
        int slot = InventoryUtil.findItemInventorySlot(Items.MACE);
        if (slot == -1) return false;
        if (slot >= 36) {
            this.swapType = 0;
            this.swapSlot = slot - 36;
            this.swapOriginal = mc.player.getInventory().selectedSlot;
            InventoryUtil.switchToSlot(this.swapSlot);
        } else {
            this.swapType = 1;
            this.swapSlot = slot;
            this.swapOriginal = mc.player.getInventory().selectedSlot;
            mc.getNetworkHandler().sendPacket(new PickFromInventoryC2SPacket(slot));
        }
        return true;
    }

    private void revertMace() {
        if (this.swapSlot != -1) {
            if (this.swapType == 0) {
                InventoryUtil.switchToSlot(this.swapOriginal);
            } else if (this.swapType == 1) {
                mc.getNetworkHandler().sendPacket(new PickFromInventoryC2SPacket(this.swapSlot));
                EntityUtil.syncInventory();
            }
        }
        this.swapType = -1;
        this.swapSlot = -1;
        this.swapOriginal = -1;
    }

    private void attackTarget(Entity entity) {
        double x = mc.player.getX();
        double y = mc.player.getY();
        double z = mc.player.getZ();
        double height = this.hasAbsorption(entity) ? this.absorptionHeight.getValue() : this.normalHeight.getValue();
        int apt = this.aPT.getValueInt();
        for (int i = 0; i < apt; ++i) {
            if (!this.stepDrop.getValue()) {
                double dropY = y - height;
                for (int j = 0; j < 4; ++j) this.sendPos(x, dropY, z);
            } else {
                double step = Math.max(1.0, this.stepHeight.getValue());
                for (double h = step; h < height; h += step) {
                    double dropY = y - h;
                    for (int j = 0; j < 4; ++j) this.sendPos(x, dropY, z);
                }
                double dropY = y - height;
                for (int j = 0; j < 4; ++j) this.sendPos(x, dropY, z);
            }
            this.sendPos(x, y, z);
            mc.getNetworkHandler().sendPacket(PlayerInteractEntityC2SPacket.attack(entity, mc.player.isSneaking()));
            mc.getNetworkHandler().sendPacket(new HandSwingC2SPacket(Hand.MAIN_HAND));
        }
    }

    private void sendPos(double x, double y, double z) {
        mc.getNetworkHandler().sendPacket(new PositionAndOnGround(x, y, z, false));
    }

    private boolean hasAbsorption(Entity entity) {
        if (!(entity instanceof LivingEntity living)) return false;
        return living.getAbsorptionAmount() > 0.0f || living.hasStatusEffect(StatusEffects.ABSORPTION);
    }

    private Entity findTarget() {
        double range = this.attackRange.getValue();
        double rangeSq = range * range;
        PlayerEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive() || player.isSpectator() || player.isCreative()) continue;
            if (Vermillion.FRIEND != null && Vermillion.FRIEND.isFriend(player)) continue;
            double dist = mc.player.squaredDistanceTo(player);
            if (dist > rangeSq || dist >= bestDist) continue;
            bestDist = dist;
            best = player;
        }
        return best;
    }
}

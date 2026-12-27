package dev.speedom.vermillion.mod.modules.impl.combat;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.TotemEvent;
import dev.speedom.vermillion.api.utils.combat.CrystalUtil;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InputRules;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.Module.Category;
import dev.speedom.vermillion.mod.modules.settings.enums.Timing;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.PickaxeItem;
import net.minecraft.item.SwordItem;
import net.minecraft.network.packet.c2s.play.PickFromInventoryC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket.Action;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.UseAction;

public class Offhand extends Module {
   private final EnumSetting<Offhand.OffhandItem> item = this.add(new EnumSetting("Item", Offhand.OffhandItem.Totem));
   private final BooleanSetting safe = this.add(new BooleanSetting("Safe", true).setParent());
   private final SliderSetting safeHealth = this.add(new SliderSetting("Health", 16.0, 0.0, 36.0, 0.1, this.safe::isOpen));
   private final BooleanSetting lethalCrystal = this.add(new BooleanSetting("LethalCrystal", true, this.safe::isOpen));
   private final BooleanSetting gapSwitch = this.add(new BooleanSetting("GapSwitch", true).setParent());
   private final BooleanSetting always = this.add(new BooleanSetting("Always", false, this.gapSwitch::isOpen));
   private final BooleanSetting gapOnTotem = this.add(new BooleanSetting("Gap-Totem", false, this.gapSwitch::isOpen));
   private final BooleanSetting gapOnSword = this.add(new BooleanSetting("Gap-Sword", true, this.gapSwitch::isOpen));
   private final BooleanSetting gapOnPick = this.add(new BooleanSetting("Gap-Pickaxe", false, this.gapSwitch::isOpen));
   private final BooleanSetting mainHandTotem = this.add(new BooleanSetting("MainHandTotem", false).setParent());
   private final SliderSetting slot = this.add(new SliderSetting("Slot", 1.0, 1.0, 9.0, 1.0, this.mainHandTotem::isOpen));
   private final BooleanSetting forceUpdate = this.add(new BooleanSetting("ForceUpdate", false, this.mainHandTotem::isOpen));
   private final BooleanSetting withOffhand = this.add(new BooleanSetting("WithOffhand", false, this.mainHandTotem::isOpen));
   private final EnumSetting<Offhand.SwapMode> swapMode = this.add(new EnumSetting("SwapMode", Offhand.SwapMode.OffhandSwap));
   private final SliderSetting delay = this.add(new SliderSetting("Delay", 50.0, 0.0, 500.0, 1.0));
   private final EnumSetting<Timing> timing = this.add(new EnumSetting("Timing", Timing.All));
   /** 吃完金苹果后，超过该时间没有再次进食则自动还原槽位/物品。 */
   private final SliderSetting revertDelay = this.add(new SliderSetting("RevertDelay", 800.0, 0.0, 5000.0, 50.0,
         () -> this.gapSwitch.getValue()
               && (this.swapMode.is(Offhand.SwapMode.ClickSlot) || this.swapMode.is(Offhand.SwapMode.New))).setSuffix("ms"));
   private final Timer timer = new Timer();
   private final Timer revertTimer = new Timer();
   private boolean pendingRevert;
   private boolean wasEatingGapple;
   private int revertSlot = -1;
   private int gappleHotbarSlot = -1;
   private int swappedInventorySlot = -1;

   public Offhand() {
      super("Offhand", Module.Category.Combat);
      this.setChinese("副手物品");
   }

   @EventListener
   public void totem(TotemEvent event) {
      if (event.getPlayer() == mc.player) {
         if (mc.player.getMainHandStack().getItem() == Items.TOTEM_OF_UNDYING) {
            mc.player.getInventory().removeStack(0);
         } else if (mc.player.getOffHandStack().getItem() == Items.TOTEM_OF_UNDYING) {
            mc.player.getInventory().offHand.set(0, ItemStack.EMPTY);
         }
      }
   }

   private boolean lethalCrystal() {
      if (!this.lethalCrystal.getValue()) {
         return false;
      } else {
         for (Entity entity : Vermillion.THREAD.getEntities()) {
            if (entity instanceof EndCrystalEntity
               && mc.player.distanceTo(entity) <= 12.0F
               && CrystalUtil.calculateDamage(new Vec3d(entity.getX(), entity.getY(), entity.getZ()), mc.player, mc.player)
                  >= EntityUtil.getHealth(mc.player)) {
               return true;
            }
         }
         return false;
      }
   }

   @EventListener
   public void onTick(ClientTickEvent event) {
      if (!nullCheck()) {
         if (!event.isPost()) {
            this.handleGapRevert();
         }
         boolean needsOffhandPause = false;
         if ((!this.timing.is(Timing.Pre) || !event.isPost()) && (!this.timing.is(Timing.Post) || !event.isPre())) {
            if (this.timer.passed(this.delay.getValueInt())) {
               if (EntityUtil.inInventory()) {
                  boolean switchMainHandTotem = mc.player.getOffHandStack().getItem() != Items.TOTEM_OF_UNDYING || this.withOffhand.getValue();
                  boolean unsafe = EntityUtil.getHealth(mc.player) < this.safeHealth.getValue() || this.lethalCrystal();

                  // —— MainHandTotem 逻辑 ——
                  if (this.mainHandTotem.getValue()) {
                     int totemSlot = InventoryUtil.findItemInventorySlot(Items.TOTEM_OF_UNDYING);
                     if (totemSlot != -1 && mc.player.getInventory().getStack(this.slot.getValueInt() - 1).getItem() != Items.TOTEM_OF_UNDYING) {
                        switch ((Offhand.SwapMode)this.swapMode.getValue()) {
                           case New:
                           case ClickSlot:
                              mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, totemSlot, 0, SlotActionType.PICKUP, mc.player);
                              mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, this.slot.getValueInt() - 1 + 36, 0, SlotActionType.PICKUP, mc.player);
                              mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, totemSlot, 0, SlotActionType.PICKUP, mc.player);
                              EntityUtil.syncInventory();
                              break;
                           case OffhandSwap:
                              mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, totemSlot, this.slot.getValueInt() - 1, SlotActionType.SWAP, mc.player);
                              EntityUtil.syncInventory();
                              break;
                           case Pick:
                              int old = mc.player.getInventory().selectedSlot;
                              InventoryUtil.switchToSlot(this.slot.getValueInt() - 1);
                              mc.getNetworkHandler().sendPacket(new PickFromInventoryC2SPacket(totemSlot));
                              InventoryUtil.switchToSlot(old);
                        }
                        if (switchMainHandTotem
                           && (!this.safe.getValue() || unsafe)
                           && (this.slot.getValueInt() - 1 != mc.player.getInventory().selectedSlot || this.forceUpdate.getValue())) {
                           InventoryUtil.switchToSlot(this.slot.getValueInt() - 1);
                        }
                        this.timer.reset();
                        return;
                     }
                  }

                  // —— Safe 模式（低血/致命水晶自动换图腾） ——
                  if (this.safe.getValue()) {
                     if (unsafe) {
                        if (!this.mainHandTotem.getValue() || !switchMainHandTotem) {
                           this.swap(Items.TOTEM_OF_UNDYING);
                           this.timer.reset();
                           return;
                        }
                        int hotBarSlot = InventoryUtil.findItem(Items.TOTEM_OF_UNDYING);
                        if (hotBarSlot != -1 && (hotBarSlot != mc.player.getInventory().selectedSlot || this.forceUpdate.getValue())) {
                           InventoryUtil.switchToSlot(hotBarSlot);
                        }
                     }
                  } else if (this.mainHandTotem.getValue() && switchMainHandTotem) {
                     int hotBarSlot = InventoryUtil.findItem(Items.TOTEM_OF_UNDYING);
                     if (hotBarSlot != -1 && (hotBarSlot != mc.player.getInventory().selectedSlot || this.forceUpdate.getValue())) {
                        InventoryUtil.switchToSlot(hotBarSlot);
                     }
                  }

                  // —— GapSwitch：右键时切换到快捷栏金苹果 ——
                  // ClickSlot：切换当前选中槽位到快捷栏金苹果；其他模式：交换金苹果到副手
                  boolean gapTrigger = this.gapOnSword.getValue() && mc.player.getMainHandStack().getItem() instanceof SwordItem
                     || this.always.getValue()
                        && mc.player.getMainHandStack().getItem() != Items.GOLDEN_APPLE
                        && mc.player.getMainHandStack().getItem() != Items.ENCHANTED_GOLDEN_APPLE
                     || this.gapOnPick.getValue() && mc.player.getMainHandStack().getItem() instanceof PickaxeItem
                     || this.gapOnTotem.getValue() && mc.player.getMainHandStack().getItem() == Items.TOTEM_OF_UNDYING;
                  // 主手持有长矛时禁止右键换苹果，避免使用长矛过程中误切物品
                  if (InputRules.canGapSwitch(gapTrigger, mc.options.useKey.isPressed(), this.gapSwitch.getValue(),
                        SpearHunter.isSimulatingSpear(), this.isHoldingSpear()) && !mc.player.isUsingItem()) {
                     if (!needsOffhandPause) {
                        if (this.swapMode.is(Offhand.SwapMode.ClickSlot)) {
                           int hotbar = this.getGAppleHotbarSlot();
                           if (hotbar != -1) {
                              this.prepareGapRevert(hotbar);
                              InventoryUtil.switchToSlot(hotbar);
                              this.timer.reset();
                              return;
                           }
                        } else if (this.swapMode.is(Offhand.SwapMode.New)) {
                           // New：优先快捷栏金苹果；没有则把背包金苹果换到当前选中槽位
                           int hotbar = this.getGAppleHotbarSlot();
                           if (hotbar != -1) {
                              this.prepareGapRevert(hotbar);
                              InventoryUtil.switchToSlot(hotbar);
                              this.timer.reset();
                              return;
                           }
                           int inventorySlot = this.findGappleInventorySlot();
                           if (inventorySlot != -1) {
                              this.swapGappleToHotbar(inventorySlot);
                              this.timer.reset();
                              return;
                           }
                        } else {
                           this.swap(Items.GOLDEN_APPLE);
                           this.timer.reset();
                           return;
                        }
                     }
                  } else {
                     // —— 常规鬼手（盾牌/紫颂/水晶/图腾/金苹果） ——
                     EnumSetting<Offhand.OffhandItem> item2 = this.item;
                     Offhand.OffhandItem i = (Offhand.OffhandItem)item2.getValue();
                     if (i == Offhand.OffhandItem.Shield) {
                        if (!needsOffhandPause) {
                           this.swap(Items.SHIELD);
                           this.timer.reset();
                        }
                     } else if (i == Offhand.OffhandItem.Chorus) {
                        if (!needsOffhandPause) {
                           this.swap(Items.CHORUS_FRUIT);
                           this.timer.reset();
                        }
                     } else if (i == Offhand.OffhandItem.Crystal) {
                        if (!needsOffhandPause) {
                           this.swap(Items.END_CRYSTAL);
                           this.timer.reset();
                        }
                     } else if (i == Offhand.OffhandItem.Totem) {
                        this.swap(Items.TOTEM_OF_UNDYING);
                        this.timer.reset();
                     } else if (i == Offhand.OffhandItem.Gapple) {
                        if (!needsOffhandPause) {
                           this.swap(Items.GOLDEN_APPLE);
                           this.timer.reset();
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void swap(Item item) {
      int itemSlot = item == Items.GOLDEN_APPLE ? this.getGAppleSlot() : this.findItemInventorySlot(item);
      if (itemSlot != -1) {
         switch ((Offhand.SwapMode)this.swapMode.getValue()) {
            case New:
            case ClickSlot:
               mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, itemSlot, 0, SlotActionType.PICKUP, mc.player);
               mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, 45, 0, SlotActionType.PICKUP, mc.player);
               mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, itemSlot, 0, SlotActionType.PICKUP, mc.player);
               EntityUtil.syncInventory();
               break;
            case OffhandSwap:
               mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, itemSlot, 40, SlotActionType.SWAP, mc.player);
               EntityUtil.syncInventory();
               break;
            case Pick:
               mc.getNetworkHandler().sendPacket(new PickFromInventoryC2SPacket(itemSlot));
               mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(Action.SWAP_ITEM_WITH_OFFHAND, new BlockPos(0, 0, 0), Direction.DOWN, 0));
               mc.getNetworkHandler().sendPacket(new PickFromInventoryC2SPacket(itemSlot));
         }
      }
   }

   private int getGAppleSlot() {
      return this.findItemInventorySlot(Items.ENCHANTED_GOLDEN_APPLE) != -1
         ? this.findItemInventorySlot(Items.ENCHANTED_GOLDEN_APPLE)
         : this.findItemInventorySlot(Items.GOLDEN_APPLE);
   }

   /** ClickSlot 模式右键吃苹果：返回快捷栏中的金苹果槽位（优先附魔金苹果）。 */
   private int getGAppleHotbarSlot() {
      int slot = InventoryUtil.findItem(Items.ENCHANTED_GOLDEN_APPLE);
      return slot != -1 ? slot : InventoryUtil.findItem(Items.GOLDEN_APPLE);
   }

   /** ClickSlot / New 模式：吃完金苹果后，若窗口期内没有再次进食则还原。 */
   private void handleGapRevert() {
      boolean eating = this.isEatingGapple();
      if (eating) {
         this.wasEatingGapple = true;
         this.revertTimer.reset();
      } else if (this.wasEatingGapple) {
         // 进食刚结束，从这一刻开始计算窗口
         this.wasEatingGapple = false;
         this.revertTimer.reset();
      }
      if (!this.pendingRevert || eating || this.wasEatingGapple || mc.player.isUsingItem() || mc.currentScreen != null) {
         return;
      }
      if (!this.revertTimer.passed(this.revertDelay.getValueInt())) {
         return;
      }
      this.revertGapSwitch();
   }

   private boolean isEatingGapple() {
      if (!mc.player.isUsingItem()) {
         return false;
      }
      ItemStack active = mc.player.getActiveItem();
      return active.getItem() == Items.GOLDEN_APPLE || active.getItem() == Items.ENCHANTED_GOLDEN_APPLE;
   }

   private void prepareGapRevert(int hotbar) {
      if (!this.pendingRevert) {
         this.revertSlot = mc.player.getInventory().selectedSlot;
         this.gappleHotbarSlot = hotbar;
         this.swappedInventorySlot = -1;
         this.pendingRevert = true;
      }
      this.revertTimer.reset();
   }

   /** New 模式：把背包里的金苹果与当前选中槽位交换，记录原物品以便还原。 */
   private void swapGappleToHotbar(int inventorySlot) {
      int selected = mc.player.getInventory().selectedSlot;
      this.revertSlot = selected;
      this.gappleHotbarSlot = selected;
      this.swappedInventorySlot = inventorySlot;
      this.pendingRevert = true;
      mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, inventorySlot, selected, SlotActionType.SWAP, mc.player);
      mc.player.getInventory().updateItems();
      EntityUtil.syncInventory();
      this.revertTimer.reset();
   }

   private void revertGapSwitch() {
      if (this.swappedInventorySlot != -1) {
         // 即使玩家已经切到其他槽位，也要把金苹果放回背包、原物品放回原快捷栏槽
         if (this.revertSlot >= 0) {
            mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, this.swappedInventorySlot, this.revertSlot, SlotActionType.SWAP, mc.player);
            mc.player.getInventory().updateItems();
            EntityUtil.syncInventory();
         }
      } else if (this.gappleHotbarSlot != -1 && mc.player.getInventory().selectedSlot == this.gappleHotbarSlot
            && this.revertSlot >= 0 && this.revertSlot != this.gappleHotbarSlot) {
         InventoryUtil.switchToSlot(this.revertSlot);
      }
      this.clearGapRevert();
   }

   private void clearGapRevert() {
      this.pendingRevert = false;
      this.wasEatingGapple = false;
      this.revertSlot = -1;
      this.gappleHotbarSlot = -1;
      this.swappedInventorySlot = -1;
   }

   /** 背包主区域（9~35）中的金苹果容器槽位，优先附魔金苹果。 */
   private int findGappleInventorySlot() {
      int slot = this.findMainInventoryItem(Items.ENCHANTED_GOLDEN_APPLE);
      return slot != -1 ? slot : this.findMainInventoryItem(Items.GOLDEN_APPLE);
   }

   private int findMainInventoryItem(Item item) {
      for (int i = 9; i < 36; i++) {
         if (mc.player.getInventory().getStack(i).getItem() == item) {
            return i;
         }
      }
      return -1;
   }

   @Override
   public void onDisable() {
      this.clearGapRevert();
   }

   /** 主手是否持有长矛类物品：优先用物品使用动作，其次按 id/类名/显示名综合识别。 */
   private boolean isHoldingSpear() {
      ItemStack stack = mc.player.getMainHandStack();
      if (stack.isEmpty()) return false;
      if (stack.getUseAction() == UseAction.SPEAR) return true;
      return InputRules.isSpearLike(Registries.ITEM.getId(stack.getItem()).getPath(),
            Registries.ITEM.getId(stack.getItem()).getNamespace(),
            stack.getItem().getClass().getName(),
            stack.getName().getString());
   }

   @Override
   public String getInfo() {
      return ((Offhand.OffhandItem)this.item.getValue()).name();
   }

   public int findItemInventorySlot(Item item) {
      if (mc.player.getOffHandStack().getItem() == Items.GOLDEN_APPLE && item == Items.GOLDEN_APPLE) {
         return -1;
      }
      if (mc.player.getOffHandStack().getItem() == Items.ENCHANTED_GOLDEN_APPLE
            && (item == Items.GOLDEN_APPLE || item == Items.ENCHANTED_GOLDEN_APPLE)) {
         return -1;
      }
      if (mc.player.getOffHandStack().getItem() == item) {
         return -1;
      }
      switch ((Offhand.SwapMode)this.swapMode.getValue()) {
         case New:
         case ClickSlot:
         case OffhandSwap:
            for (int i = 44; i >= 0; i--) {
               if (mc.player.getInventory().getStack(i).getItem() == item) {
                  return i < 9 ? i + 36 : i;
               }
            }
            break;
         case Pick:
            for (int i = 9; i < mc.player.getInventory().size() + 1; i++) {
               if (mc.player.getInventory().getStack(i).getItem() == item) {
                  return i;
               }
            }
            for (int i = 0; i < 9; i++) {
               if (mc.player.getInventory().getStack(i).getItem() == item) {
                  return i;
               }
            }
      }
      return -1;
   }

   public static enum OffhandItem {
      None,
      Totem,
      Crystal,
      Gapple,
      Shield,
      Chorus;
   }

   public static enum SwapMode {
      ClickSlot,
      OffhandSwap,
      Pick,
      New;
   }
}

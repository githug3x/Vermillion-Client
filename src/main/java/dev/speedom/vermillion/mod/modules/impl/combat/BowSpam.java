package dev.speedom.vermillion.mod.modules.impl.combat;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.item.ArrowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

public class BowSpam extends Module {
   public static BowSpam INSTANCE;
   private final SliderSetting charge = this.add(new SliderSetting("Charge", 5.0, 4.0, 20.0, 1.0));
   private final BooleanSetting onlyWhenHoldingRightClick = this.add(new BooleanSetting("WhenHoldingRightClick", false));
   private final BooleanSetting spamCrossbows = this.add(new BooleanSetting("SpamCrossbows", true));
   private final SliderSetting crossbowDelay = this.add(new SliderSetting("CrossbowDelay", 1.0, 0.0, 20.0, 1.0));
   private final BooleanSetting searchInventory = this.add(new BooleanSetting("SearchInventory", true));
   private boolean wasBow = false;
   private boolean wasHoldingRightClick = false;
   private int ticks = 0;
   private int crossbowSlot = -1;
   private int savedSlot = -1;
   private int crossbowInventorySlot = -1;

   public BowSpam() {
      super("BowSpam", "Automatically fires bows and crossbows.", Category.Combat);
      this.setChinese("自动弓弩连发");
      INSTANCE = this;
   }

   @Override
   public void onEnable() {
      this.wasBow = false;
      this.wasHoldingRightClick = false;
      this.ticks = 0;
      this.crossbowSlot = -1;
      this.savedSlot = -1;
      this.crossbowInventorySlot = -1;
   }

   @Override
   public void onDisable() {
      this.setPressed(false);
      this.releaseCrossbow();
      this.wasBow = false;
      this.wasHoldingRightClick = false;
      this.ticks = 0;
   }

   @EventListener
   public void onUpdate(UpdateEvent event) {
      if (mc.player == null || mc.interactionManager == null) return;

      if (this.spamCrossbows.getValue()) {
         boolean holdingRight = mc.options.useKey.isPressed();
         boolean wantFire = !this.onlyWhenHoldingRightClick.getValue() || holdingRight;
         if (!wantFire) {
            if (this.wasHoldingRightClick) {
               this.setPressed(false);
               this.wasHoldingRightClick = false;
            }
            this.releaseCrossbow();
            return;
         }

         int slot = this.findAnyCrossbowSlot();
         if (slot == -1) {
            this.releaseCrossbow();
         } else if (!mc.player.isUsingItem()) {
            if (this.ticks >= this.crossbowDelay.getValueInt()) {
               this.useCrossbow(slot);
               this.ticks = 0;
            } else {
               this.ticks++;
            }
         } else {
            ItemStack active = mc.player.getActiveItem();
            if (active.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(active)) {
               mc.interactionManager.stopUsingItem(mc.player);
               this.ticks = 0;
            }
         }
      } else {
         this.releaseCrossbow();
         if (!this.hasArrows()) return;

         boolean holdingRight = mc.options.useKey.isPressed();
         if (!this.onlyWhenHoldingRightClick.getValue() || holdingRight) {
            Hand bowHand = this.findBowHand();
            boolean isBow = bowHand != null;
            if (!isBow && this.wasBow) {
               this.setPressed(false);
            }
            this.wasBow = isBow;
            if (!isBow) return;

            if (mc.player.getItemUseTime() >= this.charge.getValueInt()) {
               mc.interactionManager.stopUsingItem(mc.player);
            } else {
               this.setPressed(true);
               if (!mc.player.isUsingItem()) {
                  mc.interactionManager.interactItem(mc.player, bowHand);
               }
            }
            this.wasHoldingRightClick = mc.options.useKey.isPressed();
         } else if (this.wasHoldingRightClick) {
            this.setPressed(false);
            this.wasHoldingRightClick = false;
         }
      }
   }

   private void setPressed(boolean pressed) {
      mc.options.useKey.setPressed(pressed);
   }

   private Hand findBowHand() {
      if (mc.player == null) return null;
      if (mc.player.getMainHandStack().getItem() == Items.BOW) return Hand.MAIN_HAND;
      if (mc.player.getOffHandStack().getItem() == Items.BOW) return Hand.OFF_HAND;
      return null;
   }

   private void releaseCrossbow() {
      if (mc.player != null && mc.interactionManager != null && mc.player.isUsingItem()) {
         mc.interactionManager.stopUsingItem(mc.player);
      }

      if (this.crossbowInventorySlot != -1 && mc.player != null && this.savedSlot != -1) {
         InventoryUtil.inventorySwap(this.crossbowInventorySlot, this.savedSlot);
         this.crossbowInventorySlot = -1;
      }

      if (this.crossbowSlot != -1
         && this.savedSlot != -1
         && mc.player != null
         && mc.player.getInventory().selectedSlot == this.crossbowSlot
         && this.savedSlot != this.crossbowSlot) {
         InventoryUtil.switchToSlot(this.savedSlot);
      }

      this.crossbowSlot = -1;
      this.savedSlot = -1;
   }

   private int findAnyCrossbowSlot() {
      if (mc.player == null) return -1;
      ItemStack offhand = mc.player.getOffHandStack();
      if (offhand != null && !offhand.isEmpty() && offhand.getItem() instanceof CrossbowItem) {
         return 45;
      }
      ItemStack mainhand = mc.player.getMainHandStack();
      if (mainhand != null && !mainhand.isEmpty() && mainhand.getItem() instanceof CrossbowItem) {
         return mc.player.getInventory().selectedSlot;
      }
      int limit = this.searchInventory.getValue() ? 36 : 9;
      for (int i = 0; i < limit; i++) {
         ItemStack stack = mc.player.getInventory().getStack(i);
         if (stack != null && !stack.isEmpty() && stack.getItem() instanceof CrossbowItem) {
            return i;
         }
      }
      return -1;
   }

   private void useCrossbow(int slot) {
      if (mc.player == null || mc.interactionManager == null) return;
      if (slot == 45) {
         mc.interactionManager.interactItem(mc.player, Hand.OFF_HAND);
      } else if (slot == mc.player.getInventory().selectedSlot) {
         mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
      } else if (slot >= 0 && slot < 9) {
         if (this.crossbowSlot == -1) {
            this.savedSlot = mc.player.getInventory().selectedSlot;
         }
         InventoryUtil.switchToSlot(slot);
         this.crossbowSlot = slot;
         mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
      } else if (slot >= 9 && slot < 36) {
         if (this.crossbowInventorySlot == -1) {
            this.savedSlot = mc.player.getInventory().selectedSlot;
            InventoryUtil.inventorySwap(slot, this.savedSlot);
            this.crossbowInventorySlot = slot;
            this.crossbowSlot = mc.player.getInventory().selectedSlot;
         }
         mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
      }
   }

   private boolean hasArrows() {
      if (mc.player == null) return false;
      if (mc.player.isCreative()) return true;
      for (int i = 0; i < 36; i++) {
         if (mc.player.getInventory().getStack(i).getItem() instanceof ArrowItem) {
            return true;
         }
      }
      return mc.player.getOffHandStack().getItem() instanceof ArrowItem;
   }
}

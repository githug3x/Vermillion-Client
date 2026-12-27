package dev.speedom.vermillion.mod.modules.impl.player;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.api.utils.player.MovementUtil;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.Module.Category;
import dev.speedom.vermillion.mod.modules.impl.combat.AutoMend;
import dev.speedom.vermillion.mod.modules.impl.movement.ElytraFly;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.item.ElytraItem;
import net.minecraft.network.packet.c2s.play.PickFromInventoryC2SPacket;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;

public class AutoArmor extends Module {
   public static AutoArmor INSTANCE;
   private final EnumSetting<AutoArmor.EnchantPriority> head = this.add(new EnumSetting("Head", AutoArmor.EnchantPriority.Protection));
   private final EnumSetting<AutoArmor.EnchantPriority> body = this.add(new EnumSetting("Body", AutoArmor.EnchantPriority.Protection));
   private final EnumSetting<AutoArmor.EnchantPriority> tights = this.add(new EnumSetting("Tights", AutoArmor.EnchantPriority.Protection));
   private final EnumSetting<AutoArmor.EnchantPriority> feet = this.add(new EnumSetting("Feet", AutoArmor.EnchantPriority.Protection));
   private final BooleanSetting ignoreCurse = this.add(new BooleanSetting("IgnoreCurse", true));
   private final BooleanSetting noMove = this.add(new BooleanSetting("NoMove", false));
   private final SliderSetting delay = this.add(new SliderSetting("Delay", 3.0, 0.0, 10.0, 1.0));
   private final BooleanSetting autoElytra = this.add(new BooleanSetting("AutoElytra", true));
   private final EnumSetting<AutoArmor.HotbarSwapMode> hotbarSwap = this.add(new EnumSetting("HotbarSwap", AutoArmor.HotbarSwapMode.Swap));
   private final EnumSetting<AutoArmor.InventorySwapMode> inventorySwap = this.add(new EnumSetting("InventorySwap", AutoArmor.InventorySwapMode.ClickSlot));
   private final BooleanSetting armorPreserve = this.add(new BooleanSetting("ArmorPreserve", false).setParent());
   private final SliderSetting preserveThreshold = this.add(new SliderSetting("PreserveThreshold", 10.0, 1.0, 100.0, 1.0, this.armorPreserve::isOpen));
   private int tickDelay = 0;

   public AutoArmor() {
      super("AutoArmor", Module.Category.Player);
      this.setChinese("自动穿甲");
      INSTANCE = this;
   }

   @EventListener
   public void onUpdate(UpdateEvent event) {
      if (mc.player == null || mc.world == null) {
         return;
      }
      if (this.armorPreserve.getValue()) {
         if (AutoMend.INSTANCE.isOn()) {
            if (this.equipFromCrafting()) {
               return;
            }
         } else if (this.checkAndUnequip()) {
            return;
         }
      }
      if (EntityUtil.inInventory()) {
         if (mc.player.playerScreenHandler == mc.player.currentScreenHandler) {
            if (!MovementUtil.isMoving() || !this.noMove.getValue()) {
               if (this.tickDelay > 0) {
                  this.tickDelay--;
               } else {
                  this.tickDelay = this.delay.getValueInt();
                  Map<EquipmentSlot, int[]> armorMap = new HashMap(4);
                  armorMap.put(EquipmentSlot.FEET, new int[]{36, this.getProtection(mc.player.getInventory().getStack(36)), -1, -1});
                  armorMap.put(EquipmentSlot.LEGS, new int[]{37, this.getProtection(mc.player.getInventory().getStack(37)), -1, -1});
                  armorMap.put(EquipmentSlot.CHEST, new int[]{38, this.getProtection(mc.player.getInventory().getStack(38)), -1, -1});
                  armorMap.put(EquipmentSlot.HEAD, new int[]{39, this.getProtection(mc.player.getInventory().getStack(39)), -1, -1});

                  for (int s = 0; s < 36; s++) {
                     if (this.armorPreserve.getValue() && !AutoMend.INSTANCE.isOn() && this.isPreservedArmor(mc.player.getInventory().getStack(s))) {
                        continue;
                     }
                     if ((
                           mc.player.getInventory().getStack(s).getItem() instanceof ArmorItem
                              || mc.player.getInventory().getStack(s).getItem() == Items.ELYTRA
                        )
                        && (
                           mc.player.getInventory().getStack(s).getItem() != Items.ELYTRA
                              || (!ElytraFly.INSTANCE.isOff() || !this.autoElytra.getValue())
                                 && (!ElytraFly.INSTANCE.isOn() || !ElytraFly.INSTANCE.packet.getValue())
                        )) {
                        int protection = this.getProtection(mc.player.getInventory().getStack(s));
                        EquipmentSlot slot = mc.player.getInventory().getStack(s).getItem() instanceof ElytraItem
                           ? EquipmentSlot.CHEST
                           : ((ArmorItem)mc.player.getInventory().getStack(s).getItem()).getSlotType();

                        for (Map.Entry<EquipmentSlot, int[]> e : armorMap.entrySet()) {
                           if (this.autoElytra.getValue() && ElytraFly.INSTANCE.isOn() && e.getKey() == EquipmentSlot.CHEST) {
                              if ((
                                    mc.player.getInventory().getStack(38).isEmpty()
                                       || !(mc.player.getInventory().getStack(38).getItem() instanceof ElytraItem)
                                       || !ElytraItem.isUsable(mc.player.getInventory().getStack(38))
                                 )
                                 && (
                                    e.getValue()[2] == -1
                                       || mc.player.getInventory().getStack(e.getValue()[2]).isEmpty()
                                       || !(mc.player.getInventory().getStack(e.getValue()[2]).getItem() instanceof ElytraItem)
                                       || !ElytraItem.isUsable(mc.player.getInventory().getStack(e.getValue()[2]))
                                 )
                                 && !mc.player.getInventory().getStack(s).isEmpty()
                                 && mc.player.getInventory().getStack(s).getItem() instanceof ElytraItem
                                 && ElytraItem.isUsable(mc.player.getInventory().getStack(s))) {
                                 e.getValue()[2] = s;
                              }
                           } else if (protection > 0 && e.getKey() == slot && protection > e.getValue()[1] && protection > e.getValue()[3]) {
                              e.getValue()[2] = s;
                              e.getValue()[3] = protection;
                           }
                        }
                     }
                  }

                  for (Map.Entry<EquipmentSlot, int[]> equipmentSlotEntry : armorMap.entrySet()) {
                     if (equipmentSlotEntry.getValue()[2] != -1) {
                        if (equipmentSlotEntry.getValue()[2] < 9) {
                           switch ((AutoArmor.HotbarSwapMode)this.hotbarSwap.getValue()) {
                              case Swap:
                                 int armorSlot = 44 - equipmentSlotEntry.getValue()[0];
                                 mc.interactionManager
                                    .clickSlot(mc.player.currentScreenHandler.syncId, armorSlot, equipmentSlotEntry.getValue()[2], SlotActionType.SWAP, mc.player);
                                 EntityUtil.syncInventory();
                                 break;
                              case Switch:
                                 int old = mc.player.getInventory().selectedSlot;
                                 InventoryUtil.switchToSlot(equipmentSlotEntry.getValue()[2]);
                                 sendSequencedPacket(
                                    id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, Vermillion.ROTATION.getLastYaw(), Vermillion.ROTATION.getLastPitch())
                                 );
                                 InventoryUtil.switchToSlot(old);
                           }
                        } else if (mc.player.playerScreenHandler == mc.player.currentScreenHandler) {
                           int armorSlot = 44 - equipmentSlotEntry.getValue()[0];
                           int newArmorSlot = equipmentSlotEntry.getValue()[2];
                           switch ((AutoArmor.InventorySwapMode)this.inventorySwap.getValue()) {
                              case ClickSlot:
                                 mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, newArmorSlot, 0, SlotActionType.PICKUP, mc.player);
                                 mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, armorSlot, 0, SlotActionType.PICKUP, mc.player);
                                 if (equipmentSlotEntry.getValue()[1] != -1) {
                                    mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, newArmorSlot, 0, SlotActionType.PICKUP, mc.player);
                                 }
                                 break;
                              case Pick:
                                 mc.getNetworkHandler().sendPacket(new PickFromInventoryC2SPacket(newArmorSlot));
                                 sendSequencedPacket(
                                    id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, Vermillion.ROTATION.getLastYaw(), Vermillion.ROTATION.getLastPitch())
                                 );
                                 mc.getNetworkHandler().sendPacket(new PickFromInventoryC2SPacket(newArmorSlot));
                           }

                           EntityUtil.syncInventory();
                        }

                        return;
                     }
                  }
               }
            }
         }
      }
   }

   private boolean isPreservedArmor(ItemStack stack) {
      return stack.getItem() instanceof ArmorItem && EntityUtil.getDamagePercent(stack) <= this.preserveThreshold.getValueInt();
   }

   private boolean checkAndUnequip() {
      boolean acted = false;
      for (int i = 5; i <= 8; i++) {
         ItemStack stack = mc.player.playerScreenHandler.slots.get(i).getStack();
         if (!stack.isEmpty() && stack.getItem() instanceof ArmorItem) {
            int durability = EntityUtil.getDamagePercent(stack);
            if (durability <= this.preserveThreshold.getValueInt()) {
               if (this.moveToCrafting(i)) {
                  acted = true;
               }
            }
         }
      }
      return acted;
   }

   private boolean moveToCrafting(int armorSlot) {
      PlayerScreenHandler handler = mc.player.playerScreenHandler;
      ClientPlayerInteractionManager interactionManager = mc.interactionManager;
      int syncId = handler.syncId;
      for (int i = 1; i <= 4; i++) {
         if (handler.slots.get(i).getStack().isEmpty()) {
            interactionManager.clickSlot(syncId, armorSlot, 0, SlotActionType.QUICK_MOVE, mc.player);
            interactionManager.clickSlot(syncId, i, 0, SlotActionType.QUICK_MOVE, mc.player);
            return true;
         }
      }
      for (int i = 9; i <= 40; i++) {
         if (handler.slots.get(i).getStack().isEmpty()) {
            interactionManager.clickSlot(syncId, armorSlot, 0, SlotActionType.QUICK_MOVE, mc.player);
            interactionManager.clickSlot(syncId, i, 0, SlotActionType.QUICK_MOVE, mc.player);
            return true;
         }
      }
      return false;
   }

   private boolean equipFromCrafting() {
      PlayerScreenHandler handler = mc.player.playerScreenHandler;
      ClientPlayerInteractionManager interactionManager = mc.interactionManager;
      int syncId = handler.syncId;
      for (int i = 1; i <= 4; i++) {
         ItemStack stack = handler.slots.get(i).getStack();
         if (stack.isEmpty()) continue;
         int targetSlot = -1;
         if (stack.getItem() instanceof ArmorItem armor) {
            EquipmentSlot slotType = armor.getSlotType();
            switch (slotType) {
               case HEAD:
                  targetSlot = 5;
                  break;
               case CHEST:
                  targetSlot = 6;
                  break;
               case LEGS:
                  targetSlot = 7;
                  break;
               case FEET:
                  targetSlot = 8;
                  break;
            }
         }
         if (targetSlot != -1) {
            ItemStack targetStack = handler.slots.get(targetSlot).getStack();
            if (targetStack.isEmpty() || (targetSlot == 6 && targetStack.getItem() instanceof ElytraItem)) {
               if (!targetStack.isEmpty()) {
                  moveElytraToInventory();
               }
               interactionManager.clickSlot(syncId, i, 0, SlotActionType.QUICK_MOVE, mc.player);
               interactionManager.clickSlot(syncId, targetSlot, 0, SlotActionType.QUICK_MOVE, mc.player);
               return true;
            }
         }
      }
      return false;
   }

   private void moveElytraToInventory() {
      PlayerScreenHandler handler = mc.player.playerScreenHandler;
      ClientPlayerInteractionManager interactionManager = mc.interactionManager;
      int syncId = handler.syncId;
      for (int i = 9; i <= 40; i++) {
         if (handler.slots.get(i).getStack().isEmpty()) {
            interactionManager.clickSlot(syncId, 6, 0, SlotActionType.QUICK_MOVE, mc.player);
            interactionManager.clickSlot(syncId, i, 0, SlotActionType.QUICK_MOVE, mc.player);
            return;
         }
      }
   }

   private int getProtection(ItemStack is) {
      if (is.getItem() instanceof ArmorItem || is.getItem() == Items.ELYTRA) {
         int prot = 0;
         EquipmentSlot slot = is.getItem() instanceof ArmorItem ai ? ai.getSlotType() : EquipmentSlot.BODY;
         if (is.getItem() instanceof ElytraItem) {
            if (!ElytraItem.isUsable(is)) {
               return 0;
            }

            prot = 1;
         }

         int blastMultiplier = 1;
         int protectionMultiplier = 1;
         switch (slot) {
            case HEAD:
               if (this.head.is(AutoArmor.EnchantPriority.Protection)) {
                  protectionMultiplier *= 2;
               } else {
                  blastMultiplier *= 2;
               }
               break;
            case BODY:
               if (this.body.is(AutoArmor.EnchantPriority.Protection)) {
                  protectionMultiplier *= 2;
               } else {
                  blastMultiplier *= 2;
               }
               break;
            case LEGS:
               if (this.tights.is(AutoArmor.EnchantPriority.Protection)) {
                  protectionMultiplier *= 2;
               } else {
                  blastMultiplier *= 2;
               }
               break;
            case FEET:
               if (this.feet.is(AutoArmor.EnchantPriority.Protection)) {
                  protectionMultiplier *= 2;
               } else {
                  blastMultiplier *= 2;
               }
         }

         if (is.hasEnchantments()) {
            ItemEnchantmentsComponent enchants = EnchantmentHelper.getEnchantments(is);
            if (enchants.getEnchantments()
               .contains(mc.world.getRegistryManager().getWrapperOrThrow(Enchantments.PROTECTION.getRegistryRef()).getOptional(Enchantments.PROTECTION).get())) {
               prot += enchants.getLevel(
                     (RegistryEntry)mc.world.getRegistryManager().getWrapperOrThrow(Enchantments.PROTECTION.getRegistryRef()).getOptional(Enchantments.PROTECTION).get()
                  )
                  * protectionMultiplier;
            }

            if (enchants.getEnchantments()
               .contains(mc.world.getRegistryManager().getWrapperOrThrow(Enchantments.BLAST_PROTECTION.getRegistryRef()).getOptional(Enchantments.BLAST_PROTECTION).get())) {
               prot += enchants.getLevel(
                     mc.world
                        .getRegistryManager()
                        .getWrapperOrThrow(Enchantments.BLAST_PROTECTION.getRegistryRef())
                        .getOptional(Enchantments.BLAST_PROTECTION)
                        .get()
                  )
                  * blastMultiplier;
            }

            if (enchants.getEnchantments()
                  .contains(mc.world.getRegistryManager().getWrapperOrThrow(Enchantments.BLAST_PROTECTION.getRegistryRef()).getOptional(Enchantments.BINDING_CURSE).get())
               && this.ignoreCurse.getValue()) {
               prot = -999;
            }
         }

         return (is.getItem() instanceof ArmorItem ? ((ArmorItem)is.getItem()).getProtection() : 0) + prot;
      } else {
         return !is.isEmpty() ? 0 : -1;
      }
   }

   private static enum EnchantPriority {
      Blast,
      Protection;
   }

   public static enum HotbarSwapMode {
      Swap,
      Switch;
   }

   public static enum InventorySwapMode {
      ClickSlot,
      Pick;
   }
}

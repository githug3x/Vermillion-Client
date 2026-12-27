package dev.speedom.vermillion.mod.commands.impl;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.core.impl.PlayerManager;
import dev.speedom.vermillion.mod.commands.Command;
import dev.speedom.vermillion.mod.gui.windows.WindowsScreen;
import dev.speedom.vermillion.mod.gui.windows.impl.ItemSelectWindow;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.item.Items;

public class CleanerCommand extends Command {
   public CleanerCommand() {
      super("cleaner", "[\"\"/name/reset/clear/list] | [add/remove] [name]");
   }

   @Override
   public void runCommand(String[] parameters) {
      if (parameters.length == 0) {
         PlayerManager.screenToOpen = new WindowsScreen(new ItemSelectWindow(Vermillion.CLEANER));
      } else {
         String var2 = parameters[0];
         switch (var2) {
            case "reset":
               Vermillion.CLEANER.clear();
               Vermillion.CLEANER.add(Items.NETHERITE_SWORD.getTranslationKey());
               Vermillion.CLEANER.add(Items.NETHERITE_PICKAXE.getTranslationKey());
               Vermillion.CLEANER.add(Items.NETHERITE_HELMET.getTranslationKey());
               Vermillion.CLEANER.add(Items.NETHERITE_CHESTPLATE.getTranslationKey());
               Vermillion.CLEANER.add(Items.NETHERITE_LEGGINGS.getTranslationKey());
               Vermillion.CLEANER.add(Items.NETHERITE_BOOTS.getTranslationKey());
               Vermillion.CLEANER.add(Items.OBSIDIAN.getTranslationKey());
               Vermillion.CLEANER.add(Items.ENDER_CHEST.getTranslationKey());
               Vermillion.CLEANER.add(Items.ENDER_PEARL.getTranslationKey());
               Vermillion.CLEANER.add(Items.ENCHANTED_GOLDEN_APPLE.getTranslationKey());
               Vermillion.CLEANER.add(Items.EXPERIENCE_BOTTLE.getTranslationKey());
               Vermillion.CLEANER.add(Items.COBWEB.getTranslationKey());
               Vermillion.CLEANER.add(Items.POTION.getTranslationKey());
               Vermillion.CLEANER.add(Items.SPLASH_POTION.getTranslationKey());
               Vermillion.CLEANER.add(Items.TOTEM_OF_UNDYING.getTranslationKey());
               Vermillion.CLEANER.add(Items.END_CRYSTAL.getTranslationKey());
               Vermillion.CLEANER.add(Items.ELYTRA.getTranslationKey());
               Vermillion.CLEANER.add(Items.FLINT_AND_STEEL.getTranslationKey());
               Vermillion.CLEANER.add(Items.PISTON.getTranslationKey());
               Vermillion.CLEANER.add(Items.STICKY_PISTON.getTranslationKey());
               Vermillion.CLEANER.add(Items.REDSTONE_BLOCK.getTranslationKey());
               Vermillion.CLEANER.add(Items.GLOWSTONE.getTranslationKey());
               Vermillion.CLEANER.add(Items.RESPAWN_ANCHOR.getTranslationKey());
               Vermillion.CLEANER.add(Items.ANVIL.getTranslationKey());
               this.sendChatMessage("§fItems list got reset");
               return;
            case "clear":
               Vermillion.CLEANER.getList().clear();
               this.sendChatMessage("§fItems list got clear");
               return;
            case "list":
               if (Vermillion.CLEANER.getList().isEmpty()) {
                  this.sendChatMessage("§fItems list is empty");
                  return;
               }

               for (String name : Vermillion.CLEANER.getList()) {
                  this.sendChatMessage("§a" + name);
               }

               return;
            case "add":
               if (parameters.length == 2) {
                  Vermillion.CLEANER.add(parameters[1]);
                  this.sendChatMessage("§f" + parameters[1] + (Vermillion.CLEANER.inList(parameters[1]) ? " §ahas been added" : " §chas been removed"));
                  return;
               }

               this.sendUsage();
               return;
            case "remove":
               if (parameters.length == 2) {
                  Vermillion.CLEANER.remove(parameters[1]);
                  this.sendChatMessage("§f" + parameters[1] + (Vermillion.CLEANER.inList(parameters[1]) ? " §ahas been added" : " §chas been removed"));
                  return;
               }

               this.sendUsage();
               return;
            default:
               if (parameters.length == 1) {
                  this.sendChatMessage("§f" + parameters[0] + (Vermillion.CLEANER.inList(parameters[0]) ? " §ais in whitelist" : " §cisn't in whitelist"));
               } else {
                  this.sendUsage();
               }
         }
      }
   }

   @Override
   public String[] getAutocorrect(int count, List<String> seperated) {
      if (count != 1) {
         return null;
      } else {
         String input = ((String)seperated.getLast()).toLowerCase();
         List<String> correct = new ArrayList();

         for (String x : List.of("add", "remove", "list", "reset", "clear")) {
            if (input.equalsIgnoreCase(Vermillion.getPrefix() + "cleaner") || x.toLowerCase().startsWith(input)) {
               correct.add(x);
            }
         }

         int numCmds = correct.size();
         String[] commands = new String[numCmds];
         int i = 0;

         for (String xx : correct) {
            commands[i++] = xx;
         }

         return commands;
      }
   }
}

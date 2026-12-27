package dev.speedom.vermillion.mod.commands.impl;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.core.impl.PlayerManager;
import dev.speedom.vermillion.mod.commands.Command;
import dev.speedom.vermillion.mod.gui.windows.WindowsScreen;
import dev.speedom.vermillion.mod.gui.windows.impl.ItemSelectWindow;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.item.Items;

public class TradeCommand extends Command {
   public TradeCommand() {
      super("trade", "[\"\"/name/reset/clear/list] | [add/remove] [name]");
   }

   @Override
   public void runCommand(String[] parameters) {
      if (parameters.length == 0) {
         PlayerManager.screenToOpen = new WindowsScreen(new ItemSelectWindow(Vermillion.TRADE));
      } else {
         String var2 = parameters[0];
         switch (var2) {
            case "reset":
               Vermillion.TRADE.clear();
               Vermillion.TRADE.add(Items.ENCHANTED_BOOK.getTranslationKey());
               Vermillion.TRADE.add(Items.DIAMOND_BLOCK.getTranslationKey());
               this.sendChatMessage("§fItems list got reset");
               return;
            case "clear":
               Vermillion.TRADE.clear();
               this.sendChatMessage("§fItems list got clear");
               return;
            case "list":
               if (Vermillion.TRADE.getList().isEmpty()) {
                  this.sendChatMessage("§fItems list is empty");
                  return;
               }

               for (String name : Vermillion.TRADE.getList()) {
                  this.sendChatMessage("§a" + name);
               }

               return;
            case "add":
               if (parameters.length == 2) {
                  Vermillion.TRADE.add(parameters[1]);
                  this.sendChatMessage("§f" + parameters[1] + (Vermillion.TRADE.inWhitelist(parameters[1]) ? " §ahas been added" : " §chas been removed"));
                  return;
               }

               this.sendUsage();
               return;
            case "remove":
               if (parameters.length == 2) {
                  Vermillion.TRADE.remove(parameters[1]);
                  this.sendChatMessage("§f" + parameters[1] + (Vermillion.TRADE.inWhitelist(parameters[1]) ? " §ahas been added" : " §chas been removed"));
                  return;
               }

               this.sendUsage();
               return;
            default:
               if (parameters.length == 1) {
                  this.sendChatMessage("§f" + parameters[0] + (Vermillion.TRADE.inWhitelist(parameters[0]) ? " §ais in whitelist" : " §cisn't in whitelist"));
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
            if (input.equalsIgnoreCase(Vermillion.getPrefix() + "trade") || x.toLowerCase().startsWith(input)) {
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

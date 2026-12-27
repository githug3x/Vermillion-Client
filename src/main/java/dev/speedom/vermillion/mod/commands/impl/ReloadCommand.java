package dev.speedom.vermillion.mod.commands.impl;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.core.impl.ConfigManager;
import dev.speedom.vermillion.mod.commands.Command;
import java.util.List;

public class ReloadCommand extends Command {
   public ReloadCommand() {
      super("reload", "");
   }

   @Override
   public void runCommand(String[] parameters) {
      this.sendChatMessage("§fReloading..");
      Vermillion.CONFIG = new ConfigManager();
      Vermillion.CONFIG.load();
      Vermillion.CLEANER.read();
      Vermillion.XRAY.read();
      Vermillion.TRADE.read();
      Vermillion.FRIEND.read();
   }

   @Override
   public String[] getAutocorrect(int count, List<String> seperated) {
      return null;
   }
}

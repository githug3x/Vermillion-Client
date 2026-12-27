package dev.speedom.vermillion.mod.commands.impl;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.core.Manager;
import dev.speedom.vermillion.core.impl.ConfigManager;
import dev.speedom.vermillion.mod.commands.Command;
import dev.speedom.vermillion.mod.modules.impl.client.Fonts;
import java.io.File;
import java.util.List;

public class LoadCommand extends Command {
   public LoadCommand() {
      super("load", "[config]");
   }

   @Override
   public void runCommand(String[] parameters) {
      if (parameters.length == 0) {
         this.sendUsage();
      } else {
         this.sendChatMessage("§fLoading..");
         ConfigManager.options = Manager.getFile("cfg" + File.separator + parameters[0] + ".cfg");
         Vermillion.CONFIG = new ConfigManager();
         Vermillion.CONFIG.load();
         ConfigManager.options = Manager.getFile("options.txt");
         Vermillion.save();
         Fonts.INSTANCE.refresh();
      }
   }

   @Override
   public String[] getAutocorrect(int count, List<String> seperated) {
      return null;
   }
}

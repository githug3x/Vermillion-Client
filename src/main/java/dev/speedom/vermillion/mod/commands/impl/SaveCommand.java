package dev.speedom.vermillion.mod.commands.impl;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.core.Manager;
import dev.speedom.vermillion.core.impl.ConfigManager;
import dev.speedom.vermillion.mod.commands.Command;
import java.io.File;
import java.util.List;

public class SaveCommand extends Command {
   public SaveCommand() {
      super("save", "");
   }

   @Override
   public void runCommand(String[] parameters) {
      if (parameters.length == 1) {
         this.sendChatMessage("§fSaving config named " + parameters[0]);
         File folder = new File(mc.runDirectory.getPath() + File.separator + "Vermillion".toLowerCase() + File.separator + "cfg");
         if (!folder.exists()) {
            folder.mkdirs();
         }

         ConfigManager.options = Manager.getFile("cfg" + File.separator + parameters[0] + ".cfg");
         Vermillion.save();
         ConfigManager.options = Manager.getFile("options.txt");
      } else {
         this.sendChatMessage("§fSaving..");
      }

      Vermillion.save();
   }

   @Override
   public String[] getAutocorrect(int count, List<String> seperated) {
      return null;
   }
}

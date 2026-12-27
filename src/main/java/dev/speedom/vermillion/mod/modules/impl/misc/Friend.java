package dev.speedom.vermillion.mod.modules.impl.misc;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.Module.Category;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;

public class Friend extends Module {
   public static Friend INSTANCE;

   public Friend() {
      super("Friend", Module.Category.Misc);
      this.setChinese("好友");
      INSTANCE = this;
   }

   @Override
   public void onEnable() {
      if (nullCheck()) {
         this.disable();
      } else {
         if (mc.crosshairTarget instanceof EntityHitResult entityHitResult && entityHitResult.getEntity() instanceof PlayerEntity player) {
            Vermillion.FRIEND.friend(player);
         }

         this.disable();
      }
   }
}

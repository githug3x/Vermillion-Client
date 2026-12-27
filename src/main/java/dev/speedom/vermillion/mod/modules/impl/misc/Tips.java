package dev.speedom.vermillion.mod.modules.impl.misc;

import dev.speedom.vermillion.Vermillion;
import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.DeathEvent;
import dev.speedom.vermillion.api.events.impl.EntitySpawnEvent;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.events.impl.RemoveEntityEvent;
import dev.speedom.vermillion.api.events.impl.TotemEvent;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.player.EntityUtil;
import dev.speedom.vermillion.api.utils.player.InventoryUtil;
import dev.speedom.vermillion.api.utils.render.TextUtil;
import dev.speedom.vermillion.core.impl.CommandManager;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.client.ClientSetting;
import dev.speedom.vermillion.mod.modules.impl.client.ClientSetting.Style;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;

import java.awt.Color;
import java.text.DecimalFormat;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

public class Tips extends Module {
    public static Tips INSTANCE;
    public final BooleanSetting visualRange = this.add(new BooleanSetting("VisualRange", false).setParent());
    public final BooleanSetting friends = this.add(new BooleanSetting("Friends", false, this.visualRange::isOpen));
    public final BooleanSetting playSound = this.add(new BooleanSetting("PlaySound", true, this.visualRange::isOpen));
    public final BooleanSetting popCounter = this.add(new BooleanSetting("PopCounter", true));
    public final BooleanSetting deathCoords = this.add(new BooleanSetting("DeathCoords", true));
    public final BooleanSetting serverLag = this.add(new BooleanSetting("ServerLag", true));
    public final BooleanSetting lagBack = this.add(new BooleanSetting("LagBack", true));
    public final BooleanSetting potion = this.add(new BooleanSetting("AutoPotion", true).setParent());
    public final BooleanSetting resistanceLevelCheck = this.add(new BooleanSetting("ResistanceLevelCheck", true, this.potion::isOpen));
    public final BooleanSetting totemDisplay = this.add(new BooleanSetting("TotemDisplay", true, this.potion::isOpen));
    private final SliderSetting xOffset = this.add(new SliderSetting("XOffset", 0, -500, 500, this.potion::isOpen));
    private final SliderSetting yOffset = this.add(new SliderSetting("YOffset", 0, -200, 200, this.potion::isOpen));
    private final ColorSetting potionColor = this.add(new ColorSetting("PotionColor", new Color(-1), this.potion::isOpen).injectBoolean(false));
    public final BooleanSetting headTrap = this.add(new BooleanSetting("HeadTrap", true));

    // ========== 低护甲警告 ==========
    public final BooleanSetting lowArmorWarning = this.add(new BooleanSetting("LowArmorWarning", false).setParent());
    private final SliderSetting armorWarningThreshold = this.add(new SliderSetting("ArmorWarningThreshold", 20.0, 0.0, 500.0, 1.0, this.lowArmorWarning::isOpen));
    private final SliderSetting armorWarningScale = this.add(new SliderSetting("ArmorWarningScale", 1.5, 0.5, 3.0, 0.1, this.lowArmorWarning::isOpen));
    private final SliderSetting armorWarningPosX = this.add(new SliderSetting("ArmorWarningPosX", 0.0, -1000.0, 1000.0, 1.0, this.lowArmorWarning::isOpen));
    private final SliderSetting armorWarningPosY = this.add(new SliderSetting("ArmorWarningPosY", 0.0, -1000.0, 1000.0, 1.0, this.lowArmorWarning::isOpen));

    // ========== 低血量警告 ==========
    public final BooleanSetting lowHealthWarning = this.add(new BooleanSetting("LowHealthWarning", false).setParent());
    private final SliderSetting healthWarningThreshold = this.add(new SliderSetting("HealthWarningThreshold", 6.0, 0.0, 36.0, 0.5, this.lowHealthWarning::isOpen));
    private final SliderSetting healthWarningScale = this.add(new SliderSetting("HealthWarningScale", 1.5, 0.5, 3.0, 0.1, this.lowHealthWarning::isOpen));
    private final SliderSetting healthWarningPosX = this.add(new SliderSetting("HealthWarningPosX", 0.0, -1000.0, 1000.0, 1.0, this.lowHealthWarning::isOpen));
    private final SliderSetting healthWarningPosY = this.add(new SliderSetting("HealthWarningPosY", 0.0, -1000.0, 1000.0, 1.0, this.lowHealthWarning::isOpen));

    // ========== 物品预警 ==========
    public final BooleanSetting itemAlert = this.add(new BooleanSetting("ItemAlert", false).setParent());
    private final BooleanSetting totemAlert = this.add(new BooleanSetting("TotemAlert", true, this.itemAlert::isOpen));
    private final SliderSetting totemThreshold = this.add(new SliderSetting("TotemThreshold", 2.0, 1.0, 10.0, 1.0, () -> this.itemAlert.isOpen() && this.totemAlert.getValue()));
    private final BooleanSetting potionAlert = this.add(new BooleanSetting("PotionAlert", true, this.itemAlert::isOpen));
    private final SliderSetting potionThreshold = this.add(new SliderSetting("PotionThreshold", 4.0, 1.0, 20.0, 1.0, () -> this.itemAlert.isOpen() && this.potionAlert.getValue()));
    private final BooleanSetting armorAlert = this.add(new BooleanSetting("ArmorAlert", false, this.itemAlert::isOpen));
    private final SliderSetting armorThreshold = this.add(new SliderSetting("ArmorThreshold", 30.0, 1.0, 100.0, 1.0, () -> this.itemAlert.isOpen() && this.armorAlert.getValue()));
    private final BooleanSetting armorSmart = this.add(new BooleanSetting("ArmorSmart", true, () -> this.itemAlert.isOpen() && this.armorAlert.getValue()));
    private final SliderSetting armorRange = this.add(new SliderSetting("ArmorRange", 8.0, 1.0, 32.0, 1.0, () -> this.itemAlert.isOpen() && this.armorAlert.getValue() && this.armorSmart.getValue()));
    private final SliderSetting volume = this.add(new SliderSetting("Volume", 1.0, 0.1, 2.0, 0.1, this.itemAlert::isOpen));
    private final SliderSetting cooldown = this.add(new SliderSetting("Cooldown", 5000, 0, 30000, this.itemAlert::isOpen));

    private long lastTotemAlertTime;
    private long lastPotionAlertTime;
    private long lastArmorAlertTime;
    private boolean wasTotemLow;
    private boolean wasPotionLow;
    private boolean wasArmorLow;
    private static final int WARNING_COLOR = Color.RED.getRGB();

    final DecimalFormat df = new DecimalFormat("0.0");
    final int color = new Color(190, 0, 0).getRGB();
    private final Timer lagTimer = new Timer();
    private final Timer lagBackTimer = new Timer();
    int turtles = 0;
    int totemCount = 0;

    private long headTrapLastFlashTime = 0;

    public Tips() {
        super("Tips", Module.Category.Misc);
        this.setChinese("提示");
        INSTANCE = this;
    }

    @EventListener
    public void onAddEntity(EntitySpawnEvent event) {
        if (this.visualRange.getValue() && event.getEntity() instanceof PlayerEntity && event.getEntity().getDisplayName() != null) {
            String playerName = event.getEntity().getDisplayName().getString();
            boolean isFriend = Vermillion.FRIEND.isFriend(playerName);
            if ((!isFriend || this.friends.getValue()) && event.getEntity() != mc.player) {
                CommandManager.sendMessageId(
                        (isFriend ? Formatting.AQUA + playerName : Formatting.WHITE + playerName) + "§f entered your visual range.",
                        event.getEntity().getId() + 777
                );
                if (this.playSound.getValue()) {
                    mc.world.playSound(mc.player, mc.player.getBlockPos(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 100.0F, 1.9F);
                }
            }
        }
    }

    @EventListener
    public void onRemoveEntity(RemoveEntityEvent event) {
        if (this.visualRange.getValue() && event.getEntity() instanceof PlayerEntity && event.getEntity().getDisplayName() != null) {
            String playerName = event.getEntity().getDisplayName().getString();
            boolean isFriend = Vermillion.FRIEND.isFriend(playerName);
            if ((!isFriend || this.friends.getValue()) && event.getEntity() != mc.player) {
                CommandManager.sendMessageId(
                        (isFriend ? Formatting.AQUA + playerName : Formatting.WHITE + playerName) + "§f left your visual range.",
                        event.getEntity().getId() + 777
                );
                if (this.playSound.getValue()) {
                    mc.world.playSound(mc.player, mc.player.getBlockPos(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 100.0F, 1.9F);
                }
            }
        }
    }

    @EventListener
    public void onUpdate(UpdateEvent event) {
        if (this.potion.getValue()) {
            this.turtles = InventoryUtil.getPotionCount(StatusEffects.RESISTANCE.value());
            this.totemCount = InventoryUtil.getItemCount(Items.TOTEM_OF_UNDYING);
        }
        if (nullCheck()) {
            return;
        }
        if (!this.itemAlert.getValue()) {
            this.wasTotemLow = false;
            this.wasPotionLow = false;
            this.wasArmorLow = false;
            return;
        }
        long currentTimeMillis = System.currentTimeMillis();
        long n = (long) this.cooldown.getValueInt();
        if (this.totemAlert.getValue()) {
            int itemCount = InventoryUtil.getItemCount(Items.TOTEM_OF_UNDYING);
            boolean totemLow = itemCount > 0 && itemCount <= this.totemThreshold.getValueInt();
            if (totemLow && !this.wasTotemLow && currentTimeMillis - this.lastTotemAlertTime > n) {
                this.playAlert("Low Totems: " + itemCount);
                this.lastTotemAlertTime = currentTimeMillis;
            }
            this.wasTotemLow = totemLow;
        } else {
            this.wasTotemLow = false;
        }

        if (this.potionAlert.getValue()) {
            int potionCount = InventoryUtil.getItemCount(Items.SPLASH_POTION)
                    + InventoryUtil.getItemCount(Items.LINGERING_POTION)
                    + InventoryUtil.getItemCount(Items.EXPERIENCE_BOTTLE);
            boolean potionLow = potionCount > 0 && potionCount <= this.potionThreshold.getValueInt();
            if (potionLow && !this.wasPotionLow && currentTimeMillis - this.lastPotionAlertTime > n) {
                this.playAlert("Low Potions: " + potionCount);
                this.lastPotionAlertTime = currentTimeMillis;
            }
            this.wasPotionLow = potionLow;
        } else {
            this.wasPotionLow = false;
        }

        if (this.armorAlert.getValue() && (!this.armorSmart.getValue() || this.hasNearbyEnemy())) {
            int minDamagePercent = 100;
            for (ItemStack stack : mc.player.getArmorItems()) {
                if (stack != null && !stack.isEmpty() && stack.getMaxDamage() > 0) {
                    int damagePercent = EntityUtil.getDamagePercent(stack);
                    if (damagePercent < minDamagePercent) {
                        minDamagePercent = damagePercent;
                    }
                }
            }
            boolean armorLow = minDamagePercent <= this.armorThreshold.getValueInt();
            if (armorLow && !this.wasArmorLow && currentTimeMillis - this.lastArmorAlertTime > n) {
                this.playAlert("Low Armor: " + minDamagePercent);
                this.lastArmorAlertTime = currentTimeMillis;
            }
            this.wasArmorLow = armorLow;
        } else if (!this.armorAlert.getValue()) {
            this.wasArmorLow = false;
        }
    }

    private boolean hasNearbyEnemy() {
        double rangeSq = this.armorRange.getValue() * this.armorRange.getValue();
        for (PlayerEntity entity : mc.world.getPlayers()) {
            if (entity != mc.player && entity.isAlive() && !Vermillion.FRIEND.isFriend(entity) && mc.player.squaredDistanceTo(entity) <= rangeSq) {
                return true;
            }
        }
        return false;
    }

    private void playAlert(String message) {
        this.sendMessage(message);
        mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_NOTE_BLOCK_BELL, this.volume.getValueFloat()));
    }

    @Override
    public void onDisable() {
        this.wasTotemLow = false;
        this.wasPotionLow = false;
        this.wasArmorLow = false;
    }

    @EventListener
    public void onPacketEvent(PacketEvent.Receive event) {
        this.lagTimer.reset();
        if (event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            this.lagBackTimer.reset();
        }
    }

    @Override
    public void onRender2D(DrawContext drawContext, float tickDelta) {
        if (this.serverLag.getValue() && this.lagTimer.passedS(1.4)) {
            String text = "Server not responding (" + this.df.format(this.lagTimer.getMs() / 1000.0) + "s)";
            drawContext.drawText(mc.textRenderer, text, mc.getWindow().getScaledWidth() / 2 - mc.textRenderer.getWidth(text) / 2, 10 + 9, this.color, true);
        }

        if (this.lagBack.getValue() && !this.lagBackTimer.passedS(1.5)) {
            String text = "Lagback (" + this.df.format((1500L - this.lagBackTimer.getMs()) / 1000.0) + "s)";
            drawContext.drawText(mc.textRenderer, text, mc.getWindow().getScaledWidth() / 2 - mc.textRenderer.getWidth(text) / 2, 10 + 9 * 2, this.color, true);
        }

        if (this.potion.getValue()) {
            StringBuilder stringBuilder = new StringBuilder();
            if (this.turtles > 0) {
                stringBuilder.append("§e").append(this.turtles);
            }
            if (this.totemDisplay.getValue() && this.totemCount > 0) {
                if (!stringBuilder.isEmpty()) {
                    stringBuilder.append(" ");
                }
                stringBuilder.append("§6").append(this.totemCount);
            }

            if (mc.player.hasStatusEffect(StatusEffects.RESISTANCE)
                    && (!this.resistanceLevelCheck.getValue() || mc.player.getStatusEffect(StatusEffects.RESISTANCE).getAmplifier() > 0)) {
                if (!stringBuilder.isEmpty()) {
                    stringBuilder.append(" ");
                }
                stringBuilder.append("§9").append(mc.player.getStatusEffect(StatusEffects.RESISTANCE).getDuration() / 20 + 1);
            }

            if (mc.player.hasStatusEffect(StatusEffects.STRENGTH)) {
                if (!stringBuilder.isEmpty()) {
                    stringBuilder.append(" ");
                }
                stringBuilder.append("§4").append(mc.player.getStatusEffect(StatusEffects.STRENGTH).getDuration() / 20 + 1);
            }

            if (mc.player.hasStatusEffect(StatusEffects.SPEED)) {
                if (!stringBuilder.isEmpty()) {
                    stringBuilder.append(" ");
                }
                stringBuilder.append("§b").append(mc.player.getStatusEffect(StatusEffects.SPEED).getDuration() / 20 + 1);
            }

            if (mc.player.hasStatusEffect(StatusEffects.SLOW_FALLING)) {
                if (!stringBuilder.isEmpty()) {
                    stringBuilder.append(" ");
                }
                stringBuilder.append("§7").append(mc.player.getStatusEffect(StatusEffects.SLOW_FALLING).getDuration() / 20 + 1);
            }

            String text = stringBuilder.toString();
            int renderColor = -1;
            if (potionColor.booleanValue) {
                text = Formatting.strip(text);
                renderColor = potionColor.getValue().getRGB();
            }

            int x = mc.getWindow().getScaledWidth() / 2 - mc.textRenderer.getWidth(text) / 2 + this.xOffset.getValueInt();
            int y = mc.getWindow().getScaledHeight() / 2 + 9 - this.yOffset.getValueInt();
            drawContext.drawText(mc.textRenderer, text, x, y, renderColor, true);
        }

        // HeadTrap 闪烁警告
        if (this.headTrap.getValue() && isHeadBlocked()) {
            drawHeadTrapWarning(drawContext);
        }

        if (this.lowArmorWarning.getValue() && mc.player != null) {
            drawLowArmorWarning(drawContext);
        }

        if (this.lowHealthWarning.getValue() && mc.player != null) {
            drawLowHealthWarning(drawContext);
        }
    }

    private void drawLowArmorWarning(DrawContext drawContext) {
        int minDurability = Integer.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            ItemStack armorStack = mc.player.getInventory().getArmorStack(i);
            if (armorStack != null && !armorStack.isEmpty()) {
                int durability = armorStack.getMaxDamage() - armorStack.getDamage();
                if (durability < minDurability) {
                    minDurability = durability;
                }
            }
        }
        if (minDurability != Integer.MAX_VALUE && minDurability <= (int) this.armorWarningThreshold.getValue()) {
            float screenWidth = (float) mc.getWindow().getScaledWidth();
            float screenHeight = (float) mc.getWindow().getScaledHeight();
            float scale = this.armorWarningScale.getValueFloat();
            String text = "Your armor durability is too low!";
            float x = screenWidth / 2.0F / scale - TextUtil.getWidth(text) / 2.0F + (float) this.armorWarningPosX.getValue() / scale;
            float y = screenHeight / 2.0F / scale + (float) this.armorWarningPosY.getValue() / scale;
            MatrixStack matrices = drawContext.getMatrices();
            matrices.push();
            matrices.scale(scale, scale, 1.0F);
            TextUtil.drawString(drawContext, text, (double) x, (double) y, WARNING_COLOR, false, true);
            matrices.pop();
        }
    }

    private void drawLowHealthWarning(DrawContext drawContext) {
        if (!(mc.player.getHealth() + mc.player.getAbsorptionAmount() > (float) this.healthWarningThreshold.getValue())) {
            float screenWidth = (float) mc.getWindow().getScaledWidth();
            float screenHeight = (float) mc.getWindow().getScaledHeight();
            float scale = this.healthWarningScale.getValueFloat();
            String text = "Your health is too low!";
            float x = screenWidth / 2.0F / scale - TextUtil.getWidth(text) / 2.0F + (float) this.healthWarningPosX.getValue() / scale;
            float y = screenHeight / 2.0F / scale + (float) this.healthWarningPosY.getValue() / scale;
            MatrixStack matrices = drawContext.getMatrices();
            matrices.push();
            matrices.scale(scale, scale, 1.0F);
            TextUtil.drawString(drawContext, text, (double) x, (double) y, WARNING_COLOR, false, true);
            matrices.pop();
        }
    }

    private void drawHeadTrapWarning(DrawContext drawContext) {
        String text = "HeadTrap!";
        int screenWidth = mc.getWindow().getScaledWidth();
        int screenHeight = mc.getWindow().getScaledHeight();
        int textWidth = mc.textRenderer.getWidth(text);

        int x = (screenWidth - textWidth) / 2 + this.xOffset.getValueInt();
        int y = ((screenHeight / 2) + 9) - this.yOffset.getValueInt() + 10;

        long currentTime = System.currentTimeMillis();
        boolean shouldFlash = currentTime - this.headTrapLastFlashTime < 250;
        if (currentTime - this.headTrapLastFlashTime >= 500) {
            this.headTrapLastFlashTime = currentTime;
        }

        if (shouldFlash) {
            int left = x - 2;
            int top = y - 2;
            int right = x + textWidth + 2;
            int bottom = y + 9 + 2;

            int borderColor = 0x80FF0000;
            // 上边框
            drawContext.fill(left + 1, top, right - 1, top + 1, borderColor);
            // 下边框
            drawContext.fill(left + 1, bottom - 1, right - 1, bottom, borderColor);
            // 左边框
            drawContext.fill(left, top + 1, left + 1, bottom - 1, borderColor);
            // 右边框
            drawContext.fill(right - 1, top + 1, right, bottom - 1, borderColor);
            // 半透明黑色背景
            drawContext.fill(left + 1, top + 1, right - 1, bottom - 1, 0x80000000);
        }

        drawContext.drawTextWithShadow(mc.textRenderer, Text.literal(text), x, y, -65536);
    }

    private boolean isHeadBlocked() {
        if (mc.player == null || mc.world == null) return false;
        BlockPos headPos = mc.player.getBlockPos().up(1);
        return !mc.world.getBlockState(headPos).isAir();
    }

    @EventListener
    public void onPlayerDeath(DeathEvent event) {
        PlayerEntity player = event.getPlayer();
        if (this.popCounter.getValue()) {
            if (Vermillion.POP.popContainer.containsKey(player.getName().getString())) {
                int l_Count = Vermillion.POP.popContainer.get(player.getName().getString());
                if (l_Count == 1) {
                    if (player.equals(mc.player)) {
                        this.sendMessage("§fYou§r died after popping §f" + l_Count + "§r totem.", player.getId());
                    } else {
                        this.sendMessage("§f" + player.getName().getString() + "§r died after popping §f" + l_Count + "§r totem.", player.getId());
                    }
                } else {
                    if (player.equals(mc.player)) {
                        this.sendMessage("§fYou§r died after popping §f" + l_Count + "§r totems.", player.getId());
                    } else {
                        this.sendMessage("§f" + player.getName().getString() + "§r died after popping §f" + l_Count + "§r totems.", player.getId());
                    }
                }
            } else {
                if (player.equals(mc.player)) {
                    this.sendMessage("§fYou§r died.", player.getId());
                } else {
                    this.sendMessage("§f" + player.getName().getString() + "§r died.", player.getId());
                }
            }
        }

        if (this.deathCoords.getValue() && player == mc.player) {
            this.sendMessage("§4You died at " + player.getBlockX() + ", " + player.getBlockY() + ", " + player.getBlockZ());
        }
    }

    @EventListener
    public void onTotem(TotemEvent event) {
        if (this.popCounter.getValue()) {
            PlayerEntity player = event.getPlayer();
            int l_Count = 1;
            if (Vermillion.POP.popContainer.containsKey(player.getName().getString())) {
                l_Count = Vermillion.POP.popContainer.get(player.getName().getString());
            }

            if (l_Count == 1) {
                if (player.equals(mc.player)) {
                    this.sendMessage("§fYou§r popped §f" + l_Count + "§r totem.", player.getId());
                } else {
                    this.sendMessage("§f" + player.getName().getString() + " §rpopped §f" + l_Count + "§r totems.", player.getId());
                }
            } else {
                if (player.equals(mc.player)) {
                    this.sendMessage("§fYou§r popped §f" + l_Count + "§r totem.", player.getId());
                } else {
                    this.sendMessage("§f" + player.getName().getString() + " §rhas popped §f" + l_Count + "§r totems.", player.getId());
                }
            }
        }
    }

    public void sendMessage(String message, int id) {
        if (!nullCheck()) {
            if (ClientSetting.INSTANCE.messageStyle.getValue() == Style.Moon) {
                CommandManager.sendMessageId("§f[§3" + this.getName() + "§f] " + message, id);
                return;
            }
            CommandManager.sendMessageId(message, id);
        }
    }
}
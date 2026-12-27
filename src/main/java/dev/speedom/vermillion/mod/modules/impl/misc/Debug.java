package dev.speedom.vermillion.mod.modules.impl.misc;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import java.io.BufferedWriter;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.PacketType;
import net.minecraft.network.packet.PlayPackets;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.common.KeepAliveS2CPacket;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;

/**
 * 数据包调试器（移植自 Lalahack DebugModule）。
 */
public class Debug extends Module {
    private final EnumSetting<Page> page = this.add(new EnumSetting<>("Page", Page.SERVER));
    private final BooleanSetting chat = this.add(new BooleanSetting("Chat", true, () -> this.page.getValue() == Page.GENERAL));
    private final BooleanSetting fileLog = this.add(new BooleanSetting("FileLog", false, () -> this.page.getValue() == Page.GENERAL));
    private final BooleanSetting ignoreKeepAlive = this.add(new BooleanSetting("IgnoreKeepAlive", true, () -> this.page.getValue() == Page.GENERAL));
    private final BooleanSetting enableAllServer = this.add(new BooleanSetting("EnableAllServer", false, () -> this.page.getValue() == Page.SERVER || this.page.getValue() == Page.GENERAL));
    private final BooleanSetting enableAllClient = this.add(new BooleanSetting("EnableAllClient", false, () -> this.page.getValue() == Page.CLIENT || this.page.getValue() == Page.GENERAL));

    private final Map<PacketType<?>, Intercept> serverPackets = new LinkedHashMap<>();
    private final Map<PacketType<?>, Intercept> clientPackets = new LinkedHashMap<>();
    private final Set<Packet<?>> sent = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "PacketDebug-Scheduler");
        thread.setDaemon(true);
        return thread;
    });
    private BufferedWriter writer;

    public Debug() {
        super("Debug", Module.Category.Client);
        this.setChinese("数据包调试");
        this.dumpPacketRegistry();
    }

    private void dumpPacketRegistry() {
        List<String> serverLines = new ArrayList<>();
        List<String> clientLines = new ArrayList<>();
        for (Field field : PlayPackets.class.getDeclaredFields()) {
            try {
                field.setAccessible(true);
                if (!(field.get(null) instanceof PacketType<?> type)) {
                    continue;
                }
                String path = type.id().getPath();
                if (type.side() == NetworkSide.CLIENTBOUND) {
                    BooleanSetting toggle = this.add(new BooleanSetting(path, false, () -> this.page.getValue() == Page.SERVER));
                    EnumSetting<InterceptMode> mode = this.add(new EnumSetting<>(path + "_Mode", InterceptMode.NONE,
                            () -> this.page.getValue() == Page.SERVER && toggle.getValue()));
                    SliderSetting delay = this.add(new SliderSetting(path + "_Delay", 100, 10, 5000, 10,
                            () -> this.page.getValue() == Page.SERVER && toggle.getValue() && mode.getValue() == InterceptMode.DELAY));
                    this.serverPackets.put(type, new Intercept(toggle, mode, delay));
                    serverLines.add(String.format(Locale.ROOT, "[ServerPacket] %-35s -> ID: %s", path, type.id()));
                } else if (type.side() == NetworkSide.SERVERBOUND) {
                    BooleanSetting toggle = this.add(new BooleanSetting(path, false, () -> this.page.getValue() == Page.CLIENT));
                    EnumSetting<InterceptMode> mode = this.add(new EnumSetting<>(path + "_Mode", InterceptMode.NONE,
                            () -> this.page.getValue() == Page.CLIENT && toggle.getValue()));
                    SliderSetting delay = this.add(new SliderSetting(path + "_Delay", 100, 10, 5000, 10,
                            () -> this.page.getValue() == Page.CLIENT && toggle.getValue() && mode.getValue() == InterceptMode.DELAY));
                    this.clientPackets.put(type, new Intercept(toggle, mode, delay));
                    clientLines.add(String.format(Locale.ROOT, "[ClientPacket] %-35s -> ID: %s", path, type.id()));
                }
            } catch (Throwable ignored) {
            }
        }
        Collections.sort(serverLines);
        Collections.sort(clientLines);
        this.writeRegistryLog(serverLines, clientLines);
        System.out.println("[DebugModule] Successfully loaded " + this.serverPackets.size() + " Server packets and " + this.clientPackets.size() + " Client packets.");
    }

    private void writeRegistryLog(List<String> serverLines, List<String> clientLines) {
        try {
            Path dir = FabricLoader.getInstance().getGameDir().resolve("vermillion").resolve("packetlog");
            Files.createDirectories(dir);
            Path file = dir.resolve("all_packets_registry.log");
            try (BufferedWriter out = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
                out.write("================================================================================");
                out.newLine();
                out.write("          Minecraft 1.21.1 官方网络数据包完整注册表 (共 " + (serverLines.size() + clientLines.size()) + " 个)");
                out.newLine();
                out.write("================================================================================");
                out.newLine();
                out.newLine();
                out.write("------------------ 【CLIENT 客户端上传包 (共 " + clientLines.size() + " 个)】 ------------------");
                out.newLine();
                for (String line : clientLines) {
                    out.write(line);
                    out.newLine();
                }
                out.newLine();
                out.write("------------------ 【SERVER 服务端下发包 (共 " + serverLines.size() + " 个)】 ------------------");
                out.newLine();
                for (String line : serverLines) {
                    out.write(line);
                    out.newLine();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onEnable() {
        this.sent.clear();
        if (this.fileLog.getValue()) {
            try {
                Path dir = FabricLoader.getInstance().getGameDir().resolve("vermillion").resolve("packetlog");
                Files.createDirectories(dir);
                this.writer = Files.newBufferedWriter(dir.resolve("debug.log"), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void onDisable() {
        this.sent.clear();
        this.closeWriter();
    }

    private void closeWriter() {
        if (this.writer != null) {
            try {
                this.writer.close();
            } catch (Throwable ignored) {
            }
            this.writer = null;
        }
    }

    @EventListener
    public void onReceive(PacketEvent.Receive event) {
        if (!this.isOn()) {
            return;
        }
        Packet<?> packet = event.getPacket();
        if (this.ignoreKeepAlive.getValue() && packet instanceof KeepAliveS2CPacket) {
            return;
        }
        Intercept intercept = this.serverPackets.get(packet.getPacketId());
        boolean toggled = intercept != null && intercept.toggle().getValue();
        if (this.enableAllServer.getValue() || toggled) {
            String tag = "RECV";
            if (toggled && intercept.mode().getValue() != InterceptMode.NONE) {
                tag = intercept.mode().getValue() == InterceptMode.CANCEL ? "DROP" : "HOLD";
            }
            this.log(tag, this.formatPacketDetail(packet));
        }
        if (toggled && intercept.mode().getValue() != InterceptMode.NONE) {
            if (intercept.mode().getValue() == InterceptMode.CANCEL) {
                event.cancel();
            } else if (intercept.mode().getValue() == InterceptMode.DELAY) {
                event.cancel();
                long delay = (long) intercept.delay().getValue();
                this.scheduler.schedule(() -> applyPacketDelayed(packet), delay, TimeUnit.MILLISECONDS);
            }
        }
    }

    @EventListener
    public void onSend(PacketEvent.Send event) {
        if (!this.isOn()) {
            return;
        }
        Packet<?> packet = event.getPacket();
        if (this.sent.remove(packet)) {
            return;
        }
        if (this.ignoreKeepAlive.getValue() && packet instanceof KeepAliveC2SPacket) {
            return;
        }
        Intercept intercept = this.clientPackets.get(packet.getPacketId());
        boolean toggled = intercept != null && intercept.toggle().getValue();
        if (this.enableAllClient.getValue() || toggled) {
            String tag = "SEND";
            if (toggled && intercept.mode().getValue() != InterceptMode.NONE) {
                tag = intercept.mode().getValue() == InterceptMode.CANCEL ? "DROP" : "HOLD";
            }
            this.log(tag, this.formatPacketDetail(packet));
        }
        if (toggled && intercept.mode().getValue() != InterceptMode.NONE) {
            if (intercept.mode().getValue() == InterceptMode.CANCEL) {
                event.cancel();
            } else if (intercept.mode().getValue() == InterceptMode.DELAY) {
                event.cancel();
                long delay = (long) intercept.delay().getValue();
                this.scheduler.schedule(() -> this.sendAndRecord(packet), delay, TimeUnit.MILLISECONDS);
            }
        }
    }

    private void log(String tag, String detail) {
        String line = tag + " " + detail;
        if (this.chat.getValue()) {
            this.sendMessage("§7[Debug] §f" + line);
        }
        if (this.writer != null) {
            try {
                this.writer.write("[" + System.currentTimeMillis() + "] " + line);
                this.writer.newLine();
                this.writer.flush();
            } catch (Throwable ignored) {
            }
        }
    }

    private String formatPacketDetail(Packet<?> packet) {
        if (packet instanceof ExplosionS2CPacket explosion) {
            return String.format(Locale.ROOT, "%-22s pos=(%.2f, %.2f, %.2f) radius=%.2f blocks=%d",
                    "Explode", explosion.getX(), explosion.getY(), explosion.getZ(), explosion.getRadius(), explosion.getAffectedBlocks().size());
        }
        if (packet instanceof EntityVelocityUpdateS2CPacket velocity) {
            return String.format(Locale.ROOT, "%-22s entity=%d motion=(%.3f, %.3f, %.3f)",
                    "EntityMotion", velocity.getEntityId(), velocity.getVelocityX(), velocity.getVelocityY(), velocity.getVelocityZ());
        }
        if (packet instanceof PlayerInteractItemC2SPacket useItem) {
            return String.format(Locale.ROOT, "%-22s hand=%s seq=%d rot=(%.1f, %.1f)",
                    "UseItem", useItem.getHand(), useItem.getSequence(), useItem.getYaw(), useItem.getPitch());
        }
        if (packet instanceof PlayerInteractBlockC2SPacket useBlock) {
            return String.format(Locale.ROOT, "%-22s hand=%s pos=%s side=%s seq=%d",
                    "UseItemOn", useBlock.getHand(), useBlock.getBlockHitResult().getBlockPos().toShortString(),
                    useBlock.getBlockHitResult().getSide(), useBlock.getSequence());
        }
        if (packet instanceof PlayerActionC2SPacket action) {
            return String.format(Locale.ROOT, "%-22s action=%s pos=%s dir=%s seq=%d",
                    "PlayerAction", action.getAction(), action.getPos().toShortString(), action.getDirection(), action.getSequence());
        }
        if (packet instanceof UpdateSelectedSlotC2SPacket slot) {
            return String.format(Locale.ROOT, "%-22s slot=%d", "SetCarriedItem", slot.getSelectedSlot());
        }
        if (packet instanceof HandSwingC2SPacket swing) {
            return String.format(Locale.ROOT, "%-22s hand=%s", "Swing", swing.getHand());
        }
        if (packet instanceof BlockUpdateS2CPacket block) {
            return String.format(Locale.ROOT, "%-22s pos=%s block=%s",
                    "BlockUpdate", block.getPos().toShortString(), block.getState().getBlock().getName().getString());
        }
        if (packet instanceof EntityDamageS2CPacket damage) {
            return String.format(Locale.ROOT, "%-22s entity=%d", "DamageEvent", damage.entityId());
        }
        return String.format(Locale.ROOT, "%-22s", packet.getPacketId().id().getPath());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void applyPacketDelayed(Packet packet) {
        MinecraftClient.getInstance().execute(() -> {
            try {
                if (MinecraftClient.getInstance().getNetworkHandler() != null) {
                    packet.apply(MinecraftClient.getInstance().getNetworkHandler());
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private void sendAndRecord(Packet<?> packet) {
        if (mc.getNetworkHandler() != null) {
            this.sent.add(packet);
            mc.getNetworkHandler().sendPacket(packet);
        }
    }

    public enum Page {
        GENERAL,
        SERVER,
        CLIENT
    }

    public enum InterceptMode {
        NONE,
        CANCEL,
        DELAY
    }

    private record Intercept(BooleanSetting toggle, EnumSetting<InterceptMode> mode, SliderSetting delay) {
    }
}

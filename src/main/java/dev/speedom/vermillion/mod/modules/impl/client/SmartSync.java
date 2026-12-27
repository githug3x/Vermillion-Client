package dev.speedom.vermillion.mod.modules.impl.client;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.utils.combat.CombatUtil;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.core.impl.CommandManager;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.impl.combat.AutoWeb;
import dev.speedom.vermillion.mod.modules.impl.combat.PistonPush;
import dev.speedom.vermillion.mod.modules.impl.combat.SpearHunter;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.ColorSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

import java.awt.*;
import java.util.concurrent.ConcurrentLinkedQueue;

public class SmartSync extends Module {
    public static SmartSync INSTANCE;

    public final BooleanSetting enabled = add(new BooleanSetting("Enabled", true).setChinese("启用"));
    // PushSync相关设置
    public final BooleanSetting pushSync = add(new BooleanSetting("PushSync", true).setChinese("活塞推同步"));
    // PushSync / PistonSync Settings
    private final BooleanSetting pistonSync = add(new BooleanSetting("PistonSync", true).setParent().setChinese("活塞同步"));
    private final SliderSetting pistonPacketThreshold = add(new SliderSetting("PistonPackets", 200, 5, 1000, 1, () -> pistonSync.getValue()).setSuffix("pps").setChinese("活塞数据包"));
    private final SliderSetting slowPistonDelay = add(new SliderSetting("SlowDelay", 150, 50, 1000, 10, () -> pistonSync.getValue()).setSuffix("ms").setChinese("慢速延迟"));
    private final SliderSetting defaultPistonDelay = add(new SliderSetting("DefaultDelay", 50, 10, 500, 5, () -> pistonSync.getValue()).setSuffix("ms").setChinese("默认延迟"));

    // PacketCheck Settings
    private final SliderSetting checkInterval = add(new SliderSetting("CheckInterval", 500, 100, 2000, 50).setSuffix("ms").setChinese("检查间隔"));
    private final BooleanSetting packetCheck = add(new BooleanSetting("PacketCheck", true).setParent().setChinese("数据包检查"));
    private final SliderSetting packetThreshold = add(new SliderSetting("WebPackets", 300, 5, 1000, 1, () -> packetCheck.getValue()).setSuffix("pps").setChinese("网络数据包"));

    // PredictionSync Settings
    private final BooleanSetting predictionSync = add(new BooleanSetting("PredictionSync", true).setParent().setChinese("预判同步"));
    private final SliderSetting speedThreshold = add(new SliderSetting("SpeedThreshold", 7.0f, 0.1f, 9.0f, 0.1f, () -> predictionSync.getValue()).setSuffix("m/s").setChinese("速度阈值"));
    private final SliderSetting adjustedPredictTicks = add(new SliderSetting("AdjustedPredict", 12, 0, 20, 1, () -> predictionSync.getValue()).setSuffix("ticks").setChinese("调整预判"));
    private final SliderSetting defaultPredictTicks = add(new SliderSetting("DefaultPredict", 6, 0, 20, 1, () -> predictionSync.getValue()).setSuffix("ticks").setChinese("默认预判"));
    private final SliderSetting spearDefaultPredict = add(new SliderSetting("SpearDefaultPredict", 1.0, 0.0, 5.0, 0.1, () -> predictionSync.getValue()).setSuffix("x").setChinese("长矛默认预判"));
    private final SliderSetting spearAdjustedPredict = add(new SliderSetting("SpearAdjustedPredict", 2.0, 0.0, 5.0, 0.1, () -> predictionSync.getValue()).setSuffix("x").setChinese("长矛调整预判"));

    // Warning Settings
    private final BooleanSetting warning = add(new BooleanSetting("Warning", true).setParent().setChinese("发包警告"));
    private final ColorSetting warningColor = add(new ColorSetting("Color", new Color(255, 0, 0), () -> warning.getValue()).setChinese("颜色"));
    private final SliderSetting warningYOffset = add(new SliderSetting("YOffset", 0, -100, 100, 1, () -> warning.getValue()).setChinese("Y轴偏移"));

    private final Timer checkTimer = new Timer();
    private boolean isPistonSlowed = false;
    private boolean isPredictAdjusted = false;
    private boolean isPacketCheckActive = false;
    public boolean isWarningActive = false;
    private Double originalWebPredict = null;
    private Double originalSpearPredict = null;
    private Long originalPistonDelay = null;

    // 数据包统计使用无锁队列：发送包在 Netty IO 线程计数，tick 在主线程读取
    private final ConcurrentLinkedQueue<Long> packetTimes = new ConcurrentLinkedQueue<>();
    private volatile int currentPps = 0;

    public SmartSync() {
        super("SmartSync", Category.Client);
        setChinese("智能同步");
        INSTANCE = this;
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (event.isPost() || nullCheck()) return;
        if (!this.enabled.getValue()) {
            this.restoreAll();
            return;
        }

        // Update PPS decay
        long currentTime = System.currentTimeMillis();
        while (!packetTimes.isEmpty() && currentTime - packetTimes.peek() > 1000) {
            packetTimes.poll();
        }
        currentPps = packetTimes.size();

        // Prediction Sync
        if (predictionSync.getValue()) {
            updatePredictionSync();
        } else if (isPredictAdjusted) {
            isPredictAdjusted = false;
            restorePredictSync();
        }

        // Network Status Check
        if (checkTimer.passed((long) checkInterval.getValue())) {
            checkTimer.reset();
            updateNetworkStatus();
        }
    }

    @EventListener
    public void onPacketSend(PacketEvent.Send event) {
        if (nullCheck() || !this.isOn() || !this.enabled.getValue()) return;
        long currentTime = System.currentTimeMillis();
        packetTimes.add(currentTime);
        while (!packetTimes.isEmpty() && currentTime - packetTimes.peek() > 1000) {
            packetTimes.poll();
        }
        currentPps = packetTimes.size();
    }
    
    @Override
    public void onRender2D(DrawContext drawContext, float tickDelta) {
        if (!state || !enabled.getValue() || !warning.getValue() || !isWarningActive) return;

        String text = "⚠ 发包过多！";
        int width = mc.textRenderer.getWidth(text);
        int x = mc.getWindow().getScaledWidth() / 2 - (width / 2);
        int y = mc.getWindow().getScaledHeight() / 2 - 20 + (int) warningYOffset.getValue();

        drawContext.drawTextWithShadow(mc.textRenderer, text, x, y, warningColor.getValue().getRGB());
    }

    private void updateNetworkStatus() {
        // 获取 PacketsHud 中的本地客户端发送的数据包量
        int sentPackets = currentPps;

        // 检查是否超过阈值，用于显示警告
        isWarningActive = (packetCheck.getValue() && sentPackets > (int) packetThreshold.getValue()) ||
                (pistonSync.getValue() && sentPackets > (int) pistonPacketThreshold.getValue());

        // PistonSync逻辑
        if (pistonSync.getValue()) {
            int pistonThresholdValue = (int) pistonPacketThreshold.getValue();

            if (sentPackets > pistonThresholdValue) {
                if (!isPistonSlowed) {
                    // 数据包量超过阈值，调慢活塞放置Delay
                    isPistonSlowed = true;
                    // 应用延迟到AutoPushTest
                    applyPistonSyncToAutoPush();
                    // 发送通知
                    CommandManager.sendMessage("§b[智能同步] §f发送数据包过多，已优化活塞放置!");
                }
            } else if (isPistonSlowed) {
                // 数据包量恢复正常，恢复默认活塞放置Delay
                isPistonSlowed = false;
                // 应用延迟到AutoPushTest
                applyPistonSyncToAutoPush();
            }
        }

        // 检查数据包情况，不受目标玩家影响
        if (packetCheck.getValue()) {
            int packetThresholdValue = (int) packetThreshold.getValue();

            if (sentPackets > packetThresholdValue) {
                if (!isPacketCheckActive) {
                    // 数据包量超过阈值
                    isPacketCheckActive = true;

                    // 发送通知
                    CommandManager.sendMessage("§b[智能同步] §f发送数据包过多，已优化水晶放置!");
                }
            } else if (isPacketCheckActive) {
                isPacketCheckActive = false;
            }
        }
    }

    // 获取当前活塞延迟值
    public long getCurrentPistonDelay() {
        if (isOn() && enabled.getValue() && pistonSync.getValue()) {
            return isPistonSlowed ? (long) slowPistonDelay.getValue() : (long) defaultPistonDelay.getValue();
        }
        return (long) defaultPistonDelay.getValue();
    }

    // 控制AutoPushTest中的活塞延迟
    public void applyPistonSyncToAutoPush() {
        if (!isOn() || !enabled.getValue() || !pistonSync.getValue() || PistonPush.INSTANCE == null) {
            return;
        }
        if (isPistonSlowed) {
            if (originalPistonDelay == null) {
                originalPistonDelay = (long) PistonPush.INSTANCE.updateDelay.getValue();
            }
            PistonPush.INSTANCE.updateDelay.setValue((long) slowPistonDelay.getValue());
        } else if (originalPistonDelay != null) {
            PistonPush.INSTANCE.updateDelay.setValue(originalPistonDelay);
            originalPistonDelay = null;
        }
    }

    // 判断活塞是否被减速
    public boolean isPistonSlowed() {
        return isOn() && enabled.getValue() && pistonSync.getValue() && isPistonSlowed;
    }

    @Override
    public void onDisable() {
        this.restoreAll();
    }

    private void updatePredictionSync() {
        if (!predictionSync.getValue()) return;

        PlayerEntity target = null;

        // SpearHunter 作为当前长矛追踪模块时，优先使用它锁定的目标
        if (target == null && SpearHunter.INSTANCE != null && SpearHunter.INSTANCE.isOn()) {
            target = SpearHunter.INSTANCE.getTarget();
        }

        if (target == null) {
            target = CombatUtil.getClosestEnemy(15.0);
        }

        if (target == null) {
            if (isPredictAdjusted) {
                isPredictAdjusted = false;
                this.restorePredictSync();
            }
            return;
        }

        double x = target.getX() - target.prevX;
        double z = target.getZ() - target.prevZ;
        double speed = Math.sqrt(x * x + z * z) * 20.0;
        
        float threshold = (float) speedThreshold.getValue();

        if (speed > threshold) {
            if (!isPredictAdjusted) {
                isPredictAdjusted = true;
                applyPredictSync(adjustedPredictTicks.getValue(), true);
                CommandManager.sendMessage("§b[智能同步] §f检测到目标移速变化! 已自动调整预判时长!");
            }
        } else if (speed <= threshold && isPredictAdjusted) {
            isPredictAdjusted = false;
            this.restorePredictSync();
        }
    }

    /** 恢复 SmartSync 修改前的预判值，避免覆盖用户原本的配置。 */
    private void restorePredictSync() {
        if (AutoWeb.INSTANCE != null) {
            double value = originalWebPredict != null ? originalWebPredict : defaultPredictTicks.getValue();
            AutoWeb.INSTANCE.predictTicks.setValue(value);
            originalWebPredict = null;
        }
        if (SpearHunter.INSTANCE != null) {
            double value = originalSpearPredict != null ? originalSpearPredict : spearDefaultPredict.getValue();
            SpearHunter.INSTANCE.predict.setValue(value);
            originalSpearPredict = null;
        }
    }

    private void applyPredictSync(double value, boolean adjusted) {
        if (AutoWeb.INSTANCE != null) {
            if (originalWebPredict == null) {
                originalWebPredict = AutoWeb.INSTANCE.predictTicks.getValue();
            }
            AutoWeb.INSTANCE.predictTicks.setValue(adjusted ? value : defaultPredictTicks.getValue());
        }
        if (SpearHunter.INSTANCE != null) {
            if (originalSpearPredict == null) {
                originalSpearPredict = SpearHunter.INSTANCE.predict.getValue();
            }
            SpearHunter.INSTANCE.predict.setValue(adjusted ? spearAdjustedPredict.getValue() : spearDefaultPredict.getValue());
        }
    }

    /** 模块关闭或 Enabled 关闭时，恢复所有被 SmartSync 改写过的用户设置。 */
    private void restoreAll() {
        if (AutoWeb.INSTANCE != null && originalWebPredict != null) {
            AutoWeb.INSTANCE.predictTicks.setValue(originalWebPredict);
            originalWebPredict = null;
        }
        if (SpearHunter.INSTANCE != null && originalSpearPredict != null) {
            SpearHunter.INSTANCE.predict.setValue(originalSpearPredict);
            originalSpearPredict = null;
        }
        if (PistonPush.INSTANCE != null && originalPistonDelay != null) {
            PistonPush.INSTANCE.updateDelay.setValue(originalPistonDelay);
            originalPistonDelay = null;
        }
        isPredictAdjusted = false;
        isPistonSlowed = false;
        isPacketCheckActive = false;
    }
}

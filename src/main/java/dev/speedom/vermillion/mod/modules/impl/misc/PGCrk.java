package dev.speedom.vermillion.mod.modules.impl.misc;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.PacketEvent;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.StringSetting;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;

/**
 * PGCrk — 爆破破解（ContainerAC 重命名）
 *
 * 3 个连续的 9 格容器窗口，每容器点 1 格（暴力组合 9×9×9=729 种）。
 * Chat "成功" → 输出正确组合并停止。
 * Chat "失败" → 换下一组组合重发指令重试。
 */
public class PGCrk extends Module {

    public static PGCrk INSTANCE;

    // —— ClickGUI 可自定义 ——
    private final StringSetting command = this.add(new StringSetting("Command", "/cp"));
    private final StringSetting successKey = this.add(new StringSetting("SuccessKey", "成功,正确,pass,success"));
    private final StringSetting errorKey = this.add(new StringSetting("ErrorKey", "失败,错误,fail,error,wrong"));
    private final dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting clickDelay =
            this.add(new dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting("ClickDelay", 150, 50, 1000, 10).setSuffix("ms"));
    private final dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting commandDelay =
            this.add(new dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting("CommandDelay", 2000, 200, 10000, 200).setSuffix("ms"));
    private final BooleanSetting autoRestart = this.add(new BooleanSetting("AutoRestartOnError", true));
    private final BooleanSetting debug = this.add(new BooleanSetting("Debug", true));

    private Timer commandCooldown = new Timer();
    /** 切换到 CLICK_SLOT 后，第一下点击前的额外等待（ms）。给 Minecraft ScreenHandler 同步 GUI 留时间。 */
    private int firstClickDelay = 0;
    /** WAIT_NEXT 节流：不是每帧都算 hash，避免主线程浪费。 */
    private final Timer hashCheckTimer = new Timer();

    // —— 暴力搜索状态 ——
    private final int[] combo = {0, 0, 0};
    private int containerIdx = 0;
    private int attemptCount = 0;
    private static final int MAX_ATTEMPTS = 9 * 9 * 9;

    private int lastSyncId = -1;
    private int lastSlotsHash = 0;

    private enum State { IDLE, WAIT_GUI, CLICK_SLOT, WAIT_NEXT, WAIT_RESULT, ERROR, DONE }
    private State state = State.IDLE;

    private final Timer tickTimer = new Timer();

    // —— 来自 Chat 监听的请求标记（IO 线程设置，主线程执行）——
    private volatile boolean needsAdvanceCombo = false;

    public PGCrk() {
        super("PGCrk", Module.Category.Misc);
        this.setChinese("爆破破解");
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        resetState();
        needsAdvanceCombo = false;
        if (mc.player != null) {
            notify("§e[PGCrk] 启动。组合 §f(" + combo[0] + "," + combo[1] + "," + combo[2] + ")");
            sendCommand();
        }
    }

    @Override
    public void onDisable() { state = State.IDLE; }

    private void resetState() {
        combo[0] = 0; combo[1] = 0; combo[2] = 0;
        containerIdx = 0;
        attemptCount = 0;
        lastSyncId = -1;
        lastSlotsHash = 0;
        state = State.IDLE;
    }

    // —— 发送指令（必须在主线程调用）——

    private void sendCommand() {
        if (mc.player == null) return;
        String cmd = command.getValue();
        if (cmd == null || cmd.isEmpty()) return;
        // 指令冷却 —— 防止服务器 chat cooldown / 被踢
        if (!commandCooldown.passedMs(commandDelay.getValue())) {
            if (debug.getValue()) {
                long left = (long) (commandDelay.getValue() - commandCooldown.getMs());
                notify("§7[DEBUG] 指令冷却中，还需 §b" + left + "§7ms");
            }
            return;
        }
        String cleaned = cmd.startsWith("/") ? cmd.substring(1) : cmd;
        mc.player.networkHandler.sendChatCommand(cleaned);
        commandCooldown.reset();
        state = State.WAIT_GUI;
        containerIdx = 0;
        lastSyncId = -1;
        lastSlotsHash = 0;
        tickTimer.reset();
    }

    // —— Chat 监听（Netty IO 线程）——
    // 注意：不能在 IO 线程里调 sendChatCommand / 关 GUI，会阻塞主线程或死锁。
    // 所以只做"状态标记"，实际操作在 tick 主线程里完成。

    @EventListener
    public void onChat(PacketEvent.Receive e) {
        if (state == State.IDLE || state == State.DONE) return;
        if (!(e.getPacket() instanceof GameMessageS2CPacket packet)) return;
        String text = packet.content().getString();
        if (text == null || text.isEmpty()) return;

        // 成功
        for (String k : successKey.getValue().split("[,，;；|]")) {
            if (!k.trim().isEmpty() && text.toLowerCase().contains(k.trim().toLowerCase())) {
                state = State.DONE;
                needsAdvanceCombo = false;
                if (debug.getValue()) {
                    final int finalAttempt = attemptCount + 1;
                    final int c0 = combo[0], c1 = combo[1], c2 = combo[2];
                    mc.player.sendMessage(Text.literal("§a[PGCrk] ★ 成功！正确组合 = §f(" + c0 + "," + c1 + "," + c2 + ")"), false);
                    mc.player.sendMessage(Text.literal("§a[PGCrk] 总尝试 §f" + finalAttempt + "/" + MAX_ATTEMPTS), false);
                } else {
                    final int c0 = combo[0], c1 = combo[1], c2 = combo[2];
                    mc.player.sendMessage(Text.literal("§a[PGCrk] ★ 成功！组合 §f(" + c0 + "," + c1 + "," + c2 + ")"), false);
                }
                return;
            }
        }

        // 失败 → 标记 needsAdvanceCombo，让主线程的 tick 来处理
        for (String k : errorKey.getValue().split("[,，;；|]")) {
            if (!k.trim().isEmpty() && text.toLowerCase().contains(k.trim().toLowerCase())) {
                if (debug.getValue()) {
                    mc.player.sendMessage(Text.literal("§7[DEBUG] Chat: §c" + text), false);
                }
                state = State.ERROR;
                needsAdvanceCombo = true;
                return;
            }
        }
    }

    private boolean nextCombo() {
        combo[2]++;
        if (combo[2] >= 9) { combo[2] = 0; combo[1]++; }
        if (combo[1] >= 9) { combo[1] = 0; combo[0]++; }
        if (combo[0] >= 9) { combo[0] = 0; combo[1] = 0; combo[2] = 0; return false; }
        return true;
    }

    // —— Tick 主循环（主线程）——

    @EventListener
    public void onTick(UpdateEvent event) {
        if (nullCheck()) return;

        HandledScreen<?> screen = (mc.currentScreen instanceof HandledScreen) ? (HandledScreen<?>) mc.currentScreen : null;
        ScreenHandler handler = (mc.player != null) ? mc.player.currentScreenHandler : null;

        if (needsAdvanceCombo) {
            needsAdvanceCombo = false;
            handleErrorOnMainThread();
            return;
        }

        switch (state) {
            case IDLE:
            case DONE:
                return;

            case WAIT_GUI: {
                if (screen != null && handler != null && handler.slots.size() >= 9) {
                    lastSyncId = handler.syncId;
                    lastSlotsHash = computeSlotsHash(handler);
                    state = State.CLICK_SLOT;
                    tickTimer.reset();
                    firstClickDelay = 100;
                    if (debug.getValue() && attemptCount % 10 == 0) {
                        notify("§7[DEBUG] 检测到容器（syncId=" + handler.syncId + "）");
                    }
                }
                if (tickTimer.passedS(10.0)) {
                    notify("§c[PGCrk] 等 GUI 超时 → 重发指令");
                    sendCommand();
                }
                return;
            }

            case CLICK_SLOT: {
                if (screen == null || handler == null) {
                    notify("§c[PGCrk] GUI 关闭 → 重发指令");
                    sendCommand();
                    return;
                }
                if (firstClickDelay > 0) {
                    if (tickTimer.passedMs(firstClickDelay)) {
                        firstClickDelay = 0;
                        tickTimer.reset();
                    } else {
                        return;
                    }
                }
                if (!tickTimer.passedMs(clickDelay.getValue())) return;
                tickTimer.reset();

                int slotIndex = combo[containerIdx];
                int syncId = handler.syncId;

                if (debug.getValue()) {
                    ItemStack stack = handler.slots.size() > slotIndex ? handler.slots.get(slotIndex).getStack() : ItemStack.EMPTY;
                    String itemName = stack.isEmpty() ? "空" : stack.getItem().getName().getString();
                    notify("§7[DEBUG] §b" + (containerIdx + 1) + "§7/slot§b" + slotIndex + " §7(§b" + itemName + "§7)");
                }

                mc.interactionManager.clickSlot(syncId, slotIndex, 0, SlotActionType.PICKUP, mc.player);
                mc.interactionManager.clickSlot(syncId, slotIndex, 0, SlotActionType.PICKUP, mc.player);

                lastSyncId = syncId;
                lastSlotsHash = computeSlotsHash(handler);
                containerIdx++;

                if (containerIdx >= 3) {
                    state = State.WAIT_RESULT;
                    attemptCount++;
                    tickTimer.reset();
                    if (debug.getValue() && attemptCount % 5 == 0) {
                        notify("§7[DEBUG] 3 个容器点完 → 等回复。已试 §b" + attemptCount + "/" + MAX_ATTEMPTS);
                    }
                } else {
                    state = State.WAIT_NEXT;
                    tickTimer.reset();
                }
                return;
            }

            case WAIT_NEXT: {
                if (tickTimer.passedS(15.0)) {
                    notify("§c[PGCrk] 等下一容器超时 → 重发指令");
                    sendCommand();
                    return;
                }
                if (screen != null && handler != null && hashCheckTimer.passedMs(100)) {
                    hashCheckTimer.reset();
                    int newHash = computeSlotsHash(handler);
                    if (handler.syncId != lastSyncId || newHash != lastSlotsHash) {
                        lastSyncId = handler.syncId;
                        lastSlotsHash = newHash;
                        state = State.CLICK_SLOT;
                        tickTimer.reset();
                        firstClickDelay = 80;
                    }
                }
                return;
            }

            case WAIT_RESULT: {
                if (tickTimer.passedS(15.0)) {
                    state = State.ERROR;
                    needsAdvanceCombo = true;
                }
                return;
            }

            case ERROR: {
                handleErrorOnMainThread();
                return;
            }
        }
    }

    private void handleErrorOnMainThread() {
        if (!autoRestart.getValue()) {
            notify("§c[PGCrk] 停止（AutoRestart 关闭）");
            state = State.DONE;
            return;
        }
        if (!nextCombo()) {
            notify("§c[PGCrk] 所有 " + MAX_ATTEMPTS + " 种组合已试过，停止。");
            state = State.DONE;
            return;
        }
        notify("§e[PGCrk] 换下一组: §f(" + combo[0] + "," + combo[1] + "," + combo[2] + ") §7(§f" + (attemptCount + 1) + "/" + MAX_ATTEMPTS + "§7)");
        sendCommand();
    }

    private void notify(String msg) {
        if (mc.player != null) mc.player.sendMessage(Text.literal(msg), false);
    }

    private int computeSlotsHash(ScreenHandler handler) {
        int h = 17;
        int slotsToHash = Math.min(handler.slots.size(), 9);
        for (int i = 0; i < slotsToHash; i++) {
            ItemStack stack = handler.slots.get(i).getStack();
            h = 31 * h + (stack.isEmpty() ? 0 : stack.getItem().hashCode());
            h = 31 * h + stack.getCount();
        }
        return h;
    }
}

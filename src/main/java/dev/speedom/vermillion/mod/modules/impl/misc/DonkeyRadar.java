package dev.speedom.vermillion.mod.modules.impl.misc;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.ClientTickEvent;
import dev.speedom.vermillion.api.utils.math.Timer;
import dev.speedom.vermillion.api.utils.world.XaeroWaypointUtil;
import dev.speedom.vermillion.core.impl.CommandManager;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.StringSetting;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.DonkeyEntity;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

/**
 * 驴子雷达：在渲染范围内检测驴，进入/离开时发送聊天提示，同一头驴每次存在周期只提示一次进入。
 */
public class DonkeyRadar extends Module {
    private final SliderSetting range = this.add(new SliderSetting("Range", 64.0, 8.0, 256.0, 1.0).setSuffix("m"));
    /** 检测周期，降低实体遍历频率避免卡顿。 */
    private final SliderSetting checkInterval = this.add(new SliderSetting("CheckInterval", 500.0, 100.0, 5000.0, 50.0).setSuffix("ms"));
    private final BooleanSetting enterNotify = this.add(new BooleanSetting("EnterMessage", true));
    private final StringSetting enterText = this.add(new StringSetting("EnterText",
            "§e[DonkeyRadar] §f发现驴 §a%name% §7(%x%, %y%, %z%)", this.enterNotify::isOpen));
    private final BooleanSetting leaveNotify = this.add(new BooleanSetting("LeaveMessage", true));
    private final StringSetting leaveText = this.add(new StringSetting("LeaveText",
            "§7[DonkeyRadar] 驴已离开 §f%name%", this.leaveNotify::isOpen));
    /** 自动在 Xaero 地图中添加驴子临时路径点。 */
    private final BooleanSetting xaeroWaypoints = this.add(new BooleanSetting("XaeroWaypoints", true));
    private final SliderSetting waypointMinutes = this.add(new SliderSetting("WaypointMinutes", 15.0, 1.0, 60.0, 1.0,
            this.xaeroWaypoints::isOpen).setSuffix("min"));

    private static final String WAYPOINT_NAME = "检测到的驴子";
    private static final int WAYPOINT_COLOR = 0xFF8000;
    private static final double DEDUP_RADIUS_SQ = 9.0;

    private final Timer checkTimer = new Timer();
    /** 已提示过进入的驴：UUID -> 名字，用于去重与离开提示。 */
    private final Map<UUID, String> tracked = new HashMap<>();
    /** 已为哪些驴创建了 Xaero 临时路径点。 */
    private final Map<UUID, ActiveWaypoint> activeWaypoints = new HashMap<>();
    private World lastWorld;

    public DonkeyRadar() {
        super("DonkeyRadar", "Alerts when donkeys enter or leave your render range.", Module.Category.Misc);
        this.setChinese("驴子雷达");
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (event.isPost() || this.nullCheck() || mc.world == null) return;
        // 切换世界/维度时清空记录，避免把旧世界的驴当成“离开”
        if (mc.world != this.lastWorld) {
            this.lastWorld = mc.world;
            this.tracked.clear();
            this.clearWaypoints();
            this.checkTimer.reset();
            return;
        }
        if (!this.checkTimer.passed(this.checkInterval.getValueInt())) return;
        this.checkTimer.reset();

        if (this.xaeroWaypoints.getValue()) {
            this.expireWaypoints();
        } else {
            this.clearWaypoints();
        }

        // 检测范围同时受配置值与客户端渲染距离约束
        double viewDistance = Math.max(16.0, mc.options.getViewDistance().getValue() * 16.0);
        double detectRange = Math.min(this.range.getValue(), viewDistance);
        Box box = mc.player.getBoundingBox().expand(detectRange);

        Set<UUID> present = new HashSet<>();
        for (DonkeyEntity donkey : mc.world.getEntitiesByClass(DonkeyEntity.class, box, Entity::isAlive)) {
            UUID uuid = donkey.getUuid();
            present.add(uuid);
            if (this.tracked.putIfAbsent(uuid, donkey.getName().getString()) == null) {
                if (this.enterNotify.getValue()) {
                    CommandManager.sendMessage(this.formatEnter(this.enterText.getValue(), donkey));
                }
                this.addWaypoint(donkey);
            }
        }

        Iterator<Map.Entry<UUID, String>> iterator = this.tracked.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, String> entry = iterator.next();
            if (!present.contains(entry.getKey())) {
                iterator.remove();
                // 无论是否开启离开提示，都要移除对应的临时路径点
                this.removeWaypoint(entry.getKey());
                if (this.leaveNotify.getValue()) {
                    CommandManager.sendMessage(this.formatName(this.leaveText.getValue(), entry.getValue()));
                }
            }
        }
    }

    @Override
    public void onDisable() {
        this.tracked.clear();
        this.clearWaypoints();
        this.lastWorld = null;
    }

    private void addWaypoint(DonkeyEntity donkey) {
        if (!this.xaeroWaypoints.getValue() || !XaeroWaypointUtil.isAvailable()) return;
        int x = donkey.getBlockX();
        int y = donkey.getBlockY();
        int z = donkey.getBlockZ();
        ActiveWaypoint nearby = this.findNearbyWaypoint(x, z);
        if (nearby != null) {
            // 3 格内已有未过期路径点：复用同一个，避免重复创建
            this.activeWaypoints.put(donkey.getUuid(), nearby);
            return;
        }
        XaeroWaypointUtil.WaypointHandle handle = XaeroWaypointUtil.add(x, y, z, WAYPOINT_NAME, WAYPOINT_COLOR, true);
        if (handle == null) return;
        long expireAt = System.currentTimeMillis() + this.waypointMinutes.getValueInt() * 60_000L;
        this.activeWaypoints.put(donkey.getUuid(), new ActiveWaypoint(handle, x, z, expireAt));
    }

    private ActiveWaypoint findNearbyWaypoint(int x, int z) {
        long now = System.currentTimeMillis();
        for (ActiveWaypoint waypoint : this.activeWaypoints.values()) {
            if (waypoint.expireAt <= now) continue;
            double dx = waypoint.x - x;
            double dz = waypoint.z - z;
            if (dx * dx + dz * dz <= DEDUP_RADIUS_SQ) {
                return waypoint;
            }
        }
        return null;
    }

    private void removeWaypoint(UUID uuid) {
        ActiveWaypoint waypoint = this.activeWaypoints.remove(uuid);
        // 多个驴可能共享同一个路径点，只有没人引用时才真正删除
        if (waypoint != null && !this.activeWaypoints.containsValue(waypoint)) {
            XaeroWaypointUtil.remove(waypoint.handle);
        }
    }

    private void expireWaypoints() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, ActiveWaypoint>> iterator = this.activeWaypoints.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, ActiveWaypoint> entry = iterator.next();
            ActiveWaypoint waypoint = entry.getValue();
            if (waypoint.expireAt <= now) {
                iterator.remove();
                if (!this.activeWaypoints.containsValue(waypoint)) {
                    XaeroWaypointUtil.remove(waypoint.handle);
                }
            }
        }
    }

    private void clearWaypoints() {
        Set<XaeroWaypointUtil.WaypointHandle> handles = new HashSet<>();
        for (ActiveWaypoint waypoint : this.activeWaypoints.values()) {
            handles.add(waypoint.handle);
        }
        for (XaeroWaypointUtil.WaypointHandle handle : handles) {
            XaeroWaypointUtil.remove(handle);
        }
        this.activeWaypoints.clear();
    }

    private String formatEnter(String template, DonkeyEntity donkey) {
        return this.formatName(template, donkey.getName().getString())
                .replace("%x%", String.valueOf(donkey.getBlockX()))
                .replace("%y%", String.valueOf(donkey.getBlockY()))
                .replace("%z%", String.valueOf(donkey.getBlockZ()))
                .replace("%distance%", String.format(Locale.ROOT, "%.1f", mc.player.distanceTo(donkey)));
    }

    private String formatName(String template, String name) {
        return template == null ? "" : template.replace("%name%", name == null ? "" : name);
    }

    /** 记录已创建的临时路径点，便于去重、过期与删除。 */
    private static final class ActiveWaypoint {
        final XaeroWaypointUtil.WaypointHandle handle;
        final int x;
        final int z;
        final long expireAt;

        ActiveWaypoint(XaeroWaypointUtil.WaypointHandle handle, int x, int z, long expireAt) {
            this.handle = handle;
            this.x = x;
            this.z = z;
            this.expireAt = expireAt;
        }
    }
}

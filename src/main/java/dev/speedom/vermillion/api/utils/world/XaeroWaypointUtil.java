package dev.speedom.vermillion.api.utils.world;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.World;

/**
 * Xaero 小地图/世界地图路径点适配器。
 * 全部通过反射调用，未安装 Xaero 或版本差异时静默失败，不影响其他功能。
 */
public final class XaeroWaypointUtil {
    private static boolean initialized;
    private static boolean available;
    private static Method getSessionMethod;
    private static Method getWaypointsManagerMethod;
    private static Class<?> waypointClass;
    private static Class<?> waypointTypeClass;

    private XaeroWaypointUtil() {
    }

    public static boolean isAvailable() {
        if (!initialized) {
            init();
        }
        return available;
    }

    private static void init() {
        initialized = true;
        try {
            if (!FabricLoader.getInstance().isModLoaded("xaerominimap")
                    && !FabricLoader.getInstance().isModLoaded("xaeroworldmap")) {
                return;
            }
            Class<?> sessionClass = Class.forName("xaero.common.XaeroMinimapSession");
            getSessionMethod = sessionClass.getMethod("getCurrentSession");
            getWaypointsManagerMethod = sessionClass.getMethod("getWaypointsManager");
            waypointClass = Class.forName("xaero.common.minimap.waypoints.Waypoint");
            try {
                waypointTypeClass = Class.forName("xaero.common.minimap.waypoints.WaypointType");
            } catch (Throwable ignored) {
                waypointTypeClass = null;
            }
            available = true;
        } catch (Throwable ignored) {
            available = false;
        }
    }

    /**
     * 添加一个临时路径点，返回可用于后续删除的句柄；失败时返回 null。
     */
    public static WaypointHandle add(int x, int y, int z, String name, int color, boolean temporary) {
        if (!isAvailable()) return null;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return null;
        try {
            Object session = getSessionMethod.invoke(null);
            if (session == null) return null;
            Object manager = getWaypointsManagerMethod.invoke(session);
            if (manager == null) return null;
            Object set = getWaypointSet(manager, mc.world);
            if (set == null) return null;
            Object waypoint = createWaypoint(x, y, z, name, "D", color, temporary);
            if (waypoint == null || !addToSet(set, waypoint)) return null;
            refresh(manager);
            return new WaypointHandle(waypoint, set, manager);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void remove(WaypointHandle handle) {
        if (handle == null) return;
        try {
            if (!removeFromSet(handle.set, handle.waypoint)) {
                Object list = getWaypointList(handle.set);
                if (list instanceof List<?> waypoints) {
                    waypoints.remove(handle.waypoint);
                }
            }
            refresh(handle.manager);
        } catch (Throwable ignored) {
        }
    }

    private static Object getWaypointSet(Object manager, World world) {
        Class<?> managerClass = manager.getClass();
        for (String name : new String[]{"getWaypoints", "getWaypointSet"}) {
            try {
                Method method = managerClass.getMethod(name, World.class);
                Object result = method.invoke(manager, world);
                if (result != null) return result;
            } catch (Throwable ignored) {
            }
            try {
                Method method = managerClass.getMethod(name);
                Object result = method.invoke(manager);
                if (result != null) return result;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Object createWaypoint(int x, int y, int z, String name, String symbol, int color, boolean temporary) {
        if (waypointClass == null) return null;
        Object type = waypointTypeClass == null ? null
                : enumConstant(waypointTypeClass, temporary ? new String[]{"TEMPORARY", "NORMAL"} : new String[]{"NORMAL"});
        if (type != null) {
            Object waypoint = construct(new Class<?>[]{int.class, int.class, int.class, String.class, String.class,
                    int.class, waypointTypeClass, boolean.class}, x, y, z, name, symbol, color, type, temporary);
            if (waypoint != null) return waypoint;
            waypoint = construct(new Class<?>[]{int.class, int.class, int.class, String.class, String.class,
                    int.class, waypointTypeClass}, x, y, z, name, symbol, color, type);
            if (waypoint != null) return waypoint;
        }
        // 旧版本可能没有 WaypointType：依次尝试带/不带 temporary 的构造
        Object waypoint = construct(new Class<?>[]{int.class, int.class, int.class, String.class, String.class,
                int.class, boolean.class}, x, y, z, name, symbol, color, temporary);
        if (waypoint != null) return waypoint;
        return construct(new Class<?>[]{int.class, int.class, int.class, String.class, String.class, int.class},
                x, y, z, name, symbol, color);
    }

    private static Object construct(Class<?>[] types, Object... args) {
        try {
            Constructor<?> constructor = waypointClass.getConstructor(types);
            return constructor.newInstance(args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object enumConstant(Class<?> typeClass, String[] names) {
        for (String name : names) {
            try {
                @SuppressWarnings({"unchecked", "rawtypes"})
                Object constant = Enum.valueOf((Class<? extends Enum>) typeClass, name);
                return constant;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static boolean addToSet(Object set, Object waypoint) {
        try {
            Method add = set.getClass().getMethod("add", Object.class);
            return Boolean.TRUE.equals(add.invoke(set, waypoint));
        } catch (Throwable ignored) {
            try {
                Object list = getWaypointList(set);
                if (list instanceof List<?> waypoints) {
                    @SuppressWarnings("unchecked")
                    List<Object> raw = (List<Object>) waypoints;
                    return raw.add(waypoint);
                }
            } catch (Throwable ignored2) {
            }
            return false;
        }
    }

    private static boolean removeFromSet(Object set, Object waypoint) {
        try {
            Method remove = set.getClass().getMethod("remove", Object.class);
            remove.invoke(set, waypoint);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Object getWaypointList(Object set) {
        try {
            Method method = set.getClass().getMethod("getWaypoints");
            return method.invoke(set);
        } catch (Throwable ignored) {
            return set instanceof List<?> ? set : null;
        }
    }

    private static void refresh(Object manager) {
        if (manager == null) return;
        for (String name : new String[]{"updateWaypoints", "refresh"}) {
            try {
                manager.getClass().getMethod(name).invoke(manager);
                return;
            } catch (Throwable ignored) {
            }
        }
    }

    /** 已创建路径点的句柄，删除时复用同一个 WaypointSet。 */
    public static final class WaypointHandle {
        final Object waypoint;
        final Object set;
        final Object manager;

        WaypointHandle(Object waypoint, Object set, Object manager) {
            this.waypoint = waypoint;
            this.set = set;
            this.manager = manager;
        }
    }
}

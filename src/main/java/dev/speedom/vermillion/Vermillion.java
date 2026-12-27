package dev.speedom.vermillion;

import dev.speedom.vermillion.api.events.eventbus.EventBus;
import dev.speedom.vermillion.api.events.impl.InitEvent;
import dev.speedom.vermillion.core.impl.BlurManager;
import dev.speedom.vermillion.core.impl.BreakManager;
import dev.speedom.vermillion.core.impl.CleanerManager;
import dev.speedom.vermillion.core.impl.CommandManager;
import dev.speedom.vermillion.core.impl.ConfigManager;
import dev.speedom.vermillion.core.impl.FPSManager;
import dev.speedom.vermillion.core.impl.FriendManager;
import dev.speedom.vermillion.core.impl.HoleManager;
import dev.speedom.vermillion.core.impl.ModuleManager;
import dev.speedom.vermillion.core.impl.PlayerManager;
import dev.speedom.vermillion.core.impl.PopManager;
import dev.speedom.vermillion.core.impl.RotationManager;
import dev.speedom.vermillion.core.impl.ServerManager;
import dev.speedom.vermillion.core.impl.ShaderManager;
import dev.speedom.vermillion.core.impl.ThreadManager;
import dev.speedom.vermillion.core.impl.TimerManager;
import dev.speedom.vermillion.core.impl.TradeManager;
import dev.speedom.vermillion.core.impl.XrayManager;
import dev.speedom.vermillion.mod.modules.impl.client.ClientSetting;
import java.io.File;
import java.lang.invoke.MethodHandles;
import net.fabricmc.api.ModInitializer;
import net.minecraft.client.MinecraftClient;

public class Vermillion implements ModInitializer {
    public static final String NAME = "Vermillion";
    public static final String VERSION = "1.0";
    public static final String CONFIG_DIR = "vermillion";
    public static final EventBus EVENT_BUS = new EventBus();
    public static HoleManager HOLE;
    public static PlayerManager PLAYER;
    public static TradeManager TRADE;
    public static CleanerManager CLEANER;
    public static XrayManager XRAY;
    public static ModuleManager MODULE;
    public static CommandManager COMMAND;
    public static ConfigManager CONFIG;
    public static RotationManager ROTATION;
    public static BreakManager BREAK;
    public static PopManager POP;
    public static FriendManager FRIEND;
    public static TimerManager TIMER;
    public static ShaderManager SHADER;
    public static BlurManager BLUR;
    public static FPSManager FPS;
    public static ServerManager SERVER;
    public static ThreadManager THREAD;
    public static boolean loaded;
    public static long initTime;
    public static String userId;
    public static KitConfigCompat KIT_CONFIG; // stub for migrated module compatibility

    public static void saveAsync() {
        Vermillion.save();
    }

    public static String getPrefix() {
        return ClientSetting.INSTANCE.prefix.getValue();
    }

    public static void save() {
        CONFIG.save();
        CLEANER.save();
        FRIEND.save();
        XRAY.save();
        TRADE.save();
        System.out.println("[Vermillion] Saved");
    }

    private void register() {
        EVENT_BUS.registerLambdaFactory((lookupInMethod, klass) -> (MethodHandles.Lookup)lookupInMethod.invoke(null, klass, MethodHandles.lookup()));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (loaded) {
                Vermillion.save();
            }
        }));
    }

    public void onInitialize() {
        this.register();
        CONFIG = new ConfigManager();
        MODULE = new ModuleManager();
        HOLE = new HoleManager();
        COMMAND = new CommandManager();
        FRIEND = new FriendManager();
        XRAY = new XrayManager();
        CLEANER = new CleanerManager();
        TRADE = new TradeManager();
        ROTATION = new RotationManager();
        BREAK = new BreakManager();
        PLAYER = new PlayerManager();
        POP = new PopManager();
        TIMER = new TimerManager();
        SHADER = new ShaderManager();
        BLUR = new BlurManager();
        FPS = new FPSManager();
        SERVER = new ServerManager();
        CONFIG.load();
        THREAD = new ThreadManager();

        initTime = System.currentTimeMillis();
        loaded = true;
        EVENT_BUS.post(new InitEvent());
        File folder = new File(MinecraftClient.getInstance().runDirectory.getPath() + File.separator + CONFIG_DIR + File.separator + "cfg");
        if (!folder.exists()) {
            folder.mkdirs();
        }
    }

    static {
        loaded = false;
    }
}


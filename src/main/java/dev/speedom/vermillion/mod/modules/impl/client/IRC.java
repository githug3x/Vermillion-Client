package dev.speedom.vermillion.mod.modules.impl.client;

import dev.speedom.vermillion.mod.modules.Module;
import java.io.PrintWriter;

public class IRC
        extends Module {
    public static IRC INSTANCE;
    public static PrintWriter printWriter;
    public static volatile boolean connect;

    public IRC() { super("IRC", Module.Category.Client); INSTANCE = this; }

    public boolean isConnected() { return connect; }
    public static void sendMark(double x, double y, double z, String label) {}
}
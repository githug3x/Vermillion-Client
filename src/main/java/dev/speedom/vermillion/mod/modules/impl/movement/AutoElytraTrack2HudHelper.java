package dev.speedom.vermillion.mod.modules.impl.movement;

public final class AutoElytraTrack2HudHelper {
    private AutoElytraTrack2HudHelper() {
    }

    public static String resolveText(AutoElytraTrack2Helper.IntegrationMode integrationMode, String targetName) {
        if (targetName != null && !targetName.isEmpty()) {
            return "Tracking+: " + targetName;
        }
        if (integrationMode == AutoElytraTrack2Helper.IntegrationMode.WARN_AND_IDLE) {
            return null;
        }
        return null;
    }
}

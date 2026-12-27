package dev.speedom.vermillion.mod.modules.impl.movement;

public final class AutoElytraTrack2Helper {
    private AutoElytraTrack2Helper() {
    }

    public static IntegrationMode resolve(boolean elytraFlyEnabled, ElytraFly.Mode mode) {
        if (!elytraFlyEnabled) {
            return IntegrationMode.WARN_AND_IDLE;
        }
        return switch (ElytraFlyModeHelper.getTrackingTier(mode)) {
            case FULL_CONTROL -> IntegrationMode.FULL_CONTROL;
            case ROTATION_ASSIST -> IntegrationMode.ROTATION_ASSIST;
            case PASSIVE_ONLY -> IntegrationMode.PASSIVE_ONLY;
        };
    }

    public enum IntegrationMode {
        WARN_AND_IDLE,
        FULL_CONTROL,
        ROTATION_ASSIST,
        PASSIVE_ONLY
    }
}

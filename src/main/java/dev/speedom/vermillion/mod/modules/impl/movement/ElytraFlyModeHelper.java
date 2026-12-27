package dev.speedom.vermillion.mod.modules.impl.movement;

/**
 * Stub for migrated module compatibility. 
 * Provides tier classification based on ElytraFly mode.
 */
public final class ElytraFlyModeHelper {
    private ElytraFlyModeHelper() {}

    public enum TrackingTier {
        FULL_CONTROL,
        ROTATION_ASSIST,
        PASSIVE_ONLY
    }

    public static TrackingTier getTrackingTier(ElytraFly.Mode mode) {
        if (mode == null) return TrackingTier.PASSIVE_ONLY;
        return switch (mode) {
            case Armored, Control, Boost -> TrackingTier.FULL_CONTROL;
            case Rotation, Pitch -> TrackingTier.ROTATION_ASSIST;
            default -> TrackingTier.PASSIVE_ONLY;
        };
    }
}

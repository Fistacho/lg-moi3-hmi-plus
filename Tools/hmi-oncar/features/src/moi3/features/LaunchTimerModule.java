package moi3.features;

/** Enables the factory-hosted launch timer family (0-100, 0-60 and 80-120 km/h pages). */
public final class LaunchTimerModule {
    public static void tick() { moi3.performance.PerformanceExtension.enableTile("LaunchTimer"); }
}

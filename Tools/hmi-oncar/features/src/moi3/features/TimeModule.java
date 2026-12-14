package moi3.features;

/** Time picker tile: a factory-hosted analog clock using the car's local time. */
public final class TimeModule {
    public static void tick(){moi3.performance.PerformanceExtension.enableTile("Time");}
}

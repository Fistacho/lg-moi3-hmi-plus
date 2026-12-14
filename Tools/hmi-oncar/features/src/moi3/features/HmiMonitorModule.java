package moi3.features;

/** Enables the factory-hosted HMI Monitor family. */
public final class HmiMonitorModule {
    public static void tick() { moi3.performance.PerformanceExtension.enableTile("HmiMonitor"); }
}

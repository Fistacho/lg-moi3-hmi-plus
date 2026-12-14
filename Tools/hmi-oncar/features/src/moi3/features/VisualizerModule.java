package moi3.features;

/** Enables the factory-hosted live playback instruments. */
public final class VisualizerModule {
    public static void tick() { moi3.performance.PerformanceExtension.enableTile("Visualizer"); }
}

package moi3.features;
/** Shared renderer/lifecycle library, one callback regardless of feature count. */
public final class TileRuntime {
    public static void tick()throws Exception{moi3.performance.PerformanceExtension.tickModules();}
}

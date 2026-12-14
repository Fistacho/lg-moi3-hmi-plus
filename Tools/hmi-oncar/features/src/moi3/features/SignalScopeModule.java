package moi3.features;

/** Enables the factory-hosted Signal Scope family. */
public final class SignalScopeModule {
    public static void tick() { moi3.performance.PerformanceExtension.enableTile("SignalScope"); }
}

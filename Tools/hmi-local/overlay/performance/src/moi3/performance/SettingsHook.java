package moi3.performance;

import de.vw.mib.viewmanager.internal.ViewHandler;

/**
 * Entry of the factory-return hook in LocalViewHandlerFactory.createViewHandler (see TilePatch). It runs for every
 * view handler the factory creates, so it must never throw: any problem, including a class that fails to load, returns
 * the factory handler unchanged.
 */
public final class SettingsHook {
    private SettingsHook() {}

    /** Initial attachment only; non-target handlers retain their original factory. */
    public static de.vw.mib.widgets.interfaces.WidgetCloneFactory cloneFactory(de.vw.mib.widgets.interfaces.WidgetCloneFactory factory) {
        try { return TileSettingsPanel.cloneFactory(factory); }
        catch (Throwable failure) { return factory; }
    }

    public static ViewHandler wrap(ViewHandler handler, String viewPackage, String viewName) {
        try {
            return SettingsViewHandler.wrap(handler, viewPackage, viewName);
        } catch (Throwable failure) {
            return handler;
        }
    }
}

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
        ViewHandler settings;
        try {
            settings = SettingsViewHandler.wrap(handler, viewPackage, viewName);
        } catch (Throwable failure) {
            settings = handler;
        }
        if (settings == null || !("generated.de.vw.mib.appui.systemsettings.internal.view".equals(viewPackage)
                || "generated.de.vw.mib.appui.testmode.internal.view".equals(viewPackage))) return settings;
        try {
            return (ViewHandler) Class.forName("moi3.expert.ExpertScreens")
                    .getMethod("wrapPanel", ViewHandler.class, String.class, String.class)
                    .invoke(null, settings, viewPackage, viewName);
        } catch (ClassNotFoundException | NoSuchMethodException optionalModuleUnavailable) {
            return settings;
        } catch (Throwable failure) {
            System.err.println("[EXPERT SETTINGS] View wrapper unavailable: " + failure);
            return settings;
        }
    }
}

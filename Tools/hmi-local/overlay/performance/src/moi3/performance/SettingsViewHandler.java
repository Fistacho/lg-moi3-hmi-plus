package moi3.performance;

import de.vw.mib.animation.control.AnimatedPropertiesAccessor;
import de.vw.mib.event.HMIEvent;
import de.vw.mib.event.TouchEvent;
import de.vw.mib.viewmanager.internal.ViewHandler;
import de.vw.mib.widgets.models.ViewModel;

/**
 * Delegating wrapper around the factory ViewHandler of the Screen settings view (Ssd). It forwards the whole handler
 * contract unchanged and adds exactly one step: after the generated setup() and before init() it lets
 * {@link TileSettingsPanel} prepare the HMI+ home and its categories, so the list's own init recurses into them and the normal lifecycle
 * (init, activate, deActivate, deInit) owns them. Created by {@link #wrap} from the factory-return hook
 * (see TilePatch); every other view handler is returned untouched.
 */
final class SettingsViewHandler implements ViewHandler {
    private final ViewHandler delegate;
    private final String name;
    private final boolean screen;

    private SettingsViewHandler(ViewHandler delegate, String name) {
        this.delegate = delegate;
        this.name = name;
        this.screen=TileSettingsPanel.isTarget("generated.de.vw.mib.appui.systemsettings.internal.view",name);
    }

    /** Hook target: wraps only the SystemSettings display view; fails closed to the factory handler. */
    public static ViewHandler wrap(ViewHandler handler, String viewPackage, String viewName) {
        try {
            NavTileMapBinding.register(handler,viewPackage,viewName);
            if (handler != null && (TileSettingsPanel.isTarget(viewPackage, viewName)||TileSettingsPanel.isNavigationSource(viewPackage,viewName))) {
                if (!(handler instanceof de.vw.mib.widgets.interfaces.WidgetCloneFactory)) return handler;
                TileSettingsPanel.registerFactory((de.vw.mib.widgets.interfaces.WidgetCloneFactory) handler);
                System.err.println("[TILE THEME] Wrapping Screen settings view handler " + viewPackage + "." + viewName);
                return new SettingsViewHandler(handler, viewName);
            }
        } catch (Throwable failure) {
            System.err.println("[TILE THEME] Screen settings wrapper unavailable, factory handler kept: " + failure);
        }
        return handler;
    }

    public String getName() { return delegate.getName(); }
    public ViewModel getView() { return delegate.getView(); }
    public void create() { delegate.create(); }

    public void setup() {
        delegate.setup();
        if(!screen){try{ClusterSettingsNavigation.install(delegate.getView());}catch(Throwable failure){System.err.println("[CLUSTER SETTINGS] Navigation template unavailable: "+failure);}return;}
        try {
            TileSettingsPanel.install(delegate.getView());
        } catch (Throwable failure) {
            System.err.println("[TILE THEME] Native settings rows unavailable, factory screen kept: " + failure);
            failure.printStackTrace();
            TileSettingsPanel.rollback(delegate.getView());
        }
    }

    public void init(boolean resetView) {
        delegate.init(resetView);
        if(screen)TileSettingsPanel.initialized(delegate.getView());else ClusterSettingsNavigation.initialized(delegate.getView());
    }

    public void activate() {
        if(screen)TileSettingsPanel.activated(delegate.getView());
        delegate.activate();
        if(!screen)ClusterSettingsNavigation.activated(delegate.getView());
    }
    public void deactivate() {
        if(screen)TileSettingsPanel.deactivated(delegate.getView());else ClusterSettingsNavigation.deactivated(delegate.getView());
        delegate.deactivate();
    }
    public void deinit() {
        if(screen)TileSettingsPanel.deinitialized(delegate.getView());else ClusterSettingsNavigation.deinitialized(delegate.getView());
        delegate.deinit();
    }

    public void teardown() {
        if(screen)TileSettingsPanel.rollback(delegate.getView());else ClusterSettingsNavigation.rollback(delegate.getView());
        delegate.teardown();
    }

    public void destroy() { delegate.destroy(); }
    public boolean consumeEvent(HMIEvent event) { return delegate.consumeEvent(event); }
    public boolean consumeEvent(TouchEvent event) { return delegate.consumeEvent(event); }
    public boolean isFastAccessible() { return delegate.isFastAccessible(); }
    public AnimatedPropertiesAccessor getAnimatedPropertiesAccessor() { return delegate.getAnimatedPropertiesAccessor(); }
}

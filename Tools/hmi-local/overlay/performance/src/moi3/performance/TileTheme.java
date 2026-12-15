package moi3.performance;

import de.vw.mib.widgets.models.ViewModel;
import de.vw.mib.widgets.models.WidgetModel;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicIntegerArray;

/**
 * Entry point of the optional tile theme (Standard / Ring / Bars). The pages call update() and fast() from their own
 * refresh; with the default Standard theme and no panel built, both return false after reading one int, nothing is
 * constructed and the standard page runs exactly as before.
 *
 * Failure safety: everything the theme does for a page runs inside one guard. When building the themed look, reading
 * the data, laying it out or painting it fails, the failure is logged once, the page's standard widgets are shown
 * again and the page falls back to the standard look for the rest of the session (a latch per page kind); the guard
 * returns false so the very same tick continues on the standard path. Nothing escapes into the tile runtime tick,
 * which would disable all tiles. Restoring the standard look is complete and independent per widget: each step has
 * its own guard, so one widget that refuses cannot leave the page half hidden. An OutOfMemoryError in the theme path
 * is answered the same way and additionally releases the page's theme objects; only the errors that must not be
 * swallowed (StackOverflowError, ThreadDeath and the like) are rethrown.
 *
 * Changing the theme in the settings applies on the next refresh tick of each page (about a second), without
 * rebuilding the page: the themed widgets are built once per page, shown or hidden afterwards, and released with the
 * page, so switching back and forth does not leak widgets.
 */
final class TileTheme {
    static final ThemeData.Words WORDS = TileText::text;
    private static final int KINDS = 64;
    private static final AtomicIntegerArray failed = new AtomicIntegerArray(KINDS);

    private TileTheme() {
    }

    /** True when the theme draws this page now: the caller must skip its standard update for this tick. */
    static boolean update(PerformancePage.PerformanceItem item) {
        return run(item);
    }

    /** Same for the fast (10 Hz) readings path. */
    static boolean fast(PerformancePage.PerformanceItem item) {
        return run(item);
    }

    /**
     * Theme mode for the pages that keep their layout and only change their chrome (Signal Scope, Picture Frame):
     * Standard (0) when the setting is Standard or the page already failed in a themed paint. Never throws.
     */
    static int chrome(int kind) {
        try {
            return failed(kind) ? TileThemeSettings.THEME_STANDARD : TileThemeSettings.tileTheme();
        } catch (RuntimeException | LinkageError | OutOfMemoryError unreadable) {
            return TileThemeSettings.THEME_STANDARD;
        }
    }

    /** A chrome-only page failed while themed: latch it to Standard for the session and log once. */
    static void chromeFailed(int kind, Throwable failure) {
        TileFailures.check(failure);
        if (kind >= 0 && kind < KINDS) failed.set(kind, 1);
        TileFailures.once("chrome kind=" + kind, "tile theme chrome kind=" + kind + " fell back to the standard look", failure);
    }

    static boolean failed(int kind) {
        return kind >= 0 && kind < KINDS && failed.get(kind) != 0;
    }

    /** Test hook: clears the latches. */
    static void resetFailures() {
        for (int i = 0; i < KINDS; i++) failed.set(i, 0);
    }

    private static boolean run(PerformancePage.PerformanceItem item) {
        ThemePanel panel = item.theme;
        int mode;
        try {
            mode = TileThemeSettings.tileTheme();
        } catch (RuntimeException unreadable) {
            mode = TileThemeSettings.THEME_STANDARD;   // a damaged settings file must not break the tick: Standard
        }
        if (panel == null && mode == TileThemeSettings.THEME_STANDARD) return false;
        try {
            int kind = item.kind;
            if (kind < 0 || kind >= KINDS || !ThemeLayouts.supports(kind)) return false;
            if (failed.get(kind) != 0) {
                if (item.themeHidden) restore(item);
                return false;
            }
            if (mode == TileThemeSettings.THEME_STANDARD) {
                if (item.themeHidden) restore(item);
                return false;
            }
            if (panel == null) panel = attach(item);
            if (!item.themeHidden) activate(item, panel);
            else hideClassic(item);
            if (item.isLoading()) return true;
            item.themeTick();
            hideClassic(item);   // the shift light logic may show its prompt again
            panel.palette.set(ShiftLightTheme.accentColor(), TileThemeSettings.stateColors() == TileThemeSettings.STATES_ACCENT);
            long now = System.nanoTime() / 1000000L;
            if (!ThemeReadings.fill(kind, item, panel.data, WORDS, panel.palette, panel.state, now))
                throw new IllegalStateException("no themed layout for kind " + kind);
            int top = item.title == null ? 0 : DialLayout.topBelowTitle(item.title.get_y(), item.title.get_height(), item.title.get_lineSpacing());
            if (panel.refresh(mode == TileThemeSettings.THEME_BARS, item.get_width(), item.get_height(), top)) item.repaint();
            return true;
        } catch (Throwable failure) {
            giveUp(item, failure);
            return false;
        }
    }

    /** Builds the themed widgets once and adds them to the page; a page that is already shown gets them initialised and activated like upstream late additions. */
    private static ThemePanel attach(PerformancePage.PerformanceItem item) {
        ArrayList<WidgetModel> widgets = new ArrayList<WidgetModel>();
        ThemePanel panel = ThemePanel.create(item.kind, item.themeWidth, item.themeX, item.themeStyles.unit, item.themeDisplay, widgets);
        WidgetModel[] classic = item.content.getChildren();
        WidgetModel[] all = java.util.Arrays.copyOf(classic, classic.length + widgets.size());
        for (int i = 0; i < widgets.size(); i++) all[classic.length + i] = widgets.get(i);
        item.themeClassic = classic;
        item.themeShown = new boolean[classic.length];
        item.theme = panel;
        item.content.setChildren(all);
        ViewModel view = item.content.getView();
        if (view != null) {
            boolean activated = view.is_activated();
            for (WidgetModel widget : widgets) {
                widget.init(view);
                if (activated) widget.activate();
            }
        }
        return panel;
    }

    /** Remembers which standard widgets are shown, hides them all and shows the themed panel. */
    private static void activate(PerformancePage.PerformanceItem item, ThemePanel panel) {
        WidgetModel[] classic = item.themeClassic;
        for (int i = 0; i < classic.length; i++) item.themeShown[i] = classic[i].is_visible();
        item.themeHidden = true;   // from here on a failure restores the standard widgets
        for (int i = 0; i < classic.length; i++) classic[i].set_visible(false);
        panel.show();
    }

    /** The standard code paths may show a widget again (scale labels, level rows); keep them hidden while themed. */
    private static void hideClassic(PerformancePage.PerformanceItem item) {
        WidgetModel[] classic = item.themeClassic;
        for (int i = 0; i < classic.length; i++) if (classic[i].is_visible()) classic[i].set_visible(false);
    }

    /**
     * Brings the standard look back completely: the standard widgets first (each in its own guard), then the themed
     * panel is hidden, then the page's caches are reset. Safe to call at any point and more than once.
     */
    private static void restore(PerformancePage.PerformanceItem item) {
        WidgetModel[] classic = item.themeClassic;
        boolean[] shown = item.themeShown;
        if (classic != null && shown != null) {
            for (int i = 0; i < classic.length && i < shown.length; i++) {
                if (!shown[i]) continue;
                try {
                    classic[i].set_visible(true);
                } catch (RuntimeException | LinkageError | OutOfMemoryError failure) {
                    TileFailures.once("restore widget", "tile theme could not show a standard widget again", failure);
                }
            }
        }
        ThemePanel panel = item.theme;
        if (panel != null) {
            try {
                panel.hideAll();
            } catch (RuntimeException | LinkageError | OutOfMemoryError failure) {
                TileFailures.once("restore panel", "tile theme panel could not be hidden", failure);
            }
        }
        item.themeHidden = false;
        try {
            item.themeRestored();
        } catch (RuntimeException | LinkageError | OutOfMemoryError failure) {
            TileFailures.once("restore page", "tile theme could not reset the standard page", failure);
        }
    }

    /** Frees the theme objects of a page that ran out of memory: its widgets leave the page and the GPU buffers are disposed. */
    private static void release(PerformancePage.PerformanceItem item) {
        ThemePanel panel = item.theme;
        WidgetModel[] classic = item.themeClassic;
        try {
            if (classic != null) item.content.setChildren(classic);
        } catch (RuntimeException | LinkageError | OutOfMemoryError failure) {
            TileFailures.once("release widgets", "tile theme widgets could not be removed", failure);
        }
        try {
            if (panel != null) panel.release();
        } catch (RuntimeException | LinkageError | OutOfMemoryError failure) {
            TileFailures.once("release panel", "tile theme panel could not be released", failure);
        }
        item.theme = null;
        item.themeClassic = null;
        item.themeShown = null;
    }

    private static void giveUp(PerformancePage.PerformanceItem item, Throwable failure) {
        TileFailures.check(failure);   // only the failures a tile must not survive leave here
        int kind = item.kind;
        try {
            if (kind >= 0 && kind < KINDS) failed.set(kind, 1);
            TileFailures.once("page kind=" + kind, "tile theme page kind=" + kind + " fell back to the standard look", failure);
        } catch (RuntimeException | LinkageError | OutOfMemoryError logging) {
            // the latch is what matters
        }
        if (item.themeHidden || item.theme != null) restore(item);
        if (failure instanceof OutOfMemoryError) release(item);
    }
}

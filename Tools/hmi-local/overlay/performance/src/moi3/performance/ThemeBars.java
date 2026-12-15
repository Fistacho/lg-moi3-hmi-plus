package moi3.performance;

/**
 * Bars theme: every gauge is a row of stepped segments with the figure above it, big and right aligned. Builds a
 * ThemeScene for an item of width w and 500 px height (title above y = 120, content 124..480), like ThemeRing.
 */
final class ThemeBars {
    static final int SEGMENTS = 36;
    static final float L = ThemeKit.SIDE;
    /** Unit next to the big figures. */
    static final float UNIT = 30f;

    private ThemeBars() {
    }

    static void build(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        scene.reset();
        switch (data.layout) {
            default: scalar(scene, data, palette, words, width);
        }
    }

    /** Figure size that leaves room for the unit inside the given width. */
    private static float figure(ThemeData.Cell cell, float size, float room) {
        float unit = cell.unit.isEmpty() ? 0f : ThemeScene.width(cell.unit, UNIT) + Math.max(4f, UNIT * 0.42f);
        float need = ThemeScene.width(cell.text, size);
        return need > 0f && need + unit > room ? Math.max(48f, size * (room - unit) / need) : size;
    }

    private static void scalar(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        ThemeData.Cell cell = data.cell(0);
        float right = width - L, span = right - L;
        String separator = ".";
        boolean showMax = data.showMax && Double.isFinite(cell.mark) && !cell.note.isEmpty();
        float valueRight = showMax ? L + span * 0.64f : right;
        boolean has = cell.present();
        scene.numberUnit(cell.text, cell.unit, valueRight, 246f, figure(cell, 120f, valueRight - L), UNIT, ThemeScene.RIGHT, has ? ThemePalette.TEXT : ThemePalette.DIM, ThemePalette.DIM);
        if (showMax) {
            scene.text(ThemeKit.up(words, "instrument.max"), right, 168f, 24f, ThemeScene.RIGHT, ThemePalette.DIM);
            scene.numberUnit(cell.note, cell.unit, right, 210f, 44f, 24f, ThemeScene.RIGHT, ThemePalette.TEXT, ThemePalette.DIM);
        }
        if (!cell.tag.isEmpty()) scene.text(cell.tag, L, 168f, 24f, ThemeScene.LEFT, cell.tagColor != 0 ? cell.tagColor : ThemePalette.DIM);
        float top = 280f, height = 64f;
        ThemeKit.segments(scene, cell, palette, L, top, span, height, SEGMENTS, 4f);
        int caption = ThemeKit.captionColor(has);
        for (int i = 0; i <= 30; i++) {
            // A signed axis is labelled at both ends and at its zero only.
            boolean major = cell.signed ? i % 15 == 0 : i % 6 == 0;
            float x = L + span * i / 30f;
            scene.rect(x - (major ? 1f : 0.75f), 356f, major ? 2f : 1.5f, major ? 14f : 8f, ThemePalette.FAINT);
            if (major && data.showScale && !cell.minText.isEmpty()) {
                String text = i == 0 ? (cell.reversed ? cell.maxText : cell.minText) : i == 30 ? (cell.reversed ? cell.minText : cell.maxText) : mid(cell, i / 30.0, separator);
                scene.text(text, x, 396f, 24f, i == 0 ? ThemeScene.LEFT : i == 30 ? ThemeScene.RIGHT : ThemeScene.CENTER, caption);
            }
        }
    }

    private static String mid(ThemeData.Cell cell, double fraction, String separator) {
        double f = cell.reversed ? 1 - fraction : fraction;
        return ThemeKit.scaleLabel(cell.min + (cell.max - cell.min) * f, separator);
    }
}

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
            case ThemeData.TEMPERATURE: temperature(scene, data, palette, words, width); break;
            case ThemeData.ROWS3: rows(scene, data, palette, words, width); break;
            case ThemeData.TYRES: tyres(scene, data, palette, words, width); break;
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

    private static void temperature(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        ThemeData.Cell cell = data.cell(0);
        float right = width - L, span = right - L;
        boolean has = cell.present();
        scene.numberUnit(cell.text, cell.unit, right, 246f, figure(cell, 120f, span), UNIT, ThemeScene.RIGHT, has ? ThemePalette.TEXT : ThemePalette.DIM, ThemePalette.DIM);
        if (!cell.tag.isEmpty()) scene.text(cell.tag, L, 180f, 28f, ThemeScene.LEFT, cell.tagColor != 0 ? cell.tagColor : ThemePalette.DIM);
        float top = 280f, height = 64f;
        ThemeKit.segments(scene, cell, palette, L, top, span, height, SEGMENTS, 4f);
        // Ideal range: a 6 px band under the bar in the in-range green, the same colour whatever the state of the reading.
        if (Double.isFinite(cell.idealLow)) {
            float a = L + span * ThemeKit.fraction(cell.idealLow, cell.min, cell.max), b = L + span * ThemeKit.fraction(cell.idealHigh, cell.min, cell.max);
            scene.rect(a, 352f, b - a, 6f, ThemePalette.OK);
        }
        if (data.showScale && !cell.minText.isEmpty()) {
            scene.text(cell.minText, L, 410f, 24f, ThemeScene.LEFT, ThemeKit.captionColor(has));
            scene.text(cell.maxText, right, 410f, 24f, ThemeScene.RIGHT, ThemeKit.captionColor(has));
        }
    }

    /** Several gauges as rows: caption left, figure right, bar below, optional note line. */
    private static void rows(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        int n = data.cellCount;
        float right = width - L, span = right - L;
        float footer = data.footer.isEmpty() ? 0f : 30f;
        float pitch = (ThemeKit.BOTTOM - ThemeKit.TOP - footer) / n;
        float size = n == 2 ? 64f : n == 3 ? 48f : 36f;
        float caption = n == 2 ? 24f : 22f;
        boolean note = n <= 3;
        int segments = n == 4 ? 24 : 30;
        for (int i = 0; i < n; i++) {
            ThemeData.Cell cell = data.cell(i);
            float top = ThemeKit.TOP + i * pitch;
            float baseline = top + size * 0.86f;
            float valueWidth = ThemeScene.width(cell.text, size) + (cell.unit.isEmpty() ? 0f : ThemeScene.width(cell.unit, size * 0.4f) + 8f);
            scene.text(cell.label, L, baseline, ThemeKit.fitSize(cell.label, caption, span - valueWidth - 16f), ThemeScene.LEFT, ThemePalette.DIM);
            scene.numberUnit(cell.text, cell.unit, right, baseline, size, Math.max(22f, size * 0.4f), ThemeScene.RIGHT, ThemeKit.figureColor(cell), ThemePalette.DIM);
            float barTop = top + size + 12f;
            float barHeight = Math.max(12f, Math.min(34f, pitch - size - 26f - (note ? 26f : 0f)));
            ThemeKit.segments(scene, cell, palette, L, barTop, span, barHeight, segments, n == 4 ? 3f : 4f);
            String line = !cell.tag.isEmpty() ? cell.tag : cell.note;
            if (note && !line.isEmpty()) scene.text(line, L, barTop + barHeight + 28f, 22f, ThemeScene.LEFT, cell.tagColor != 0 ? cell.tagColor : ThemePalette.DIM);
        }
        if (!data.footer.isEmpty()) scene.text(data.footer, right, ThemeKit.BOTTOM - 4f, 22f, ThemeScene.RIGHT, ThemePalette.DIM);
    }

    /** Four wheels as a 2 x 2 block keeping the car's layout: front row above rear row, left wheel left. */
    private static void tyres(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        float usable = width - 2 * L, gap = 28f, cell = (usable - gap) / 2f;
        float[] tops = {ThemeKit.TOP + 8f, ThemeKit.TOP + 8f + 176f};
        for (int i = 0; i < 4; i++) {
            ThemeData.Cell c = data.cell(i);
            // Two upright columns (the fit does not shear this block), so both rows start at the same x.
            float x = L + (i % 2) * (cell + gap), top = tops[i / 2];
            scene.text(c.label, x, top + 22f, ThemeKit.fitSize(c.label, 24f, cell), ThemeScene.LEFT, ThemePalette.DIM);
            float size = 56f, baseline = top + 22f + size;
            float noteWidth = c.note.isEmpty() ? 0f : ThemeScene.width(c.note, 24f) + 10f, unitWidth = c.unit.isEmpty() ? 0f : ThemeScene.width(c.unit, 24f) + 8f;
            // Figure, target suffix and unit form one line: "2.1 / 2.4 bar".
            float figure = ThemeKit.fitSize(c.text, size, cell - noteWidth - unitWidth);
            float figureWidth = ThemeScene.width(c.text, figure);
            scene.text(c.text, x, baseline, figure, ThemeScene.LEFT, ThemeKit.figureColor(c));
            if (!c.note.isEmpty()) scene.text(c.note, x + figureWidth + 10f, baseline, 24f, ThemeScene.LEFT, ThemePalette.DIM);
            if (!c.unit.isEmpty()) scene.text(c.unit, x + figureWidth + noteWidth + 8f, baseline, 24f, ThemeScene.LEFT, ThemePalette.DIM);
            ThemeKit.segments(scene, c, palette, x, baseline + 14f, cell, 16f, 14, 3f);
        }
        if (!data.footer.isEmpty()) scene.text(data.footer, width / 2f, ThemeKit.BOTTOM - 4f, 24f, ThemeScene.CENTER, ThemePalette.DIM);
    }
}

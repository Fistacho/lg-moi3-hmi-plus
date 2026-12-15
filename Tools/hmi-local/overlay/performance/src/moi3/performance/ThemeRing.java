package moi3.performance;

/**
 * Ring theme: every gauge is a 270 degree ring opening downwards, with the figure inside it. One big ring for a
 * single reading, mini rings for several. Builds a ThemeScene for an item of width w and 500 px height; the factory
 * title owns y < 120 and the content runs from 124 to about 480.
 */
final class ThemeRing {
    static final float CY = 300f, RADIUS = 132f, WIDTH = 34f;

    private ThemeRing() {
    }

    static void build(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        scene.reset();
        switch (data.layout) {
            case ThemeData.TEMPERATURE: temperature(scene, data, palette, words, width); break;
            case ThemeData.ROWS3:
                rows(scene, data, palette, words, width); break;
            case ThemeData.TYRES: tyres(scene, data, palette, words, width); break;
            default: scalar(scene, data, palette, words, width);
        }
    }

    private static void ticks(ThemeScene scene, float cx, float cy, float outer, int count, int major) {
        for (int i = 0; i <= count; i++) {
            boolean big = i % major == 0;
            scene.radial(cx, cy, ThemeKit.ringAngle((float) i / count), outer + 8f, outer + (big ? 22f : 15f), big ? 3f : 2f, ThemePalette.FAINT);
        }
    }

    private static void endLabels(ThemeScene scene, float cx, String low, String high, int color) {
        scene.text(low, cx - 100f, CY + 142f, 24f, ThemeScene.CENTER, color);
        scene.text(high, cx + 100f, CY + 142f, 24f, ThemeScene.CENTER, color);
    }

    /** Inner figure of the big ring, shrunk when the text would touch the ring. */
    /** The figure and its unit side by side must stay inside the ring: the figure shrinks by what the unit takes. */
    private static float figure(String text, String unit, float unitSize, float size) {
        return figure(text, unit, unitSize, size, RADIUS, WIDTH);
    }

    private static float figure(String text, String unit, float unitSize, float size, float r, float w) {
        float inner = 2 * (r - w / 2f) - 28f;
        float unitWidth = unit == null || unit.isEmpty() ? 0f : ThemeScene.width(unit, unitSize) + Math.max(4f, unitSize * 0.42f);
        return ThemeKit.fitSize(text, size, inner - unitWidth);
    }

    private static void scalar(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        ThemeData.Cell cell = data.cell(0);
        float cx = width / 2f;
        ThemeKit.ring(scene, cell, palette, cx, CY, RADIUS, WIDTH, true);
        ticks(scene, cx, CY, RADIUS + WIDTH / 2f, 18, 3);
        boolean has = cell.present();
        float size = figure(cell.text, cell.unit, 28f, 88f);
        scene.numberUnit(cell.text, cell.unit, cx, CY + 22f, size, 28f, ThemeScene.CENTER, has ? ThemePalette.TEXT : ThemePalette.DIM, ThemePalette.DIM);
        if (data.showMax && Double.isFinite(cell.mark) && !cell.note.isEmpty())
            scene.text(ThemeKit.up(words, "instrument.max") + " " + cell.note + (cell.unit.isEmpty() ? "" : " " + cell.unit), cx, CY + 62f, 24f, ThemeScene.CENTER, ThemePalette.DIM);
        if (data.showScale && !cell.minText.isEmpty()) endLabels(scene, cx, cell.reversed ? cell.maxText : cell.minText, cell.reversed ? cell.minText : cell.maxText, ThemeKit.captionColor(has));
        if (cell.signed && data.showScale) scene.text("0", cx, CY - RADIUS + WIDTH / 2f + 40f, 24f, ThemeScene.CENTER, ThemeKit.captionColor(has));
        if (!cell.tag.isEmpty()) scene.text(cell.tag, cx, CY + 62f, 24f, ThemeScene.CENTER, cell.tagColor != 0 ? cell.tagColor : ThemePalette.DIM);
    }

    private static void temperature(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        ThemeData.Cell cell = data.cell(0);
        float cx = width / 2f, outer = RADIUS + WIDTH / 2f;
        ThemeKit.ring(scene, cell, palette, cx, CY, RADIUS, WIDTH, false);
        // Ideal range: a 6 px band hugging the ring in the in-range green, the same colour whatever the state of the reading.
        if (Double.isFinite(cell.idealLow))
            scene.arc(cx, CY, outer + 3f, outer + 9f, ThemeKit.ringAngle(ThemeKit.fraction(cell.idealLow, cell.min, cell.max)),
                ThemeKit.ringAngle(ThemeKit.fraction(cell.idealHigh, cell.min, cell.max)), ThemePalette.OK);
        if (cell.present()) scene.radial(cx, CY, ThemeKit.ringAngle(ThemeKit.position(cell, cell.value)), RADIUS - WIDTH / 2f - 8f, outer + 8f, 5f, ThemePalette.TEXT);
        scene.numberUnit(cell.text, cell.unit, cx, CY + 22f, figure(cell.text, cell.unit, 30f, 88f), 30f, ThemeScene.CENTER, cell.present() ? ThemePalette.TEXT : ThemePalette.DIM, ThemePalette.DIM);
        if (!cell.tag.isEmpty()) scene.text(cell.tag, cx, CY + 66f, 28f, ThemeScene.CENTER, cell.tagColor != 0 ? cell.tagColor : ThemePalette.DIM);
        if (data.showScale && !cell.minText.isEmpty()) endLabels(scene, cx, cell.minText, cell.maxText, ThemeKit.captionColor(cell.present()));
    }

    /** Several gauges as mini rings: one row of 2 or 3, or a 2 x 2 grid of 4 (tyres, monitor). */
    private static void rows(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        int n = data.cellCount;
        float usable = width - 2 * ThemeKit.SIDE;
        boolean grid = n == 4;
        float r = grid ? Math.min(58f, usable / 8f) : Math.min(n == 2 ? 104f : 76f, usable / (2f * n) - 12f);
        float stroke = Math.max(10f, r * 0.24f), outer = r + stroke / 2f;
        float valueSize = Math.max(26f, r * (n == 2 ? 0.62f : grid ? 0.74f : 0.6f)), unitSize = Math.max(20f, valueSize * 0.42f);
        float caption = n == 2 ? 24f : 22f;
        float footer = data.footer.isEmpty() ? 0f : 28f;
        float blockTop = ThemeKit.TOP, blockBottom = ThemeKit.BOTTOM - footer;
        float cellHeight = 2 * outer + caption + 10f + (grid ? 0f : 26f);
        float slack = Math.max(0f, (blockBottom - blockTop) - (grid ? 2 * cellHeight : cellHeight));
        for (int i = 0; i < n; i++) {
            ThemeData.Cell cell = data.cell(i);
            float cx, cy;
            if (grid) {
                cx = width / 2f + (i % 2 == 0 ? -1 : 1) * Math.min(usable / 4f, 140f);
                cy = blockTop + slack / 2f + outer + (i / 2) * (cellHeight + slack / 2f);
            } else {
                cx = width / 2f + (i - (n - 1) / 2f) * (usable / n);
                cy = blockTop + slack / 2f + outer;
            }
            ThemeKit.ring(scene, cell, palette, cx, cy, r, stroke, false);
            boolean has = cell.present();
            scene.numberUnit(cell.text, cell.unit, cx, cy + valueSize * 0.34f, ThemeKit.fitSize(cell.text, valueSize, 2 * (r - stroke / 2f) - 14f), unitSize, ThemeScene.CENTER,
                ThemeKit.figureColor(cell), ThemePalette.DIM);
            float cellWidth = grid ? Math.min(usable / 2f - 10f, 230f) : usable / n - 8f;
            scene.text(cell.label, cx, cy + outer + caption + 4f, ThemeKit.fitSize(cell.label, caption, cellWidth), ThemeScene.CENTER, ThemePalette.DIM);
            String line = !cell.tag.isEmpty() ? cell.tag : cell.note;
            if (!line.isEmpty() && !grid) scene.text(line, cx, cy + outer + caption + 4f + 26f, ThemeKit.fitSize(line, 22f, cellWidth), ThemeScene.CENTER, cell.tagColor != 0 ? cell.tagColor : ThemePalette.DIM);
        }
        if (!data.footer.isEmpty()) scene.text(data.footer, width / 2f, ThemeKit.BOTTOM - 4f, 22f, ThemeScene.CENTER, ThemePalette.DIM);
    }

    /**
     * Four wheels in the car's layout (front row above rear row, left wheel left). Each quadrant has the label on top, a
     * ring on its left (pressure against the target) and, to the right of the ring, the figure with its unit and below it
     * the target. The figure is as large as in Bars.
     */
    private static void tyres(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        float usable = width - 2 * ThemeKit.SIDE, gap = 16f, quadrant = (usable - gap) / 2f;
        float r = 46f, stroke = 15f, outer = r + stroke / 2f;
        float[] tops = {ThemeKit.TOP + 6f, ThemeKit.TOP + 6f + 180f};
        for (int i = 0; i < 4; i++) {
            ThemeData.Cell c = data.cell(i);
            float x0 = ThemeKit.SIDE + (i % 2) * (quadrant + gap), top = tops[i / 2];
            scene.text(c.label, x0, top + 20f, ThemeKit.fitSize(c.label, 22f, quadrant), ThemeScene.LEFT, ThemePalette.DIM);
            float cy = top + 34f + outer;
            ThemeKit.ring(scene, c, palette, x0 + outer, cy, r, stroke, false);
            float x = x0 + 2 * outer + 14f, room = quadrant - 2 * outer - 14f;
            float unitWidth = c.unit.isEmpty() ? 0f : ThemeScene.width(c.unit, 24f) + 10f;
            float figure = ThemeKit.fitSize(c.text, 56f, room - unitWidth);
            scene.numberUnit(c.text, c.unit, x, cy + 6f, figure, 24f, ThemeScene.LEFT, ThemeKit.figureColor(c), ThemePalette.DIM);
            if (!c.note.isEmpty()) scene.text(c.note, x, cy + 50f, ThemeKit.fitSize(c.note, 26f, room), ThemeScene.LEFT, ThemePalette.DIM);
        }
        if (!data.footer.isEmpty()) scene.text(data.footer, width / 2f, ThemeKit.BOTTOM - 4f, 22f, ThemeScene.CENTER, ThemePalette.DIM);
    }
}

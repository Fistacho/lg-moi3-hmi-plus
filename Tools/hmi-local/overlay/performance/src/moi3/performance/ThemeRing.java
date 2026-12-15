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
}

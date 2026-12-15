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
        scene.roles(palette);
        switch (data.layout) {
            case ThemeData.TEMPERATURE: temperature(scene, data, palette, words, width); break;
            case ThemeData.ROWS2: case ThemeData.ROWS3: case ThemeData.MONITOR:
                rows(scene, data, palette, words, width); break;
            case ThemeData.TYRES: tyres(scene, data, palette, words, width); break;
            case ThemeData.GMETER: gmeter(scene, data, palette, words, width); break;
            case ThemeData.COMPASS: compass(scene, data, palette, words, width); break;
            case ThemeData.ALTITUDE: altitude(scene, data, palette, words, width); break;
            case ThemeData.CLOCK: clock(scene, data, palette, words, width); break;
            case ThemeData.VU: vu(scene, data, palette, words, width); break;
            case ThemeData.SPECTRUM: spectrum(scene, data, palette, words, width); break;
            case ThemeData.SHIFT: shift(scene, data, palette, words, width); break;
            case ThemeData.LAUNCH: launch(scene, data, palette, words, width); break;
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
        // A long unit (L/100 km, kWh/100 km) would leave the figure small beside it: it gets a line of its own under the figure.
        boolean stacked = cell.unit.length() > 4;
        int figureColor = has ? ThemePalette.TEXT : ThemePalette.DIM;
        if (stacked) {
            scene.text(cell.text, cx, CY + 16f, ThemeKit.fitSize(cell.text, 88f, 2 * (RADIUS - WIDTH / 2f) - 28f), ThemeScene.CENTER, figureColor);
            scene.text(cell.unit, cx, CY + 54f, ThemeKit.fitSize(cell.unit, 26f, 150f), ThemeScene.CENTER, ThemePalette.DIM);
        } else {
            float size = figure(cell.text, cell.unit, 28f, 88f);
            scene.numberUnit(cell.text, cell.unit, cx, CY + 22f, size, 28f, ThemeScene.CENTER, figureColor, ThemePalette.DIM);
        }
        // The line under the figure sits in the lower part of the ring, where the ring is narrow: the unit is not repeated when it has its own line.
        float line = stacked ? CY + 88f : CY + 62f;
        if (data.showMax && Double.isFinite(cell.mark) && !cell.note.isEmpty()) {
            String max = ThemeKit.up(words, "instrument.max") + " " + cell.note + (cell.unit.isEmpty() || stacked ? "" : " " + cell.unit);
            scene.text(max, cx, line, ThemeKit.fitSize(max, stacked ? 22f : 24f, 170f), ThemeScene.CENTER, ThemePalette.DIM);
        }
        if (data.showScale && !cell.minText.isEmpty()) endLabels(scene, cx, cell.reversed ? cell.maxText : cell.minText, cell.reversed ? cell.minText : cell.maxText, ThemeKit.captionColor(has));
        if (cell.signed && data.showScale) scene.text("0", cx, CY - RADIUS + WIDTH / 2f + 40f, 24f, ThemeScene.CENTER, ThemeKit.captionColor(has));
        if (!cell.tag.isEmpty()) scene.text(cell.tag, cx, line, 24f, ThemeScene.CENTER, cell.tagColor != 0 ? cell.tagColor : ThemePalette.DIM);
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
        if (!data.footer.isEmpty()) scene.text(data.footer, width / 2f, ThemeKit.BOTTOM - 4f, 22f, ThemeScene.CENTER, data.footerColor != 0 ? data.footerColor : ThemePalette.DIM);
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

    private static void gmeter(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        float cx = width / 2f, cy = 256f, r = 118f;
        float scale = r / 1.2f;
        scene.arc(cx, cy, r - 3f, r + 3f, 0f, 360f, ThemePalette.TRACK);
        scene.arc(cx, cy, r * 0.5f - 1.5f, r * 0.5f + 1.5f, 0f, 360f, ThemePalette.TRACK);
        scene.rect(cx - 1f, cy - r, 2f, 2 * r, ThemePalette.TRACK);
        scene.rect(cx - r, cy - 1f, 2 * r, 2f, ThemePalette.TRACK);
        boolean has = Double.isFinite(data.lateral) && Double.isFinite(data.longitudinal);
        if (has) {
            float x = cx + (float) Math.max(-1.2, Math.min(1.2, data.lateral)) * scale;
            float y = cy - (float) Math.max(-1.2, Math.min(1.2, data.longitudinal)) * scale;
            scene.line(cx, cy, x, y, 4f, palette.mid);
            scene.arc(x, y, 0f, 14f, 0f, 360f, palette.accent);
            scene.arc(x, y, 0f, 6f, 0f, 360f, ThemePalette.TEXT);
        }
        scene.numberUnit(data.cell(0).text, data.cell(0).unit, cx, 448f, 72f, 28f, ThemeScene.CENTER, has ? ThemePalette.TEXT : ThemePalette.DIM, ThemePalette.DIM);
    }

    private static void compass(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        float cx = width / 2f;
        boolean has = Double.isFinite(data.heading);
        float turn = has ? (float) -data.heading : 0f;
        scene.arc(cx, CY, RADIUS - 3f, RADIUS + 3f, 0f, 360f, ThemePalette.TRACK);
        for (int i = 0; i < 72; i++) {
            boolean big = i % 9 == 0, mid = i % 3 == 0;
            scene.radial(cx, CY, turn + i * 5f, RADIUS - (big ? 26f : mid ? 18f : 12f), RADIUS - 4f, big ? 4f : 2f, big ? ThemePalette.TEXT : ThemePalette.FAINT);
        }
        // North: an accent triangle riding the ring, the fixed pointer at the top shows the heading. Without a heading there is
        // nothing to point at, so neither is drawn (no data, no marks).
        if (has) {
            double a = Math.toRadians(turn);
            float s = (float) Math.sin(a), c = (float) -Math.cos(a), r0 = RADIUS + 12f, r1 = RADIUS + 34f;
            scene.triangle(cx + r0 * s, CY + r0 * c, cx + r1 * s - 9f * c, CY + r1 * c + 9f * s, cx + r1 * s + 9f * c, CY + r1 * c - 9f * s, palette.accent);
            scene.triangle(cx - 10f, CY - RADIUS - 30f, cx + 10f, CY - RADIUS - 30f, cx, CY - RADIUS - 12f, palette.light);
        }
        scene.numberUnit(data.headingText, has ? "\u00b0" : "", cx, CY + 22f, 88f, 36f, ThemeScene.CENTER, has ? ThemePalette.TEXT : ThemePalette.DIM, ThemePalette.DIM);
        if (has) scene.text(data.headingWord, cx, CY + 68f, 30f, ThemeScene.CENTER, palette.light);
    }

    private static void altitude(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        ThemeData.Cell cell = data.cell(0);
        float cx = width / 2f;
        // Altitude has no scale, so there is nothing to draw but the figure and its unit (the same in Bars).
        scene.numberUnit(cell.text, cell.unit, cx, CY + 32f, ThemeKit.fitSize(cell.text, 120f, 2 * RADIUS - 20f), 34f, ThemeScene.CENTER, cell.present() ? ThemePalette.TEXT : ThemePalette.DIM, ThemePalette.DIM);
    }

    private static void clock(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        float cx = width / 2f;
        boolean has = data.clockSecond >= 0;
        scene.arc(cx, CY, RADIUS - 5f, RADIUS + 5f, 0f, 360f, ThemePalette.TRACK);
        for (int i = 0; i < 60; i++) {
            boolean hour = i % 5 == 0;
            scene.radial(cx, CY, i * 6f, RADIUS + 12f, RADIUS + (hour ? 30f : 20f), hour ? 3f : 2f, hour ? ThemePalette.DIM : ThemePalette.FAINT);
        }
        if (has) scene.arc(cx, CY, RADIUS - 5f, RADIUS + 5f, 0f, Math.max(0.5f, (data.clockSecond % 60) * 6f), palette.accent);
        scene.text(data.clockText, cx, CY + 28f, ThemeKit.fitSize(data.clockText, 96f, 2 * RADIUS - 56f), ThemeScene.CENTER, has ? ThemePalette.TEXT : ThemePalette.DIM);
        if (has) scene.text(data.clockSeconds, cx, CY + 72f, 26f, ThemeScene.CENTER, ThemePalette.DIM);
    }

    private static void vu(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        if (!data.available) {
            noSignal(scene, data, width / 2f, CY);
            return;
        }
        float usable = width - 2 * ThemeKit.SIDE, r = Math.min(104f, usable / 4f - 10f), stroke = Math.max(12f, r * 0.24f), cy = ThemeKit.CENTER_Y - 18f;
        for (int i = 0; i < 2; i++) {
            ThemeData.Cell cell = data.cell(i);
            float cx = width / 2f + (i == 0 ? -1 : 1) * usable / 4f;
            ThemeKit.ring(scene, cell, palette, cx, cy, r, stroke, true);
            if (cell.present() && cell.value > cell.max - 4) scene.arc(cx, cy, r - stroke / 2f, r + stroke / 2f, ThemeKit.ringAngle(ThemeKit.fraction(cell.max - 4, cell.min, cell.max)), ThemeKit.ringAngle(ThemeKit.position(cell, cell.value)), ThemePalette.HOT);
            scene.text(cell.label, cx, cy + r + stroke / 2f + 42f, 34f, ThemeScene.CENTER, ThemePalette.TEXT);
        }
    }

    /** The audio pages without a signal: no frame, only the words on the plain tile. */
    private static void noSignal(ThemeScene scene, ThemeData data, float cx, float cy) {
        scene.text(data.footer, cx, cy + 10f, 36f, ThemeScene.CENTER, ThemePalette.TEXT);
    }

    private static void spectrum(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        float cx = width / 2f, cy = CY - 10f, inner = 52f, reach = 84f;
        if (!data.bandsValid) {
            noSignal(scene, data, cx, cy);
            return;
        }
        int n = ThemeData.BANDS_COUNT;
        float step = 300f / n, startAngle = -150f;
        for (int i = 0; i < n; i++) {
            float a0 = startAngle + i * step + 3f, a1 = startAngle + (i + 1) * step - 3f;
            double level = data.bands[i];
            scene.arc(cx, cy, inner, inner + 5f, a0, a1, ThemePalette.TRACK);
            float tip = inner + 5f + (float) (reach * Math.max(0.0, Math.min(1.0, level)));
            if (level > 0.02) scene.arc(cx, cy, inner, tip, a0, a1, level > 0.85 ? palette.light : palette.accent);
        }
        // Frequency axis as in the standard page: 60 Hz at the start of the ring, 16 kHz at its end, 1 kHz between.
        double a = Math.toRadians(-150);
        float edge = inner + 5f + reach + 14f;
        scene.text("60", cx + edge * (float) Math.sin(a) - 4f, cy - edge * (float) Math.cos(a) + 24f, 24f, ThemeScene.RIGHT, ThemePalette.DIM);
        scene.text("16k", cx - edge * (float) Math.sin(a) + 4f, cy - edge * (float) Math.cos(a) + 24f, 24f, ThemeScene.LEFT, ThemePalette.DIM);
        scene.text("1k", cx, cy + 9f, 24f, ThemeScene.CENTER, ThemePalette.DIM);
    }

    private static void shift(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        ThemeData.Cell cell = data.cell(0);
        float cx = width / 2f, r = 120f, w = 30f, outer = r + w / 2f;
        int warn = data.stage == 2 ? ThemePalette.HOT : data.stage == 1 ? ThemePalette.WARN : 0;
        cell.color = warn;
        ThemeKit.ring(scene, cell, palette, cx, CY, r, w, false);
        float redStart = ThemeKit.ringAngle((float) data.redline);
        scene.arc(cx, CY, outer + 5f, outer + 11f, redStart, ThemeKit.ringAngle(1f), ThemePalette.HOT);
        ticks(scene, cx, CY, outer + 5f, 8, 1);
        scene.numberUnit(data.speedText, data.speedUnit, cx, CY + 22f, figure(data.speedText, data.speedUnit, 26f, 88f, r, w), 26f, ThemeScene.CENTER, ThemePalette.TEXT, ThemePalette.DIM);
        scene.text(data.cue, cx, CY - 56f, ThemeKit.fitSize(data.cue, 30f, 136f), ThemeScene.CENTER, ThemePalette.HOT);
        scene.numberUnit(cell.text, cell.unit, cx, CY + 62f, 32f, 24f, ThemeScene.CENTER, warn != 0 ? warn : ThemePalette.DIM, ThemePalette.DIM);
        if (data.showScale && !cell.minText.isEmpty()) endLabels(scene, cx, cell.minText, cell.maxText, ThemePalette.DIM);
    }

    /**
     * Launch timer: one ring that fills from the segment's start speed to its end speed with the run time inside it, the
     * status under the time and, along the open bottom of the ring, the start speed, the session best and the end speed.
     */
    private static void launch(ThemeScene scene, ThemeData data, ThemePalette palette, ThemeData.Words words, int width) {
        ThemeData.Cell run = data.cell(0), best = data.cell(1);
        float cx = width / 2f;
        boolean has = run.present();
        ThemeKit.ring(scene, run, palette, cx, CY, RADIUS, WIDTH, false);
        scene.numberUnit(run.text, run.unit, cx, CY + 22f, figure(run.text, run.unit, 28f, 88f), 28f, ThemeScene.CENTER, run.text.equals("--") ? ThemePalette.DIM : ThemePalette.TEXT, ThemePalette.DIM);
        if (!run.tag.isEmpty()) scene.text(run.tag, cx, CY + 62f, ThemeKit.fitSize(run.tag, 24f, 2 * (RADIUS - WIDTH / 2f) - 40f), ThemeScene.CENTER, run.tagColor != 0 ? run.tagColor : ThemePalette.DIM);
        scene.text(run.minText, cx - 116f, CY + 142f, 24f, ThemeScene.CENTER, ThemePalette.DIM);
        scene.text(run.maxText, cx + 116f, CY + 142f, 24f, ThemeScene.CENTER, ThemePalette.DIM);
        float label = ThemeKit.fitSize(best.label, 22f, 70f);
        float gap = 8f, size = 28f;
        float labelWidth = ThemeScene.width(best.label, label), valueWidth = ThemeScene.width(best.text, size) + (best.unit.isEmpty() ? 0f : ThemeScene.width(best.unit, 22f) + 9f);
        float left = cx - (labelWidth + gap + valueWidth) / 2f;
        scene.text(best.label, left, CY + 142f, label, ThemeScene.LEFT, ThemePalette.DIM);
        scene.numberUnit(best.text, best.unit, left + labelWidth + gap, CY + 142f, size, 22f, ThemeScene.LEFT, best.text.equals("--") ? ThemePalette.DIM : ThemePalette.TEXT, ThemePalette.DIM);
    }
}

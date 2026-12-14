package moi3.performance;

import de.vw.mib.graphics.Color4f;
import de.vw.mib.graphics.Graphics3D;
import de.vw.mib.graphics.GraphicsException;
import de.vw.mib.graphics.Rectangle;
import de.vw.mib.graphics.drawable.DrawableException;
import de.vw.mib.graphics.drawable.shape.PolyLineDrawable;
import de.vw.mib.graphics.drawable.shape.RectangleDrawable;
import de.vw.mib.graphics.math.geometry.Point2f;
import de.vw.mib.widgets.AbstractWidget;
import de.vw.mib.widgets.StaticImage;
import de.vw.mib.widgets.models.ViewModel;
import de.vw.mib.widgets.models.WidgetModel;
import de.vw.mib.widgets.models.TextAreaModel;
import de.vw.mib.widgets.params.StaticImageParams;
import de.vw.mib.widgets.ui.AbstractWidgetUI;
import java.util.Arrays;
import java.util.List;

/** Instrument content inside the shared factory page, with no view or input hooks. */
final class VisualizerPage {
    private static final int[] LEVELS = {-40, -30, -20, -10, 0};
    private static final int BAND_COUNT = 12;
    private static final long BAND_DELAY_NS = 80_000_000L;
    static final double VU_MIN = -40;
    private static final int SEGMENTS = 16;
    private static final int TILE_SKEW = 108;
    private static final int SPECTRUM_INSET = 20;
    private static final double PEAK_HOLD_SECONDS = 0.8;

    static AudioFace add(List<AbstractWidget> widgets, boolean spectrum, int width, int height, int displayPosition,
                         TextAreaModel title, TextAreaModel scale, TextAreaModel channel) {
        // The later banks put the left item 42 px outside the screen. The final right
        // item is centred in its larger canvas, so the spectrum needs extra right clearance.
        int x = displayPosition == 3 ? 42 : displayPosition == 5 ? -48 : 0;
        if (displayPosition == 0) width -= 52;
        if (displayPosition == 3) width -= 42;
        if (displayPosition == 5) width -= 30;
        StaticImageParams params = new StaticImageParams();
        params.x = x;
        params.width = width;
        params.height = height;
        params.layoutable = false;
        StaticImage canvas = new StaticImage();
        canvas.init(params, "Visualizer_Instruments", 0);
        int contentTop = DialLayout.topBelowTitle(title.get_y(), title.get_height(), title.get_lineSpacing()) + 12;
        AudioFace face = new AudioFace(spectrum, contentTop);
        canvas.setUI(face);
        widgets.add(canvas);
        if (spectrum) {
            label(widgets, "Low", "60", x + frequencyX(width, height, 0), height - 27, 48, 23, scale);
            label(widgets, "Mid", "1k", x + frequencyX(width, height, 6), height - 27, 48, 23, scale);
            label(widgets, "High", "16k", x + frequencyX(width, height, 11), height - 27, 62, 23, scale);
        } else {
            for (int side = 0; side < 2; side++) {
                float top = dialTop(height, side, contentTop), radius = dialRadius(width, height);
                for (int level : LEVELS) {
                    Point2f p = dialPoint(width, top, radius, level, 32);
                    label(widgets, "Scale_" + side + "_" + level,
                          level == 0 ? "0" : "\u2212" + -level, x + Math.round(p.x), Math.round(p.y), 57, 23, scale);
                }
                label(widgets, "Channel_" + side, side == 0 ? "L" : "R",
                      x + center(width) - Math.round(radius * 0.65f) - 7, Math.round(top + 40), 48, 30, channel);
            }
        }
        return face;
    }

    private static void label(List<AbstractWidget> widgets, String name, String value, int x, int centerY,
                              int width, int size, TextAreaModel template) {
        de.vw.mib.widgets.TextArea label = PerformancePage.text("Visualizer_" + name, value,
                x - width / 2, centerY - 21, width, 42, template, true);
        de.vw.mib.graphics.font.FontAttribs font = new de.vw.mib.graphics.font.FontAttribs(label.get_font());
        font.setSize(size);
        label.set_font(font);
        label.set_alignmentHorizontal(1);
        label.set_alignmentVertical(1);
        label.set_baselineOffset(0);
        widgets.add(label);
    }

    private static float dialTop(int height, int channel, int contentTop) {
        int first = Math.max(145, contentTop + 46); // Scale marks extend 32 px above the arc.
        return first + channel * (height - first - 49) * 0.53f;
    }
    private static int center(int width) { return width / 2 + 8; }
    private static float dialRadius(int width, int height) { return Math.min(center(width) * 0.98f, height * 0.76f); }
    private static Point2f dialPoint(int width, float top, float radius, double value, float offset) {
        double angle = Math.toRadians(-34 + 68 * (40 + value) / 40);
        return new Point2f(center(width) + (float) Math.sin(angle) * (radius + offset),
            top + radius - (float) Math.cos(angle) * (radius + offset));
    }
    private static float skew(float y, int height) { return TILE_SKEW * (height - y) / height; }
    private static float barPitch(int width) { return (width - TILE_SKEW - 2 * SPECTRUM_INSET) / 12f; }
    private static int frequencyX(int width, int height, int band) {
        return Math.round(SPECTRUM_INSET + (band + .5f) * barPitch(width) + skew(height - 31, height));
    }

    private static float[] quad(float left, float right, int top, int bottom, int height) {
        return new float[]{left + skew(top, height), top, left + skew(bottom, height), bottom,
                           right + skew(top, height), top, right + skew(bottom, height), bottom};
    }

    static double bandSweep(long elapsedNanos, int band) {
        return EntranceInstruments.sweep(elapsedNanos - band * BAND_DELAY_NS);
    }

    static final class AudioFace extends AbstractWidgetUI {
        private RectangleDrawable rectangle;
        private PolyLineDrawable stroke;
        private VectorInstrumentsUI.FillArcMesh segments;
        private final float[] segmentVertices = new float[(6 * BAND_COUNT * SEGMENTS - 2) * 2];
        private final boolean spectrum;
        private final int contentTop;
        private long entranceStart;
        private boolean entering;
        AudioFace(boolean spectrum, int contentTop) { this.spectrum = spectrum; this.contentTop = contentTop; }
        void startEntrance() { entranceStart = System.nanoTime(); entering = true; }
        void stopEntrance() { entering = false; }
        boolean entranceRunning() { return isSweeping(System.nanoTime() - entranceStart); }
        private boolean isSweeping(long age) {
            long tail = spectrum ? (BAND_COUNT - 1) * BAND_DELAY_NS : 0;
            return entering && EntranceInstruments.sweeping(Math.max(0, age - tail));
        }
        private final double[] peaks = new double[BAND_COUNT];
        private final double[] holdUntil = new double[BAND_COUNT];
        private long lastSpectrumFrame;

        @Override public void paint(Graphics3D graphics, ViewModel view, WidgetModel widget, Rectangle clip,
                                    Rectangle bounds, boolean debug, float alpha, int effect) {
            int width = widget.get_width(), height = widget.get_height();
            long now = System.nanoTime();
            long entranceAge = now - entranceStart;
            boolean sweeping = isSweeping(entranceAge);
            if (!sweeping) entering = false;
            double elapsed = now / 1e9;
            double[] samples = PlaybackFeed.latest();
            int accent = ShiftLightTheme.accentColor();
            try {
                if (rectangle == null) rectangle = graphics.getDrawableManager().createRectangleDrawable();
                if (stroke == null) stroke = graphics.getDrawableManager().createPolyLineDrawable();
                if (!spectrum) {
                    double sweep = sweeping ? EntranceInstruments.sweep(entranceAge) : 0;
                    for (int channel = 0; channel < 2; channel++) {
                        double level = sweeping ? VU_MIN * (1 - sweep) : samples == null ? VU_MIN : samples[channel];
                        dial(width, height, channel, level, accent, alpha);
                    }
                } else {
                    int bottom = height - 48;
                    int pitch = (bottom - Math.max(145, contentTop)) / SEGMENTS;
                    float widthPerBand = barPitch(width);
                    int used = 0;
                    double dt = Math.max(0, (now - lastSpectrumFrame) / 1e9);
                    int axisLeft = Math.round(SPECTRUM_INSET + skew(bottom + 4, height));
                    rect(axisLeft, bottom + 4, Math.round(widthPerBand * 12), 1, 0xFF77797B, alpha);
                    for (int band = 0; band < BAND_COUNT; band++) {
                        double percent = sweeping ? bandSweep(entranceAge, band) * 100
                            : samples == null ? 0 : (samples[band + 2] + 65) * 100 / 65;
                        int count = Math.max(0, Math.min(SEGMENTS, (int)Math.ceil(percent * SEGMENTS / 100)));
                        if (sweeping || samples == null) {
                            peaks[band] = 0;
                            holdUntil[band] = 0;
                        } else if (count >= peaks[band]) {
                            peaks[band] = count;
                            holdUntil[band] = elapsed + PEAK_HOLD_SECONDS;
                        } else if (elapsed > holdUntil[band]) {
                            peaks[band] = Math.max(count, peaks[band] - 8 * Math.min(dt, elapsed - holdUntil[band]));
                        }
                        float left = SPECTRUM_INSET + band * widthPerBand;
                        for (int step = 0; step < count; step++) {
                            int rowBottom = bottom - step * pitch;
                            float[] points = quad(left, left + widthPerBand - 5, rowBottom - pitch + 4, rowBottom, height);
                            if (used != 0) {
                                float lastX = segmentVertices[used - 2], lastY = segmentVertices[used - 1];
                                segmentVertices[used++] = lastX;
                                segmentVertices[used++] = lastY;
                                segmentVertices[used++] = points[0];
                                segmentVertices[used++] = points[1];
                            }
                            System.arraycopy(points, 0, segmentVertices, used, points.length);
                            used += points.length;
                        }
                        int peak = (int)Math.ceil(peaks[band]);
                        if (peak > 0) {
                            int y = bottom - peak * pitch + 1;
                            rect(Math.round(left + skew(y, height)), y, Math.round(widthPerBand - 5), 3, 0xFFF3F4F6, alpha);
                        }
                    }
                    if (used > 0) {
                        if (segments == null) segments = new VectorInstrumentsUI.FillArcMesh(graphics.getMeshManager(), segmentVertices.length / 2);
                        segments.upload(new VectorDial.FillArc(Arrays.copyOf(segmentVertices, used), accent), 0);
                        segments.draw(graphics, 0, 0, alpha);
                    }
                    lastSpectrumFrame = now;
                }
            } catch (DrawableException error) { logDrawableError(error); }
            catch (GraphicsException error) { logDrawableError(new DrawableException(error)); }
        }

        private void dial(int width, int height, int channel, double db, int accent, float alpha) throws DrawableException {
            float top = dialTop(height, channel, contentTop), radius = dialRadius(width, height);
            arc(width, top, radius, -40, -4, 0xFFF3F4F6, alpha);
            arc(width, top, radius, -4, 0, 0xFFFF332A, alpha);
            for (int level = -40; level <= 0; level += 5) {
                line(new Point2f[]{dialPoint(width, top, radius, level, 5),
                    dialPoint(width, top, radius, level, level % 10 == 0 ? 16 : 12)}, 2, 0xFFF3F4F6, alpha);
            }
            if (!Double.isFinite(db)) return;
            db = Math.max(-40, Math.min(0, db));
            float length = Math.min(105, (height - 176) * 0.34f);
            line(new Point2f[]{dialPoint(width, top, radius, db, -length), dialPoint(width, top, radius, db, 8)},
                5, accent, alpha);
        }

        private void arc(int width, float top, float radius, int first, int last, int color, float alpha) throws DrawableException {
            Point2f[] points = new Point2f[last - first + 1];
            for (int i = 0; i < points.length; i++) points[i] = dialPoint(width, top, radius, first + i, 0);
            line(points, 8, color, alpha);
        }

        private void line(Point2f[] points, int pixels, int color, float alpha) throws DrawableException {
            stroke.setClosed(false);
            stroke.setCoordinates2D(points);
            stroke.setStrokeWidth(pixels);
            stroke.setColor(new Color4f(color));
            stroke.setAlpha(alpha);
            stroke.draw();
        }

        private void rect(int x, int y, int width, int height, int color, float alpha) throws DrawableException {
            rectangle.set(x, y, width, height);
            rectangle.setColor(new Color4f(color));
            rectangle.setAlpha(alpha);
            rectangle.draw();
        }

        @Override public void deInit() {
            disposeDrawable(stroke);
            disposeDrawable(rectangle);
            if (segments != null) segments.mesh.dispose();
            stroke = null;
            rectangle = null;
            segments = null;
            super.deInit();
        }
    }
}

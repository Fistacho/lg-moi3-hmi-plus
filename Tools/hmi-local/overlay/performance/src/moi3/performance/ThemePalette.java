package moi3.performance;

/**
 * Colours of the optional tile theme: neutral text and track tones, state colours and a four-step ramp derived from
 * the accent colour the tiles already use (the pointer colour setting). The pages and the layouts name a state by one of
 * four role colours: blue cold, green in range, amber warning, red too hot or critical. What is drawn for a role depends
 * on the "State colours" setting:
 * <ul>
 * <li>Traffic light (default): the role colours as they are.</li>
 * <li>Accent: "in range" is drawn in the accent colour, the warning in a more yellow amber ({@link #WARN_ACCENT}), the
 * alarm stays red and cold stays blue. The state word is always printed. An accent that cannot be told apart from the
 * other three states, that has too little contrast to the tile or that would hide the pointer mark is not used for "in
 * range": a neutral light grey ({@link #OK_NEUTRAL}) is used instead (red, orange, blue, yellow and white fall under
 * this rule; see {@link #accentOk(int)}).</li>
 * </ul>
 */
final class ThemePalette {
    static final int TEXT = 0xFFECEBE6;
    static final int DIM = 0xFF8D8D96;
    static final int FAINT = 0xFF8A8A94;
    static final int TRACK = 0xFF30303A;
    static final int WARN = 0xFFFFC23D;
    static final int HOT = 0xFFE5242B;
    static final int COOL = 0xFF5AA9FF;
    static final int OK = 0xFF6FCF97;
    /** Warning in Accent mode: more yellow than {@link #WARN}, clearly apart from the orange and Cupra pointer colours. */
    static final int WARN_ACCENT = 0xFFFFCB2E;
    /** "In range" in Accent mode when the accent itself cannot be used. */
    static final int OK_NEUTRAL = 0xFFB9BCC8;
    /** Smallest CIE76 distance between "in range" and each of warning, alarm and cold. */
    static final float MIN_DISTANCE = 30f;
    /** Smallest contrast ratios of "in range" to the track and to the pointer mark. */
    static final float MIN_TRACK_CONTRAST = 3f, MIN_MARK_CONTRAST = 1.4f;

    /** Accent, light accent, mid accent and dark accent (ARGB). */
    int accent, light, mid, dark;
    /** What the roles "in range" and "warning" are drawn as; the roles themselves in Traffic light. Alarm and cold never change. */
    int ok = OK, warn = WARN;
    private boolean accentStates;
    private int ramp;

    ThemePalette() {
        set(0xFFFF8A00);
    }

    /** Traffic light states. */
    void set(int argb) {
        set(argb, false);
    }

    /** True when the states are drawn in the accent scheme. */
    boolean accentStates() {
        return accentStates;
    }

    /** Derives the ramp from one ARGB accent colour (the alpha is ignored) and selects the state colours. */
    void set(int argb, boolean accentStates) {
        if (ramp == (argb | 0xFF000000) && this.accentStates == accentStates) return;
        ramp = argb | 0xFF000000;
        this.accentStates = accentStates;
        ok = accentStates ? accentOk(argb) : OK;
        warn = accentStates ? WARN_ACCENT : WARN;
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        accent = 0xFF000000 | argb & 0xFFFFFF;
        light = mix(r, g, b, 255, 0.55f);
        mid = mix(r, g, b, 0, 0.32f);
        dark = mix(r, g, b, 0, 0.78f);
    }

    /** What is drawn for a role colour; every other colour is drawn as it is. */
    int shown(int color) {
        if (!accentStates) return color;
        return color == OK ? ok : color == WARN ? warn : color;
    }

    /** "In range" in Accent mode: the accent when it is usable, else the neutral grey. */
    static int accentOk(int argb) {
        int rgb = 0xFF000000 | argb;
        boolean apart = distance(rgb, WARN_ACCENT) >= MIN_DISTANCE && distance(rgb, HOT) >= MIN_DISTANCE && distance(rgb, COOL) >= MIN_DISTANCE;
        boolean seen = contrast(rgb, TRACK) >= MIN_TRACK_CONTRAST && contrast(rgb, TEXT) >= MIN_MARK_CONTRAST;
        return apart && seen ? rgb : OK_NEUTRAL;
    }

    /** CIE76 colour difference between two opaque sRGB colours. */
    static float distance(int a, int b) {
        float[] x = lab(a), y = lab(b);
        return (float) Math.sqrt((x[0] - y[0]) * (x[0] - y[0]) + (x[1] - y[1]) * (x[1] - y[1]) + (x[2] - y[2]) * (x[2] - y[2]));
    }

    /** WCAG contrast ratio of two opaque sRGB colours (1 to 21). */
    static float contrast(int a, int b) {
        float x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + 0.05f) / (Math.min(x, y) + 0.05f);
    }

    private static float channel(int c) {
        float v = c / 255f;
        return v <= 0.04045f ? v / 12.92f : (float) Math.pow((v + 0.055f) / 1.055f, 2.4);
    }

    private static float luminance(int argb) {
        return 0.2126f * channel(argb >> 16 & 0xFF) + 0.7152f * channel(argb >> 8 & 0xFF) + 0.0722f * channel(argb & 0xFF);
    }

    private static float[] lab(int argb) {
        float r = channel(argb >> 16 & 0xFF), g = channel(argb >> 8 & 0xFF), b = channel(argb & 0xFF);
        float x = f((0.4124f * r + 0.3576f * g + 0.1805f * b) / 0.95047f);
        float y = f(0.2126f * r + 0.7152f * g + 0.0722f * b);
        float z = f((0.0193f * r + 0.1192f * g + 0.9505f * b) / 1.08883f);
        return new float[]{116f * y - 16f, 500f * (x - y), 200f * (y - z)};
    }

    private static float f(float t) {
        return t > 216f / 24389f ? (float) Math.cbrt(t) : (24389f / 27f * t + 16f) / 116f;
    }

    /** A dark plate of a state colour: the colour at the given strength over the near-black tile. */
    static int tint(int color, float strength) {
        int r = 11 + Math.round(((color >> 16 & 0xFF) - 11) * strength);
        int g = 11 + Math.round(((color >> 8 & 0xFF) - 11) * strength);
        int b = 11 + Math.round(((color & 0xFF) - 11) * strength);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static int mix(int r, int g, int b, int target, float amount) {
        return 0xFF000000 | Math.round(r + (target - r) * amount) << 16 | Math.round(g + (target - g) * amount) << 8 | Math.round(b + (target - b) * amount);
    }
}

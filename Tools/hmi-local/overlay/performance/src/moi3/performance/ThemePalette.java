package moi3.performance;

/**
 * Colours of the optional tile theme: neutral text and track tones, state colours and a four-step ramp derived from
 * the accent colour the tiles already use (the pointer colour setting). State colours are fixed and mean the same in
 * every page: blue cold, green in range, amber warning, red too hot or critical.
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

    /** Accent, light accent, mid accent and dark accent (ARGB). */
    int accent, light, mid, dark;

    ThemePalette() {
        set(0xFFFF8A00);
    }

    /** Derives the ramp from one ARGB accent colour; the alpha is ignored. */
    void set(int argb) {
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        accent = 0xFF000000 | argb & 0xFFFFFF;
        light = mix(r, g, b, 255, 0.55f);
        mid = mix(r, g, b, 0, 0.32f);
        dark = mix(r, g, b, 0, 0.78f);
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

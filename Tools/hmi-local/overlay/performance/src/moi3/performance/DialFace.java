package moi3.performance;

/** Dial-face choices in selector order. IDs are persisted independently of the order. */
enum DialFace {
    AUDI("audi", "Audi"),
    AUDI_4("audi-4", "Audi chrome", true),
    AUDI_INSET("audi-inset", "Audi dual ring", true),
    BLACK_TINT("black-tint", "Black tint", 0xA0000000),
    BLANK("blank", "Blank"),
    CLASSIC("classic", "Classic"),
    CUPRA("cupra", "Cupra"),
    DARK_GLOSSY("dark-glossy", "Dark glossy"),
    MIB2P("mib2p", "Graphite"),
    MINIMAL("minimal", "Minimal"),
    MINIMAL_INSET("minimal-inset", "Minimal dual ring", true),
    MONITOR_GRAY("monitor-gray", "Monitor gray", 0xFF2B2F35),
    SEAT("seat", "Seat"),
    SKODA("skoda", "Skoda"),
    SKODA_WITHOUT_GLOSS("skoda-without-gloss", "Skoda matte"),
    SKODA_ONE("skoda-one", "Smoked glass"),
    VW("vw", "VW"),
    VW_INSET("vw-inset", "VW dual ring", true),
    VW_2("vw-2", "VW steel");

    final String id;
    final String label;
    final boolean insetRim;
    final int fillColor;

    DialFace(String id, String label) {
        this(id, label, false, 0);
    }

    DialFace(String id, String label, boolean insetRim) {
        this(id, label, insetRim, 0);
    }

    DialFace(String id, String label, int fillColor) {
        this(id, label, false, fillColor);
    }

    DialFace(String id, String label, boolean insetRim, int fillColor) {
        this.id = id;
        this.label = label;
        this.insetRim = insetRim;
        this.fillColor = fillColor;
    }

    boolean vectorFill() { return fillColor != 0; }

    boolean replacesOuterRim() {
        return this != BLANK && this != SKODA_ONE;
    }

    /** The Time clock retains a vector outline for blank and solid-fill faces. */
    boolean clockNeedsVectorRim() {
        return vectorFill() || !replacesOuterRim();
    }

    static DialFace fromId(String id) {
        for (DialFace face : values()) {
            if (face.id.equals(id)) return face;
        }
        return BLANK;
    }

    static String[] labels() {
        DialFace[] faces = values();
        String[] labels = new String[faces.length];
        for (int i = 0; i < faces.length; i++) labels[i] = faces[i].label;
        return labels;
    }
}

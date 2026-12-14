package moi3.performance;

import moi3.i18n.HmiLanguage;

final class TileText {
    static final String MODULE = "tile-runtime";

    private TileText() {}

    static String text(String key) {
        return HmiLanguage.text(MODULE, key);
    }

    static String format(String key, Object... arguments) {
        return HmiLanguage.format(MODULE, key, arguments);
    }
}

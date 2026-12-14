package moi3.desktop;

import de.vw.mib.widgets.models.WidgetModel;

/** Keep the former terminal host open for a middle tile without widening the new terminal. */
final class TileHostBounds {
    final int rightTileWidth, rightAreaWidth;
    private final int middleWidth;

    TileHostBounds(WidgetModel middle, WidgetModel rightTile, WidgetModel rightArea) {
        middleWidth = middle.get_width();
        rightTileWidth = rightTile.get_width();
        rightAreaWidth = rightArea.get_width();
    }

    void extendMiddle(WidgetModel tile, WidgetModel area) {
        if (tile.get_width() != middleWidth) tile.set_width(middleWidth);
        if (area.get_width() != middleWidth) area.set_width(middleWidth);
    }
}

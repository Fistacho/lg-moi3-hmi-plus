package moi3.performance;

import de.vw.mib.widgets.models.StaticImageModel;
import de.vw.mib.widgets.params.StaticImageParams;

/** Keep factory outer-column canvases and crops independent of the item viewport. */
final class TileBackgroundLayout {
    private TileBackgroundLayout() {}

    static void apply(StaticImageParams params, StaticImageModel donor, int viewportWidth) {
        // Factory slot 0 uses a 675px canvas cropped by 105px on the left.
        // FlowList also centres our 570px item inside that canvas (52px offset).
        // Undo both offsets so the original diagonal and inter-tile gap remain visible.
        if (donor.get_width() == 675 && viewportWidth == 570) {
            params.width = donor.get_width();
            int crop = params.width - viewportWidth;
            params.x = -crop - crop / 2;
        } else if (donor.get_width() == 765 && viewportWidth == 565) {
            // The outer-right background starts at the factory canvas origin.
            // Keep its full silhouette and cancel the 100px item-centering inset;
            // squeezing it to the viewport clips the diagonal beside its neighbour.
            params.width = donor.get_width();
            params.x = -(params.width - viewportWidth) / 2;
        }
    }
}

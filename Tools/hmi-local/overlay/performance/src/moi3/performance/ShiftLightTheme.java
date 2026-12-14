package moi3.performance;

import de.vw.mib.graphics.image.Image;
import de.vw.mib.widgets.StaticImage;
import de.vw.mib.widgets.models.StaticImageModel;
import java.nio.ByteBuffer;

/** Uses the selected dial accent and the stock canvas for the full-tile shift warning. */
final class ShiftLightTheme {
    private static final int[] WARNING_RGB={0,0x936D00,0xAB0B20,0x490610};
    static final int DIM_RED=3;
    // Native display roles 0..5 share the four factory alpha silhouettes.
    private static final int[] SHAPE_BY_DISPLAY={0,1,2,2,1,3};

    private ShiftLightTheme(){}

    static int accentColor(){
        int selected=TileThemeSettings.selectedNeedle();
        if(selected!=0)return DialStyles.indicatorColor(selected);
        int fallback=DialStyles.indicatorColor(TileThemeSettings.DEFAULT_NEEDLE);
        ThemeStyle theme=ThemeRegistry.style(TileThemeSettings.theme());
        if(theme==null)return fallback;
        int needle=theme.color("engine_speed","scalar","needle.color",fallback);
        return theme.color("engine_speed","scalar","bar.color",needle);
    }

    static void applyBackground(StaticImage widget,StaticImageModel normal,int displayPosition,int stage){
        Image template=normal.get_image();
        Image warning=stage==0?null:TileIcons.shiftBackground(template,SHAPE_BY_DISPLAY[displayPosition],stage);
        widget.set_image(warning==null?template:warning);
        widget.repaint();
    }

    /** Keep the existing factory alpha byte exactly, including antialiased edge pixels. */
    static ByteBuffer warningPixels(byte[] silhouette,int stage){
        int rgb=WARNING_RGB[stage]<<8;
        ByteBuffer image=ByteBuffer.allocateDirect(silhouette.length);
        for(int i=3;i<silhouette.length;i+=4)image.putInt(rgb|(silhouette[i]&255));
        image.flip();
        return image;
    }
}

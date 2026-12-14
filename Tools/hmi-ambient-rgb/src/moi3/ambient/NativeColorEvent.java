package moi3.ambient;

import de.vw.mib.widgets.models.ColorChooserModel;

/** Use the existing generated colorChanged binding: presets retain OEM side effects and guards. */
final class NativeColorEvent {
    static int count(ColorChooserModel source){int[] colors=source.get_colorBasePoints();return colors==null?0:Math.min(30,colors.length);}
    static int sendPreset(ColorChooserModel source,int slot){
        if(slot<1||slot>count(source))throw new IllegalArgumentException("Invalid OEM palette slot");
        int rgb=source.getColorForIndex(slot-1);send(source,rgb);return rgb;
    }
    static void send(ColorChooserModel source,int rgb){
        int event=source.getController().getOutEventMapping("colorChanged");
        if(event<0)throw new IllegalStateException("Factory color event unavailable");
        source.getView().getViewEventDispatcher().createAndSubmitIntegerValueEvent(event,rgb);
    }
}

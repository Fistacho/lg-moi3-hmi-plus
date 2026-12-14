package moi3.performance;

import de.vw.mib.graphics.Color;
import moi3.ui.Dial;

/** Compatibility adapter; rendering is shared with all tile modules. */
final class VoltageDial extends Dial {
    VoltageDial(int x,int y,int width,int height,Color foreground){super(x,y,width,height,foreground,0,16);}
    void temperature(String text,double minimum,double maximum){value(text,minimum,maximum);}
}

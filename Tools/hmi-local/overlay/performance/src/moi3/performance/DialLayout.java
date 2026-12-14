package moi3.performance;
/** Center dials within the hosted viewport, including the clipped outer columns. */
final class DialLayout {
    /** Free space kept below the dial inside the tile. */
    static final int BOTTOM_MARGIN=20;
    /** Rows below the dial centre (value text top, unit top, icon top, status top). */
    static final int VALUE_DY=0,UNIT_DY=60,ICON_DY=100,STATUS_DY=130;
    /** Visible arc radius as a fraction of the dial size (measured on the 244 px OEM face and the 488 px HMI face). */
    static final double ARC_FRACTION=0.43;
    /** Numeric scale labels sit just inside the arc, as a fraction of the dial size. */
    static final double LABEL_FRACTION=0.27;
    private static final int TITLE_GAP=8;
    private DialLayout(){}
    /** Native title templates are measured after the dial is constructed. */
    static int topBelowTitle(int y,int height,int lineSpacing){return y+Math.max(height,lineSpacing)+TITLE_GAP;}
    static int shift(int slot){return 60;}
    static int itemOffset(int canvas,int content){return Math.max(0,canvas-content)/2;}
    static int dialWidth(int viewport){return Math.min(438,Math.max(0,viewport-100));}
    static int dialX(int viewport){return (viewport-dialWidth(viewport))/2;}
    static int contentWidth(int slot,int canvas,int viewport){return slot>=0&&slot<9&&viewport>0?Math.min(canvas,viewport):canvas;}
    /** The ONE dial size for every gauge kind on every tile page: a square of at most 400, limited by item width and by the height left under the title (top = title bottom). */
    static int size(int itemWidth,int itemHeight,int top){return Math.max(0,Math.min(400,Math.min(itemWidth-100,itemHeight-top-BOTTOM_MARGIN)));}
    /** Top of the square dial: vertically centred in the area between the title and the bottom of the tile. */
    static int y(int itemHeight,int top,int size){return top+Math.max(0,(itemHeight-top-size)/2);}
    /** Vertical centre of the dial; every text row and the icon are placed relative to it. */
    static int centerY(int y,int size){return y+size/2;}
    /** Left edge of the square dial inside an item of the given width (before the column shift correction). */
    static int x(int itemWidth,int size){return Math.max(0,(itemWidth-size)/2);}
    /** Distance of a scale label centre from the dial centre. */
    static float labelRadius(int size){return (float)(size*LABEL_FRACTION);}
}

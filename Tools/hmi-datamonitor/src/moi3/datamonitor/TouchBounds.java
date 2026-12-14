package moi3.datamonitor;
/** Absolute touch coordinates; right/bottom edges are outside the widget. */
final class TouchBounds {
    static boolean contains(int x,int y,int left,int top,int width,int height){return width>0&&height>0&&x>=left&&y>=top&&(long)x<((long)left+width)&&(long)y<((long)top+height);}
}

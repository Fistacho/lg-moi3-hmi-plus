package moi3.desktop;
/** Capture one tile gesture; vertical drags must not snap the desktop pager. */
final class TileGesture {
    static final int IGNORE=0,TILE=1,DESKTOP=2;
    private boolean captured;private int x,y,axis;
    int route(int type,int nextX,int nextY,boolean inside){
        if(type==1){captured=inside;x=nextX;y=nextY;axis=0;return inside?TILE:IGNORE;}
        if(!captured)return IGNORE;
        long dx=(long)nextX-x,dy=(long)nextY-y;
        if(axis==0&&(type==3||type==4)&&dx*dx+dy*dy>=144)axis=Math.abs(dx)>Math.abs(dy)?DESKTOP:TILE;
        int result=axis==DESKTOP?DESKTOP:TILE;
        if(type==0||type==2||type==11)reset();
        return result;
    }
    void reset(){captured=false;axis=0;}
}

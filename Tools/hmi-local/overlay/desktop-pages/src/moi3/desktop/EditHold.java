package moi3.desktop;
/** One stationary long press; a swipe must never open the tile editor. */
final class EditHold {
    private long started=-1;private int x,y;
    boolean update(int type,int nextX,int nextY,long now){
        if(type==1){started=now;x=nextX;y=nextY;return false;}
        long dx=(long)nextX-x,dy=(long)nextY-y;
        if(type==0||type==2||type==11||type==6||dx*dx+dy*dy>=144){started=-1;return false;}
        if(type==17&&started>=0&&now-started>=1000){started=-1;return true;}
        return false;
    }
    void reset(){started=-1;}
}

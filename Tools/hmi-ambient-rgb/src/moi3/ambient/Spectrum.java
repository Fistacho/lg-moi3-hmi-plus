package moi3.ambient;

/** White followed by a continuous hue sweep, as on the factory VW color track. */
final class Spectrum {
    static final int MAX=7*255;
    static final int[] STOPS={0xffffff,0xff0000,0xffff00,0x00ff00,0x00ffff,0x0000ff,0xff00ff,0xff0000};
    static int color(int position){
        if(position<0||position>MAX)throw new IllegalArgumentException("Spectrum position");
        if(position==MAX)return STOPS[7];
        int segment=position/255,t=position%255,a=STOPS[segment],b=STOPS[segment+1],result=0;
        for(int shift=0;shift<=16;shift+=8){int x=(a>>shift)&255,y=(b>>shift)&255;result|=((x*(255-t)+y*t+127)/255)<<shift;}
        return result;
    }
    /** Position the thumb near the existing color without sending a normalized replacement. */
    static int position(int rgb){
        int best=0;long distance=Long.MAX_VALUE;
        for(int p=0;p<=MAX;p++){
            int c=color(p);long d=0;
            for(int shift=0;shift<=16;shift+=8){int delta=((rgb>>shift)&255)-((c>>shift)&255);d+=delta*delta;}
            if(d<distance){distance=d;best=p;}
        }
        return best;
    }
}

package moi3.performance;

import java.util.*;

/**
 * Pure geometry of one dial: turns a {@link ThemeStyle} into layers of vector shapes in pixels
 * relative to the dial centre (y down, angle 0 = 3 o'clock, clockwise positive). No toolkit types, so it
 * can be tested without the HMI. Pointers are built pointing at 12 o'clock; the widget rotates them.
 */
final class VectorDial {
    /** A stroked polyline ({@code disc=false}) or a filled circle ({@code disc=true}, radius in {@code width}). */
    static final class Shape {
        final boolean disc,closed;final float[] pts;final float width;final int argb;
        private Shape(boolean disc,boolean closed,float[] pts,float width,int argb){this.disc=disc;this.closed=closed;this.pts=pts;this.width=width;this.argb=argb;}
        int points(){return pts.length/2;}
    }

    private static final int MAX_FILL_SEGMENTS=180;
    static final int MAX_FILL_VERTICES=(MAX_FILL_SEGMENTS+1)*2;

    static final class FillArc {
        final float[] vertices;
        final int argb;

        FillArc(float[] vertices,int argb){
            this.vertices=vertices;
            this.argb=argb;
        }
    }

    final List<Shape> face=new ArrayList<Shape>(),foreground=new ArrayList<Shape>(),pointer=new ArrayList<Shape>();
    /** G-meter only: arc pointers 1..4 (outermost last), each drawn at 6 o'clock. */
    final List<List<Shape>> gmeterPointers=new ArrayList<List<Shape>>();

    private final ThemeStyle style;private final String gauge,cls;private final float scale;
    private final int scaleTickStart;

    static String classOf(String gauge){
        if(gauge.equals("altitude"))return "ring";
        if(gauge.equals("steering")||gauge.equals("yaw")||gauge.equals("wheel_angle"))return "steering";
        if(gauge.equals("compass")||gauge.equals("gmeter"))return gauge;
        return "scalar";
    }

    VectorDial(ThemeStyle style,String gauge,float size){
        this(style,gauge,size,false,false,0);
    }

    VectorDial(ThemeStyle style,String gauge,float size,boolean hasArtwork,boolean insetRim){
        this(style,gauge,size,hasArtwork,insetRim,0);
    }

    VectorDial(ThemeStyle style,String gauge,float size,boolean hasArtwork,boolean insetRim,int fillColor){
        this.style=style;this.gauge=gauge;this.cls=classOf(gauge);
        this.scale=size/(float)style.num(gauge,cls,"design.size",244);
        if(fillColor!=0)disc(face,s("rim.2.radius",127),fillColor);
        else if(!hasArtwork)buildDiscs();
        buildRims(hasArtwork,insetRim);
        scaleTickStart=face.size();
        if(cls.equals("scalar")){buildScalarTicks();buildNeedle();}
        else if(cls.equals("ring")){buildRingTicks();buildBars();}
        else if(cls.equals("steering")){buildSteeringTicks();buildNeedle();}
        else if(cls.equals("compass")){buildCompassFace();buildCompassRing();}
        else buildGMeter();
        buildCap();
    }

    private double n(String key,double def){return style.num(gauge,cls,key,def);}
    private static boolean isMultiple(double value,double step){return Math.abs(value/step-Math.rint(value/step))<0.000001;}
    private int c(String key,int def){return style.color(gauge,cls,key,def);}
    private float s(String key,double def){return (float)(n(key,def)*scale);}
    private float radius(){return s("arc.radius",104);}

    /** Degrees per polyline segment of arcs and circles (theme key arc.step): smaller is smoother. */
    private double arcStep(){return Math.max(0.25,n("arc.step",1));}

    private static float[] pt(double r,double deg){double a=Math.toRadians(deg);return new float[]{(float)(r*Math.cos(a)),(float)(r*Math.sin(a))};}

    private void line(List<Shape> layer,double r0,double r1,double deg,float width,int argb){
        float[] a=pt(r0,deg),b=pt(r1,deg);layer.add(new Shape(false,false,new float[]{a[0],a[1],b[0],b[1]},width,argb));
    }
    private void arc(List<Shape> layer,double r,double a0,double a1,float width,int argb){
        int steps=Math.max(2,(int)Math.ceil(Math.abs(a1-a0)/arcStep()));float[] p=new float[(steps+1)*2];
        for(int i=0;i<=steps;i++){float[] q=pt(r,a0+(a1-a0)*i/steps);p[i*2]=q[0];p[i*2+1]=q[1];}
        layer.add(new Shape(false,false,p,width,argb));
    }
    private void circle(List<Shape> layer,double r,float width,int argb){
        int steps=Math.max(8,(int)Math.ceil(360.0/arcStep()));float[] p=new float[steps*2];
        for(int i=0;i<steps;i++){float[] q=pt(r,360.0*i/steps);p[i*2]=q[0];p[i*2+1]=q[1];}
        layer.add(new Shape(false,true,p,width,argb));
    }
    private void disc(List<Shape> layer,double r,int argb){layer.add(new Shape(true,false,new float[]{0,0},(float)r,argb));}

    private void buildDiscs(){
        int count=(int)n("disc.count",0);
        for(int i=1;i<=count;i++)disc(face,s("disc."+i+".radius",100),c("disc."+i+".color",0xFF2B2F35));
    }

    /** Rim arcs: the scale arc for scalar dials, full circles for ring/compass/gmeter, two side arcs for steering. */
    private void buildRims(boolean hasArtwork,boolean insetRim){
        int count=(int)n("rim.count",0);
        if(hasArtwork)count=Math.min(count,(int)n("rim.artwork.count",count));
        for(int i=1;i<=count;i++){
            float r=s("rim."+i+".radius",104),w=s("rim."+i+".width",2);int argb=c("rim."+i+".color",0xFF3E4144);
            if(cls.equals("scalar"))arc(face,r,n("face.start",135),n("face.end",405),w,argb);
            else if(cls.equals("steering")){double span=n("steering.tick.step",9)*n("steering.tick.span",6);for(int centre:new int[]{180,0})arc(face,r,centre-span,centre+span,w,argb);}
            else circle(face,r,w,argb);
        }
        if(cls.equals("gmeter")&&!insetRim&&n("gmeter.inner.rim.width",0)>0)circle(face,n("arc.radius",104)*n("gmeter.inner.rim.factor",0.5)*scale,s("gmeter.inner.rim.width",2),c("gmeter.inner.rim.color",0x40FFFFFF));
    }

    private void tick(List<Shape> layer,String prefix,double deg){
        if(n(prefix+".width",2)<=0)return;
        line(layer,n(prefix+".from",90)*scale,n(prefix+".to",104)*scale,deg,s(prefix+".width",2),c(prefix+".color",0xFFFFFFFF));
    }

    private void buildScalarTicks(){
        double start=n("face.start",135),end=n("face.end",405);int count=Math.max(1,(int)n("tick.count",32)),every=Math.max(1,(int)n("tick.major.every",8));
        if(n("tick.inner.width",0)>0)for(int i=0;i<=count;i++)tick(face,"tick.inner",start+(end-start)*i/count);
        for(int i=0;i<=count;i++)tick(face,i%every==0?"tick.major":"tick.minor",start+(end-start)*i/count);
        double redline=n("redline.start",1);
        if(redline>=0&&redline<1)arc(face,radius(),start+(end-start)*redline,end,s("redline.width",4),c("redline.color",0xFFFF332A));
    }
    private void buildRingTicks(){
        double step=Math.max(1,n("tick.step",10)),major=Math.max(1,n("tick.major.step",30));
        for(double deg=0;deg<360;deg+=step)tick(face,isMultiple(deg,major)?"tick.major":"tick.minor",deg);
    }
    private void buildSteeringTicks(){
        int span=(int)n("steering.tick.span",6);double step=n("steering.tick.step",9);
        for(int centre:new int[]{180,0})for(int k=-span;k<=span;k++)tick(face,(k==-span||k==0||k==span)?"tick.major":"tick.minor",centre+step*k);
    }
    private void buildCompassFace(){
        double step=Math.max(1,n("tick.step",45)),major=Math.max(1,n("tick.major.step",90));
        for(double deg=0;deg<360;deg+=step)tick(face,isMultiple(deg,major)?"tick.major":"tick.minor",deg-90);
        if(n("north.marker.size",0)>0){
            float r=radius(),h=s("north.marker.size",18),w=s("north.marker.half",7),gap=s("north.marker.gap",4);int argb=c("north.marker.color",0xFFF76120);
            // Triangle outline as a closed polyline with a stroke wide enough to read as filled.
            float top=-(r+gap),base=-(r+gap+h);
            face.add(new Shape(false,true,new float[]{0,top,-w,base,w,base},s("north.marker.stroke",3),argb));
        }
    }

    /** Needle spans needle.from .. needle.to measured from the centre along 12 o'clock (to > from). */
    private void buildNeedle(){
        float from=s("needle.from",84),to=s("needle.to",105);
        pointer.add(new Shape(false,false,new float[]{0,-from,0,-to},s("needle.width",4),c("needle.color",0xFFF76120)));
    }

    boolean supportsFillArc(){
        return cls.equals("scalar")||cls.equals("steering");
    }

    List<Shape> faceWithoutScaleTicks(){
        return supportsFillArc()?face.subList(0,scaleTickStart):face;
    }

    List<Shape> scaleTicks(){
        return supportsFillArc()?face.subList(scaleTickStart,face.size()):Collections.emptyList();
    }

    /** The arc ends at the animated pointer angle. Signed angle gauges fill outward from zero. */
    FillArc fillArc(double pointerAngle){
        if(!supportsFillArc()||!Double.isFinite(pointerAngle))return null;

        boolean signed=cls.equals("steering");
        double zero=-90;
        double span=n("steering.tick.step",9)*n("steering.tick.span",6);
        double minimum=signed?zero-span:n("face.start",135);
        double maximum=signed?zero+span:n("face.end",405);
        double start=signed?zero:minimum;
        // The widget wraps its rotation at 360°. Place the angle on the dial's sweep
        // before clamping, with arc coordinates measured from three o'clock.
        double centre=(minimum+maximum)/2;
        double angle=centre+Math.IEEEremainder(pointerAngle-90-centre,360);
        double end=Math.max(minimum,Math.min(maximum,angle));

        float outer=s("tick.major.to",104);
        float inner=Math.max(0,s("tick.major.from",90));
        if(start==end||!(outer>inner))return null;

        double low=Math.min(start,end),sweep=Math.abs(end-start);
        int segments=Math.max(1,Math.min(MAX_FILL_SEGMENTS,(int)Math.ceil(sweep/2)));
        float[] vertices=new float[(segments+1)*4];
        for(int i=0;i<=segments;i++){
            double theta=Math.toRadians(low+sweep*i/segments);
            float x=(float)Math.cos(theta),y=(float)Math.sin(theta);
            int j=i*4;
            vertices[j]=inner*x;
            vertices[j+1]=inner*y;
            vertices[j+2]=outer*x;
            vertices[j+3]=outer*y;
        }
        return new FillArc(vertices,c("needle.color",0xFFF76120));
    }

    /** Short rim ticks, independent of the moving pointer and cached face. */
    List<Shape> extrema(double minimum,double maximum){
        List<Shape> result=new ArrayList<Shape>();
        if(!cls.equals("scalar")&&!cls.equals("steering"))return result;
        double start=cls.equals("steering")?-90-n("steering.tick.step",9)*n("steering.tick.span",6):n("face.start",135);
        double end=cls.equals("steering")?-90+n("steering.tick.step",9)*n("steering.tick.span",6):n("face.end",405);
        double[] values={minimum,maximum};
        for(int i=0;i<values.length;i++)if(Double.isFinite(values[i])){
            double angle=start+(end-start)*Math.max(0,Math.min(1,values[i]));
            int color=i==0?c("extrema.min.color",0xCCFFFFFF):c("extrema.max.color",c("needle.color",0xFFF76120));
            line(result,n("extrema.from",121)*scale,n("extrema.to",132)*scale,angle,s("extrema.width",3),color);
        }
        return result;
    }

    private void buildCap(){
        double r=n("cap.radius",0);if(r<=0)return;
        disc(foreground,r*scale,c("cap.color",0xFFFFFFFF));
    }

    private void buildBars(){
        if(n("bar.width",0)<=0)return;
        for(int deg:new int[]{180,0})line(foreground,n("bar.from",77)*scale,n("bar.to",107)*scale,deg,s("bar.width",4),c("bar.color",0xFFF76120));
    }

    private void buildTyre(){
        float w=s("tyre.width",36),h=s("tyre.height",92),corner=s("tyre.corner",10),stroke=s("tyre.stroke",3);
        int body=c("tyre.body.color",0x00000000),outline=c("tyre.outline.color",0xE6FFFFFF),tread=c("tyre.tread.color",0xE6FFFFFF);
        if((body>>>24)!=0)pointer.add(new Shape(false,false,new float[]{0,-h/2+corner,0,h/2-corner},w,body));
        pointer.add(new Shape(false,true,roundedRect(w/2,h/2,corner),stroke,outline));
        int treads=(int)n("tyre.treads",3);float gap=s("tyre.tread.gap",11),inset=s("tyre.tread.inset",7),tw=s("tyre.tread.width",1.5);
        for(int i=-treads;i<=treads;i++)pointer.add(new Shape(false,false,new float[]{-w/2+inset,i*gap,w/2-inset,i*gap},tw,tread));
        for(int deg:new int[]{180,0})line(pointer,w/scale/2+n("tyre.bar.gap",6),n("bar.to",92),deg,s("bar.width",4),c("bar.color",0xFFF76120));
    }
    private static float[] roundedRect(float hw,float hh,float r){
        r=Math.min(r,Math.min(hw,hh));List<Float> p=new ArrayList<Float>();
        float[][] centres={{hw-r,-hh+r,-90},{hw-r,hh-r,0},{-hw+r,hh-r,90},{-hw+r,-hh+r,180}};
        for(float[] corner:centres)for(int i=0;i<=4;i++){double a=Math.toRadians(corner[2]+90.0*i/4);p.add((float)(corner[0]+r*Math.cos(a)));p.add((float)(corner[1]+r*Math.sin(a)));}
        float[] out=new float[p.size()];for(int i=0;i<out.length;i++)out[i]=p.get(i);return out;
    }

    private void buildCompassRing(){
        double step=Math.max(1,n("ring.tick.step",15));
        for(double deg=0;deg<360;deg+=step)if(!isMultiple(deg,90))tick(pointer,"ring.tick.minor",deg-90);
        for(int deg=0;deg<360;deg+=90)tick(pointer,deg==0?"ring.tick.north":"ring.tick.major",deg-90);
        float lr=s("letter.radius",75),h=s("letter.height",8),w=h*0.72f,sw=s("letter.width",2.2);
        int white=c("letter.color",0xFFFFFFFF),north=c("letter.north.color",0xFFF76120);
        String letters="NESW";
        for(int i=0;i<4;i++){
            float[] centre=pt(lr,i*90-90);
            for(float[] stroke:glyph(letters.charAt(i),w,h)){
                float[] p=new float[stroke.length];for(int k=0;k<p.length;k+=2){p[k]=centre[0]+stroke[k];p[k+1]=centre[1]+stroke[k+1];}
                pointer.add(new Shape(false,false,p,sw,i==0?north:white));
            }
        }
    }
    /** Letter outlines as strokes inside a box of half width w and half height h. */
    private static float[][] glyph(char letter,float w,float h){
        switch(letter){
            case 'N':return new float[][]{{-w,h,-w,-h,w,h,w,-h}};
            case 'E':return new float[][]{{w,-h,-w,-h,-w,h,w,h},{-w,0,w*0.6f,0}};
            case 'S':return new float[][]{{w,-h*0.7f,w*0.6f,-h,-w*0.6f,-h,-w,-h*0.6f,-w,-h*0.2f,-w*0.5f,0,w*0.5f,0,w,h*0.2f,w,h*0.6f,w*0.6f,h,-w*0.6f,h,-w,h*0.7f}};
            default:return new float[][]{{-w,-h,-w*0.5f,h,0,-h*0.1f,w*0.5f,h,w,-h}};
        }
    }

    private void buildGMeter(){
        for(int deg=0;deg<360;deg+=90)tick(foreground,"tick.major",deg);
        float cross=s("gmeter.cross",6),cw=s("gmeter.cross.width",2);int cc=c("gmeter.cross.color",0xE6FFFFFF);
        if(cw>0){foreground.add(new Shape(false,false,new float[]{-cross,0,cross,0},cw,cc));foreground.add(new Shape(false,false,new float[]{0,-cross,0,cross},cw,cc));}
        for(int i=1;i<=4;i++){
            double outer=n("gmeter.outer."+i,90),half=n("gmeter.half."+i,25);float w=s("gmeter.width",4);int argb=c("gmeter.color",0xFFF76120);
            List<Shape> one=new ArrayList<Shape>();arc(one,outer*scale-w/2,90-half,90+half,w,argb);gmeterPointers.add(one);
        }
    }
}

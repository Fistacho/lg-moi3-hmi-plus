package moi3.ui;

import de.vw.mib.graphics.*;
import de.vw.mib.graphics.drawable.DrawableException;
import de.vw.mib.graphics.drawable.shape.PolyLineDrawable;
import de.vw.mib.graphics.math.geometry.Point2f;
import de.vw.mib.widgets.Container;
import de.vw.mib.widgets.models.*;
import de.vw.mib.widgets.params.ContainerParams;
import de.vw.mib.widgets.ui.AbstractWidgetUI;

/** Native vector dial: no new bitmap, skin JAR, or graphics download. */
public class Dial extends Container {
    private double angle=135,peak=Double.NaN;
    final Color foreground;
    private final double minimum,maximum;
    public Dial(int x,int y,int width,int height,Color foreground,double minimum,double maximum) {
        if(!Double.isFinite(minimum)||!Double.isFinite(maximum)||maximum<=minimum)throw new IllegalArgumentException("Invalid dial range");
        this.minimum=minimum;this.maximum=maximum;
        this.foreground=foreground;
        ContainerParams params=new ContainerParams();params.x=x;params.y=y;params.width=width;params.height=height;params.layoutable=false;
        init(params,"Shared_Value_Dial",0);setUI(new UI());
    }
    public void value(String text) { value(text,minimum,maximum); }
    public void value(String text,double minimum,double maximum) {
        double next=DialScale.needleAngle(text,minimum,maximum);
        if(Double.doubleToLongBits(next)!=Double.doubleToLongBits(angle)){angle=next;repaint();}
    }
    /** Fraction supplied by a module's session history or vehicle-reported peak; NaN hides it. */
    public void peakFraction(double fraction){double next=Double.isFinite(fraction)?135+270*Math.max(0,Math.min(1,fraction)):Double.NaN;if(Double.doubleToLongBits(next)!=Double.doubleToLongBits(peak)){peak=next;repaint();}}
    public static float radius(int width,int height){return Math.min(width/2f-48,height/2f-30);}
    private static final class UI extends AbstractWidgetUI {
        private PolyLineDrawable line;
        public void deInit(){if(line!=null){line.dispose();line=null;}super.deInit();}
        private void draw(Graphics3D graphics,Point2f[] points,float width,Color4f color,float alpha)throws DrawableException {
            if(line==null)line=graphics.getDrawableManager().createPolyLineDrawable();
            line.setCoordinates2D(points);line.setClosed(false);line.setStrokeWidth(width);line.setColor(color);line.setAlpha(alpha);line.draw();
        }
        private Point2f point(float x,float y,float radius,double angle) {
            double radians=Math.toRadians(angle);return new Point2f(x+radius*(float)Math.cos(radians),y+radius*(float)Math.sin(radians));
        }
        public void paint(Graphics3D graphics,ViewModel view,WidgetModel widget,Rectangle clip,Rectangle bounds,boolean debug,float alpha,int effect) {
            Dial dial=(Dial)widget;float x=dial.get_width()/2f,y=dial.get_height()/2f,r=radius(dial.get_width(),dial.get_height());
            Color4f color=new Color4f(1f,1f,1f);color.set(dial.foreground.getCurrentColor());
            try {
                Point2f[] arc=new Point2f[91];for(int i=0;i<arc.length;i++)arc[i]=point(x,y,r,135+i*3);
                draw(graphics,arc,3,color,alpha*.45f);
                Point2f[] rim=new Point2f[91];for(int i=0;i<rim.length;i++)rim[i]=point(x,y,r+10,135+i*3);
                draw(graphics,rim,6,color,alpha*.12f);draw(graphics,rim,2,color,alpha*.55f);
                for(int tick=0;tick<=32;tick++) {
                    boolean major=tick%8==0;double angle=135+270*tick/32d;
                    draw(graphics,new Point2f[]{point(x,y,r-64,angle),point(x,y,r-18,angle)},1.5f,color,alpha*.14f);
                    draw(graphics,new Point2f[]{point(x,y,r-(major?20:10),angle),point(x,y,r,angle)},major?4:2,color,alpha*(major?.9f:.45f));
                }
                Color4f red=new Color4f(1f,.08f,.04f);
                if(Double.isFinite(dial.peak))draw(graphics,new Point2f[]{point(x,y,r+3,dial.peak),point(x,y,r-10,dial.peak)},3,red,alpha*.9f);
                if(Double.isFinite(dial.angle))draw(graphics,new Point2f[]{point(x,y,r-65,dial.angle),point(x,y,r-14,dial.angle )},7,red,alpha);

            }catch(DrawableException error){logDrawableError(error);}
        }
    }
}

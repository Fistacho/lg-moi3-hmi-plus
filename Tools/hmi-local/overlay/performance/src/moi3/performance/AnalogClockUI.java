package moi3.performance;

import de.vw.mib.graphics.Color4f;
import de.vw.mib.graphics.Graphics3D;
import de.vw.mib.graphics.GraphicsException;
import de.vw.mib.graphics.Rectangle;
import de.vw.mib.graphics.drawable.DrawableException;
import de.vw.mib.graphics.drawable.shape.PolyLineDrawable;
import de.vw.mib.graphics.math.geometry.Point2f;
import de.vw.mib.widgets.models.ViewModel;
import de.vw.mib.widgets.models.WidgetModel;
import de.vw.mib.widgets.ui.AbstractWidgetUI;

/** Clock face using the selected custom dial's rim and tick style. */
final class AnalogClockUI extends AbstractWidgetUI {
    private PolyLineDrawable stroke;
    private VectorInstrumentsUI.FillArcMesh fill,cap;
    private int second=-1,accent;

    boolean update(int nextSecond,int nextAccent){
        if(second==nextSecond&&accent==nextAccent)return false;
        second=nextSecond;accent=nextAccent;return true;
    }

    @Override public void paint(Graphics3D graphics,ViewModel view,WidgetModel widget,Rectangle clip,Rectangle bounds,boolean debug,float alpha,int effect){
        try{
            if(stroke==null){stroke=graphics.getDrawableManager().createPolyLineDrawable();stroke.setName("HMI+ analog clock");}
            float cx=widget.get_width()/2f,cy=widget.get_height()/2f;
            DialFace selected=TileThemeSettings.dialFace();
            ThemeStyle style=DialStyles.style("altitude");
            float scale=Math.min(widget.get_width(),widget.get_height())/
                (float)(style==null?244:style.num("altitude","ring","design.size",244));
            float radius=(float)(style==null?105:style.num("altitude","ring","rim.1.radius",105))*scale;
            float rimWidth=(float)(style==null?2.4:style.num("altitude","ring","rim.1.width",2.4))*scale;
            int rimColor=style==null?0xFFEEECE6:style.color("altitude","ring","rim.1.color",0xFFEEECE6);
            if(selected.vectorFill()){
                // The native ellipse adds shading. Use the same flat mesh as the other dials.
                paintDisc(graphics,cx,cy,radius+rimWidth/2f,selected.fillColor,alpha,false);
            }
            if(selected.clockNeedsVectorRim()){
                Point2f[] ring=new Point2f[49];
                for(int i=0;i<ring.length;i++)ring[i]=point(cx,cy,radius,i*360f/48);
                line(ring,rimWidth,rimColor,alpha);
            }
            for(int tick=0;tick<12;tick++){
                boolean major=tick%3==0;
                float angle=tick*30f;
                String key=major?"tick.major":"tick.minor";
                float from=(float)(style==null?(major?85:92):style.num("altitude","ring",key+".from",major?85:92))*scale;
                float to=(float)(style==null?101:style.num("altitude","ring",key+".to",101))*scale;
                float width=(float)(style==null?(major?4.5:2.4):style.num("altitude","ring",key+".width",major?4.5:2.4))*scale;
                int color=style==null?(major?0xFFF9F7F1:0xFF9EAAA9):style.color("altitude","ring",key+".color",major?0xFFF9F7F1:0xFF9EAAA9);
                if(width>0)line(new Point2f[]{point(cx,cy,from,angle),point(cx,cy,to,angle)},width,color,alpha);
            }
            if(second>=0){
                float hour=AnalogClockHands.hourDegrees(second),minute=AnalogClockHands.minuteDegrees(second),seconds=AnalogClockHands.secondDegrees(second);
                line(new Point2f[]{point(cx,cy,radius*.10f,hour+180f),point(cx,cy,radius*.56f,hour)},
                     9f*scale,accent,alpha);
                line(new Point2f[]{point(cx,cy,radius*.13f,minute+180f),point(cx,cy,radius*.80f,minute)},
                     5f*scale,accent,alpha);
                line(new Point2f[]{point(cx,cy,radius*.16f,seconds+180f),point(cx,cy,radius*.88f,seconds)},
                     2f*scale,accent,alpha);
                paintDisc(graphics,cx,cy,Math.max(1f,4f*scale),accent,alpha,true);
            }
        }catch(DrawableException failure){logDrawableError(failure);}
    }

    private void paintDisc(Graphics3D graphics,float cx,float cy,float radius,int color,float alpha,boolean centre)throws DrawableException{
        try{
            VectorInstrumentsUI.FillArcMesh disc=centre?cap:fill;
            if(disc==null){
                disc=new VectorInstrumentsUI.FillArcMesh(graphics.getMeshManager());
                if(centre)cap=disc;else fill=disc;
            }
            if(disc.angle!=radius||disc.argb!=color)
                disc.upload(discGeometry(radius,color),radius);
            disc.draw(graphics,cx,cy,alpha);
        }catch(GraphicsException failure){throw new DrawableException(failure);}
    }

    // Clock-only updates also run alongside older instrument renderers.
    private static VectorDial.FillArc discGeometry(float radius,int color){
        int segments=180;
        float[] vertices=new float[(segments+1)*4];
        for(int i=0;i<=segments;i++){
            double angle=2.0*Math.PI*i/segments;
            // Each pair starts at the centre, followed by a point on the circumference.
            vertices[i*4+2]=(float)(radius*Math.cos(angle));
            vertices[i*4+3]=(float)(radius*Math.sin(angle));
        }
        return new VectorDial.FillArc(vertices,color);
    }

    private static Point2f point(float cx,float cy,float radius,float degrees){
        double radians=Math.toRadians(degrees);
        return new Point2f(cx+(float)(Math.sin(radians)*radius),cy-(float)(Math.cos(radians)*radius));
    }

    private void line(Point2f[] points,float width,int color,float alpha)throws DrawableException{
        stroke.setClosed(false);stroke.setCoordinates2D(points);stroke.setColor(new Color4f(color));
        if(width>0f){stroke.setStrokeWidth(width+1f);stroke.setAlpha(alpha*.28f);stroke.draw();}
        stroke.setStrokeWidth(width);stroke.setAlpha(alpha);stroke.draw();
    }

    @Override public void deInit(){
        disposeDrawable(stroke);
        if(fill!=null)fill.mesh.dispose();
        if(cap!=null)cap.mesh.dispose();
        stroke=null;fill=null;cap=null;
        super.deInit();
    }
}

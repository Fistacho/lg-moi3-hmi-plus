package moi3.performance;

import de.vw.mib.graphics.Graphics3D;
import de.vw.mib.graphics.GraphicsException;
import de.vw.mib.graphics.Rectangle;
import de.vw.mib.graphics.drawable.DrawableException;
import de.vw.mib.widgets.models.ViewModel;
import de.vw.mib.widgets.models.WidgetModel;
import de.vw.mib.widgets.ui.AbstractWidgetUI;

/** Horizontal segmented bar. The RPM variant also paints a redline marker. */
final class ShiftLightUI extends AbstractWidgetUI {
    private static final int SEGMENTS=32;
    private static final int REDLINE_SEGMENT=VehicleReadings.RPM_REDLINE*SEGMENTS/VehicleReadings.RPM_MAX;
    private static final int CHARCOAL=0xFF353B43;
    private static final int IVORY=0xFFFFFBEA;
    private static final int REDLINE=0xFFFF443A;
    private static final int WARNING_REDLINE=0xFFFFBBAD;
    private static final float INSET=14f,GAP=2.3f;
    // The factory tile moves left 105px from the top to the bottom of its 500px edge.
    private static final float TILE_SLOPE=105f/500f;

    private final int height;
    private final boolean showRedline;
    private final float slant,pitch;
    private VectorInstrumentsUI.FillArcMesh track,fill,redline;
    private int activeSegments,activeColor;
    private boolean warning;

    ShiftLightUI(int width,int height){
        this(width,height,true);
    }

    ShiftLightUI(int width,int height,boolean showRedline){
        this.height=height;
        this.showRedline=showRedline;
        slant=height*TILE_SLOPE;
        pitch=(width-2*INSET-slant+GAP)/SEGMENTS;
    }

    int labelX(int rpm){
        float offset=(pitch*SEGMENTS-GAP)*rpm/VehicleReadings.RPM_MAX;
        return Math.round(INSET+slant/2+offset);
    }

    static int filledSegments(double rpm){
        return filledFraction(rpm/VehicleReadings.RPM_MAX);
    }

    boolean update(double rpm,boolean warning,int accent){
        return update(filledSegments(rpm),warning,warning?IVORY:accent);
    }

    static int filledFraction(double fraction){
        if(!Double.isFinite(fraction)||fraction<=0)return 0;
        return (int)(Math.min(fraction,1.0)*SEGMENTS);
    }

    boolean updateLevel(double fraction,int accent){
        return update(filledFraction(fraction),false,accent);
    }

    private boolean update(int count,boolean warning,int color){
        if(activeSegments==count&&activeColor==color&&this.warning==warning)return false;
        activeSegments=count;
        activeColor=color;
        this.warning=warning;
        return true;
    }

    @Override public void paint(Graphics3D graphics,ViewModel view,WidgetModel widget,Rectangle clip,Rectangle bounds,boolean debug,float alpha,int effect){
        try{
            if(track==null){
                track=mesh(graphics,SEGMENTS);
                track.upload(segments(0,SEGMENTS,height,CHARCOAL),SEGMENTS);
            }
            track.draw(graphics,0,0,alpha);
            if(activeSegments>0){
                if(fill==null)fill=mesh(graphics,SEGMENTS);
                if(fill.angle!=activeSegments||fill.argb!=activeColor){
                    fill.upload(segments(0,activeSegments,height,activeColor),activeSegments);
                }
                fill.draw(graphics,0,0,alpha);
            }
            if(showRedline){
                int markerColor=warning?WARNING_REDLINE:REDLINE;
                if(redline==null)redline=mesh(graphics,SEGMENTS-REDLINE_SEGMENT);
                if(redline.argb!=markerColor){
                    redline.upload(segments(REDLINE_SEGMENT,SEGMENTS-REDLINE_SEGMENT,3f,markerColor),0);
                }
                redline.draw(graphics,0,0,alpha);
            }
        }catch(GraphicsException failure){logDrawableError(new DrawableException(failure));}
    }

    private static VectorInstrumentsUI.FillArcMesh mesh(Graphics3D graphics,int count)throws GraphicsException{
        return new VectorInstrumentsUI.FillArcMesh(graphics.getMeshManager(),6*count-2);
    }

    private VectorDial.FillArc segments(int start,int count,float depth,int color){
        float[] vertices=new float[(6*count-2)*2];
        float bottomSlant=slant-depth*TILE_SLOPE;
        int at=0;
        for(int i=start;i<start+count;i++){
            float left=INSET+i*pitch,right=left+pitch-GAP;
            if(i>start){
                // Repeat the neighboring vertices to restart the strip without filling its gap.
                vertices[at]=vertices[at-2];
                vertices[at+1]=vertices[at-1];
                vertices[at+2]=left+slant;
                vertices[at+3]=0;
                at+=4;
            }
            vertices[at++]=left+slant;
            vertices[at++]=0;
            vertices[at++]=left+bottomSlant;
            vertices[at++]=depth;
            vertices[at++]=right+slant;
            vertices[at++]=0;
            vertices[at++]=right+bottomSlant;
            vertices[at++]=depth;
        }
        return new VectorDial.FillArc(vertices,color);
    }

    private static void dispose(VectorInstrumentsUI.FillArcMesh mesh){
        if(mesh!=null)mesh.mesh.dispose();
    }

    @Override public void deInit(){
        dispose(track);dispose(fill);dispose(redline);
        track=null;fill=null;redline=null;
        super.deInit();
    }
}

package moi3.sportmonitor;

import moi3.i18n.HmiLanguage;

import de.vw.mib.event.*;
import de.vw.mib.graphics.*;
import de.vw.mib.graphics.font.FontAttribs;
import de.vw.mib.graphics.image.Image;
import de.vw.mib.graphics.image.ScaleImage;
import de.vw.mib.widgets.*;
import de.vw.mib.widgets.controller.AbstractWidgetController;
import de.vw.mib.widgets.models.*;
import de.vw.mib.widgets.params.*;
import de.vw.mib.widgets.ui.*;
import java.util.*;

/** Authored .153 screen using native Instruments and the supplied donor pixels. */
final class PerformanceScreen extends Container {
    private static final boolean SHOW_CLOSE=Boolean.getBoolean("moi3.monitors.showClose");
    private final MonitorState state;
    private long languageRevision=-1;
    private final String[] instrumentLabels=new String[5];
    private static final String[] INSTRUMENT_LABELS={"instrument.boost","instrument.gMeter","instrument.coolant","instrument.power","instrument.oil"};
    private TextArea headingCaption, signalTestCaption, monitorCaption, closeCaption;
    private final Runnable close,monitor,openSignalTest;
    private final Instruments[][] dials=new Instruments[3][5];
    private final TextArea[] values=new TextArea[3],units=new TextArea[3],labels=new TextArea[3];
    private final MonitorReadings[] last=new MonitorReadings[5];
    private String lastPreferences="";
    private final int columnWidth;
    private volatile long painted;
    private long lastRefresh;
    PerformanceScreen(int width,int height,MonitorState state,Runnable close,Runnable monitor,Runnable openSignalTest){
        this.state=state;this.close=close;this.monitor=monitor;this.openSignalTest=openSignalTest;columnWidth=(width-60)/3;
        ContainerParams p=new ContainerParams();p.x=0;p.y=0;p.width=width;p.height=height;p.layoutable=false;
        init(p,"PerformanceMonitor_Screen",0);setUI(new ScreenUI());setController(new Controls());
        List<WidgetModel> children=new ArrayList<WidgetModel>();
        StaticImageParams background=new StaticImageParams();background.width=width;background.height=height;background.layoutable=false;
        background.image=DialImages.image(2139);StaticImage image=new StaticImage();image.init(background,"PerformanceMonitor_Background",0);image.setUI(new StaticImageUI());children.add(image);
        headingCaption=text("Heading",PerformanceMonitor.text("heading"),20,12,width-690,58,36);
        children.add(headingCaption);
        signalTestCaption=text("SignalTest",PerformanceMonitor.text("signalTest"),width-680,20,205,48,24);
        children.add(signalTestCaption);
        monitorCaption=text("Monitor",PerformanceMonitor.text("dataMonitor"),width-430,20,240,48,24);
        children.add(monitorCaption);
        if(SHOW_CLOSE) {
            closeCaption=text("Close",PerformanceMonitor.text("close"),width-170,20,150,48,24);
            children.add(closeCaption);
        }
        for(int c=0;c<3;c++){
            int size=Math.min(340,columnWidth-40),x=30+c*columnWidth+(columnWidth-size)/2;
            for(int k=0;k<5;k++){
                InstrumentsParams params=new InstrumentsParams();params.x=x;params.y=155;params.width=size;params.height=size;params.layoutable=false;
                params.backgroundImage=DialImages.image(k==1?1734:k==2||k==4?1722:1723);
                params.backgroundColor=Color.WHITE;params.foregroundImage=k==1?DialImages.image(1733):new Image();params.foregroundColor=Color.WHITE;
                params.mode=k==1?1:0;params.radiusDrawingArea=100;params.valueMin=0;params.valueMax=1000;
                params.value=0;params.valueAngle=0;params.valuesPerRound=360;params.scaleParams=new int[]{225,495};params.scaleValues=new int[]{0,1000};
                params.scaleStrokeAngles=new int[0];params.scaleStrokeTypes=new int[0];params.scaleStrokeColors=new Color[]{Color.WHITE,Color.ORANGE};
                params.scaleStrokeImages=new Image[]{new Image(),new Image(),new Image()};params.warningZoneAngles=new int[0];
                params.pointerColors=new Color[]{Color.ORANGE,Color.ORANGE,Color.ORANGE,Color.ORANGE};
                params.pointerImages=k==1?new Image[]{DialImages.image(1725),DialImages.image(1726),DialImages.image(1727),DialImages.image(1728)}:new Image[]{DialImages.image(1724),new Image()};
                params.pointerIdx=k==1?0:1;params.haloAlphas=new int[]{255,235,215,195,175,155,135,115,95,75,55,35,15,0};
                Instruments dial=new Instruments();dial.init(params,"PerformanceMonitor_Dial_"+c+"_"+k,0);
                dial.setUI(k==1?new InstrumentsGMeterUI():new InstrumentsPointerUI());dial.set_visible(false);dials[c][k]=dial;children.add(dial);
            }
            int left=30+c*columnWidth;
            children.add(text("Previous"+c,"‹",left+30,88,75,58,42));
            labels[c]=text("Label"+c,"",left+100,95,columnWidth-200,50,24);children.add(labels[c]);
            children.add(text("Next"+c,"›",left+columnWidth-105,88,75,58,42));
            values[c]=text("Value"+c,"--",x,265,size,80,52);children.add(values[c]);
            units[c]=text("Unit"+c,"",x,350,size,40,25);children.add(units[c]);
        }
        setChildren(children.toArray(new WidgetModel[children.size()]));
    }
    private static TextArea text(String name,String value,int x,int y,int width,int height,int size){
        TextAreaParams p=new TextAreaParams();p.x=x;p.y=y;p.width=width;p.height=height;p.layoutable=false;
        p.text=value;p.font=new FontAttribs("SeatBcn-Web-Regular.ttf",size,0);p.colorForeground=Color.WHITE;p.colorBackground=new Color(0);
        p.alignmentHorizontal=1;p.alignmentVertical=1;p.baselineOffset=0;
        TextArea result=new TextArea();result.init(p,"PerformanceMonitor_"+name,0);result.setUI(new TextAreaUI());return result;
    }
    void update(Map<?,?> feed){
        String preferences=String.valueOf(feed.get("temperature.preference"))+"/"+String.valueOf(feed.get("pressure.preference"));
        if(!preferences.equals(lastPreferences)){Arrays.fill(last,null);lastPreferences=preferences;}
        if(languageRevision!=HmiLanguage.revision()){
            languageRevision=HmiLanguage.revision();
            headingCaption.set_text(PerformanceMonitor.text("heading"));
            if(signalTestCaption!=null)signalTestCaption.set_text(PerformanceMonitor.text("signalTest"));
            if(monitorCaption!=null)monitorCaption.set_text(PerformanceMonitor.text("dataMonitor"));
            if(closeCaption!=null)closeCaption.set_text(PerformanceMonitor.text("close"));
            for(int i=0;i<instrumentLabels.length;i++)instrumentLabels[i]=PerformanceMonitor.text(INSTRUMENT_LABELS[i]);
        }
        for(int c=0;c<3;c++){
            int selected=state.selected(c);MonitorReadings reading=MonitorReadings.read(feed,selected);
            if(Double.isFinite(reading.number))last[selected]=reading;
            else if(MonitorReadings.stale(feed,selected)&&last[selected]!=null)reading=last[selected];
            labels[c].set_text(instrumentLabels[selected]);values[c].set_text(reading.text);units[c].set_text(reading.unit);
            for(int k=0;k<5;k++)dials[c][k].set_visible(k==selected);
            Instruments dial=dials[c][selected];
            if(selected==1){dial.set_value(Double.isFinite(reading.number)?(int)Math.round(Math.min(1,reading.number)*1000):0);dial.set_valueAngle((int)Math.round(reading.angle));}
            else{
                dial.set_pointerIdx(reading.pointer()?0:1);
                if(reading.pointer())dial.set_value((int)Math.round((reading.number-reading.minimum)/(reading.maximum-reading.minimum)*1000));
            }
        }
        // Static unavailable readings otherwise leave the compositor's cached frame unchanged.
        // Renew actual-paint evidence while visible so selected-signal demand does not expire.
        long now=System.nanoTime()/1000000;
        if(now-lastRefresh>=500){lastRefresh=now;repaint();}
    }
    boolean rendered(){return is_visible()&&getAbsAlpha()>0&&System.nanoTime()/1000000-painted<1500;}
    String[] demand(){Set<String> ids=new HashSet<String>();if(rendered())for(int c=0;c<3;c++){
        int kind=state.selected(c);if(kind==2)ids.add("coolant");if(kind==3)ids.add("sport.power");if(kind==0)ids.add("sport.pressure");if(kind==1){ids.add("accel.lateral");ids.add("accel.longitudinal");}if(kind==4)ids.add("oil");
    }return ids.toArray(new String[ids.size()]);}
    private final class ScreenUI extends ContainerUI {
        public void paint(Graphics3D g,ViewModel view,WidgetModel widget,Rectangle clip,Rectangle bounds,boolean debug,float alpha,int effect){
            if(alpha>0&&clip.width>0&&clip.height>0)painted=System.nanoTime()/1000000;
            super.paint(g,view,widget,clip,bounds,debug,alpha,effect);
        }
    }
    private final class Controls extends AbstractWidgetController {
        private int pressedColumn=-1,startY;private boolean swiped,clickArmed;
        public boolean consumeHMIEvent(HMIEvent event,String name){return false;}
        public boolean consumeTouchEvent(TouchEvent event){
            int x=event.getX()-getAbsX(),y=event.getY()-getAbsY(),column=(x-30)/columnWidth;
            if(x<0||y<0||x>=get_width()||y>=get_height())return false;
            boolean valid=column>=0&&column<3&&x>=30&&x<30+3*columnWidth;
            if(event.getType()==TouchEvent.PRESS){pressedColumn=valid?column:-1;startY=y;swiped=false;clickArmed=true;}
            if((event.getType()==TouchEvent.DRAG||event.getType()==TouchEvent.FLICK)&&pressedColumn>=0&&!swiped&&Math.abs(y-startY)>=45){
                state.cycle(pressedColumn,y<startY?1:-1);swiped=true;clickArmed=false;
            }
            if(event.getType()==TouchEvent.CLICK&&!swiped&&clickArmed){
                clickArmed=false; // A routed native click can reach the container more than once.
                if(y>=0&&y<75){
                    if(x>=get_width()-680&&x<get_width()-475)openSignalTest.run();
                    else if(x>=get_width()-180){if(SHOW_CLOSE)close.run();}
                    else if(x>=get_width()-450)monitor.run();
                }
                else if(valid&&y>=80&&y<150){int local=x-(30+column*columnWidth);state.cycle(column,local<columnWidth/2?-1:1);}
            }
            if(event.getType()==TouchEvent.CANCEL){pressedColumn=-1;clickArmed=false;}
            if(event.getType()==TouchEvent.RELEASE)pressedColumn=-1;
            return true;
        }
    }
}

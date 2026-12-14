package moi3.datamonitor;

import de.vw.mib.event.*;
import de.vw.mib.widgets.*;
import de.vw.mib.widgets.models.*;
import de.vw.mib.widgets.params.ContainerParams;
import de.vw.mib.widgets.controller.AbstractWidgetController;
import java.util.*;

/** Temporary monitor-style view; remove its launcher after the RSI trial. */
final class RsiProbeScreen extends Container {
    private final TextArea[][] rows=new TextArea[10][3];private final TextArea detail,engine,paging;
    private int selected,page;private final RsiProbe probe;
    RsiProbeScreen(int width,int height,Runnable close,RsiProbe probe){
        this.probe=probe;ContainerParams params=new ContainerParams();params.width=width;params.height=height;params.layoutable=false;
        init(params,"RsiProbe_Screen",0);setUI(new MonitorScreen.UI());
        List<WidgetModel> children=new ArrayList<WidgetModel>();
        children.add(MonitorScreen.text("RsiHeading","RSI live values | temporary read-only view",24,12,1300,50,29));
        children.add(MonitorScreen.text("RsiClose","[ Close ]",1395,14,150,50,27));
        String[] headings={"VALUE","RECEIVED VALUE","UNIT"};int[] x={24,720,1200},w={680,450,320};
        for(int c=0;c<3;c++)children.add(MonitorScreen.text("RsiColumn"+c,headings[c],x[c],78,w[c],35,20));
        for(int r=0;r<10;r++)for(int c=0;c<3;c++){rows[r][c]=MonitorScreen.text("RsiRow"+r+"_"+c,c==0?RsiProbe.LABELS[r]:"--",x[c],120+r*42,w[c],40,25);children.add(rows[r][c]);}
        detail=MonitorScreen.text("RsiDetail","Tap a row for its source and reported state",24,550,1500,62,19);children.add(detail);
        engine=MonitorScreen.text("RsiEngine","[ Engine: -- ]",24,620,970,50,25);children.add(engine);
        paging=MonitorScreen.text("RsiPaging","[ Previous | Next ]",1010,620,530,50,25);children.add(paging);
        setChildren(children.toArray(new WidgetModel[children.size()]));
        setController(new AbstractWidgetController(){
            public boolean consumeHMIEvent(HMIEvent event,String name){return false;}
            public boolean consumeTouchEvent(TouchEvent event){if(event.getType()==TouchEvent.CLICK){
                if(event.getX()>1380&&event.getY()<80)close.run();
                else if(event.getY()>=120&&event.getY()<540)selected=page*10+Math.min(9,(event.getY()-120)/42);
                else if(event.getY()>=620&&event.getY()<675){if(event.getX()<1000)probe.nextEngine();else {int pages=(probe.readings().size()+9)/10;page=(page+(event.getX()<1260?pages-1:1))%pages;selected=page*10;}}
            }return true;}
        });
    }
    void update(){
        List<RsiProbe.Reading> data=probe.readings();int pages=(data.size()+9)/10;page=Math.min(page,pages-1);selected=Math.min(selected,data.size()-1);
        for(int i=0;i<10;i++){int index=page*10+i;boolean present=index<data.size();
            rows[i][0].set_text(!present?"":index<RsiProbe.LABELS.length?RsiProbe.LABELS[index]:data.get(index).label);
            rows[i][1].set_text(present?data.get(index).value:"");rows[i][2].set_text(present?data.get(index).unit:"");}
        detail.set_text(data.get(selected).detail);engine.set_text("[ "+probe.engineLabel()+" — tap to switch ]");
        paging.set_text("[ <   "+(page+1)+" / "+pages+"   > ]");
    }
    static Container launcher(Runnable open){
        ContainerParams params=new ContainerParams();params.x=1140;params.y=12;params.width=245;params.height=52;params.layoutable=false;
        Container button=new Container();button.init(params,"RsiProbe_Launcher",0);button.setUI(new MonitorScreen.UI());
        button.setChildren(new WidgetModel[]{MonitorScreen.text("RsiLaunch","[ RSI values ]",8,0,235,50,25)});
        button.setController(new AbstractWidgetController(){public boolean consumeHMIEvent(HMIEvent event,String name){return false;}
            public boolean consumeTouchEvent(TouchEvent event){
                if(!TouchBounds.contains(event.getX(),event.getY(),button.getAbsX(),button.getAbsY(),button.get_width(),button.get_height()))return false;
                if(event.getType()==TouchEvent.CLICK)open.run();return true;}});return button;
    }
}

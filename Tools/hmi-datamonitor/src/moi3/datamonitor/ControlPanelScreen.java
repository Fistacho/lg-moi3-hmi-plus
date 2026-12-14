package moi3.datamonitor;

import de.vw.mib.event.*;
import de.vw.mib.graphics.Color;
import de.vw.mib.widgets.*;
import de.vw.mib.widgets.controller.AbstractWidgetController;
import de.vw.mib.widgets.models.*;
import de.vw.mib.widgets.params.ContainerParams;
import java.util.*;

/** Writable native request browser. Browsing/editing never calls a setter. */
final class ControlPanelScreen extends Container {
    private static final String[] LAYERS={"All","ASL","DSI"};
    private static final String[] KEYS={"1234567890-.","qwertyuiop[]","asdfghjkl;{}","zxcvbnm,\"/:_"};
    private final SetterCatalog catalog;private final Runnable close;private final SetterExecutor executor=new SetterExecutor();
    private final SetterReadback readback=new SetterReadback();private final TextArea currentValue,readbackSource;
    private final List<WidgetModel> listWidgets=new ArrayList<WidgetModel>(),detailWidgets=new ArrayList<WidgetModel>(),keyWidgets=new ArrayList<WidgetModel>();
    private final TextArea[][] rows=new TextArea[10][4];private final TextArea footer,signature,location,hint,arguments,result,execute,keyboardHeading;
    private final TextArea[] controls=new TextArea[5],keys=new TextArea[48];
    private final Map<String,String> drafts=new java.util.concurrent.ConcurrentHashMap<String,String>();
    private List<SetterCatalog.Entry> filtered=Collections.emptyList();private boolean dirty=true,detail,keyboard,searching,upper;private int layer,page;
    private String query="",group="All",typed="",description="";private SetterCatalog.Entry selected;
    ControlPanelScreen(int width,int height,Runnable close,SetterCatalog catalog) {
        this.close=close;this.catalog=catalog;ContainerParams params=new ContainerParams();params.width=width;params.height=height;params.layoutable=false;
        init(params,"ExtendedControlPanel_Screen",0);setUI(new MonitorScreen.UI());setController(new Controls());
        List<WidgetModel> children=new ArrayList<WidgetModel>();
        children.add(text("Heading","Extended control panel",24,12,1280,52,30));children.add(text("Close","[ Close ]",1395,14,150,50,27));
        int[] xs={24,550,860,1240},widths={515,300,370,290};String[] headings={"SETTER","API / GROUP","ARGUMENT TYPES","EXECUTION"};
        for(int i=0;i<4;i++)add(children,listWidgets,text("Column"+i,headings[i],xs[i],80,widths[i],38,20));
        for(int row=0;row<10;row++)for(int col=0;col<4;col++){rows[row][col]=text("Row"+row+"_"+col,"",xs[col],125+row*41,widths[col],39,21);add(children,listWidgets,rows[row][col]);}
        int[] cx={24,190,380,650,1210},cw={155,170,260,550,320};
        for(int i=0;i<5;i++){controls[i]=text("Control"+i,"",cx[i],620,cw[i],50,22);add(children,listWidgets,controls[i]);}
        signature=text("Signature","",24,90,1500,65,24);add(children,detailWidgets,signature);
        location=text("Location","",24,160,1500,55,19);add(children,detailWidgets,location);
        hint=text("Hint","",24,220,1500,60,21);add(children,detailWidgets,hint);
        currentValue=text("CurrentValue","Current: --",24,285,1500,45,25);add(children,detailWidgets,currentValue);
        readbackSource=text("ReadbackSource","",24,332,1500,35,17);add(children,detailWidgets,readbackSource);
        arguments=text("Arguments","",24,380,1500,65,27);add(children,detailWidgets,arguments);
        add(children,detailWidgets,text("Edit","[ Edit arguments ]",24,480,600,65,28));
        execute=text("Execute","[ Execute ]",1150,480,380,65,28);add(children,detailWidgets,execute);
        result=text("Result","",24,565,1500,50,22);add(children,detailWidgets,result);
        add(children,detailWidgets,text("Back","[ Back to setters ]",24,620,600,50,24));
        keyboardHeading=text("KeyboardHeading","",24,80,1500,55,26);add(children,keyWidgets,keyboardHeading);
        for(int row=0;row<4;row++)for(int col=0;col<12;col++){int index=row*12+col;keys[index]=text("Key"+index,"",24+col*125,150+row*75,120,65,27);add(children,keyWidgets,keys[index]);}
        String[] actions={"[ Aa ]","[ Space ]","[ Delete ]","[ Clear ]","[ Apply ]","[ Cancel ]"};
        for(int i=0;i<6;i++)add(children,keyWidgets,text("KeyboardAction"+i,actions[i],24+i*250,495,240,70,25));
        footer=text("Footer","",24,680,1500,22,16);children.add(footer);
        setChildren(children.toArray(new WidgetModel[children.size()]));update();
    }
    private static TextArea text(String name,String value,int x,int y,int width,int height,int size){return MonitorScreen.text("ExtendedControl_"+name,value,x,y,width,height,size);}
    private static void add(List<WidgetModel> children,List<WidgetModel> mode,WidgetModel widget){children.add(widget);mode.add(widget);}
    private static String shortText(String value,int count){return value.length()>count?value.substring(0,count-3)+"...":value;}
    private List<SetterCatalog.Entry> entries() {
        if(dirty){List<SetterCatalog.Entry> out=new ArrayList<SetterCatalog.Entry>();for(SetterCatalog.Entry entry:catalog.entries)
            if((layer==0||entry.layer.equals(LAYERS[layer]))&&(group.equals("All")||entry.group().equals(group))&&(query.isEmpty()||entry.search.contains(query)))out.add(entry);
            filtered=out;dirty=false;page=Math.min(page,Math.max(0,(out.size()-1)/10));}return filtered;
    }
    void tick(){
        if(detail&&!keyboard&&selected!=null){readback.select(selected);readback.tick();String initial=readback.draft();if(initial!=null)drafts.putIfAbsent(selected.id,initial);}
        else readback.close();
        executor.pump();update();
    }
    void cancelQueued(){executor.cancelQueued();readback.close();}
    void update() {
        List<SetterCatalog.Entry> visible=entries();
        for(int row=0;row<10;row++) {
            int index=page*10+row;String[] values={"","","",""};
            if(index<visible.size()){SetterCatalog.Entry entry=visible.get(index);String blocked=SetterPolicy.blocked(entry);
                values=new String[]{entry.name,entry.layer+" / "+entry.domain,entry.parameters(),blocked.isEmpty()?"Writable":"Review required"};
                rows[row][3].set_colorForeground(blocked.isEmpty()?Color.GREEN:Color.YELLOW);}
            for(int col=0;col<4;col++)rows[row][col].set_text(shortText(values[col],col==0?40:col==1?24:col==2?29:23));
        }
        String[] labels={"[ Prev ]","[ Next ]","[ "+LAYERS[layer]+" ]","[ Group: "+shortText(group,33)+" ]","[ Find ]"};
        for(int i=0;i<5;i++)controls[i].set_text(labels[i]);
        if(selected!=null){signature.set_text(selected.shortOwner()+"."+selected.name+"("+selected.parameters()+")");location.set_text(selected.owner);
            currentValue.set_text("Current: "+shortText(readback.matches(selected)?readback.current():"--",110));readbackSource.set_text(shortText(readback.matches(selected)?readback.context():"",145));
            String blocked=SetterPolicy.blocked(selected);hint.set_text(shortText(blocked.isEmpty()?description:blocked,140));arguments.set_text("Arguments (JSON array): "+drafts.getOrDefault(selected.id,"[]"));
            execute.set_text(executor.busy()?"[ Waiting... ]":blocked.isEmpty()?"[ Execute ]":"[ Review required ]");execute.set_colorForeground(blocked.isEmpty()?Color.ORANGE:Color.DARK_GRAY);result.set_text(executor.result());}
        keyboardHeading.set_text((searching?"Find: ":"Arguments: ")+typed+"_");
        for(int row=0;row<4;row++)for(int col=0;col<12;col++){char key=KEYS[row].charAt(col);keys[row*12+col].set_text("[ "+(upper?Character.toUpperCase(key):key)+" ]");}
        for(WidgetModel widget:listWidgets)widget.set_visible(!detail&&!keyboard);for(WidgetModel widget:detailWidgets)widget.set_visible(detail&&!keyboard);for(WidgetModel widget:keyWidgets)widget.set_visible(keyboard);
        footer.set_text(keyboard?"Apply edits arguments only. A setter runs only after Execute.":detail?"One explicit request. No automatic retry. API acceptance does not confirm a physical state change.":
            "Page "+(page+1)+"/"+Math.max(1,(visible.size()+9)/10)+" | "+visible.size()+" matches / "+catalog.entries.size()+" setters | query="+query);
    }
    private void edit(boolean search){searching=search;typed=search?query:drafts.getOrDefault(selected.id,"[]");keyboard=true;upper=false;}
    private void groupNext(){List<String> groups=new ArrayList<String>();groups.add("All");Set<String> names=new TreeSet<String>();for(SetterCatalog.Entry entry:catalog.entries)if(layer==0||entry.layer.equals(LAYERS[layer]))names.add(entry.group());groups.addAll(names);group=groups.get((groups.indexOf(group)+1)%groups.size());page=0;dirty=true;}
    private final class Controls extends AbstractWidgetController {
        public boolean consumeHMIEvent(HMIEvent event,String name){return false;}
        public boolean consumeTouchEvent(TouchEvent event) {
            if(event.getType()!=TouchEvent.CLICK)return true;int x=event.getX(),y=event.getY();
            if(x>1380&&y<80){executor.cancelQueued();close.run();return true;}
            if(keyboard) {
                if(y>=150&&y<450&&x>=24&&x<1524){int row=(y-150)/75,col=(x-24)/125;if(row<4&&col<12&&typed.length()<2048){char key=KEYS[row].charAt(col);typed+=upper?Character.toUpperCase(key):key;}}
                else if(y>=495&&y<570&&x>=24){int action=(x-24)/250;
                    if(action==0)upper=!upper;if(action==1&&typed.length()<2048)typed+=" ";if(action==2&&!typed.isEmpty())typed=typed.substring(0,typed.length()-1);if(action==3)typed="";
                    if(action==4){if(searching){query=typed.toLowerCase(Locale.ROOT).trim();page=0;dirty=true;}else drafts.put(selected.id,typed);keyboard=false;}if(action==5)keyboard=false;}
            }else if(detail) {
                if(y>=480&&y<550){if(x<650)edit(false);else if(x>=1150&&selected!=null)executor.queue(selected,drafts.getOrDefault(selected.id,"[]"));}
                else if(y>=620&&y<675&&x<650)detail=false;
            }else {
                if(y>=125&&y<535){int index=page*10+(y-125)/41;if(index<entries().size()){selected=entries().get(index);description=executor.describe(selected);detail=true;}}
                else if(y>=620&&y<675){int pages=Math.max(1,(entries().size()+9)/10);if(x<180)page=Math.floorMod(page-1,pages);else if(x<370)page=(page+1)%pages;
                    else if(x<640){layer=(layer+1)%LAYERS.length;group="All";page=0;dirty=true;}else if(x<1210)groupNext();else edit(true);}
            }
            update();return true;
        }
    }
}

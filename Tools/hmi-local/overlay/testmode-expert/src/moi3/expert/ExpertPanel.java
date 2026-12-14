package moi3.expert;

import de.vw.mib.event.*;
import de.vw.mib.graphics.*;
import de.vw.mib.graphics.drawable.DrawableException;
import de.vw.mib.graphics.drawable.shape.RectangleDrawable;
import de.vw.mib.graphics.font.FontAttribs;
import de.vw.mib.widgets.*;
import de.vw.mib.widgets.controller.AbstractWidgetController;
import de.vw.mib.widgets.models.*;
import de.vw.mib.widgets.params.*;
import de.vw.mib.widgets.ui.*;
import java.util.*;

/** Native Testmode pages. Opening or editing a draft never sends a request. */
final class ExpertPanel extends Container {
    static final String[] GROUPS={"cockpit","mfa","lightingasl","drivemode","lighting","ambience","audio","haptics","climate","seats","parking","comfort","navigation","screens","catalogue.charging","catalogue.navrouting","catalogue.map","catalogue.traffic","catalogue.guidance","catalogue.assistance","catalogue.climate","catalogue.light","catalogue.audio","catalogue.display","catalogue.connectivity","catalogue.system","catalogue.actions","dsi","factory.smartlight","factory.roof","factory.seats"};
    static final String[] TITLES={"Cockpit and HUD","Cluster/MFA content","Lighting ASL controls","Driving modes","Advanced lighting","Ambience colours and zones","Audio processing","Input feedback","Climate","Seats","Parking and camera","Comfort","Navigation visualization","All HMI screens","Charging and energy","Navigation and routing","Map renderer","Traffic","Guidance and places","Driver assistance","Additional climate","Additional lighting","Additional audio/haptics","Displays and off-road","Phone and connectivity","System and UI","Actions, resets and diagnostics","All DSI controls","Smart light (local test)","Roof (local test)","Seats (local test)"};
    final TextArea heading,footer,back,apply;
    final TextArea[] labels=new TextArea[6],values=new TextArea[6];
    final Runnable close;
    String group="";
    int page,choicePage,draft=-1;
    int rgbDraft;
    Control selected;
    String[] draftOptions=new String[0];
    List<Control> controls=Collections.emptyList();
    String error="";
    ExpertPanel(Runnable close){
        this.close=close;ContainerParams p=new ContainerParams();p.x=190;p.y=65;p.width=1370;p.height=520;p.layoutable=false;
        init(p,"TESTMODE_EXPERT_SETTINGS",0);setUI(new UI());setController(new Controller());
        List<WidgetModel> children=new ArrayList<>();
        heading=text("Heading","Expert settings",24,5,1090,55,30);children.add(heading);
        back=text("Back","Back",1190,5,155,55,25);children.add(back);
        for(int i=0;i<6;i++){labels[i]=text("Label"+i,"",24,75+i*58,850,32,25);values[i]=text("Value"+i,"",24,106+i*58,1290,25,18);children.add(labels[i]);children.add(values[i]);}
        children.add(text("Previous","Previous",24,440,200,40,24));children.add(text("Next","Next",240,440,200,40,24));
        apply=text("Apply","",1000,440,340,40,25);children.add(apply);
        footer=text("Status","",24,488,1320,27,18);children.add(footer);
        setChildren(children.toArray(new WidgetModel[children.size()]));refresh();
    }
    static TextArea text(String name,String value,int x,int y,int width,int height,int size){
        TextAreaParams p=new TextAreaParams();p.x=x;p.y=y;p.width=width;p.height=height;p.layoutable=false;p.text=value;
        p.font=new FontAttribs("SeatBcn-Web-Regular.ttf",size,0);p.colorForeground=Color.WHITE;p.colorBackground=new Color(0);
        TextArea t=new TextArea();t.init(p,"Expert_"+name,0);t.setUI(new TextAreaUI());return t;
    }
    void showGroup(String next){
        if(next.isEmpty()){menu();return;}
        ExpertScreens.closeProviders();group=next;page=choicePage=0;selected=null;draft=-1;error="";
        if(next.startsWith("factory.")){FactoryPages.open(next.substring(8));return;}
        controls=ExpertScreens.controls(next);refresh();
    }
    void menu(){ExpertScreens.closeProviders();group="";selected=null;controls=Collections.emptyList();draftOptions=new String[0];page=choicePage=0;error="";refresh();}
    void refresh(){
        if(selected!=null&&!rgbEditor()&&!Arrays.equals(draftOptions,safeOptions())){draft=-1;draftOptions=safeOptions().clone();error="Available choices changed; select again";}
        heading.set_text(selected!=null?selected.label():group.isEmpty()?"Expert settings":group.startsWith("dsi.")?"DSI / "+group.substring(4):title(group));
        int count=group.isEmpty()?GROUPS.length:selected==null?controls.size():safeOptions().length;
        int currentPage=selected==null?page:choicePage;
        for(int row=0;row<6;row++){
            int index=currentPage*6+row;String label="",value="";Color color=Color.WHITE;
            if(index<count){
                if(group.isEmpty()){label=TITLES[index];value=GROUPS[index].startsWith("factory.")?"Open the shipped factory page":"Open controls and current availability";}
                else if(selected==null){Control c=controls.get(index);label=c.label();String[] options=c.options();int at=c.selected();value=(c.available()&&at>=0&&at<options.length?options[at]+" | ":"")+c.status();if(!c.available())color=Color.DARK_GRAY;}
                else{label=(index==draft?"> ":"  ")+safeOptions()[index];value=selected.available()&&index==selected.selected()?"Current readback":index==draft?"Draft selection":"";if(!selected.available())color=Color.DARK_GRAY;}
            }
            labels[row].set_text(shorten(label,87));labels[row].set_colorForeground(color);values[row].set_text(shorten(value,145));
        }
        if(rgbEditor()||selected instanceof RangeControl){
            for(int i=0;i<6;i++){labels[i].set_text("");values[i].set_text("");labels[i].set_colorForeground(Color.WHITE);}
            if(rgbEditor()){
                String[] channels={"Red","Green","Blue"};
                for(int i=0;i<3;i++){labels[i].set_text(channels[i]);values[i].set_text("Draft: "+((rgbDraft>>(16-i*8))&255)+" / 255");}
                labels[3].set_text(String.format("Draft colour #%06X",rgbDraft));
                int current=((RgbControl)selected).color();values[3].set_text(current<0?"No vehicle colour readback":String.format("Vehicle readback #%06X",current));
                values[4].set_text("Ambient and contour are colour channels; physical zones have separate brightness controls.");
            }else{labels[0].set_text("Brightness");values[0].set_text("Draft: "+Math.max(0,draft)+"% | Vehicle: "+(selected.selected()<0?"unknown":selected.selected()+"%"));}
            values[5].set_text("Touch or drag a slider to edit. Send request applies the draft.");
        }
        apply.set_text(selected!=null?(selected.available()&&(rgbEditor()||draft>=0)?"Send request":"Unavailable"):"");
        apply.set_colorForeground(selected!=null&&selected.available()?Color.ORANGE:Color.DARK_GRAY);
        footer.set_text(shorten(!error.isEmpty()?error:selected!=null?selected.status():"Page "+(currentPage+1)+" / "+Math.max(1,(count+5)/6),145));
    }
    String[] safeOptions(){try{return selected.options();}catch(RuntimeException e){return new String[0];}}
    boolean rgbEditor(){return selected instanceof RgbControl&&selected.id().endsWith(".rgb");}
    boolean slider(int x,int y){
        if(x<420||x>1120)return false;
        if(rgbEditor()&&y>=75&&y<249){int channel=(y-75)/58;int value=Math.max(0,Math.min(255,Math.round((x-420)*255f/700)));int shift=16-channel*8;rgbDraft=(rgbDraft&~(255<<shift))|(value<<shift);error="";refresh();return true;}
        if(selected instanceof RangeControl&&y>=75&&y<133){draft=Math.max(0,Math.min(100,Math.round((x-420)*100f/700)));error="";refresh();return true;}
        return false;
    }
    static String title(String id){for(int i=0;i<GROUPS.length;i++)if(GROUPS[i].equals(id))return TITLES[i];return id;}
    static String shorten(String text,int max){if(text==null)return "";return text.length()>max?text.substring(0,max-3)+"...":text;}
    void action(int x,int y){
        if(slider(x,y))return;
        if(x>=1180&&y<65){if(selected!=null){selected=null;draft=-1;choicePage=0;}else if(group.startsWith("dsi."))showGroup("dsi");else if(!group.isEmpty())menu();else close.run();refresh();return;}
        int count=group.isEmpty()?GROUPS.length:selected==null?controls.size():safeOptions().length;
        if(y>=440&&y<480){
            if(x<440){int move=x<225?-1:1;int next=Math.max(0,Math.min((Math.max(1,count)-1)/6,(selected==null?page:choicePage)+move));if(selected==null)page=next;else choicePage=next;}
            else if(x>=1000&&selected!=null&&(rgbEditor()||draft>=0)&&selected.available())try{if(rgbEditor()){((RgbControl)selected).sendColor(rgbDraft);error="";}else if(!Arrays.equals(draftOptions,safeOptions())){draft=-1;error="Available choices changed; select again";}else{selected.select(draft);error="";}}catch(RuntimeException failure){error="Request failed: "+failure.getMessage();}
        }else if(y>=75&&y<423){int index=(selected==null?page:choicePage)*6+(y-75)/58;if(index<count){
            if(group.isEmpty())showGroup(GROUPS[index]);else if(selected==null){Control next=controls.get(index);if(group.equals("dsi")&&next.id().startsWith("dsi.section."))showGroup("dsi."+next.id().substring(12));else if(group.equals("screens"))try{next.select(0);error="Opening "+next.label();}catch(RuntimeException failure){error="Open failed: "+failure.getMessage();}else{selected=next;draftOptions=safeOptions().clone();draft=selected.selected();if(rgbEditor()){rgbDraft=((RgbControl)selected).color();if(rgbDraft<0)rgbDraft=0x147fff;}choicePage=0;}}else if(!rgbEditor()&&!(selected instanceof RangeControl)){draftOptions=safeOptions().clone();draft=index;error="";}
        }}refresh();
    }
    private final class Controller extends AbstractWidgetController {
        public boolean consumeHMIEvent(HMIEvent event,String name){return false;}
        public boolean consumeTouchEvent(TouchEvent event){if(event.getType()==TouchEvent.CLICK)action(event.getX()-190,event.getY()-65);return true;}
    }
    static final class UI extends ContainerUI {
        RectangleDrawable background;
        public void deInit(){if(background!=null){background.dispose();background=null;}super.deInit();}
        public void paint(Graphics3D graphics,ViewModel view,WidgetModel widget,Rectangle clip,Rectangle bounds,boolean debug,float alpha,int effect){
            try{if(background==null)background=graphics.getDrawableManager().createRectangleDrawable();background.set(0,0,widget.get_width(),widget.get_height());background.setColor(new Color4f(.025f,.035f,.055f));background.setAlpha(alpha);background.draw();
                if(widget instanceof ExpertPanel){ExpertPanel p=(ExpertPanel)widget;int count=p.rgbEditor()?3:p.selected instanceof RangeControl?1:0;
                    for(int i=0;i<count;i++){int value=p.rgbEditor()?(p.rgbDraft>>(16-i*8))&255:Math.max(0,p.draft);int max=p.rgbEditor()?255:100;
                        background.set(420,85+i*58,700,26);background.setColor(new Color4f(.18f,.20f,.24f));background.draw();
                        background.set(420,85+i*58,Math.max(2,value*700/max),26);background.setColor(p.rgbEditor()?new Color4f(i==0?1f:.15f,i==1?1f:.15f,i==2?1f:.15f):new Color4f(.9f,.5f,.2f));background.draw();}
                    if(p.rgbEditor()){background.set(900,260,220,60);background.setColor(new Color4f(((p.rgbDraft>>16)&255)/255f,((p.rgbDraft>>8)&255)/255f,(p.rgbDraft&255)/255f));background.draw();}
                }
            }catch(DrawableException e){logDrawableError(e);}
            super.paint(graphics,view,widget,clip,bounds,debug,alpha,effect);
        }
    }
}

package moi3.expert;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import moi3.performance.NativeExpertMenu;
import moi3.performance.NativeExpertMenu.Entry;

/** Expert navigation and draft state. The factory settings list owns the widgets. */
final class ExpertPanel implements NativeExpertMenu.Model {
    static final String[] GROUPS={"cockpit","mfa","lightingasl","drivemode","lighting","ambience","audio","haptics","climate","seats","parking","comfort","navigation","screens","catalogue.charging","catalogue.navrouting","catalogue.map","catalogue.traffic","catalogue.guidance","catalogue.assistance","catalogue.climate","catalogue.light","catalogue.audio","catalogue.display","catalogue.connectivity","catalogue.system","catalogue.actions","dsi","factory.smartlight","factory.roof","factory.seats"};
    static final String[] TITLES={"Cockpit and HUD","Cluster/MFA content","Lighting ASL controls","Driving modes","Advanced lighting","Ambience colours and zones","Audio processing","Input feedback","Climate","Seats","Parking and camera","Comfort","Navigation visualization","All HMI screens","Charging and energy","Navigation and routing","Map renderer","Traffic","Guidance and places","Driver assistance","Additional climate","Additional lighting","Additional audio/haptics","Displays and off-road","Phone and connectivity","System and UI","Actions, resets and diagnostics","All DSI controls","Smart light (local test)","Roof (local test)","Seats (local test)"};
    private static final String[] RGB={"Red","Green","Blue"};

    String group="";
    Control selected;
    List<Control> controls=Collections.emptyList();
    private int revision,draft=-1,rgbDraft;
    private String[] options=new String[0];
    private String error="";

    @Override public void open(String group) {
        ExpertScreens.active=this;
        showGroup(group);
    }

    @Override public void close() {
        if(ExpertScreens.active==this) {
            ExpertScreens.active=null;
            ExpertScreens.closeProviders();
        }
        group="";
        controls=Collections.emptyList();
        resetDraft();
    }

    private void showGroup(String next) {
        ExpertScreens.closeProviders();
        group=next;
        resetDraft();
        if(next.startsWith("factory.")) {
            controls=Collections.emptyList();
            FactoryPages.open(next.substring(8));
        }else controls=next.isEmpty()?Collections.<Control>emptyList():ExpertScreens.controls(next);
    }

    private void resetDraft() {
        selected=null;
        draft=-1;
        options=new String[0];
        error="";
        revision++;
    }

    @Override public boolean back() {
        if(selected!=null)resetDraft();
        else if(group.startsWith("dsi."))showGroup("dsi");
        else if(!group.isEmpty())showGroup("");
        else return false;
        return true;
    }

    @Override public String title() {
        if(selected!=null)return selected.label();
        if(group.isEmpty())return "Expert settings";
        if(group.startsWith("dsi."))return "DSI / "+group.substring(4);
        for(int i=0;i<GROUPS.length;i++)if(GROUPS[i].equals(group))return TITLES[i];
        return group;
    }

    @Override public int revision(){return revision;}

    @Override public int rowCount() {
        if(group.isEmpty())return GROUPS.length;
        if(selected==null)return Math.max(controls.size(),1);
        return 2;
    }

    @Override public Entry entry(int index) {
        if(group.isEmpty())return new Entry(TITLES[index],"",true,false);
        if(selected==null) {
            if(controls.isEmpty())return new Entry("No controls available","",false,false);
            Control control=controls.get(index);
            return new Entry(control.label(),currentValue(control),true,false);
        }
        if(index==0)return new Entry("Send request","",canApply(),false);
        String current=rgbEditor()?rgbStatus():currentValue(selected);
        return new Entry(error.isEmpty()?"Current status":error,current,false,false);
    }

    @Override public void activate(int index) {
        if(index<0||index>=rowCount())return;
        if(group.isEmpty()){showGroup(GROUPS[index]);return;}
        if(selected==null) {
            if(!controls.isEmpty())choose(controls.get(index));
            return;
        }
        if(index==0)apply();
    }

    private void choose(Control control) {
        if(group.equals("dsi")&&control.id().startsWith("dsi.section.")) {
            showGroup("dsi."+control.id().substring(12));
        }else if(group.equals("screens")) {
            control.select(0);
        }else {
            selected=control;
            options=options(control).clone();
            draft=control.selected();
            if(rgbEditor()) {
                rgbDraft=((RgbControl)control).color();
                if(rgbDraft<0)rgbDraft=0x147fff;
            }
            revision++;
        }
    }

    void previewDraft(String id,int index) {
        for(Control control:controls)if(control.id().equals(id)&&control.available()&&!group.equals("screens")) {
            choose(control);
            if(sliderCount()==1)draftSlider(0,index);
            else chooseDraft(index);
            return;
        }
    }

    private void apply() {
        if(!canApply())return;
        try {
            if(rgbEditor())((RgbControl)selected).sendColor(rgbDraft);
            else selected.select(draft);
            error="";
        }catch(RuntimeException failure){error="Request failed: "+failure.getMessage();}
    }

    private boolean canApply() {
        return selected.available()&&(rgbEditor()||draft>=0&&draft<options.length&&Arrays.equals(options,options(selected)));
    }

    @Override public int choiceCount(){return selected!=null&&sliderCount()==0?options.length:0;}
    @Override public Entry choice() {
        String value=draft>=0&&draft<options.length?options[draft]:"Select a value";
        return new Entry("Draft selection",value,selected.available(),false);
    }
    @Override public Entry option(int index) {
        return new Entry(options[index],"",selected.available(),index==draft);
    }
    @Override public void chooseDraft(int index) {
        if(index>=0&&index<choiceCount()&&selected.available()&&Arrays.equals(options,options(selected))) {
            draft=index;
            error="";
        }
    }
    private boolean rgbEditor(){return selected instanceof RgbControl&&selected.id().endsWith(".rgb");}

    @Override public int sliderCount(){return rgbEditor()?3:selected instanceof RangeControl?1:0;}
    @Override public int sliderMax(){return rgbEditor()?255:100;}
    @Override public int sliderValue(int index){return rgbEditor()?rgbDraft>>(16-index*8)&255:Math.max(0,draft);}

    @Override public Entry slider(int index) {
        String value=rgbEditor()?Integer.toString(sliderValue(index)):sliderValue(index)+"%";
        return new Entry(rgbEditor()?RGB[index]:"Brightness",value,selected.available(),false);
    }

    @Override public void draftSlider(int index,int value) {
        if(index<0||index>=sliderCount()||!selected.available())return;
        int next=Math.max(0,Math.min(sliderMax(),value));
        if(rgbEditor()) {
            int shift=16-index*8;
            rgbDraft=(rgbDraft&~(255<<shift))|(next<<shift);
        }else draft=next;
        error="";
    }

    void refresh() {
        if(selected==null||rgbEditor())return;
        String[] now=options(selected);
        if(Arrays.equals(options,now))return;
        draft=-1;
        options=now.clone();
        error="Available choices changed";
        revision++;
    }

    private String rgbStatus() {
        int current=((RgbControl)selected).color();
        return String.format(Locale.ROOT,"Draft #%06X  |  %s",rgbDraft,current<0?"No vehicle readback":String.format(Locale.ROOT,"Vehicle #%06X",current));
    }

    private static String currentValue(Control control) {
        String[] choices=options(control);
        int at=control.selected();
        return (control.available()&&at>=0&&at<choices.length?choices[at]+"  |  ":"")+control.status();
    }

    private static String[] options(Control control) {
        try{return control.options();}
        catch(RuntimeException failure){return new String[0];}
    }
}

package moi3.performance;

import de.vw.mib.datapool.LocalListItemControl;
import de.vw.mib.graphics.Color;
import de.vw.mib.widgets.AbstractTemplateList;
import de.vw.mib.widgets.ListItem;
import de.vw.mib.widgets.Slider;
import de.vw.mib.widgets.controller.DefaultSliderController;
import de.vw.mib.widgets.event.OutEventAdapter;
import de.vw.mib.widgets.interfaces.WidgetCloneFactory;
import de.vw.mib.widgets.models.AbstractButtonModel;
import de.vw.mib.widgets.models.DropDownModel;
import de.vw.mib.widgets.models.ListItemModel;
import de.vw.mib.widgets.models.SliderModel;
import de.vw.mib.widgets.models.StaticImageModel;
import de.vw.mib.widgets.models.TextAreaModel;
import de.vw.mib.widgets.models.ViewModel;
import de.vw.mib.widgets.models.WidgetModel;
import de.vw.mib.widgets.params.SliderParams;
import de.vw.mib.widgets.ui.SliderUI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** Factory settings rows for the optional Expert model. View and list own the widget lifecycle. */
public final class NativeExpertMenu {
    private static final int ACTION=-1,CHOICE=-2,OPTION=-3;

    public interface Model {
        void open(String group);
        void close();
        boolean back();
        String title();
        int revision();
        int rowCount();
        Entry entry(int index);
        void activate(int index);
        int choiceCount();
        Entry choice();
        Entry option(int index);
        void chooseDraft(int index);
        int sliderCount();
        Entry slider(int index);
        int sliderMax();
        int sliderValue(int index);
        void draftSlider(int index,int value);
    }

    public static final class Entry {
        final String label,value;
        final boolean enabled,selected;

        public Entry(String label,String value,boolean enabled,boolean selected) {
            this.label=label;
            this.value=value;
            this.enabled=enabled;
            this.selected=selected;
        }
    }

    private final Model model;
    private final AbstractTemplateList list;
    private final WidgetModel donor;
    private final WidgetModel optionDonor;
    private final SliderModel sliderStyle;
    private final Set<Row> rows=Collections.newSetFromMap(new IdentityHashMap<Row,Boolean>());
    private final List<Row> masters=new ArrayList<>();
    final DropDownModel popup;
    private final Row actions,choice,options;
    private boolean visible;
    private int revision=-1;

    NativeExpertMenu(Model model,AbstractTemplateList list,WidgetModel donor,DropDownModel nativePopup,WidgetCloneFactory clones) {
        this.model=model;
        this.list=list;
        this.donor=donor;
        sliderStyle=ClusterPixelControl.factorySlider();
        popup=(DropDownModel)NativeSettingsWidgets.copy(nativePopup,null,Collections.<WidgetModel,WidgetModel>emptyMap(),"HMIPlus_Expert_DropDown");
        AbstractTemplateList optionList=(AbstractTemplateList)popup.get_dropDownListRef();
        List<WidgetModel> optionTree=new ArrayList<>(Arrays.asList(optionList.getChildren()));
        int optionIndex=-1;
        for(int i=0;i<optionTree.size();i++)if(optionTree.get(i) instanceof ListItemModel){optionIndex=i;break;}
        if(optionIndex<0)throw new IllegalStateException("Expert choice option template unavailable");
        optionDonor=optionTree.get(optionIndex);
        options=make(OPTION);
        options.set_limitation(-1);
        optionTree.set(optionIndex,options);
        optionList.setWidgetCloneFactory(clones);
        optionList.setListItemTransfer(TileSettingsPanel.authoredTransfer(null));
        optionList.setChildren(optionTree.toArray(new WidgetModel[0]));
        for(int channel=0;channel<3;channel++)masters.add(make(channel));
        choice=make(CHOICE);
        masters.add(choice);
        actions=make(ACTION);
        actions.set_limitation(-1);
        masters.add(actions);
        for(Row row:masters)row.set_availableInVariant(false);
    }

    void addTo(List<WidgetModel> children) {
        if(list.is_orderInverted()) {
            List<Row> reversed=new ArrayList<>(masters);
            Collections.reverse(reversed);
            children.addAll(0,reversed);
        }else children.addAll(masters);
    }

    void open(String group){visible=true;model.open(group);}

    void close() {
        if(!visible)return;
        visible=false;
        model.close();
        for(Row row:masters)row.set_availableInVariant(false);
        revision=-1;
    }

    boolean back(){return model.back();}
    String title(){return model.title();}

    void sync() {
        if(!visible)return;
        if(revision!=model.revision()) {
            revision=model.revision();
            actions.setListItemControl(new LocalListItemControl(model.rowCount()));
            options.setListItemControl(new LocalListItemControl(model.choiceCount()));
            choice.set_availableInVariant(model.choiceCount()>0);
            for(Row row:masters)if(row.channel!=CHOICE)row.set_availableInVariant(row.channel<model.sliderCount());
            list.invalidateList();
            list.setValue(0);
        }
        for(Row row:new ArrayList<>(rows))row.sync(row.index);
    }

    void dispose(){for(Row row:new ArrayList<>(rows))row.dispose();}

    private Row make(int channel) {
        Row row=new Row(this,channel);
        if(channel==OPTION) {
            NativeSettingsWidgets.copy(optionDonor,row,Collections.<WidgetModel,WidgetModel>emptyMap(),"HMIPlus_Expert_Option");
            row.button=(AbstractButtonModel)NativeSettingsWidgets.find(row,"Button");
            row.text=(TextAreaModel)NativeSettingsWidgets.find(row,"Label");
        }else {
            if(channel==CHOICE) {
                WidgetModel originalPopup=((de.vw.mib.widgets.models.DropDownButtonModel)NativeSettingsWidgets.find(donor,"DropDownButton")).get_dropDownRef();
                NativeSettingsWidgets.copy(donor,row,Collections.singletonMap(originalPopup,(WidgetModel)popup),"HMIPlus_Expert_Choice");
            }else NativeSettingsWidgets.copyAction(donor,row,channel==ACTION?"HMIPlus_Expert_Action":"HMIPlus_Expert_Slider_"+channel);
            row.button=(AbstractButtonModel)NativeSettingsWidgets.find(row,"DropDownButton");
            row.text=(TextAreaModel)NativeSettingsWidgets.find(row,"TextLabel");
            row.value=(TextAreaModel)NativeSettingsWidgets.find(row,"CurrentBrightness");
            if(channel!=CHOICE) {
                WidgetModel arrow=NativeSettingsWidgets.find(row,"ArrowGlowContainer");
                if(arrow!=null)arrow.set_visible(false);
                int width=row.get_width();
                row.text.set_width(Math.max(1,width*49/100));
                row.value.set_x(width/2);
                row.value.set_width(Math.max(1,width/2-50));
            }
            if(channel>=0)row.makeSlider(sliderStyle);
        }
        row.set_targetId(-1900-channel);
        row.setListItemControl(new LocalListItemControl(1));
        rows.add(row);
        return row;
    }

    static final class Row extends ListItem {
        final NativeExpertMenu menu;
        final int channel;
        int index=-1;
        AbstractButtonModel button;
        TextAreaModel text,value;
        Slider slider;
        boolean syncing;

        Row(NativeExpertMenu menu,int channel){this.menu=menu;this.channel=channel;}

        Row copy(){return menu.make(channel);}

        @Override public void init(ViewModel view) {
            super.init(view);
            button.getController().addOutEventListener(action);
            if(slider!=null)slider.getController().addOutEventListener(slide);
        }

        @Override public void deInit(){removeListeners();super.deInit();}

        void dispose(){removeListeners();setListItemControl(null);menu.rows.remove(this);}

        boolean sync(int index) {
            this.index=index;
            Entry entry;
            if(channel==ACTION) {
                if(index<0||index>=menu.model.rowCount())return false;
                entry=menu.model.entry(index);
            }else if(channel==CHOICE) {
                if(menu.model.choiceCount()==0)return false;
                entry=menu.model.choice();
            }else if(channel==OPTION) {
                if(index<0||index>=menu.model.choiceCount())return false;
                entry=menu.model.option(index);
            }else {
                if(channel>=menu.model.sliderCount())return false;
                entry=menu.model.slider(channel);
            }
            text.set_text(entry.label);
            if(value!=null)value.set_text(entry.value);
            set_alpha(entry.enabled?255:125);
            if(channel<0) {
                button.set_interactive(entry.enabled);
                if(channel!=CHOICE)button.set_activated(entry.selected);
            }else {
                syncing=true;
                try {
                    slider.set_interactive(entry.enabled);
                    slider.set_valueMax(menu.model.sliderMax());
                    slider.set_value(menu.model.sliderValue(channel));
                }finally{syncing=false;}
            }
            return true;
        }

        private void makeSlider(SliderModel style) {
            button.set_interactive(false);
            int width=get_width(),height=get_height();
            SliderParams params=new SliderParams();
            params.x=width*43/100;
            params.y=10;
            params.width=Math.max(40,width*36/100);
            params.height=Math.max(40,height-20);
            params.layoutable=false;
            params.interactive=true;
            params.valueMin=0;
            params.valueMax=255;
            params.step=1;
            params.paddingMin=9;
            params.paddingMax=9;
            params.valueChangeInstantly=true;
            params.touchForwardingMode=2;
            List<WidgetModel> skin=new ArrayList<>();
            if(style!=null) {
                WidgetModel thumb=style.get_imageSliderRef();
                if(thumb instanceof StaticImageModel) {
                    StaticImageModel image=(StaticImageModel)NativeSettingsWidgets.copy(thumb,null,Collections.<WidgetModel,WidgetModel>emptyMap(),"HMIPlus_Expert_Thumb");
                    params.imageSliderRef=image;
                    skin.add(image);
                }
                WidgetModel track=NativeSettingsWidgets.find(style,"SliderBackground");
                if(track instanceof StaticImageModel) {
                    WidgetModel image=NativeSettingsWidgets.copy(track,null,Collections.<WidgetModel,WidgetModel>emptyMap(),"HMIPlus_Expert_Track");
                    image.set_width(params.width);
                    skin.add(0,image);
                }
                params.imagesSlider=style.get_imagesSlider();
                params.colorsSlider=style.get_colorsSlider();
                params.imagesProgress=style.get_imagesProgress();
                params.colorsProgress=style.get_colorsProgress();
                params.imageSliderValuePointX=style.get_imageSliderValuePointX();
                params.imageSliderValuePointY=style.get_imageSliderValuePointY();
            }
            slider=new Slider();
            slider.init(params,"HMIPlus_Expert_SliderControl",0);
            slider.setController(new DefaultSliderController());
            slider.setUI(style==null?new ClusterPixelControl.RailUI():new SliderUI());
            slider.setChildren(skin.toArray(new WidgetModel[0]));
            value.set_x(width*82/100);
            value.set_width(Math.max(1,width*17/100));
            List<WidgetModel> children=new ArrayList<>(Arrays.asList(getChildren()));
            children.add(slider);
            setChildren(children.toArray(new WidgetModel[0]));
        }

        private void removeListeners() {
            button.getController().removeOutEventListener(action);
            if(slider!=null)slider.getController().removeOutEventListener(slide);
        }

        private final OutEventAdapter action=new OutEventAdapter(){
            @Override public void outHMIEventFired(String event) {
                if(!menu.visible||menu.revision!=menu.model.revision()||!"released".equals(event)||!is_visible()||!button.is_interactive())return;
                if(channel==ACTION)menu.model.activate(index);
                else if(channel==OPTION)menu.model.chooseDraft(index);
            }
        };

        private final OutEventAdapter slide=new OutEventAdapter(){
            @Override public void outIntegerEventFired(String event,int value) {
                if(menu.visible&&!syncing&&slider.is_interactive()&&"valueChanged".equals(event))menu.model.draftSlider(channel,value);
            }
        };
    }
}

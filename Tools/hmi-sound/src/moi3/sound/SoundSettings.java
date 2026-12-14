package moi3.sound;

import moi3.i18n.HmiLanguage;

import de.vw.mib.animation.control.AnimatedPropertiesAccessor;
import de.vw.mib.event.*;
import de.vw.mib.viewmanager.internal.ViewHandler;
import de.vw.mib.view.internal.tree.CloneData;
import de.vw.mib.widgets.*;
import de.vw.mib.widgets.models.*;
import de.vw.mib.widgets.interfaces.*;
import de.vw.mib.widgets.event.OutEventAdapter;
import de.vw.mib.datapool.LocalListItemControl;
import de.vw.mib.widgets.list.ListItemTransfer;
import java.util.*;

/** Two authored checkbox rows inside the factory Sound setup list. */
public final class SoundSettings implements ViewHandler {
    private static final Map<WidgetCloneFactory,Boolean> factories=new WeakHashMap<WidgetCloneFactory,Boolean>();
    private static final Map<AbstractTemplateList,SoundSettings> lists=new WeakHashMap<AbstractTemplateList,SoundSettings>();
    final ViewHandler delegate;
    final Set<Row> rows=Collections.newSetFromMap(new IdentityHashMap<Row,Boolean>());
    AbstractTemplateList list;WidgetModel donor;WidgetModel[] original;boolean live;
    private SoundSettings(ViewHandler delegate){this.delegate=delegate;}
    public static ViewHandler wrap(ViewHandler handler,String pkg,String name){
        try{if((Boolean)Class.forName("moi3.performance.HmiPlusSettings").getMethod("consolidated").invoke(null))return handler;}
        catch(ReflectiveOperationException standaloneModule){}
        String base=name==null?"":name.split("@",2)[0];
        if(handler!=null&&"generated.de.vw.mib.appui.sound.internal.view".equals(pkg)&&("Ssm".equals(base)||"SOUND_SETUP_MAIN".equals(base))){
            if(!(handler instanceof WidgetCloneFactory))return handler;
            factories.put((WidgetCloneFactory)handler,Boolean.TRUE);return new SoundSettings(handler);
        }
        return handler;
    }
    public static WidgetCloneFactory cloneFactory(final WidgetCloneFactory factory){
        if(!factories.containsKey(factory))return factory;
        return new WidgetCloneFactory(){
            public WidgetCloneable createWidgetCloneable(WidgetCloneable source){return source instanceof Row?((Row)source).copy():factory.createWidgetCloneable(source);}
            public void destroyWidgetCloneable(WidgetCloneable item){if(item instanceof Row)((Row)item).dispose();else factory.destroyWidgetCloneable(item);}
        };
    }
    public static void transfers(CloneData data){data.forEachWidget(widget->{if(widget instanceof AbstractTemplateList&&lists.containsKey(widget))transfer((AbstractTemplateList)widget);});}
    static void transfer(AbstractTemplateList list){
        final ListItemTransfer previous=list.getListItemTransfer();
        list.setListItemTransfer(new ListItemTransfer(){public boolean transferData(ListItemModel item,int id,int index){if(item instanceof Row){((Row)item).sync();return index==0;}return previous==null||previous.transferData(item,id,index);}});
    }
    Row make(boolean welcome){
        Row row=new Row(this,welcome);NativeWidgets.copy(donor,row,Collections.<WidgetModel,WidgetModel>emptyMap(),welcome?"Lifecycle_Welcome":"Lifecycle_Goodbye");
        row.button=(AbstractButtonModel)NativeWidgets.find(row,"Button");row.text=(TextAreaModel)NativeWidgets.find(row,"TextLabel");
        row.setListItemControl(row.control);row.button.getController().addOutEventListener(row.listener);rows.add(row);row.sync();return row;
    }
    public String getName(){return delegate.getName();}public ViewModel getView(){return delegate.getView();}
    public void create(){delegate.create();}
    public void setup(){
        delegate.setup();
        try{
            donor=NativeWidgets.find(getView(),"Acoustik Touchscreen Feedback");
            if(!(donor instanceof ListItemModel)||!(donor.getParent() instanceof AbstractTemplateList))throw new IllegalStateException("Factory Sound checkbox template missing");
            list=(AbstractTemplateList)donor.getParent();original=list.getChildren();
            Row welcome=make(true),goodbye=make(false);
            WidgetModel[] next=Arrays.copyOf(original,original.length+2);next[original.length]=welcome;next[original.length+1]=goodbye;
            lists.put(list,this);transfer(list);list.setChildren(next);
            System.err.println("[lifecycle-sound] Native Sound settings rows installed");
        }catch(Exception failure){if(list!=null&&original!=null)list.setChildren(original);for(Row row:new ArrayList<Row>(rows))row.dispose();lists.remove(list);list=null;SoundModule.log("Sound settings unavailable: "+failure);}
    }
    public void init(boolean reset){delegate.init(reset);live=true;}
    public void activate(){delegate.activate();}public void deactivate(){delegate.deactivate();}
    public void deinit(){live=false;delegate.deinit();}
    public void teardown(){if(list!=null){list.setChildren(original);lists.remove(list);}for(Row row:new ArrayList<Row>(rows))row.dispose();delegate.teardown();}
    public void destroy(){delegate.destroy();}
    public boolean consumeEvent(HMIEvent event){return delegate.consumeEvent(event);}
    public boolean consumeEvent(TouchEvent event){return delegate.consumeEvent(event);}
    public boolean isFastAccessible(){return delegate.isFastAccessible();}
    public AnimatedPropertiesAccessor getAnimatedPropertiesAccessor(){return delegate.getAnimatedPropertiesAccessor();}
    static void tick(){for(SoundSettings screen:new ArrayList<SoundSettings>(lists.values()))if(screen.live)for(Row row:new ArrayList<Row>(screen.rows))row.sync();}
    static int rowCount(){int count=0;for(SoundSettings screen:lists.values())count+=screen.rows.size();return count;}
    private static final class Row extends ListItem {
        final SoundSettings owner;final boolean welcome;final LocalListItemControl control=new LocalListItemControl(1);
        AbstractButtonModel button;TextAreaModel text;
        Row(SoundSettings owner,boolean welcome){this.owner=owner;this.welcome=welcome;}
        Row copy(){return owner.make(welcome);}
        public void init(ViewModel view){super.init(view);setListItemControl(control);button.getController().addOutEventListener(listener);}
        public void deInit(){button.getController().removeOutEventListener(listener);super.deInit();}
        void sync(){
            text.set_text(HmiLanguage.text("lifecycle-sound",welcome?"welcome":"goodbye"));boolean available=SoundModule.available();
            set_enabled(available);button.set_enabled(available);button.set_interactive(available);text.set_enabled(available);
            if(available)button.set_activated(SoundModule.enabled(welcome));
        }
        final OutEventAdapter listener=new OutEventAdapter(){public void outHMIEventFired(String event){
            if(!"released".equals(event)||!owner.live||!is_visible()||!button.is_interactive())return;
            try{SoundModule.setEnabled(welcome,!SoundModule.enabled(welcome));for(Row row:owner.rows)row.sync();}catch(Exception failure){SoundModule.log("Preference write failed: "+failure);}
        }};
        void dispose(){if(button!=null)button.getController().removeOutEventListener(listener);setListItemControl(null);owner.rows.remove(this);}
    }
}

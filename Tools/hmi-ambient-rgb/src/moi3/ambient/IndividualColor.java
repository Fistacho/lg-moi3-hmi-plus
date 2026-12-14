package moi3.ambient;

import moi3.i18n.HmiLanguage;

import de.vw.mib.animation.control.AnimatedPropertiesAccessor;
import de.vw.mib.event.*;
import de.vw.mib.viewmanager.internal.ViewHandler;
import de.vw.mib.widgets.*;
import de.vw.mib.widgets.models.*;
import de.vw.mib.widgets.params.ContainerParams;
import de.vw.mib.widgets.ui.ContainerUI;
import de.vw.mib.widgets.event.OutEventAdapter;
import java.util.*;
import de.vw.mib.widgets.interfaces.*;
import de.vw.mib.widgets.list.ListItemTransfer;
import de.vw.mib.datapool.LocalListItemControl;
import de.vw.mib.view.internal.tree.CloneData;

/** Factory Individual editor extension. No palette sentinel or fabricated RGB list entry. */
public final class IndividualColor implements ViewHandler {
    static final Map<WidgetCloneFactory,Boolean> factories=new WeakHashMap<WidgetCloneFactory,Boolean>();
    static final Map<WidgetModel,Editor> palettes=new WeakHashMap<WidgetModel,Editor>();
    public static WidgetCloneFactory cloneFactory(final WidgetCloneFactory original){
        if(!factories.containsKey(original))return original;
        return new WidgetCloneFactory(){
            public WidgetCloneable createWidgetCloneable(WidgetCloneable source){return source instanceof CustomRow?((CustomRow)source).copy():original.createWidgetCloneable(source);}
            public void destroyWidgetCloneable(WidgetCloneable item){if(item instanceof CustomRow)((CustomRow)item).dispose();else original.destroyWidgetCloneable(item);}
        };
    }
    public static void transfers(CloneData data){
        data.forEachWidget(widget->{
            final Editor editor=palettes.get(widget);if(editor==null)return;
            wrapTransfer((AbstractTemplateList)widget);
        });
    }
    static void wrapTransfer(final AbstractTemplateList list){
            final ListItemTransfer original=list.getListItemTransfer();if(original==null)return;
            list.setListItemTransfer(new ListItemTransfer(){public boolean transferData(ListItemModel item,int id,int index){
                if(item instanceof CustomRow){((CustomRow)item).sync();return index==0;}
                return original.transferData(item,id,index);
            }});
    }
    static void refreshLanguage(){
        for(Editor editor:new ArrayList<Editor>(palettes.values()))
            if(editor.isLive())for(CustomRow row:editor.rows)row.refreshCaption();
    }
    final ViewHandler delegate;
    final List<Editor> editors=new ArrayList<Editor>();
    ZonePreview zonePreview;
    boolean live;

    IndividualColor(ViewHandler delegate){this.delegate=delegate;}
    public static ViewHandler wrap(ViewHandler handler,String pkg,String name){
        if(handler instanceof IndividualColor)return handler;
        String base=name==null?"":name.split("@",2)[0];
        if(handler!=null&&pkg.equals("generated.de.vw.mib.appui.seatcarcontrols.internal.view")&&(base.equals("Cae")||base.equals("CONTROLS_AMBIENTLIGHT_EDIT"))){
            if(handler instanceof WidgetCloneFactory)factories.put((WidgetCloneFactory)handler,Boolean.TRUE);
            return new IndividualColor(handler);
        }
        return handler;
    }
    public String getName(){return delegate.getName();}public ViewModel getView(){return delegate.getView();}
    public void create(){delegate.create();}
    public void setup(){
        delegate.setup();
        try{
            if(!(delegate instanceof WidgetCloneFactory))throw new IllegalStateException("Factory clone lifecycle unavailable");
            factories.put((WidgetCloneFactory)delegate,Boolean.TRUE);
            ViewModel view=getView();
            zonePreview=new ZonePreview((GenericCarAdjusterModel)NativeWidgets.find(view,"GenericCarAdjuster_Color"),
                (GenericCarAdjusterModel)NativeWidgets.find(view,"GenericCarAdjuster_Brightness"));
            WidgetModel button=NativeWidgets.find(NativeWidgets.find(view,"SettingsBtns_ColorBrightness"),"Button_Color"),slider=NativeWidgets.find(view,"Slider");
            Editor base=new Editor((ContainerModel)NativeWidgets.find(view,"Container_BaseColorList"),false,button,slider);
            Editor contour=new Editor((ContainerModel)NativeWidgets.find(view,"Container_ContourColorList"),true,button,slider);
            editors.add(base);editors.add(contour);
            base.attach();contour.attach();
            System.out.println("[ambient-custom] Installed native Individual RGB editors");
        }catch(RuntimeException failure){for(Editor e:editors)e.restore();editors.clear();System.err.println("[ambient-custom] Factory view retained: "+failure);failure.printStackTrace();}
    }
    public void init(boolean reset){delegate.init(reset);if(zonePreview!=null)zonePreview.bind();for(Editor e:editors)e.bind();}
    public void activate(){delegate.activate();live=true;for(Editor e:editors)e.readInitialColor();}
    public void deactivate(){live=false;for(Editor e:editors)e.close();delegate.deactivate();}
    public void deinit(){if(zonePreview!=null)zonePreview.unbind();delegate.deinit();}
    public void teardown(){if(zonePreview!=null)zonePreview.unbind();for(Editor e:editors)e.restore();editors.clear();zonePreview=null;delegate.teardown();}
    public void destroy(){delegate.destroy();}
    public boolean consumeEvent(HMIEvent event){return delegate.consumeEvent(event);}
    public boolean consumeEvent(TouchEvent event){return delegate.consumeEvent(event);}
    public boolean isFastAccessible(){return delegate.isFastAccessible();}public AnimatedPropertiesAccessor getAnimatedPropertiesAccessor(){return delegate.getAnimatedPropertiesAccessor();}
    static WidgetModel clone(WidgetModel donor,String name){return NativeWidgets.copy(donor,null,Collections.<WidgetModel,WidgetModel>emptyMap(),name);}
    static void bounds(WidgetModel w,int x,int y,int width,int height){w.set_layoutable(false);w.set_x(x);w.set_y(y);w.set_width(width);w.set_height(height);w.set_visible(true);w.set_enabled(true);}
    static TextAreaModel label(WidgetModel donor,String name,String text,int x,int y,int width){
        TextAreaModel t=(TextAreaModel)clone(first(donor,TextAreaModel.class),name);bounds(t,x,y,width,45);t.set_baselineOffset(0);t.set_alignmentVertical(1);t.set_alignmentHorizontal(0);t.set_colorForeground(de.vw.mib.graphics.Color.WHITE);t.set_text(text);return t;
    }
    static AbstractButtonModel button(WidgetModel donor,String name,String text,int x,int y,int width){
        AbstractButtonModel b=(AbstractButtonModel)clone(donor,name);bounds(b,x,y,width,70);
        WidgetModel background=first(b,StaticImageModel.class);if(background!=null)bounds(background,0,0,width,70);
        TextAreaModel t=(TextAreaModel)first(b,TextAreaModel.class);if(t==null)throw new IllegalStateException("OEM button has no text: "+donor.get_name());bounds(t,0,0,width,70);t.set_baselineOffset(0);t.set_alignmentVertical(1);t.set_colorForeground(de.vw.mib.graphics.Color.WHITE);t.set_text(text);b.set_selected(false);b.set_interactive(true);
        ButtonModel nativeButton=(ButtonModel)b;de.vw.mib.graphics.Color[] colors=nativeButton.get_textColors().clone();Arrays.fill(colors,de.vw.mib.graphics.Color.WHITE);nativeButton.set_textColors(colors);return b;
    }
    static WidgetModel first(WidgetModel w,Class<?> type){if(type.isInstance(w))return w;if(w instanceof ContainerModel)for(WidgetModel c:((ContainerModel)w).getChildren()){WidgetModel found=first(c,type);if(found!=null)return found;}return null;}
    final class Editor {
        final ContainerModel parent;
        final WidgetModel[] original,paletteOriginal;
        final boolean contour;
        final Container panel;
        final SliderModel slider;
        final AbstractTemplateList palette;
        final WidgetModel rowDonor;
        final ColorChooserModel source;
        final Set<CustomRow> rows=Collections.newSetFromMap(new IdentityHashMap<CustomRow,Boolean>());
        final CustomRow[] masters=new CustomRow[31];
        int draft=0xffffff,selectedSlot=-1;
        boolean open,updating,customEdited;
        final OutEventAdapter sliderListener=new OutEventAdapter(){public void outIntegerEventFired(String event,int position){if(event.equals("valueChanged")&&live&&open&&!updating&&visible(parent))changed(position);}};
        final de.vw.mib.widgets.event.PropertyChangedListener sourceListener=(widget,id)->sourceChanged(id);
        void sourceChanged(int id){
            if(id==ColorChooserModel.PID_COLOR_BASE_POINTS)refreshRows();
            if((id==ColorChooserModel.PID_COLOR_INDEX||id==ColorChooserModel.PID_COLOR_BASE_POINTS)&&!open&&!customEdited){int index=source.get_colorIndex();if(index>=0&&index<presetCount()){selectedSlot=index+1;selectVisual();preview(source.getHMIColorForIndex(index));}}
        };
        Editor(ContainerModel parent,boolean contour,WidgetModel textDonor,WidgetModel sliderDonor){
            if(parent==null||textDonor==null||sliderDonor==null)throw new IllegalStateException("Missing OEM templates");
            this.parent=parent;this.contour=contour;original=parent.getChildren();
            palette=(AbstractTemplateList)NativeWidgets.find(parent,contour?"WidgetList_Countour_Colors":"WidgetList_Colors");paletteOriginal=palette.getChildren();
            source=(ColorChooserModel)NativeWidgets.find(parent,"Color_Selector");
            WidgetModel swatch=NativeWidgets.find(palette,"Button_Color");
            if(!(swatch instanceof ButtonModel))throw new IllegalStateException("Missing OEM color swatch");
            rowDonor=swatch.getParent();if(!(rowDonor instanceof ListItemModel))throw new IllegalStateException("Missing palette item template");
            for(int slot=0;slot<masters.length;slot++)masters[slot]=makeRow(textDonor,slot);
            ContainerParams p=new ContainerParams();p.x=0;p.y=220;p.width=palette.get_width();p.height=90;p.layoutable=false;
            panel=new Container();panel.init(p,"CustomColorSpectrum",0);panel.setUI(new ContainerUI());
            slider=(SliderModel)IndividualColor.clone(sliderDonor,"CustomSpectrumSlider");
            bounds(slider,85,45,p.width-170,4);slider.set_valueMin(0);slider.set_valueMax(Spectrum.MAX);slider.set_step(1);
            slider.set_touchInsets(new de.vw.mib.graphics.Insets(-25,-15,-25,-15));
            slider.set_valueChangeOnlyOnRelease(true);slider.set_valueChangeInstantly(false);slider.setUI(new RainbowUI());
            WidgetModel track=NativeWidgets.find(slider,"Background");if(track!=null)track.set_visible(false);
            if(slider.get_imageProgressRef()!=null)slider.get_imageProgressRef().set_visible(false);
            AbstractImageModel thumb=slider.get_imageSliderRef();if(thumb!=null){thumb.set_width(60);thumb.set_height(60);thumb.set_y(-28);thumb.set_visible(true);}
            slider.set_imageSliderValuePointX(30);slider.set_imageSliderValuePointY(30);
            panel.setChildren(new WidgetModel[]{slider});panel.set_visible(false);refreshRows();
        }
        boolean isLive(){return live;}
        int presetCount(){return NativeColorEvent.count(source);}
        CustomRow makeRow(WidgetModel textDonor,int slot){
            CustomRow item=new CustomRow(this,textDonor,slot);NativeWidgets.copy(rowDonor,item,Collections.<WidgetModel,WidgetModel>emptyMap(),slot==0?"CustomColorRow":"OEMColorRow"+slot);
            item.button=(ButtonModel)NativeWidgets.find(item,"Button_Color");item.button.set_interactive(true);item.button.set_visible(true);
            item.button.setUI(new SwatchUI());
            for(WidgetModel child:item.button.getChildren())child.set_visible(true);
            if(slot==0){
                TextAreaModel caption=label(textDonor,"CustomColorCaption",HmiLanguage.text("ambient-rgb","custom"),0,0,item.button.get_width());item.caption=caption;bounds(caption,0,0,item.button.get_width(),item.button.get_height());caption.set_alignmentHorizontal(1);caption.set_font(new de.vw.mib.graphics.font.FontAttribs("SeatBcn-Web-Regular.ttf",22,0));
                WidgetModel[] children=item.button.getChildren(),next=Arrays.copyOf(children,children.length+1);next[children.length]=caption;item.button.setChildren(next);item.button.set_textAreaRefs(new TextAreaModel[]{caption});
            }
            item.set_selectedButtonRefs(new AbstractButtonModel[]{item.button});item.setListItemControl(item.control);rows.add(item);return item;
        }
        void bind(){
            if(!(palette.getController() instanceof PaletteController)){palette.getController().deInit();palette.setController(new PaletteController());palette.getController().init();}
            palette.set_interactive(true);palette.set_touchInsets(new de.vw.mib.graphics.Insets(-15,0,-15,0));
            palette.set_followMode(false);palette.set_listControlEnabled(false);
            slider.getController().addOutEventListener(sliderListener);source.addPropertyChangedListener(sourceListener);refreshRows();
        }
        void attach(){
            WidgetModel[] next=Arrays.copyOf(original,original.length+1);next[original.length]=panel;parent.setChildren(next);
            palettes.put(palette,this);wrapTransfer(palette);palette.setChildren(masters);
            palette.setController(new PaletteController());palette.set_followMode(false);palette.set_scrollTypeTouch(TemplateListModel.SCROLLTYPETOUCH_STEPLESS);palette.set_listControlEnabled(false);
            System.out.println("[ambient-custom] Scrolling palette capacity=31; Custom first");
        }
        void readInitialColor(){
            int current=-1;try{current=ColorRequests.read(ColorRequests.api(),contour);}catch(RuntimeException unavailable){}
            if(current>=0&&!customEdited){
                draft=current;
                int index=source.get_colorIndex();
                // The factory index can still point at an OEM swatch after a direct RGB request.
                // Only treat it as selected when its actual color matches the active RGB value.
                customEdited=index<0||index>=presetCount()||
                    (source.getHMIColorForIndex(index)&0xffffff)!=current;
            }
            if(customEdited)selectedSlot=0;
            else {int index=source.get_colorIndex();selectedSlot=index>=0&&index<presetCount()?index+1:-1;}
            refreshRows();selectVisual();if(selectedSlot==0)show();
        }
        // Native selectedIndex also drives rotary focus and viewport snapping. Keep
        // the active color separate so scrolling never pulls back to that swatch.
        void selectVisual(){for(CustomRow item:rows)item.delegateSelected(item.slot==selectedSlot);}
        void show(){
            selectedSlot=0;customEdited=true;open=true;updating=true;slider.set_value(Spectrum.position(draft));updating=false;
            panel.set_visible(true);selectVisual();refreshRows();preview(draft);System.out.println("[ambient-custom] Open "+(contour?"contour":"ambient")+" spectrum editor; selected slot=0");
        }
        void choosePreset(int slot){
            if(slot<1||slot>presetCount())return;
            close();customEdited=false;selectedSlot=slot;selectVisual();refreshRows();preview(source.getHMIColorForIndex(slot-1));
            int rgb=NativeColorEvent.sendPreset(source,slot);
            System.out.println("[ambient-custom] OEM slot="+slot+" backend index="+(slot-1)+" rgb="+Integer.toHexString(rgb)+"; spectrum hidden");
        }
        void changed(int position){
            if(position<0||position>Spectrum.MAX)return;draft=Spectrum.color(position);customEdited=true;refreshRows();selectVisual();preview(draft);
            System.out.println("[ambient-custom] Slider released spectrum="+position+" rgb="+Integer.toHexString(draft));
            try{ColorRequests.send(ColorRequests.api(),contour,draft);}catch(RuntimeException unavailable){System.out.println("[ambient-custom] Color unavailable; preview only");}
        }
        void preview(int rgb){if(zonePreview!=null)zonePreview.choose(contour,rgb&0xffffff);}
        void refreshRows(){
            for(CustomRow item:new ArrayList<CustomRow>(rows))item.sync();
            if(slider!=null){de.vw.mib.graphics.Color[] colors=new de.vw.mib.graphics.Color[18];Arrays.fill(colors,new de.vw.mib.graphics.Color(0xff000000|draft));slider.set_colorsSlider(colors);}
        }
        void close(){open=false;panel.set_visible(false);}
        void restore(){close();source.removePropertyChangedListener(sourceListener);palettes.remove(palette);parent.setChildren(original);palette.setChildren(paletteOriginal);for(CustomRow item:new ArrayList<CustomRow>(rows))item.dispose();}
    }
    static final class CustomRow extends ListItem {
        final Editor editor;final WidgetModel textDonor;final int slot;final LocalListItemControl control=new LocalListItemControl(1);
        ButtonModel button;TextAreaModel caption;int lastRGB=-1;
        CustomRow(Editor editor,WidgetModel textDonor,int slot){this.editor=editor;this.textDonor=textDonor;this.slot=slot;}
        CustomRow copy(){return editor.makeRow(textDonor,slot);}
        void refreshCaption(){if(caption!=null)caption.set_text(HmiLanguage.text("ambient-rgb","custom"));}
        void sync(){
            refreshCaption();
            boolean exists=slot==0||slot<=editor.presetCount();set_visible(exists);set_enabled(true);set_availableInVariant(exists);if(!exists)return;
            int rgb=slot==0?editor.draft:editor.source.getHMIColorForIndex(slot-1);
            if(rgb==lastRGB){delegateSelected(slot==editor.selectedSlot);return;}lastRGB=rgb;
            de.vw.mib.graphics.Color[] fill=new de.vw.mib.graphics.Color[18];Arrays.fill(fill,new de.vw.mib.graphics.Color(0xff000000|rgb));
            // IconColor is the swatch face. Background_Color retains the OEM selection outline.
            button.set_colorsForeground(fill);if(button.get_imageForegroundRef()!=null)button.get_imageForegroundRef().set_color(fill[0]);
            int light=299*((rgb>>16)&255)+587*((rgb>>8)&255)+114*(rgb&255);
            de.vw.mib.graphics.Color[] text=new de.vw.mib.graphics.Color[18];Arrays.fill(text,light>150000?de.vw.mib.graphics.Color.BLACK:de.vw.mib.graphics.Color.WHITE);button.set_textColors(text);delegateSelected(slot==editor.selectedSlot);
        }
        public void delegateSelected(boolean selected){if(button!=null)button.set_selected(slot==editor.selectedSlot);}
        final OutEventAdapter listener=new OutEventAdapter(){public void outHMIEventFired(String event){if(event.equals("released")&&editor.isLive()&&is_visible()&&button.is_interactive()){if(slot==0)editor.show();else editor.choosePreset(slot);}}};
        public void init(ViewModel view){super.init(view);setListItemControl(control);button.getController().addOutEventListener(listener);sync();}
        public void deInit(){button.getController().removeOutEventListener(listener);super.deInit();}
        void dispose(){button.getController().removeOutEventListener(listener);setListItemControl(null);editor.rows.remove(this);}
    }    static boolean visible(WidgetModel w){for(;w!=null;w=w.getParent())if(!w.is_visible()||!w.is_enabled())return false;return true;}
    static final class SwatchUI extends de.vw.mib.widgets.ui.AbstractButtonUI {
        de.vw.mib.graphics.drawable.shape.PolyLineDrawable outline;
        public void deInit(){if(outline!=null){outline.dispose();outline=null;}super.deInit();}
        public void paint(de.vw.mib.graphics.Graphics3D g,ViewModel view,WidgetModel w,de.vw.mib.graphics.Rectangle clip,de.vw.mib.graphics.Rectangle bounds,boolean debug,float alpha,int effect){
            super.paint(g,view,w,clip,bounds,debug,alpha,effect);
            if(!((ButtonModel)w).is_selected())return;
            try{
                if(outline==null){
                    outline=g.getDrawableManager().createPolyLineDrawable();
                    de.vw.mib.graphics.math.geometry.Point2f[] points=new de.vw.mib.graphics.math.geometry.Point2f[20];
                    float[] cx={w.get_width()-16,w.get_width()-16,16,16},cy={8,w.get_height()-8,w.get_height()-8,8};
                    for(int corner=0;corner<4;corner++)for(int i=0;i<5;i++){double angle=Math.toRadians(-90+corner*90+i*22.5);points[corner*5+i]=new de.vw.mib.graphics.math.geometry.Point2f(cx[corner]+8*(float)Math.cos(angle),cy[corner]+8*(float)Math.sin(angle));}
                    outline.setCoordinates2D(points);outline.setClosed(true);outline.setStrokeWidth(2f);outline.setColor(new de.vw.mib.graphics.Color4f(1f,.4f,0f));
                }
                outline.setAlpha(alpha);outline.draw();
            }catch(de.vw.mib.graphics.drawable.DrawableException failure){logDrawableError(failure);}
        }
    }
    static final class PaletteController extends de.vw.mib.widgets.controller.DefaultWidgetListController {
        int downX,downY,startValue;boolean down,dragged,suppressClick;
        public boolean consumeTouchEvent(TouchEvent event){
            AbstractTemplateList list=(AbstractTemplateList)getWidget();int type=event.getType();
            if(type==TouchEvent.PRESS){down=true;dragged=false;suppressClick=false;downX=event.getX();downY=event.getY();startValue=list.getValue();super.consumeTouchEvent(event);return true;}
            if((type==TouchEvent.DRAG||type==TouchEvent.FLICK)&&!down){down=true;downX=event.getX();downY=event.getY();startValue=list.getValue();}
            if(down&&(type==TouchEvent.DRAG||type==TouchEvent.FLICK)&&Math.abs(event.getX()-downX)>20&&Math.abs(event.getY()-downY)<60){
                if(!dragged){abortTouchActions();list.stopInternalAnimations();dragged=true;}
                list.setValue(Math.max(list.getMinimum(),Math.min(list.getMaximum(),startValue+downX-event.getX())));return true;
            }
            if(dragged&&(type==TouchEvent.RELEASE||type==TouchEvent.CLICK||type==TouchEvent.CANCEL)){
                System.out.println("[ambient-custom] Palette scroll value="+list.getValue()+" range="+list.getMaximum()+" vertical="+list.isVertical());setTouchActive(false);setTouchedWidget(null);down=dragged=false;suppressClick=true;return true;
            }
            if(type==TouchEvent.CLICK&&suppressClick){suppressClick=false;return true;}
            if(type==TouchEvent.RELEASE||type==TouchEvent.CLICK||type==TouchEvent.CANCEL)down=false;
            return super.consumeTouchEvent(event);
        }
        public void revalidateSelectedIndex(){}
        protected boolean forwardHMIEventToListImplementation(HMIEvent event,String name){return "release".equals(name)?false:super.forwardHMIEventToListImplementation(event,name);}
    }
    static final class RainbowUI extends de.vw.mib.widgets.ui.AbstractSliderUI {
        de.vw.mib.graphics.drawable.shape.RectangleGradientDrawable[] strips;
        public void deInit(){if(strips!=null){for(de.vw.mib.graphics.drawable.shape.RectangleGradientDrawable strip:strips)if(strip!=null)strip.dispose();strips=null;}super.deInit();}
        public void paint(de.vw.mib.graphics.Graphics3D g,ViewModel view,WidgetModel w,de.vw.mib.graphics.Rectangle clip,de.vw.mib.graphics.Rectangle bounds,boolean debug,float alpha,int effect){
            try{
                if(strips==null){
                    strips=new de.vw.mib.graphics.drawable.shape.RectangleGradientDrawable[7];
                    for(int i=0;i<7;i++){
                        strips[i]=g.getDrawableManager().createRectangleGradientDrawable();
                        de.vw.mib.graphics.Color4f[] colors=new de.vw.mib.graphics.Color4f[2];
                        for(int j=0;j<2;j++){int c=Spectrum.STOPS[i+j];colors[j]=new de.vw.mib.graphics.Color4f(((c>>16)&255)/255f,((c>>8)&255)/255f,(c&255)/255f);}
                        strips[i].setGradient(new de.vw.mib.graphics.Gradient(1,0,0,0f,new float[]{0f,1f},new float[]{.5f}));strips[i].setGradientColors(colors);strips[i].setColor(de.vw.mib.graphics.Color4f.WHITE);
                    }
                }
                for(int i=0;i<7;i++){int left=i*w.get_width()/7,right=(i+1)*w.get_width()/7;strips[i].set(left,0,right-left,4);strips[i].setAlpha(alpha);strips[i].draw();}
            }catch(de.vw.mib.graphics.drawable.DrawableException e){logDrawableError(e);}
            super.paint(g,view,w,clip,bounds,debug,alpha,effect);
        }
    }
}


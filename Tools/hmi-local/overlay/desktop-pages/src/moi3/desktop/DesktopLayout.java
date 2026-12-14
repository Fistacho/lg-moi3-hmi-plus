package moi3.desktop;

import de.vw.mib.widgets.*;
import de.vw.mib.widgets.models.*;
import de.vw.mib.widgets.params.*;
import de.vw.mib.widgets.ui.*;
import de.vw.mib.widgets.interfaces.*;
import de.vw.mib.widgets.list.ListItemTransfer;
import de.vw.mib.widgets.controller.*;
import de.vw.mib.event.*;
import java.lang.reflect.*;
import java.lang.ref.WeakReference;
import java.util.*;

/** One authored native page with three independent screen areas. */
final class DesktopLayout {
    private static final Map<WidgetList,WeakReference<State>> installed=new WeakHashMap<WidgetList,WeakReference<State>>();
    private static final int THIRD_PAGE = 2;
    private static volatile long editorDeadline;
    private static volatile boolean editorSeen;
    private static volatile long returnDeadline;

    static void expectThirdPageReturn() {
        editorSeen = false;
        returnDeadline = 0;
        editorDeadline = System.nanoTime() / 1000000 + 10000;
    }

    static void editor(boolean open) {
        long now = System.nanoTime() / 1000000;
        if (open && editorDeadline > now) {
            editorSeen = true;
            editorDeadline = 0;
        } else if (!open && editorSeen) {
            editorSeen = false;
            returnDeadline = now + 1000;
        }
    }

    private static void restorePage(WidgetList list) {
        if (returnDeadline <= System.nanoTime() / 1000000 ||
                !list.getView().is_activated() || !list.isPaging() ||
                list.get_itemCount() != THIRD_PAGE + 1) return;
        // Use the same item page, spacing and padding as the native pager's snap.
        int thirdX = Math.min(list.getMaximum(),
                list.getItemPage(THIRD_PAGE) * (list.get_width() + list.get_spacingPage()) - list.get_padding().left);
        if (thirdX <= list.getItemX(THIRD_PAGE - 1) ||
                list.getViewport().x == thirdX && !list.isSnapAnimationRunning()) return;

        // The factory picker can only return to pages 1–2. Correct its reset once,
        // using the layout's third-page position, then let the pager handle swipes.
        returnDeadline = 0;
        list.stopSnapAnimation();
        list.setViewportX(thirdX);
        list.performLayout();
        System.err.println("[TILE EXTENDER] Returned to desktop page 3 (x=" + thirdX + ") after the tile editor");
    }
    static String status(){StringBuilder out=new StringBuilder();for(WeakReference<State> ref:installed.values()){State s=ref.get();if(s==null)continue;
        out.append("pages=").append(s.list.get_itemCount()).append(" selected=").append(s.list.get_pageIndex()).append('\n');
        out.append("viewportX=").append(s.list.getViewport().x).append('\n');
        for(int slot=5;slot<9;slot++){WidgetModel area=find(s.list,"ScreenAreaTile"+slot);out.append("slot=").append(slot).append(" area=").append(area!=null);
            if(area instanceof ContainerModel){out.append(" views=");for(WidgetModel view:((ContainerModel)area).getChildren())out.append(view.get_name()).append(',');}
            if(area!=null)out.append(" width=").append(area.get_width());WidgetModel tile=find(s.list,"Tile"+slot);if(tile!=null)out.append(" tileWidth=").append(tile.get_width());out.append('\n');}
    }return out.toString();}
    static boolean visit(WidgetModel widget)throws Exception{
        boolean found=false;
        if(widget instanceof WidgetList&&"WidgetList_Tiles".equals(widget.get_name())){
            WidgetList list=(WidgetList)widget;
            boolean hasThird=false;for(WidgetModel child:list.getChildren())if(child instanceof ThirdPage)hasThird=true;
            if(!hasThird&&list.getView()!=null&&list.get_itemCount()==2){
                WidgetModel source=null;for(WidgetModel child:list.getChildren())if("Page1".equals(child.get_name()))source=child;
                if(source instanceof ContainerModel){State state=new State(list,(ContainerModel)source);state.install();installed.put(list,new WeakReference<State>(state));
                }
            }
            WeakReference<State> reference=installed.get(list);
            State state=reference==null?null:reference.get();
            if(state!=null){state.hooks();state.extendMiddleHost();found=true;restorePage(list);state.updatePageAnimation();}
        }
        if(widget instanceof ContainerModel)for(WidgetModel child:((ContainerModel)widget).getChildren())found|=visit(child);
        return found;
    }
    private static WidgetModel find(WidgetModel root,String name){if(name.equals(root.get_name()))return root;if(root instanceof ContainerModel)for(WidgetModel child:((ContainerModel)root).getChildren()){WidgetModel result=find(child,name);if(result!=null)return result;}return null;}
    private static void handler(WidgetList list,String name,WidgetModel[] children)throws Exception{Method m=AbstractTemplateList.class.getDeclaredMethod(name,WidgetModel[].class);m.setAccessible(true);m.invoke(list,new Object[]{children});}
    private static final class State {
        final WidgetList list;final ContainerModel source;final WidgetCloneFactory factory;
        final TileHostBounds hostBounds;
        final SequencedImageModel pageAnimation;
        Boolean thirdPageVisible;
        WidgetCloneFactory supplier;ListItemTransfer transfer;
        State(WidgetList list,ContainerModel source){this.list=list;this.source=source;
            hostBounds=new TileHostBounds(find(source,"Tile3"),find(source,"Tile5"),find(source,"ScreenAreaTile5"));
            WidgetModel donor=find(source,"PageAnimation");
            pageAnimation=donor instanceof SequencedImageModel?(SequencedImageModel)donor:null;
            factory=new WidgetCloneFactory(){
            public WidgetCloneable createWidgetCloneable(WidgetCloneable original){return original instanceof ThirdPage?make():supplier.createWidgetCloneable(original);}
            public void destroyWidgetCloneable(WidgetCloneable original){if(!(original instanceof ThirdPage))supplier.destroyWidgetCloneable(original);}
        };}
        void hooks(){
            if(list.getWidgetCloneFactory()!=factory){supplier=list.getWidgetCloneFactory();list.setWidgetCloneFactory(factory);}
            if(list.getListItemTransfer()!=transfer){final ListItemTransfer original=list.getListItemTransfer();transfer=new ListItemTransfer(){public boolean transferData(ListItemModel target,int template,int index){return target instanceof ThirdPage||original!=null&&original.transferData(target,template,index);}};list.setListItemTransfer(transfer);}
        }
        void extendMiddleHost(){
            // Tile 6 now uses middle-B artwork. ScreenAreaUI clips to the host width,
            // so the old 565px terminal viewport would cut off its 606px silhouette.
            hostBounds.extendMiddle(find(source,"Tile5"),find(source,"ScreenAreaTile5"));
            WidgetModel visible=list.getItem(1);
            if(visible!=null&&visible!=source)hostBounds.extendMiddle(find(visible,"Tile5"),find(visible,"ScreenAreaTile5"));
        }
        ThirdPage make(){
            ThirdPage page=new ThirdPage(this);ListItemParams params=new ListItemParams();params.width=source.get_width();params.height=source.get_height();params.layoutable=false;
            page.init(params,"Page2",0);page.setUI(new ListItemUI());page.setController(new DefaultListItemController());List<WidgetModel> children=new ArrayList<WidgetModel>();
            for(int column=0;column<3;column++){
                final int slot=6+column;WidgetModel template=find(source,"Tile"+(3+column));WidgetModel area=find(source,"ScreenAreaTile"+(3+column));
                if(template==null||area==null)throw new IllegalStateException("Factory page geometry missing");
                ContainerParams cp=new ContainerParams();cp.x=template.get_x();cp.y=template.get_y();cp.width=column==2?hostBounds.rightTileWidth:template.get_width();cp.height=template.get_height();cp.layoutable=false;
                Container tile=new Container();tile.init(cp,"Tile"+slot,0);tile.setUI(new ContainerUI());
                ScreenAreaParams sp=new ScreenAreaParams();sp.x=area.get_x();sp.y=area.get_y();sp.width=column==2?hostBounds.rightAreaWidth:area.get_width();sp.height=area.get_height();sp.layoutable=false;
                ScreenAreaModel nativeArea=(ScreenAreaModel)area;sp.scalemode=nativeArea.get_scalemode();sp.viewAlignment=nativeArea.get_viewAlignment();sp.viewTransitionMode=nativeArea.get_viewTransitionMode();
                sp.viewTypesAlignment=nativeArea.get_viewTypesAlignment();sp.viewTypesAnimatable=nativeArea.get_viewTypesAnimatable();sp.viewTypesBlurActive=nativeArea.get_viewTypesBlurActive();sp.viewTypesBlurAllowed=nativeArea.get_viewTypesBlurAllowed();
                ScreenArea screen=new ScreenArea();screen.init(sp,"ScreenAreaTile"+slot,0);screen.setUI(new ScreenAreaUI());screen.setController(new DefaultScreenAreaController());
                if(column==0&&pageAnimation!=null){
                    page.animation=makePageAnimation();
                    // Keep the factory sibling order so the hosted view paints before the sweep.
                    tile.setChildren(new WidgetModel[]{screen,page.animation});
                }else tile.setChildren(new WidgetModel[]{screen});
                tile.setController(new AbstractWidgetController(){
                    private final EditHold hold=new EditHold();private final TileGesture gesture=new TileGesture();
                    // The car does not stream HOLD (17) with real coordinates the way the simulator does (the root delegator only broadcasts a (0,0) HOLD), so a press also arms a native HMI timer like the factory tiles do.
                    private de.vw.mib.timer.Timer holdTimer;private int pressX,pressY;
                    private void disarm(){if(holdTimer!=null){try{holdTimer.stop();}catch(RuntimeException ignored){}holdTimer=null;}}
                    private void arm(){disarm();try{holdTimer=de.vw.mib.widgets.internal.ServiceManager.timerManager.createTimer("TileExtender.holdTimer"+slot,1000L,false,new Runnable(){public void run(){holdTimer=null;hold.reset();open();}},de.vw.mib.widgets.internal.ServiceManager.eventDispatcher);holdTimer.start();}catch(RuntimeException failure){holdTimer=null;System.err.println("[TILE EXTENDER] Hold timer unavailable: "+failure);}}
                    // Factory tiles never call startEditMode while the NHTSA blocking flag (421, model isNHTSASpeedLimitExceeded) is set: the view's state machine opens PO_SEAT-HOMESCREEN_MAIN_SPEED_TOO_HIGH instead. Slots 6-8 have no state machine event of their own, so while blocked replay the long-press event of factory tile 3 (2100000107), which only the blocked branch consumes, and never dispatch the editor.
                    private void open(){if(!TileExtender.blocked()){TileExtender.edit(slot);return;}System.err.println("[TILE EXTENDER] Editor blocked while driving, showing warning for slot="+slot);setOutEventMapping("longPressed",2100000107);fireHMIEvent("longPressed");}
                    public void deActivate(){disarm();hold.reset();gesture.reset();super.deActivate();}
                    public boolean consumeHMIEvent(HMIEvent event,String name){return false;}
                    public boolean consumeTouchEvent(TouchEvent event){
                        int x=event.getX(),y=event.getY(),type=event.getType();
                        boolean inside=x>=tile.getAbsX()&&x<tile.getAbsX()+tile.get_width()&&y>=tile.getAbsY()&&y<tile.getAbsY()+tile.get_height();
                        int route=gesture.route(type,x,y,inside);
                        if(route==TileGesture.IGNORE||type==TouchEvent.HOLD&&!inside)return false;
                        if(type==TouchEvent.PRESS){
                            returnDeadline = 0;
                            pressX=x;pressY=y;arm();
                        }
                        else if(type!=TouchEvent.HOLD){long mx=(long)x-pressX,my=(long)y-pressY;if(type==TouchEvent.RELEASE||type==TouchEvent.CLICK||type==TouchEvent.CANCEL||type==TouchEvent.PRESS2||mx*mx+my*my>=144)disarm();}
                        if(hold.update(type,x,y,System.nanoTime()/1000000)){disarm();open();return true;}
                        // The hosted FlowList mutates TouchEvent coordinates. Never leak them to the desktop.
                        boolean consumed=false;
                        if(route==TileGesture.TILE||type==TouchEvent.CANCEL)try{consumed=screen.consumeTouchEvent(event);}finally{event.setCoordinates(x,y);}
                        // HOLD is broadcast by the native delegator. Claim it only when editing actually fires.
                        return type==TouchEvent.HOLD?consumed:route==TileGesture.TILE;
                    }});

                children.add(tile);
            }
            page.setChildren(children.toArray(new WidgetModel[children.size()]));return page;
        }
        private SequencedImage makePageAnimation(){
            SequencedImageParams params=new SequencedImageParams();
            params.x=pageAnimation.get_x();
            params.y=pageAnimation.get_y();
            params.width=pageAnimation.get_width();
            params.height=pageAnimation.get_height();
            params.layoutable=pageAnimation.is_layoutable();
            params.visible=false;
            params.easings=pageAnimation.get_easings();
            params.sequenceImages=pageAnimation.get_sequenceImages();
            params.repeat=pageAnimation.is_repeat();
            params.state=0;
            params.stateMode=pageAnimation.get_stateMode();
            SequencedImage animation=new SequencedImage();
            animation.init(params,"PageAnimation",0);
            animation.setUI(new SequencedImageUI());
            return animation;
        }
        void updatePageAnimation(){
            if(pageAnimation==null||!list.getView().is_activated()){
                thirdPageVisible=null;
                return;
            }
            // The factory page index only describes the first two pages.
            int boundary=(list.getItemX(1)+list.getItemX(2))/2;
            boolean third=list.getViewport().x>boundary;
            boolean crossed=thirdPageVisible!=null&&third!=thirdPageVisible;
            thirdPageVisible=third;
            if(!crossed)return;
            ListItemModel item=list.getItem(2);
            if(item instanceof ThirdPage){
                SequencedImage animation=((ThirdPage)item).animation;
                animation.set_visible(false);
                animation.set_visible(true);
            }
        }
        void install()throws Exception{
            ThirdPage page=make();page.master=true;hooks();WidgetModel[] old=list.getChildren(),children=Arrays.copyOf(old,old.length+1);children[old.length]=page;
            handler(list,"removeListItemChangedHandler",old);list.setChildren(children);page.init(list.getView());page.activate();handler(list,"registerListItemChangedHandler",children);
            list.validateListImmediately(6);list.performLayout();System.err.println("[TILE EXTENDER] Desktop now has "+list.get_itemCount()+" native pages");
        }
    }
    private static final class ThirdPage extends ListItem {
        final State owner;boolean master;SequencedImage animation;
        ThirdPage(State owner){this.owner=owner;}
        public void init(ViewModel view){if(master)owner.hooks();super.init(view);}
    }
}

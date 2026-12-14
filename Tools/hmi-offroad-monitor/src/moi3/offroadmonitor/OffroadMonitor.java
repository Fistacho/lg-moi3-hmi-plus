package moi3.offroadmonitor;

import moi3.i18n.HmiLanguage;
import moi3.datamonitor.*;
import de.vw.mib.app.framework.AppDefinition;
import de.vw.mib.app.internal.AppSystemServices;
import de.vw.mib.sm.internal.StatemachineServices;
import de.vw.mib.hmi.internal.CommonHmiServices;
import de.vw.mib.widgets.Container;
import java.util.*;
/** Independently installed native CarDesktop hosted screen. */
public final class OffroadMonitor {
 static String text(String key){return HmiLanguage.text("offroadmonitor",key);}
 private static final String APP="Moi3OffroadMonitor";
 private static final MonitorState state=new MonitorState();
 private static boolean shown,renderedCurrent;private static String[] demandCurrent=new String[0];
 public static Map<String,String> snapshot(){Map<String,String> out=new LinkedHashMap<String,String>();out.put("shown",Boolean.toString(shown));out.put("rendered",Boolean.toString(renderedCurrent));out.put("menu.active",Boolean.toString(DataMonitor.hostedEntryActive(4)));out.put("background.bitmap","module:2139");out.put("menu.registration",DataMonitor.hostedEntryStage(4));
  for(int c=0;c<3;c++){out.put("selected."+c,Integer.toString(state.selected(c)));out.put("label."+c,MonitorState.NAMES[state.selected(c)]);}out.put("demand",Arrays.toString(demandCurrent));NativeCarScreenGate gate=CarScreens.gate(APP);if(gate!=null)out.putAll(gate.lifecycleSnapshot());return Collections.unmodifiableMap(out);
 }
 private static final Runnable fastRefresh=new Runnable(){public void run(){NativeCarScreenGate g=CarScreens.gate(APP);if(g!=null&&shown)g.refresh();}};
 public static void tick()throws Exception{
  HmiLanguage.tick();
  DataMonitor.configureHostedEntry(4,text("menu"),1406,APP);
  NativeCarScreenGate gate=CarScreens.gate(APP);shown=gate!=null&&gate.visible();
  if(shown)gate.refresh();
  FastTick.want(shown,fastRefresh);
  boolean eligible=shown&&!DataMonitor.screenOpen();
  if(eligible&&!DataMonitor.externalSelected(APP))DataMonitor.selectExternalScreen(APP);
  renderedCurrent=eligible&&gate.rendered();demandCurrent=renderedCurrent?gate.demand():new String[0];
  if(!shown)DataMonitor.dismissExternalScreen(APP);
  DataMonitor.externalScreen(APP,renderedCurrent,demandCurrent);
 }
 public static final class Gate extends NativeCarScreenGate {
  private OffroadScreen screen;
  public Gate(AppDefinition app,AppSystemServices system,StatemachineServices sm,CommonHmiServices common){super(app,system,sm,common,"MOI3_OFFROAD_MONITOR_MAIN");}
  protected Container createScreen(int width,int height){try{DialImages.install();}catch(java.io.IOException e){throw new IllegalStateException(e);}screen=new OffroadScreen(width,height,state,()->CarScreens.drivingData(),()->DataMonitor.openMonitor());return screen;}
  public void refresh(){if(screen!=null)screen.update(TileFeed.snapshot());}
  public boolean rendered(){return visible()&&screen!=null&&screen.rendered();}
  public String[] demand(){return screen==null?new String[0]:screen.demand();}
 }
}

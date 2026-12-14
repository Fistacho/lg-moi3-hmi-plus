package moi3.expert.screens;

import de.vw.mib.cio.*;
import de.vw.mib.cio.app.framework.ShowContentCio;
import java.lang.reflect.Method;
import java.util.*;
import moi3.expert.Control;
import moi3.expert.ExpertScreens;

/** Runtime browser for every registered screen-navigation CIO, including hidden intents. */
public final class ScreenControls {
    private ScreenControls(){}
    public static List<Control> controls(){
        try{
            CioDictionary dictionary=(CioDictionary)ExpertScreens.service(CioDictionary.class.getName());
            CioDispatcher dispatcher=(CioDispatcher)ExpertScreens.service(CioDispatcher.class.getName());
            if(dictionary==null||dispatcher==null)return Collections.emptyList();
            Method all=dictionary.getClass().getDeclaredMethod("getAllCioIntents");all.setAccessible(true);
            return collect((Collection<?>)all.invoke(dictionary),dispatcher);
        }catch(Exception failure){System.err.println("[EXPERT SCREENS] "+failure);return Collections.emptyList();}
    }
    static List<Control> collect(Collection<?> registered,CioDispatcher dispatcher){
        List<Entry> rows=new ArrayList<Entry>();Set<Long> seen=new HashSet<Long>();
        for(Object value:registered)if(value instanceof CioIntent){CioIntent intent=(CioIntent)value;if(navigable(intent)&&seen.add(intent.getCioIntentId()))rows.add(new Entry(intent,dispatcher));}
        Collections.sort(rows,(a,b)->a.label.compareToIgnoreCase(b.label));return new ArrayList<Control>(rows);
    }
    static boolean navigable(CioIntent intent){return intent instanceof ShowContentCio||String.valueOf(intent.getCioIntentClass()).startsWith("Show");}
    static String label(CioIntent intent){String name=intent.getCioIntentName(),usage=intent.getUsage();if(name==null||name.isEmpty())name=String.valueOf(intent.getCioIntentClass());return name+(usage==null||usage.isEmpty()?"":" | "+usage);}
    private static final class Entry implements Control{
        final CioIntent intent;final CioDispatcher dispatcher;final String label;
        Entry(CioIntent intent,CioDispatcher dispatcher){this.intent=intent;this.dispatcher=dispatcher;this.label=ScreenControls.label(intent);}
        public String id(){return "screens."+intent.getCioIntentId();}public String label(){return label;}public String[] options(){return new String[]{"Open screen"};}public int selected(){return intent.isActive()?0:-1;}
        /** Hidden supplier intents remain dispatchable from this explicit expert browser. */
        public boolean available(){return true;}
        public String status(){return (intent.isAvailable()?"Supplier available":"Normally hidden/unavailable")+" | "+intent.getCioIntentClass()+(intent.isActive()?" | active":"");}
        public void select(int index){if(index!=0)throw new IllegalArgumentException("Open screen");dispatcher.dispatch(intent,null);}
    }
}

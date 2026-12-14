package moi3.performance;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.homescreen2.seat.*;
import de.vw.mib.cio.*;
import de.vw.mib.cio.framework.CioIdService;
import java.util.*;

/** One-way identity migration only: no legacy picker, app adapter or renderer is registered. */
final class NativeTileMigration {
    static boolean paused;static int converted;private static boolean writing;
    private NativeTileMigration(){}
    static long legacyId(CioIdService ids,NativeTileSpec spec,int slot){
        return ids.getCioIntentId("SEAT-CarTile","SEAT-CarTile_"+slot,"Local"+spec.label+"Tile","CreateHostedApp","SEAT-"+spec.label+"Tile_"+slot);
    }
    /** Both released Energy identities now restore the same kind at Electrical page 1 or 2. */
    static int replacementPage(CioIdService ids,NativeTileSpec target,int slot,long identity,int page){
        if("Electrical".equals(target.label)){
            String app="SEAT-FactoryEnergyTile",instance=app+"_"+slot;
            long factory=ids.getCioIntentId(app,instance,"CreateHostedApp","CreateHostedApp",instance);
            long alias=ids.getCioIntentId("SEAT-CarTile","SEAT-CarTile_"+slot,"LocalEnergyTile","CreateHostedApp","SEAT-EnergyTile_"+slot);
            if(identity==factory||identity==alias)return page==1?2:1;
        }
        if(identity!=legacyId(ids,target,slot))return -1;
        // The former Electrical alias had only battery voltage.
        return "Electrical".equals(target.label)?0:target.normalize(page);
    }
    private static <T>T service(Class<T> type){org.osgi.framework.ServiceReference ref=ServiceManager.bundleContext.getServiceReference(type.getName());return ref==null?null:type.cast(ServiceManager.bundleContext.getService(ref));}
    private static HomescreenSeatApi api(){ASLClientAPIRegistry registry=service(ASLClientAPIRegistry.class);return registry==null?null:registry.getAPI(HomescreenSeatApi.class,0);}
    static void tick(){
        if(paused||writing||NativePerformance.cioIds==null)return;
        HomescreenSeatApi api=api();CioDictionary dictionary=service(CioDictionary.class);
        if(api==null||dictionary==null||!api.attributes().isHomescreenSeatValid()||api.attributes().getHomescreenSeat()==null)return;
        Map<String,CioIntent> nativeIntents=new HashMap<String,CioIntent>();
        CioIntent[] intents=dictionary.getCioIntents("CreateHostedApp","SEATTile");if(intents==null)return;
        for(CioIntent intent:intents)if(intent!=null)nativeIntents.put(intent.getCioIntentName(),intent);
        TileContainerSeat[] tiles=api.attributes().getHomescreenSeat().toArray();int count=0;
        for(int i=0;i<tiles.length;i++){
            int slot=tiles[i].getPosition();if(slot<0||slot>8)continue;
            for(NativeTileSpec spec:NativeTileSpec.ALL){
                CioIntent target=nativeIntents.get(spec.key(slot));
                if(!PerformanceExtension.enabled(spec.label)||target==null)continue;
                int page=replacementPage(NativePerformance.cioIds,spec,slot,tiles[i].getCioIntentId(),tiles[i].isPageSet()?tiles[i].getPage():0);
                if(page<0)continue;
                tiles[i]=api.factory().createTileContainerSeat_Builder().copy(tiles[i]).setCioIntentId(target.getCioIntentId()).setPage(page).createTileContainerSeat();count++;break;
            }
        }
        if(count==0)return;final int changed=count;writing=true;
        api.requests().setHomescreenSeat(new HomescreenSeatApi.Response.Adapter(){public void request_finished(int result){writing=false;if(result==0)converted+=changed;System.err.println("[FACTORY TILES] Legacy selection migration count="+changed+" result="+result);}},api.factory().createTileContainerSeat_Builder().createTileContainerSeatList(tiles));
    }
    /** Simulator acceptance fixture: hold only this process, then verify migration after a cold restart. */
    static void seedLegacy(){
        if(Boolean.getBoolean("moi3.oncar"))throw new IllegalStateException("Simulator fixture only");
        HomescreenSeatApi api=api();if(api==null||!api.attributes().isHomescreenSeatValid()||NativePerformance.cioIds==null)throw new IllegalStateException("Simulator not ready");
        TileContainerSeat[] tiles=api.attributes().getHomescreenSeat().toArray();paused=true;
        for(int i=0;i<tiles.length;i++){int slot=tiles[i].getPosition();if(slot>=0&&slot<NativeTileSpec.ALL.length){NativeTileSpec spec=NativeTileSpec.ALL[slot];tiles[i]=api.factory().createTileContainerSeat_Builder().copy(tiles[i]).setCioIntentId(legacyId(NativePerformance.cioIds,spec,slot)).setPage(spec.count()-1).createTileContainerSeat();}}
        api.requests().setHomescreenSeat(new HomescreenSeatApi.Response.Adapter(){},api.factory().createTileContainerSeat_Builder().createTileContainerSeatList(tiles));
    }
}

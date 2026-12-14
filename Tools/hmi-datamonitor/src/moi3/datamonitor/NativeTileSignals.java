package moi3.datamonitor;

import java.util.*;

/**
 * Narrow callback boundary for a future receipt-aware native provider. No native reader,
 * memory access, socket/file poller, registration or producer is installed by this class.
 * A provider must independently enforce firmware/boot/PID/mapping guards and prove per-source
 * receipt sequence/age. Cache polling alone MUST NOT call these methods as a new receipt.
 */
public final class NativeTileSignals {
    private NativeTileSignals(){}
    private static final Map<String,Seen> seen=new HashMap<String,Seen>();
    private static SignalBook owner;
    private static final class Seen{final String epoch;final long seq;final int value;Seen(String e,long s){this(e,s,0);}Seen(String e,long s,int v){epoch=e;seq=s;value=v;}}
    public static Set<String> requested(){
        Set<String> ids=new HashSet<String>(TileFeed.demand());
        ids.retainAll(Arrays.asList("outside.temperature","drive.torque",SignalBook.NORMALIZED_TORQUE,"generator.load"));
        return Collections.unmodifiableSet(ids);
    }
    private static long now(){return System.nanoTime()/1000000;}
    private static SignalBook book(){SignalBook b=TileFeed.nativeBook();if(owner!=b){seen.clear();owner=b;}return b;}
    private static boolean epoch(String e){return e!=null&&e.matches("[A-Za-z0-9_.:-]{1,128}");}
    private static boolean newer(String id,String e,long sequence){Seen old=seen.get(id);return sequence>=0&&(old==null||!old.epoch.equals(e)||sequence>old.seq);}
    private static void reject(SignalBook b,String id,String unit,String reason,long at){
        SignalBook.Signal old=b.signal(id);String flags="Native source rejected: "+reason;
        if(old!=null&&(old.valid||!flags.equals(old.flags)))b.observeUntil(id,null,unit,false,flags,at,Long.MAX_VALUE);
    }
    public static synchronized boolean canReceipt(String epoch,long sequence,int canId,byte[] payload,boolean sourceValid,boolean variantVerified,long receiptAgeMs){
        return canReceipt(epoch,sequence,canId,payload,sourceValid,variantVerified,receiptAgeMs,now());
    }
    static boolean canReceipt(String epoch,long sequence,int canId,byte[] payload,boolean sourceValid,boolean variantVerified,long age,long at){
        String id,unit,description;
        long lifetime;
        switch(canId){
            case 0x3db:id="outside.temperature";unit="C";description="unfiltered Gateway_72";lifetime=10000;break;
            case 0x663:id="generator.load";unit="percent_estimated";description="generator utilization; percent inferred from DBC range";lifetime=2000;break;
            case 0x3ea:id=SignalBook.NORMALIZED_TORQUE;unit="normalized";description="Gateway_77 summed hybrid drive torque";lifetime=1000;break;
            default:return false;
        }
        SignalBook b=book();if(b==null||!TileFeed.demand(at).contains(id))return false;
        if(!epoch(epoch)||sequence<0||payload==null||payload.length!=8||!sourceValid||!variantVerified||age<0||age>=lifetime){reject(b,id,unit,"invalid identity/receipt/variant/quality",at);return false;}
        if(!newer(id,epoch,sequence))return false;
        Number value;
        if(canId==0x3ea){
            // Bits 38..47 form one little-endian word. Motor_11_alt is bit 2 of byte 0.
            int raw=((payload[4]&0xc0)>>>6)|((payload[5]&0xff)<<2);
            if((payload[0]&4)!=0||raw>1018){
                reject(b,id,unit,"aged or reserved Gateway_77 torque",at);
                seen.put(id,new Seen(epoch,sequence));
                return false;
            }
            value=raw-509;
        }else if(canId==0x3db){
            int raw=payload[7]&255;
            if(raw>252){reject(b,id,unit,"reserved outside-temperature code",at);return false;}
            value=raw*.5-50;
        }else{
            int raw=payload[4]&31;
            value=(raw*3225+25)/1000d;
        }
        b.observeUntil(id,value,unit,true,"Native receipt "+epoch+" seq="+sequence+"; "+description,at-age,at+lifetime-age);
        seen.put(id,new Seen(epoch,sequence));return true;
    }
    public static synchronized boolean torqueReceipt(String epoch,long torqueSequence,long factorSequence,long torqueAgeMs,long factorAgeMs,
            int raw,int factor,boolean stable,boolean sourceValid,boolean factorValid,boolean sourceAged,
            float scale,float offset,float factorScale,float factorOffset,boolean receiptVerified){
        return torqueReceipt(epoch,torqueSequence,factorSequence,torqueAgeMs,factorAgeMs,raw,factor,stable,sourceValid,factorValid,sourceAged,scale,offset,factorScale,factorOffset,receiptVerified,now());
    }
    static boolean torqueReceipt(String epoch,long seq,long factorSeq,long age,long factorAge,int raw,int factor,
            boolean stable,boolean valid,boolean factorValid,boolean aged,float scale,float offset,float factorScale,float factorOffset,boolean receiptVerified,long at){
        SignalBook b=book();String id="drive.torque";if(b==null||!TileFeed.demand(at).contains(id))return false;
        if(!epoch(epoch)||seq<0||factorSeq<0||age<0||age>=1000||factorAge<0||factorAge>=5000||!receiptVerified||!stable||!valid||!factorValid||aged||raw<0||raw>1018||factor<1||factor>3||scale!=1||offset!=-509||factorScale!=1||factorOffset!=0){reject(b,id,"Nm","unverified/aged/invalid torque or factor",at);return false;}
        Seen oldFactor=seen.get("factor");
        if(oldFactor!=null&&oldFactor.epoch.equals(epoch)&&(factorSeq<oldFactor.seq||factorSeq==oldFactor.seq&&factor!=oldFactor.value)){reject(b,id,"Nm","factor sequence moved backwards",at);return false;}
        boolean factorChanged=oldFactor!=null&&oldFactor.epoch.equals(epoch)&&factor!=oldFactor.value;
        // Remember genuine factor receipts even when the accompanying torque is unusable.
        // Otherwise an older factor could be replayed after a rejected transition.
        seen.put("factor",new Seen(epoch,factorSeq,factor));
        if(age>factorAge||factorChanged&&!newer(id,epoch,seq)){
            reject(b,id,"Nm","new torque receipt required after factor receipt/change",at);return false;
        }
        if(!newer(id,epoch,seq))return false;
        long expires=at+Math.min(1000-age,5000-factorAge);
        b.observeUntil(id,(raw-509)*factor,"Nm",true,"Native receipt "+epoch+" torqueSeq="+seq+" factorSeq="+factorSeq+"; summed hybrid drive torque",at-age,expires);
        seen.put(id,new Seen(epoch,seq));return true;
    }
}

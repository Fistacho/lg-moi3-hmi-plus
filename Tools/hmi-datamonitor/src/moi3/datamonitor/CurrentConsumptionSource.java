package moi3.datamonitor;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.car.tripcomputer.TripComputerAPI;
import de.vw.mib.asl.clientapi.car.unit.CarUnitAPI.Enumerations.Unit;
import de.vw.mib.asl.clientapi.car.unit.UnitBasedDouble;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxy;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxyFactory;
import org.dsi.ifc.base.DSIListener;
import org.dsi.ifc.carkombi.DSICarKombi;
import org.dsi.ifc.carkombi.DSICarKombiListener;
import org.dsi.ifc.global.CarBCConsumption;
import org.dsi.ifc.global.CarConstants;
import org.osgi.framework.ServiceReference;

/**
 * Instantaneous consumption, "consumption.current", in the unit names of VehicleReadings.ConsumptionUnit (l_per_100km, l_per_h, ...).
 * The value is the board computer "current consumption 1" the instrument cluster shows: DSICarKombi attribute
 * ATTR_BCCURRENTCONSUMPTION1, delivered to updateBCCurrentConsumption1. The factory board computer does not subscribe it,
 * so this class does. While the cluster has no valid value the ASL trip computer CurrentConsumptionCombustionDouble is used.
 * Both are subscribed only while a tile asks for the signal and released, with the signal paused, when nobody does.
 */
final class CurrentConsumptionSource {
    static final String ID="consumption.current";
    private static final int[] KOMBI_ATTRIBUTES={DSICarKombi.ATTR_BCCURRENTCONSUMPTION1};
    // A failed subscription is retried after 5 s, 15 s and 60 s, then left alone until the page is hidden and shown again.
    private static final long[] RETRY_MS={5000L,15000L,60000L};
    private final SignalBook book;
    private final Object lock=new Object();
    private volatile boolean active;
    private int kombiAttempts,tripAttempts;
    private long kombiRetry,tripRetry;
    private boolean kombiLogged,tripLogged;
    private DSIProxy proxy;private DSICarKombi kombi;
    private TripComputerAPI trip;private boolean tripSubscribed;
    // Last reading of each source, guarded by lock.
    private boolean kombiValid,tripValid;
    private double kombiValue=Double.NaN,tripValue=Double.NaN;
    private String kombiUnit="?",tripUnit="?",kombiFlags="kombi: no callback",tripFlags="trip computer: no callback";
    private final DSICarKombiListener kombiListener=new DSICarKombiListener() {
        @Override public void updateBCCurrentConsumption1(CarBCConsumption value,int validFlag){kombi(value,validFlag);}
    };
    private final TripComputerAPI.Listener tripListener=new TripComputerAPI.Listener.Adapter() {
        @Override public void updateCurrentConsumptionCombustionDouble(boolean valid,UnitBasedDouble value){trip(valid,value);}
    };
    CurrentConsumptionSource(SignalBook book){
        this.book=book;
        book.define(ID,"Current consumption (cluster BC, trip computer fallback)","DSI.CarKombi.BCCurrentConsumption1 | ASL.TripComputer.CurrentConsumptionCombustionDouble");
    }
    /** Called from the DataMonitor thread only. No lock is held while calling DSI or ASL, so a synchronous callback cannot deadlock. */
    void reconcile(boolean wanted) {
        if(!wanted) {
            if(!active)return;
            active=false;releaseKombi();releaseTrip();
            // Pausing inside the lock: a callback that was already running cannot publish after the signal is paused.
            synchronized(lock) {
                kombiValid=false;tripValid=false;kombiFlags="kombi: no callback";tripFlags="trip computer: no callback";
                book.pause(ID);
            }
            return;
        }
        if(!active) {
            active=true;kombiAttempts=0;kombiRetry=0;kombiLogged=false;tripAttempts=0;tripRetry=0;tripLogged=false;
            book.waiting(ID,"visible; awaiting cluster BC / trip computer callback");
        }
        long now=VehicleSources.now();
        if(kombi==null&&kombiAttempts<=RETRY_MS.length&&now>=kombiRetry) {
            kombiAttempts++;
            if(!subscribeKombi()&&kombiAttempts<=RETRY_MS.length)kombiRetry=now+RETRY_MS[kombiAttempts-1];
        }
        if(!tripSubscribed&&tripAttempts<=RETRY_MS.length&&now>=tripRetry) {
            tripAttempts++;
            if(!subscribeTrip()&&tripAttempts<=RETRY_MS.length)tripRetry=now+RETRY_MS[tripAttempts-1];
        }
    }
    // The shared DSIProxy has no release call (the factory board computer keeps its service the same way); releaseKombi removes our listener.
    private boolean subscribeKombi() {
        try {
            DSIProxy shared=DSIProxyFactory.getDSIProxyAPI().getDSIProxy();
            DSICarKombi service=(DSICarKombi)shared.getService(null,DSICarKombi.class,0);
            if(service==null){kombiFailure("kombi service unavailable",null);return false;}
            shared.addResponseListener(null,DSICarKombiListener.class,0,kombiListener);
            // Set only after each step succeeded, so releaseKombi undoes exactly what was done.
            proxy=shared;
            service.setNotification(KOMBI_ATTRIBUTES,kombiListener);
            kombi=service;
            return true;
        }catch(Exception|LinkageError error){kombiFailure("kombi subscribe",error);releaseKombi();return false;}
    }
    private void releaseKombi() {
        if(kombi!=null)try{kombi.clearNotification(KOMBI_ATTRIBUTES,kombiListener);}catch(Exception|LinkageError error){kombiFailure("kombi clear",error);}
        if(proxy!=null)try{proxy.removeResponseListener(null,DSICarKombiListener.class,0,kombiListener);}catch(Exception|LinkageError error){kombiFailure("kombi remove",error);}
        kombi=null;proxy=null;
    }
    private boolean subscribeTrip() {
        try {
            if(trip==null) {
                ServiceReference reference=ServiceManager.bundleContext.getServiceReference(ASLClientAPIRegistry.class.getName());
                if(reference==null){tripFailure("ASL registry unavailable",null);return false;}
                try {
                    ASLClientAPIRegistry registry=(ASLClientAPIRegistry)ServiceManager.bundleContext.getService(reference);
                    trip=registry==null?null:(TripComputerAPI)registry.getAPI(TripComputerAPI.class,0);
                }finally{ServiceManager.bundleContext.ungetService(reference);}
                if(trip==null){tripFailure("trip computer API unavailable",null);return false;}
            }
            tripSubscribed=true;
            trip.attributes().subscribe(tripListener,TripComputerAPI.Attributes.CurrentConsumptionCombustionDouble);
            return true;
        }catch(Exception|LinkageError error){tripSubscribed=false;tripFailure("trip computer subscribe",error);return false;}
    }
    private void releaseTrip() {
        if(!tripSubscribed)return;
        try{trip.attributes().unsubscribe(tripListener,TripComputerAPI.Attributes.CurrentConsumptionCombustionDouble);}
        catch(Exception|LinkageError error){tripFailure("trip computer unsubscribe",error);}
        tripSubscribed=false;
    }
    private void kombiFailure(String what,Throwable error){if(!kombiLogged){kombiLogged=true;failure(what,error);}}
    private void tripFailure(String what,Throwable error){if(!tripLogged){tripLogged=true;failure(what,error);}}
    private void kombi(CarBCConsumption value,int validFlag) {
        synchronized(lock) {
            if(!active)return;
            if(value==null){kombiValid=false;kombiFlags="kombi: validFlag="+validFlag+" container=null";}
            else {
                float number=value.getConsumptionValue();
                int state=value.getState();
                boolean finite=!Float.isNaN(number)&&!Float.isInfinite(number);
                kombiUnit=kombiUnitName(value.getConsumptionUnit());
                // Through the decimal text, so 7.3f is published as 7.3 rather than 7.300000190734863.
                kombiValue=finite?Double.parseDouble(Float.toString(number)):Double.NaN;
                kombiValid=validFlag==DSIListener.ATTRVALIDFLAG_VALID&&state==CarConstants.BCVALUESTATE_VALID
                    &&finite&&!kombiUnit.startsWith("dsi:");
                kombiFlags="kombi DSI BCCurrentConsumption1: validFlag="+validFlag+" state="+state+" unit="+value.getConsumptionUnit();
            }
            publish();
        }
    }
    private void trip(boolean outerValid,UnitBasedDouble value) {
        synchronized(lock) {
            if(!active)return;
            if(value==null){tripValid=false;tripFlags="trip computer: outerValid="+outerValid+" container=null";}
            else {
                String restriction=value.isRestrictionSet()?value.getRestriction():null;
                boolean blocked="init".equalsIgnoreCase(restriction)||"error".equalsIgnoreCase(restriction);
                tripUnit=value.isUnitSet()?tripUnitName(value.getUnit()):"?";
                tripValue=value.isValueSet()?value.getValue():Double.NaN;
                tripValid=outerValid&&value.isValueSet()&&!blocked&&Double.isFinite(tripValue)
                    &&!"?".equals(tripUnit)&&!tripUnit.startsWith("enum:");
                tripFlags="trip computer CurrentConsumptionCombustionDouble: outerValid="+outerValid+" restriction="+restriction;
            }
            publish();
        }
    }
    /** Called with the lock held. The cluster value wins when valid and displayable. Both sources call back on change. */
    private void publish() {
        long now=VehicleSources.now();
        if(kombiValid)book.observeSubscription(ID,Double.valueOf(kombiValue),kombiUnit,true,"source=cluster; "+kombiFlags,now);
        else if(tripValid)book.observeSubscription(ID,Double.valueOf(tripValue),tripUnit,true,"source=trip computer (fallback); "+kombiFlags+"; "+tripFlags,now);
        else book.observeSubscription(ID,null,kombiUnit,false,"no valid source; "+kombiFlags+"; "+tripFlags,now);
    }
    /** DSI CarConstants.CONSUMPTIONUNIT_* to the unit names the tiles parse. KWHPM (per mile or per 100 miles) is ambiguous and stays "dsi:20". */
    static String kombiUnitName(int unit) {
        switch(unit) {
            case CarConstants.CONSUMPTIONUNIT_LP100KM:return "l_per_100km";
            case CarConstants.CONSUMPTIONUNIT_KMPL:return "km_per_l";
            case CarConstants.CONSUMPTIONUNIT_LPH:return "l_per_h";
            case CarConstants.CONSUMPTIONUNIT_MPG_UK:return "mpg_UK";
            case CarConstants.CONSUMPTIONUNIT_MPG_US:return "mpg_US";
            case CarConstants.CONSUMPTIONUNIT_GPH:return "gallon_per_h";
            case CarConstants.CONSUMPTIONUNIT_KGP100KM:return "kg_per_100km";
            case CarConstants.CONSUMPTIONUNIT_KMPKG:return "km_per_kg";
            case CarConstants.CONSUMPTIONUNIT_KGPH:return "kg_per_h";
            case CarConstants.CONSUMPTIONUNIT_M3P100KM:return "m3_per_100km";
            case CarConstants.CONSUMPTIONUNIT_KMPM3:return "km_per_m3";
            case CarConstants.CONSUMPTIONUNIT_M3PH:return "m3_per_h";
            case CarConstants.CONSUMPTIONUNIT_MPLBS_UK:return "miles_per_lbs";
            case CarConstants.CONSUMPTIONUNIT_LBSPH:return "lbs_per_h";
            case CarConstants.CONSUMPTIONUNIT_MPYARD3:return "miles_per_yard3";
            case CarConstants.CONSUMPTIONUNIT_YARD3PH:return "yard3_per_h";
            case CarConstants.CONSUMPTIONUNIT_KWHP100KM:return "kWh_per_100km";
            case CarConstants.CONSUMPTIONUNIT_KMPKWH:return "km_per_kWh";
            case CarConstants.CONSUMPTIONUNIT_MPKWH:return "miles_per_kWh";
            case CarConstants.CONSUMPTIONUNIT_KWHPH:return "kW";
            case CarConstants.CONSUMPTIONUNIT_MPKG:return "miles_per_kg";
            case CarConstants.CONSUMPTIONUNIT_MPM3:return "miles_per_m3";
            case CarConstants.CONSUMPTIONUNIT_MPGUSE:return "mpge_US";
            default:return "dsi:"+unit;
        }
    }
    /** ASL CarUnitAPI.Enumerations.Unit to the same names. KILOWATTHOURS_PER_100MILES stays "enum:20". */
    static String tripUnitName(int unit) {
        switch(unit) {
            case Unit.LITERS_PER_100KM:return "l_per_100km";
            case Unit.KILOMETERS_PER_LITER:return "km_per_l";
            case Unit.LITERS_PER_HOUR:return "l_per_h";
            case Unit.MILES_PER_GALLON_UK:return "mpg_UK";
            case Unit.MILES_PER_GALLON_US:return "mpg_US";
            case Unit.GALLONS_PER_HOUR:return "gallon_per_h";
            case Unit.KILOGRAMS_PER_100KM:return "kg_per_100km";
            case Unit.KILOMETERS_PER_KG:return "km_per_kg";
            case Unit.KILOGRAMS_PER_HOUR:return "kg_per_h";
            case Unit.CUBIC_METERS_PER_100KM:return "m3_per_100km";
            case Unit.KILOMETERS_PER_CUBIC_METER:return "km_per_m3";
            case Unit.CUBIC_METERS_PER_HOUR:return "m3_per_h";
            case Unit.MILES_PER_POUND_UK:return "miles_per_lbs";
            case Unit.POUNDS_PER_HOUR:return "lbs_per_h";
            case Unit.MILES_PER_CUBIC_YARD:return "miles_per_yard3";
            case Unit.CUBIC_YARDS_PER_HOUR:return "yard3_per_h";
            case Unit.KILOWATTHOURS_PER_100KM:return "kWh_per_100km";
            case Unit.KILOMETERS_PER_KILOWATTHOUR:return "km_per_kWh";
            case Unit.MILES_PER_KILOWATTHOUR:return "miles_per_kWh";
            case Unit.KILOWATTS:return "kW";
            case Unit.MILES_PER_KILOGRAM:return "miles_per_kg";
            case Unit.MILES_PER_CUBIC_METER:return "miles_per_m3";
            case Unit.MILES_PER_GALLON_US_EQUIVALENT:return "mpge_US";
            default:return "enum:"+unit;
        }
    }
    private static void failure(String what,Throwable error){System.err.println("[DATA MONITOR] current consumption "+what+(error==null?"":": "+error.getClass().getSimpleName()));}
}

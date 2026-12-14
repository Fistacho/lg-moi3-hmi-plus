package moi3.datamonitor;

import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.baseservice.units.UnitsBaseServiceAPI;

/** Factory unit preferences used by visible custom tiles and monitors. */
final class TileUnits {
    private UnitsBaseServiceAPI api;private boolean subscribed;private long retry;
    private static volatile String temperature="";
    private static volatile String pressure="",distance="",speed="";
    private final UnitsBaseServiceAPI.Listener listener=new UnitsBaseServiceAPI.Listener.Adapter(){
        public void updateTemperatureUnit(boolean valid,UnitsBaseServiceAPI.Enumerations.TemperatureUnitConfiguration value){
            temperature=valid&&value!=null&&(value.name().equals("C")||value.name().equals("F"))?value.name():"";
            TileFeed.temperaturePreference=temperature;
        }
        public void updatePressureUnit(boolean valid,UnitsBaseServiceAPI.Enumerations.PressureUnitConfiguration value){
            pressure=valid&&value!=null&&(value.name().equals("bar")||value.name().equals("psi")||value.name().equals("kPa"))?value.name():"";
            TileFeed.pressurePreference=pressure;
        }
        public void updateDistanceUnit(boolean valid,UnitsBaseServiceAPI.Enumerations.DistanceUnitConfiguration value){
            distance=valid&&value!=null&&(value.name().equals("km")||value.name().equals("miles"))?value.name():"";
            TileFeed.distancePreference=distance;
        }
        public void updateSpeedUnit(boolean valid,UnitsBaseServiceAPI.Enumerations.SpeedUnitConfiguration value){
            speed=valid&&value!=null&&(value.name().equals("kmPerHour")||value.name().equals("milesPerHour"))?value.name():"";
            TileFeed.speedPreference=speed;
        }
    };
    static String temperature(){return temperature;}
    private static final int[] ATTRIBUTES={UnitsBaseServiceAPI.Attributes.TemperatureUnit,
        UnitsBaseServiceAPI.Attributes.PressureUnit,UnitsBaseServiceAPI.Attributes.DistanceUnit,
        UnitsBaseServiceAPI.Attributes.SpeedUnit};
    void reconcile(boolean needed){
        if(!needed){if(subscribed)try{for(int attribute:ATTRIBUTES)api.attributes().unsubscribe(listener,attribute);subscribed=false;}catch(Exception ignored){}return;}
        if(subscribed||VehicleSources.now()<retry)return;retry=VehicleSources.now()+5000;
        try{
            ASLClientAPIRegistry registry=(ASLClientAPIRegistry)DataMonitor.service(ASLClientAPIRegistry.class.getName());if(registry==null)return;
            api=registry.getAPI(UnitsBaseServiceAPI.class,0);
            for(int attribute:ATTRIBUTES)api.attributes().subscribe(listener,attribute);subscribed=true;
            listener.updateTemperatureUnit(api.attributes().isTemperatureUnitValid(),api.attributes().getTemperatureUnit());
            listener.updatePressureUnit(api.attributes().isPressureUnitValid(),api.attributes().getPressureUnit());
            listener.updateDistanceUnit(api.attributes().isDistanceUnitValid(),api.attributes().getDistanceUnit());
            listener.updateSpeedUnit(api.attributes().isSpeedUnitValid(),api.attributes().getSpeedUnit());
        }catch(Exception|LinkageError unavailable){}
    }
}

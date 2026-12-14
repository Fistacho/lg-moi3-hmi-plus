package moi3.performance;

/** Opt-in lane assist restoration and stable selection learning. */
final class LaneAssistMemory {
    static final long STARTUP_NANOS=5000000000L,STABLE_NANOS=2000000000L;
    static final long LEARN_NANOS=3000000000L,TIMEOUT_NANOS=5000000000L,RETRY_NANOS=30000000000L;
    interface Preference {
        boolean loaded();boolean enabled();boolean active();boolean saving();String failure();
        void save(boolean enabled,boolean active);
    }
    interface Vehicle {int read();boolean available();long failures();void request(boolean active);}
    final Preference preference;
    Vehicle vehicle;
    private boolean session,restore,pending,attempted,protectedBefore,stable,learning,ignition;
    private int current=-1,observed=-1,stableValue,learnValue;
    private long sessionAt,stableAt,learnAt,sentAt,sentFailures;
    private String result;

    LaneAssistMemory(Preference preference){this.preference=preference;}
    boolean enabled(){return preference.loaded()&&preference.enabled();}
    boolean available(){return preference.loaded()&&!preference.saving()&&(enabled()||ignition&&current>=0&&vehicle!=null&&vehicle.available());}
    String status(){
        if(!preference.loaded())return "Loading preference…";
        if(preference.saving())return "Saving preference…";
        if(preference.failure()!=null)return preference.failure();
        if(!enabled())return "Off";
        if(result!=null)return result;
        if(pending)return "Changing…";
        if(current<0||vehicle==null||!vehicle.available())return "Vehicle data unavailable";
        return restore?"Temporarily unavailable":"On";
    }
    void toggle(){
        if(!available())return;
        preference.save(!enabled(),enabled()?preference.active():current==1);
        restore=pending=learning=false;observed=current;result=null;
    }
    void tick(long now,boolean ignitionValid,boolean ignitionOn,boolean protectedWindow,boolean profileBusy){
        ignition=ignitionValid&&ignitionOn;
        try{current=vehicle==null?-1:vehicle.read();}catch(RuntimeException unavailable){current=-1;}
        if(!ignitionValid){stable=learning=false;return;}
        if(!ignitionOn){session=false;pending=false;stable=false;learning=false;protectedBefore=false;return;}
        if(!preference.loaded()||preference.saving())return;
        if(!enabled()){session=false;pending=restore=learning=false;return;}
        if(preference.failure()!=null)return;
        if(!session){session=true;restore=true;sessionAt=now;stable=false;attempted=false;result=null;}
        if(protectedWindow&&!protectedBefore){restore=true;attempted=false;learning=false;result=null;}
        protectedBefore=protectedWindow;
        if(pending){
            if(vehicle.failures()!=sentFailures){pending=false;restore=false;observed=current;result="Change rejected";return;}
            if(current==(preference.active()?1:0)){pending=false;restore=false;observed=current;result=null;}
            else if(now-sentAt>=TIMEOUT_NANOS){pending=false;restore=false;observed=current;result="Change not confirmed";return;}
            else return;
        }
        if(current<0||!vehicle.available()){stable=learning=false;return;}
        if(!stable||stableValue!=current){stable=true;stableValue=current;stableAt=now;}
        if(profileBusy){learning=false;return;}
        if(restore||protectedWindow){
            learning=false;observed=current;
            if(now-sessionAt<STARTUP_NANOS||now-stableAt<STABLE_NANOS)return;
            if(current==(preference.active()?1:0)){restore=false;observed=current;return;}
            if(attempted&&now-sentAt<RETRY_NANOS)return;
            attempted=true;sentAt=now;sentFailures=vehicle.failures();pending=true;result=null;
            try{vehicle.request(preference.active());}
            catch(RuntimeException failure){pending=false;restore=false;observed=current;result="Change not confirmed";}
            return;
        }
        if(current==observed){learning=false;return;}
        if(!learning||learnValue!=current){learning=true;learnValue=current;learnAt=now;return;}
        if(now-learnAt<LEARN_NANOS)return;
        learning=false;observed=current;result=null;
        if((current==1)!=preference.active())preference.save(true,current==1);
    }
}

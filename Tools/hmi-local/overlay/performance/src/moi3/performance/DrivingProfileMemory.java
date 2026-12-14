package moi3.performance;

/** Remembers confirmed driver selections and restores once per ignition session. */
final class DrivingProfileMemory {
    static final long TIMEOUT_NANOS=5000000000L;
    static final long STARTUP_NANOS=5000000000L;
    static final long STABLE_NANOS=2000000000L;
    static final long LEARN_NANOS=3000000000L;
    interface Preference {
        boolean loaded();boolean enabled();int profile();boolean saving();String failure();
        void save(boolean enabled,int profile);
    }
    interface Vehicle {State read();void request(int profile);}
    static final class State {
        final boolean ignitionValid,ignition,standstillValid,standstill,profileValid,optionsValid;
        final int profile,existing,available;
        final long sequence,failures;
        State(boolean ignitionValid,boolean ignition,boolean standstillValid,boolean standstill,
                boolean profileValid,int profile,boolean optionsValid,int existing,int available,long sequence,long failures){
            this.ignitionValid=ignitionValid;this.ignition=ignition;this.standstillValid=standstillValid;this.standstill=standstill;
            this.profileValid=profileValid;this.profile=profile;this.optionsValid=optionsValid;this.existing=existing;this.available=available;
            this.sequence=sequence;this.failures=failures;
        }
        boolean exists(int id){return optionsValid&&id>0&&id<=19&&(existing&(1<<id))!=0;}
        boolean allowed(int id){return exists(id)&&(available&(1<<id))!=0;}
        boolean current(){return profileValid&&exists(profile);}
    }
    final Preference preference;
    Vehicle vehicle;
    private boolean session,tracking,pending;
    private int observed,target,baseline;
    private long sentAt,sentSequence,sentFailures,sessionAt,stableAt,learnAt;
    private int stableProfile,learnProfile;
    private boolean ready,learning;
    private String result;

    DrivingProfileMemory(Preference preference){this.preference=preference;}
    boolean restoring(){return pending;}
    boolean enabled(){return preference.loaded()&&preference.enabled();}
    boolean available(){
        if(!preference.loaded()||preference.saving())return false;
        if(enabled())return true; // Turning memory off must work even when vehicle data is unavailable.
        State state=vehicle==null?null:vehicle.read();
        // A confirmed profile is enough to remember the selection. Ignition and
        // standstill are required only when sending a restore request.
        return state!=null&&state.current();
    }
    String status(){
        if(!preference.loaded())return "Loading driving profile memory…";
        if(preference.saving())return "Saving driving profile memory…";
        if(preference.failure()!=null)return preference.failure();
        if(!enabled())return available()?"Off":"Driving profiles unavailable";
        if(result!=null)return result;
        if(pending)return "Restoring driving profile…";
        if(tracking)return "On";
        State state=vehicle==null?null:vehicle.read();
        if(state==null||!state.ignitionValid||!state.profileValid||!state.optionsValid)return "Waiting for valid driving profile data";
        if(!state.ignition)return "Driving profile saved for next start";
        if(!state.standstillValid)return "Waiting for vehicle standstill data";
        if(!state.allowed(preference.profile()))return "Saved driving profile unavailable";
        return "Waiting to restore driving profile";
    }
    void toggle(){
        if(!available())return;
        if(enabled()){
            preference.save(false,preference.profile());pending=false;tracking=false;learning=false;result=null;
        }else{
            State state=vehicle.read();
            preference.save(true,state.profile);session=true;tracking=true;pending=false;observed=state.profile;learning=false;result=null;
        }
    }
    void tick(long now){
        if(!preference.loaded()||preference.saving())return;
        if(!enabled()){session=false;tracking=false;pending=false;learning=false;result=null;return;}
        if(preference.failure()!=null)return;
        State state=vehicle==null?null:vehicle.read();
        if(state==null)return;
        if(state.ignitionValid&&!state.ignition){session=false;tracking=false;pending=false;result=null;return;}
        if(pending){
            if(state.failures!=sentFailures){finish(state,"Driving profile request rejected");return;}
            if(state.ignitionValid&&state.current()&&state.sequence>sentSequence&&state.profile==target){finish(state,null);return;}
            // A different post-start choice wins; never keep enforcing the old stored mode.
            if(state.ignitionValid&&state.current()&&state.sequence>sentSequence&&state.profile!=baseline){finish(state,null);observed=baseline;remember(state,now);return;}
            if(now-sentAt>=TIMEOUT_NANOS){finish(state,"Driving profile restore not confirmed");return;}
            return;
        }
        if(!state.ignitionValid){ready=false;learning=false;return;}
        if(!session){session=true;tracking=false;pending=false;result=null;observed=0;sessionAt=now;ready=false;learning=false;}
        // Seeing movement during startup cancels restoration even before profile data arrives.
        if(!tracking&&state.standstillValid&&!state.standstill){
            finish(state,"Driving profile restore skipped while driving");
            if(!state.current())observed=-1;
            return;
        }
        if(!state.current()){ready=false;learning=false;return;}
        if(tracking){remember(state,now);return;}
        if(!state.standstillValid){ready=false;return;}
        if(!state.standstill){finish(state,"Driving profile restore skipped while driving");return;}
        if(!state.allowed(preference.profile())){ready=false;return;}
        if(!ready||stableProfile!=state.profile){ready=true;stableProfile=state.profile;stableAt=now;}
        if(now-sessionAt<STARTUP_NANOS||now-stableAt<STABLE_NANOS)return;
        target=preference.profile();baseline=state.profile;sentSequence=state.sequence;sentFailures=state.failures;sentAt=now;pending=true;
        try{vehicle.request(target);}catch(RuntimeException failure){finish(state,"Driving profile request failed");}
    }
    private void finish(State state,String message){learning=false;pending=false;tracking=true;observed=state.ignitionValid&&state.current()?state.profile:baseline;result=message;}
    private void remember(State state,long now){
        if(observed<0){observed=state.profile;return;}
        if(state.profile==observed){learning=false;return;}
        if(!learning||learnProfile!=state.profile){learning=true;learnProfile=state.profile;learnAt=now;return;}
        if(now-learnAt<LEARN_NANOS)return;
        learning=false;observed=state.profile;
        if(state.profile!=preference.profile())preference.save(true,state.profile);
        result=null;
    }
}

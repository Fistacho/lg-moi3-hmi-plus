package moi3.performance;

/** Enforces an explicitly saved disable preference independently of page visibility. */
final class StartStopMemory {
    static final long RETRY_NANOS=30000000000L;
    interface Preference {
        boolean loaded();
        boolean disabled();
        boolean saving();
        String failure();
        void save(boolean disabled);
    }
    final Preference preference;
    StartStopControl control;
    private Boolean manual;
    private boolean attempted;
    private long attemptedAt;
    private boolean protectedBefore;

    StartStopMemory(Preference preference){this.preference=preference;}

    void tick(long now){tick(now,false,false);}
    void tick(long now,boolean profileBusy,boolean protectedWindow){
        if(protectedWindow&&!protectedBefore)attempted=false;
        protectedBefore=protectedWindow;
        if(control==null)return;
        control.refresh(now);
        if(!preference.loaded()||preference.saving())return;
        if(manual!=null){
            if(preference.failure()!=null){manual=null;return;}
            if(!control.available())return;
            boolean activation=manual.booleanValue();manual=null;
            if(control.request(activation,now)){attempted=true;attemptedAt=now;}
            return;
        }
        if(!profileBusy&&preference.disabled()&&control.available()&&control.enabled()&&
                (!attempted||now-attemptedAt>=RETRY_NANOS)){
            attempted=true;attemptedAt=now;control.request(false,now);
        }
    }

    boolean disabled(){return preference.loaded()&&preference.disabled();}
    boolean available(){return control!=null&&control.available()&&preference.loaded()&&!preference.saving()&&manual==null;}
    String status(){
        if(!preference.loaded())return "Loading preference…";
        if(preference.saving())return "Saving preference…";
        if(preference.failure()!=null)return preference.failure();
        return control==null?"Vehicle data unavailable":control.status();
    }
    void toggle(long now){
        if(control!=null)control.refresh(now);
        if(!available())return;
        boolean disable=!preference.disabled();
        manual=Boolean.valueOf(!disable);
        preference.save(disable);
    }
}

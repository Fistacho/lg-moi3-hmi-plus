package moi3.performance;

/** Keeps profile-induced vehicle resets out of preference learning. */
final class ProfileChangeProtection {
    static final long WINDOW_NANOS=10000000000L;
    private int profile;
    private boolean active;
    private long changedAt;

    void observe(DrivingProfileMemory.State state,long now){
        if(state==null)return;
        if(state.ignitionValid&&!state.ignition){profile=0;active=false;return;}
        if(!state.ignitionValid||!state.ignition||!state.profileValid)return;
        if(profile!=0&&profile!=state.profile)begin(now);
        profile=state.profile;
    }
    void begin(long now){active=true;changedAt=now;}
    boolean active(long now){return active&&now-changedAt<WINDOW_NANOS;}
}

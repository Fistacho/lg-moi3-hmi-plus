package moi3.sound;

/** Never queue a preference across a profile boundary or write an untracked record. */
final class Preferences {
    interface Access {
        boolean changing();
        int profile();
        Object record();
        boolean writable(Object record);
        boolean read(Object record,boolean welcome);
        void write(Object record,boolean welcome,boolean value);
    }
    private final Access access;
    Preferences(Access access){this.access=access;}
    private static final class Snapshot {
        final Object record;final int profile;
        Snapshot(Object record,int profile){this.record=record;this.profile=profile;}
    }
    private Snapshot snapshot(){
        if(access.changing())throw new IllegalStateException("Profile change in progress; try again when complete");
        int profile=access.profile();Object record=access.record();
        if(record==null||!access.writable(record))throw new IllegalStateException("OEM sound persistence not ready or record locked");
        Snapshot snapshot=new Snapshot(record,profile);check(snapshot);return snapshot;
    }
    private void check(Snapshot snapshot){
        if(access.changing()||access.profile()!=snapshot.profile||access.record()!=snapshot.record||!access.writable(snapshot.record))
            throw new IllegalStateException("Sound profile changed; preference not confirmed, try again");
    }
    boolean available(){try{snapshot();return true;}catch(IllegalStateException unavailable){return false;}}
    boolean enabled(boolean welcome){
        try{Snapshot snapshot=snapshot();boolean value=access.read(snapshot.record,welcome);check(snapshot);return value;}
        catch(IllegalStateException unavailable){return false;}
    }
    void set(boolean welcome,boolean value){
        Snapshot snapshot=snapshot();check(snapshot);access.write(snapshot.record,welcome,value);check(snapshot);
        boolean actual=access.read(snapshot.record,welcome);check(snapshot);
        if(actual!=value)throw new IllegalStateException("Sound preference readback mismatch");
    }
}

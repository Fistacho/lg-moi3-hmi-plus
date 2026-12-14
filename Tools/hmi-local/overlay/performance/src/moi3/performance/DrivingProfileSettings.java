package moi3.performance;

/** Process lifecycle for the native Advanced settings preference, independent of page visibility. */
final class DrivingProfileSettings {
    private static DrivingProfileMemory memory;
    private static long lastConnect;
    private static final ProfileChangeProtection protection=new ProfileChangeProtection();
    private static DrivingProfileMemory.State feedback;
    static DrivingProfileMemory.State feedback(){return feedback;}
    static boolean protectedPreferences(long now){return protection.active(now);}
    static boolean restoring(){return memory!=null&&memory.restoring();}
    private DrivingProfileSettings(){}
    static DrivingProfileMemory state(){return memory;}
    static void tick(){
        long now=System.nanoTime();
        if(memory==null)memory=new DrivingProfileMemory(new DrivingProfilePreference(DrivingProfilePreference.file()));
        if(memory.vehicle==null&&(lastConnect==0||now-lastConnect>=1000000000L)){
            lastConnect=now;
            try{memory.vehicle=new DrivingProfileBackend();}catch(RuntimeException unavailable){}
        }
        feedback=memory.vehicle==null?null:memory.vehicle.read();
        protection.observe(feedback,now);
        boolean wasPending=memory.restoring();
        memory.tick(now);
        if(!wasPending&&memory.restoring())protection.begin(now);
    }
}

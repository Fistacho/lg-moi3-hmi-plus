package moi3.sound;

/** Transition ownership, independent of the vehicle and audio transport. */
final class Lifecycle {
    interface Backend { boolean enabled(boolean welcome); void play(boolean welcome, long generation); }
    private final Backend backend;
    private Boolean ignition;
    private long generation;
    Lifecycle(Backend backend) { this.backend=backend; }
    synchronized void ignition(boolean valid, boolean value) {
        if(!valid){ignition=null;generation++;return;}
        if(ignition==null){ignition=value;return;}
        if(ignition.booleanValue()==value)return;
        ignition=value;long token=++generation;
        if(backend.enabled(value))backend.play(value,token);
    }
    synchronized boolean current(long token){return token==generation;}
    synchronized String state(){return ignition==null?"invalid":ignition.toString();}
    synchronized void cancel(){generation++;}
}

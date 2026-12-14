package moi3.performance;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.regex.*;

/** Atomic lane-assist memory; all disk access runs outside the HMI event thread. */
final class LaneAssistPreference implements LaneAssistMemory.Preference {
    private final Path file;
    private volatile boolean loaded,enabled,saving;
    private volatile boolean active;
    private volatile String failure;
    private boolean[] queued;
    LaneAssistPreference(Path file){
        this.file=file;
        Thread worker=new Thread(new Runnable(){public void run(){work();}},"HMI+ lane assist memory");
        worker.setDaemon(true);worker.start();
    }
    static Path file(){
        String explicit=System.getProperty("moi3.laneassist.settings.file","");
        if(!explicit.isEmpty())return Paths.get(explicit);
        return Boolean.getBoolean("moi3.oncar")?Paths.get("/vw/moi3-hmi-trial/lane-assist.properties"):
            Paths.get(System.getProperty("moi3.local.root","")+"/tmp/lane-assist.properties");
    }
    public boolean loaded(){return loaded;}
    public boolean enabled(){return enabled;}
    public boolean active(){return active;}
    public boolean saving(){return saving;}
    public String failure(){return failure;}
    public synchronized void save(boolean on,boolean value){
        if(!loaded||saving)return;
        saving=true;queued=new boolean[]{on,value};notifyAll();
    }
    private void work(){
        try{
            if(Files.exists(file,LinkOption.NOFOLLOW_LINKS)){
                if(Files.isSymbolicLink(file)||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>64)throw new IOException("Invalid lane assist file");
                Matcher value=Pattern.compile("enabled=(true|false)\nactive=(true|false)\n").matcher(new String(Files.readAllBytes(file),StandardCharsets.US_ASCII));
                if(!value.matches())throw new IOException("Invalid lane assist preference");
                boolean state=Boolean.parseBoolean(value.group(2));boolean on=Boolean.parseBoolean(value.group(1));
                active=state;enabled=on;
            }
        }catch(IOException problem){failure="Preference not loaded";System.err.println("[LANE ASSIST] "+problem);}
        loaded=true;
        for(;;){
            boolean[] next;
            synchronized(this){while(queued==null)try{wait();}catch(InterruptedException done){return;}next=queued;queued=null;}
            Path temporary=null;
            try{
                Path parent=file.toAbsolutePath().getParent();Files.createDirectories(parent);
                if(Files.isSymbolicLink(file))throw new IOException("Symbolic lane assist file");
                temporary=Files.createTempFile(parent,".lane-assist-",".tmp");
                try(FileOutputStream out=new FileOutputStream(temporary.toFile())){
                    out.write(("enabled="+next[0]+"\nactive="+next[1]+"\n").getBytes(StandardCharsets.US_ASCII));out.getFD().sync();
                }
                Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                active=next[1];enabled=next[0];failure=null;
            }catch(IOException problem){failure="Preference not saved";System.err.println("[LANE ASSIST] "+problem);}
            finally{if(temporary!=null)try{Files.deleteIfExists(temporary);}catch(IOException ignored){}saving=false;}
        }
    }
}

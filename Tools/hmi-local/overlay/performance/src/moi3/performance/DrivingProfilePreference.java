package moi3.performance;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.regex.*;

/** Atomic driving-profile memory; all disk access runs outside the HMI event thread. */
final class DrivingProfilePreference implements DrivingProfileMemory.Preference {
    private final Path file;
    private volatile boolean loaded,enabled,saving;
    private volatile int profile;
    private volatile String failure;
    private int[] queued;
    DrivingProfilePreference(Path file){
        this.file=file;
        Thread worker=new Thread(new Runnable(){public void run(){work();}},"HMI+ driving profile memory");
        worker.setDaemon(true);worker.start();
    }
    static Path file(){
        String explicit=System.getProperty("moi3.drivingprofile.settings.file","");
        if(!explicit.isEmpty())return Paths.get(explicit);
        return Boolean.getBoolean("moi3.oncar")?Paths.get("/vw/moi3-hmi-trial/driving-profile.properties"):
            Paths.get(System.getProperty("moi3.local.root","")+"/tmp/driving-profile.properties");
    }
    public boolean loaded(){return loaded;}
    public boolean enabled(){return enabled;}
    public int profile(){return profile;}
    public boolean saving(){return saving;}
    public String failure(){return failure;}
    public synchronized void save(boolean on,int value){
        if(!loaded||saving)return;
        if(value<0||value>19||on&&value==0)throw new IllegalArgumentException("Invalid remembered driving profile");
        saving=true;queued=new int[]{on?1:0,value};notifyAll();
    }
    private void work(){
        try{
            if(Files.exists(file,LinkOption.NOFOLLOW_LINKS)){
                if(Files.isSymbolicLink(file)||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>64)throw new IOException("Invalid driving profile file");
                Matcher value=Pattern.compile("enabled=(true|false)\nprofile=([0-9]{1,2})\n").matcher(new String(Files.readAllBytes(file),StandardCharsets.US_ASCII));
                if(!value.matches())throw new IOException("Invalid driving profile preference");
                int id=Integer.parseInt(value.group(2));boolean on=Boolean.parseBoolean(value.group(1));
                if(id>19||on&&id==0)throw new IOException("Invalid remembered driving profile");
                profile=id;enabled=on;
            }
        }catch(IOException problem){failure="Driving profile memory not loaded";System.err.println("[DRIVING PROFILE] "+problem);}
        loaded=true;
        for(;;){
            int[] next;
            synchronized(this){while(queued==null)try{wait();}catch(InterruptedException done){return;}next=queued;queued=null;}
            Path temporary=null;
            try{
                Path parent=file.toAbsolutePath().getParent();Files.createDirectories(parent);
                if(Files.isSymbolicLink(file))throw new IOException("Symbolic driving profile file");
                temporary=Files.createTempFile(parent,".driving-profile-",".tmp");
                try(FileOutputStream out=new FileOutputStream(temporary.toFile())){
                    out.write(("enabled="+(next[0]==1)+"\nprofile="+next[1]+"\n").getBytes(StandardCharsets.US_ASCII));out.getFD().sync();
                }
                Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                profile=next[1];enabled=next[0]==1;failure=null;
            }catch(IOException problem){failure="Driving profile memory not saved";System.err.println("[DRIVING PROFILE] "+problem);}
            finally{if(temporary!=null)try{Files.deleteIfExists(temporary);}catch(IOException ignored){}saving=false;}
        }
    }
}

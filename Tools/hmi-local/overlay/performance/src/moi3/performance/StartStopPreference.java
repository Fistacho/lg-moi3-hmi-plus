package moi3.performance;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** One atomic, durable preference; filesystem work never runs on the HMI event thread. */
final class StartStopPreference implements StartStopMemory.Preference {
    private final Path file;
    private final boolean disableMode;
    private volatile boolean loaded,value,saving;
    private volatile String failure;
    private Boolean queued;

    StartStopPreference(Path file){this(file,false);}
    StartStopPreference(Path file,boolean disableMode){
        this.file=file;this.disableMode=disableMode;
        Thread worker=new Thread(new Runnable(){public void run(){work();}},"HMI+ stop/start preference");
        worker.setDaemon(true);worker.start();
    }
    static Path file(){
        String explicit=System.getProperty("moi3.startstop.settings.file","");
        if(!explicit.isEmpty())return Paths.get(explicit);
        return Boolean.getBoolean("moi3.oncar")?Paths.get("/vw/moi3-hmi-trial/start-stop.properties"):
            Paths.get(System.getProperty("moi3.local.root","")+"/tmp/start-stop.properties");
    }
    public boolean loaded(){return loaded;}
    public boolean disabled(){return value;}
    boolean enabled(){return value;}
    public boolean saving(){return saving;}
    public String failure(){return failure;}
    public synchronized void save(boolean value){
        if(!loaded||saving)return;
        saving=true;queued=Boolean.valueOf(value);notifyAll();
    }
    private void work(){
        try{
            if(Files.exists(file,LinkOption.NOFOLLOW_LINKS)){
                if(Files.isSymbolicLink(file)||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>64)throw new IOException("Invalid preference file");
                String value=new String(Files.readAllBytes(file),StandardCharsets.US_ASCII);
                if(disableMode){
                    if(value.equals("disabled=true\n"))this.value=true;
                    else if(value.equals("disabled=false\n"))this.value=false;
                    else if(value.equals("enabled=true\n"))this.value=false;
                    else if(value.equals("enabled=false\n"))this.value=true;
                    else throw new IOException("Invalid preference value");
                }else if(value.equals("enabled=true\n"))this.value=true;
                else if(value.equals("enabled=false\n"))this.value=false;
                else throw new IOException("Invalid preference value");
            }
        }catch(IOException problem){failure="Preference not loaded";System.err.println("[START STOP] "+problem);}
        loaded=true;
        for(;;){
            boolean value;
            synchronized(this){
                while(queued==null)try{wait();}catch(InterruptedException done){return;}
                value=queued.booleanValue();queued=null;
            }
            Path temporary=null;
            try{
                Path parent=file.toAbsolutePath().getParent();Files.createDirectories(parent);
                if(Files.isSymbolicLink(file))throw new IOException("Symbolic preference file");
                temporary=Files.createTempFile(parent,".start-stop-",".tmp");
                try(FileOutputStream out=new FileOutputStream(temporary.toFile())){
                    out.write(((disableMode?"disabled=":"enabled=")+value+"\n").getBytes(StandardCharsets.US_ASCII));out.getFD().sync();
                }
                Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                this.value=value;failure=null;
            }catch(IOException problem){failure="Preference not saved";System.err.println("[START STOP] "+problem);}
            finally{
                if(temporary!=null)try{Files.deleteIfExists(temporary);}catch(IOException ignored){}
                saving=false;
            }
        }
    }
}

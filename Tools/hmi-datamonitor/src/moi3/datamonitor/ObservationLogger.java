package moi3.datamonitor;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.LongSupplier;

/**
 * Bounded observation logger for the live DSI / ASL declarations (see OBSERVATION-LOGGER.md).
 *
 * AUTO mode (default): a limited campaign that needs no SSH. Once the catalogue is loaded, the home screen is up and uptime is at
 * least 90 s, it sweeps the vehicle declaration groups (dynamics groups first) one dwell each, appends every completed group
 * window to one file per boot in {@code /vw/moi3-hmi-observations/} and keeps a small cursor file so the sweep continues across
 * reboots until every group was observed once (then it stays idle unless the RERUN marker is created). Kill switch: a file
 * named DISABLE in that directory. MANUAL mode: the old marker file in /tmp arms an ad-hoc run into the /tmp TSV.
 * Never polls, never keeps files open, swallows all I/O errors, bounded in size, files, time and free space.
 */
final class ObservationLogger {
    static final String MARKER="moi3-datamonitor-log.enable",OUTPUT="moi3-datamonitor-observations.tsv",DIRECTORY="moi3-hmi-observations";
    /** Dynamics patterns, most wanted first; matched at word starts / camelCase humps of group, owner and declaration names. */
    static final String[] PRIORITY={"acceleration","accel","lateral","longitudinal","yaw","steering","wheel angle","wheelangle","boost",
        "charge pressure","chargepressure","power","torque","engine","drivetrain","sport","offroad","carkombi","drivingcharacteristics",
        "statistics","eco","hybrid","e_traction","etraction","bordcomputer","boardcomputer","car vehicle states","carvehiclestates","vehicle states"};
    static final long CHECK_MS=5000,DWELL_MS=15000,PRIORITY_DWELL_MS=7000,MAX_RUN_MS=60L*60000,MAX_BYTES=2000000;
    static final long MIN_UPTIME_MS=90000,MAX_BOOT_MS=120L*60000,FILE_CAP=1000000,TOTAL_CAP=4000000,MIN_FREE=100L<<20;
    static final int MAX_FILES=12,MAX_ATTEMPTS=3;
    static final String FILE_PREFIX="observations-",STATE="state.tsv",DISABLE="DISABLE",RERUN="RERUN";
    private static final String HEADER="uptime_s\tid\tlayer\tdomain\towner\tname\tstate\traw\tunit\tcount\tmin\tmax\tflags\n";
    private static final int NONE=0,AUTO=1,MANUAL=2;

    private static final class Group {
        final String key;final List<Catalog.Entry> entries;final int priority;int attempts;boolean seen;
        Group(String key,List<Catalog.Entry> entries,int priority){this.key=key;this.entries=entries;this.priority=priority;}
        boolean complete(){return seen||attempts>=MAX_ATTEMPTS;}
        long dwell(){return priority<PRIORITY.length?PRIORITY_DWELL_MS:DWELL_MS;}
    }

    private final SignalBook book;private final List<Group> groups=new ArrayList<Group>();
    private final Path marker,output,base,fallback;private final String bootId,release;
    /** Test hooks. */
    LongSupplier uptimeMs=ObservationLogger::procUptimeMs;long minFree=MIN_FREE,maxBootMs=MAX_BOOT_MS;
    private int mode=NONE,index,cycles;private boolean paused,manualLatched,autoLatched,doneKnown,persistent;
    private long runStart,windowStart,lastCheck=Long.MIN_VALUE,written,sweepMs;
    private Path dir,bootFile,target;private String pending;private boolean stateLoaded;

    ObservationLogger(Catalog catalog,SignalBook book,Path marker,Path output){this(catalog,book,marker,output,null,null,null,null);}
    ObservationLogger(Catalog catalog,SignalBook book,Path marker,Path output,Path base,Path fallback,String bootId,String release) {
        this.book=book;this.marker=marker;this.output=output;this.base=base;this.fallback=fallback;
        this.bootId=bootId!=null?bootId:readBootId();this.release=release!=null?release:releaseId();
        Map<String,List<Catalog.Entry>> byKey=new TreeMap<String,List<Catalog.Entry>>();
        for(Catalog.Entry e:catalog.entries)
            if(e.vehicle&&("DSI".equals(e.layer)||"ASL client API".equals(e.layer)))byKey.computeIfAbsent(e.group(),k->new ArrayList<Catalog.Entry>()).add(e);
        for(Map.Entry<String,List<Catalog.Entry>> g:byKey.entrySet()) {
            boolean data=false;for(Catalog.Entry e:g.getValue())if(!e.provider)data=true;
            if(data)groups.add(new Group(g.getKey(),Collections.unmodifiableList(g.getValue()),priority(g.getKey(),g.getValue())));
        }
        // Stable: priority groups first (pattern order), then the rest alphabetically (TreeMap order is kept by the stable sort).
        Collections.sort(groups,(a,b)->Integer.compare(a.priority,b.priority));
    }
    int groups(){return groups.size();}
    boolean active(){return mode!=NONE;}
    boolean auto(){return mode==AUTO;}
    boolean done(){return doneKnown;}
    Path file(){return bootFile;}
    List<String> order(){List<String> o=new ArrayList<String>();for(Group g:groups)o.add(g.key);return o;}

    private static int priority(String key,List<Catalog.Entry> entries) {
        int best=PRIORITY.length;
        for(int i=0;i<PRIORITY.length&&best==PRIORITY.length;i++) {
            if(hit(key,PRIORITY[i])){best=i;break;}
            for(Catalog.Entry e:entries)if(hit(e.owner,PRIORITY[i])||hit(e.name,PRIORITY[i])){best=i;break;}
        }
        return best;
    }
    private static boolean hit(String text,String pattern) {
        for(int i=0;i+pattern.length()<=text.length();i++)
            if(text.regionMatches(true,i,pattern,0,pattern.length())&&boundary(text,i))return true;
        return false;
    }
    private static boolean boundary(String text,int i){return i==0||!Character.isLetter(text.charAt(i-1))||Character.isUpperCase(text.charAt(i));}

    /** Declarations that should currently be observed on behalf of the logger; empty when idle or when the monitor owns the sources. */
    List<Catalog.Entry> window(long now,boolean busy,boolean ready) {
        try {
            if(lastCheck==Long.MIN_VALUE||now-lastCheck>=CHECK_MS){lastCheck=now;check(now,ready);}
            if(mode==NONE)return Collections.emptyList();
            if(busy){if(!paused){flush(now,false);paused=true;}return Collections.emptyList();}
            if(paused){paused=false;windowStart=now;}
            if(mode==MANUAL&&(now-runStart>=MAX_RUN_MS||written>=MAX_BYTES)){
                flush(now,false);manualLatched=true;mode=NONE;line("# stopped: "+(written>=MAX_BYTES?"size cap":"time cap")+"; remove the marker to re-arm\n");return Collections.emptyList();
            }
            if(mode==AUTO&&sweepMs>=maxBootMs){stopAuto(now,"sweep time cap for this boot");return Collections.emptyList();}
            if(groups.isEmpty())return Collections.<Catalog.Entry>emptyList();
            if(now-windowStart>=groups.get(index).dwell()){
                flush(now,true);
                if(mode==NONE)return Collections.emptyList();
                advance();windowStart=now;
                if(mode==NONE)return Collections.emptyList();
            }
            return groups.get(index).entries;
        }catch(RuntimeException error){mode=NONE;return Collections.emptyList();}
    }

    private void check(long now,boolean ready) {
        boolean manual=Files.exists(marker);
        if(!manual)manualLatched=false;
        if(manual&&mode!=MANUAL&&!manualLatched){if(mode!=NONE){if(!paused)flush(now,false);line("# stopped: manual marker takes over\n");mode=NONE;}startManual(now);return;}
        if(!manual&&mode==MANUAL){if(!paused)flush(now,false);mode=NONE;line("# stopped: marker removed\n");}
        if(mode==AUTO){
            if(disabled()){if(!paused)flush(now,false);stopAuto(now,"DISABLE present");autoLatched=false;}
            else if(persistent&&dir.toFile().getUsableSpace()<minFree){if(!paused)flush(now,false);stopAuto(now,"free space below "+(minFree>>20)+" MB");}
            return;
        }
        if(mode==NONE&&!manual&&base!=null&&!autoLatched)tryAuto(now,ready);
    }

    private boolean disabled(){return (base!=null&&Files.exists(base.resolve(DISABLE)))||(dir!=null&&Files.exists(dir.resolve(DISABLE)))||(fallback!=null&&Files.exists(fallback.resolve(DISABLE)));}

    private void startManual(long now) {
        mode=MANUAL;paused=false;index=0;cycles=0;runStart=now;windowStart=now;written=0;target=output;
        long size=0;try{if(Files.exists(output))size=Files.size(output);}catch(Exception ignored){}
        written=size;pending=(size==0?HEADER:"")+"# boot "+bootId+" release "+release+"\n# run start groups="+groups.size()+" dwell_ms="+DWELL_MS+" manual\n";
    }

    private void tryAuto(long now,boolean ready) {
        if(!ready||uptimeMs.getAsLong()<MIN_UPTIME_MS||groups.isEmpty())return;
        if(disabled())return;
        if(dir==null&&!resolveDir())return;
        if(doneKnown){
            if(!Files.exists(dir.resolve(RERUN)))return;
            doneKnown=false;stateLoaded=false;for(Group g:groups){g.seen=false;g.attempts=0;}
            try{Files.deleteIfExists(dir.resolve(RERUN));Files.deleteIfExists(dir.resolve(STATE));}catch(Exception ignored){}
        }
        if(!stateLoaded){loadState();stateLoaded=true;}
        if(doneKnown)return;
        if(persistent&&dir.toFile().getUsableSpace()<minFree){autoLatched=true;System.err.println("[OBSERVATION LOGGER] free space below "+(minFree>>20)+" MB, not starting");return;}
        if(bootFile==null)bootFile=dir.resolve(FILE_PREFIX+bootId.replace("-","").substring(0,Math.min(8,bootId.replace("-","").length()))+"-"+(uptimeMs.getAsLong()/1000)+".tsv");
        int next=pending(-1);
        if(next<0){finish();return;}
        long size=0;try{if(Files.exists(bootFile))size=Files.size(bootFile);}catch(Exception ignored){}
        mode=AUTO;paused=false;index=next;target=bootFile;written=size;windowStart=now;runStart=now;
        pending=(size==0?HEADER:"")+"# boot "+bootId+" release "+release+"\n# run start groups="+groups.size()+" pending="+pendingCount()+" cursor="+groups.get(index).key+"\n";
        prune();
    }

    /** Picks the persistent directory once, falling back to /tmp with a one-line diagnostic. */
    private boolean resolveDir() {
        String why="no base directory";
        try{Files.createDirectories(base);if(Files.isDirectory(base)&&Files.isWritable(base)){probe(base);dir=base;persistent=true;return true;}why="not writable: "+base;}
        catch(Exception e){why=String.valueOf(e);}
        System.err.println("[OBSERVATION LOGGER] persistent dir unavailable: "+why+(fallback==null?"":"; falling back to "+fallback));
        if(fallback==null){autoLatched=true;return false;}
        try{Files.createDirectories(fallback);if(Files.isDirectory(fallback)&&Files.isWritable(fallback)){dir=fallback;persistent=false;return true;}}catch(Exception ignored){}
        autoLatched=true;return false;
    }
    private static void probe(Path directory)throws Exception{Path p=directory.resolve(".probe");Files.write(p,new byte[0]);Files.delete(p);}

    private int pending(int after) {
        for(int i=after+1;i<groups.size();i++)if(!groups.get(i).complete())return i;
        for(int i=0;i<=after&&i<groups.size();i++)if(!groups.get(i).complete())return i;
        return -1;
    }
    private int pendingCount(){int n=0;for(Group g:groups)if(!g.complete())n++;return n;}

    private void advance() {
        if(mode==AUTO){
            int next=pending(index);
            if(next<0){finish();return;}
            index=next;
        }else{
            index++;if(index>=groups.size()){index=0;cycles++;line("# cycle "+cycles+" complete\n");}
        }
    }

    private void finish() {
        mode=NONE;doneKnown=true;saveState();
        line("# cycle complete: every group observed or tried "+MAX_ATTEMPTS+" times; idle until "+RERUN+" is created\n");
    }
    private void stopAuto(long now,String why){mode=NONE;autoLatched=true;line("# stopped: "+why+"\n");}

    /** Builds the current window; on completion marks the group, appends once and rewrites the cursor file. */
    private void flush(long now,boolean complete) {
        if(groups.isEmpty()||index>=groups.size())return;
        Group group=groups.get(index);int seen=0;StringBuilder out=new StringBuilder();long up=uptimeMs.getAsLong()/1000;
        for(Catalog.Entry e:group.entries) {
            SignalBook.Signal s=book.signal(e.id);if(s==null||s.count==0)continue;seen++;
            out.append(up).append('\t').append(e.id).append('\t').append(e.layer).append('\t').append(e.domain).append('\t')
                .append(e.owner.substring(e.owner.lastIndexOf('.')+1)).append('\t').append(e.name).append('\t').append(s.state(now)).append('\t')
                .append(clean(s.raw)).append('\t').append(clean(s.unit)).append('\t').append(s.count).append('\t')
                .append(s.minimum==null?"":s.minimum).append('\t').append(s.maximum==null?"":s.maximum).append('\t').append(clean(s.flags)).append('\n');
        }
        out.insert(0,"# window "+group.key+" declared="+group.entries.size()+" observed="+seen+(complete?"":" (partial)")+"\n");
        if(mode==AUTO&&complete){group.attempts++;if(seen>0)group.seen=true;sweepMs+=Math.max(0,now-windowStart);}
        if(mode==AUTO&&!room(out.length())){mode=NONE;autoLatched=true;line("# stopped: per-file cap\n");return;}
        line(out.toString());
        if(mode==AUTO){saveState();prune();}
    }

    private boolean room(int extra){return written+extra<=FILE_CAP;}

    private void line(String text) {
        try {
            if(target==null)return;
            if(pending!=null){text=pending+text;pending=null;}
            byte[] bytes=text.getBytes(StandardCharsets.UTF_8);
            if(mode!=AUTO&&written+bytes.length>MAX_BYTES+4096)return;
            Files.write(target,bytes,StandardOpenOption.CREATE,StandardOpenOption.APPEND);written+=bytes.length;
        }catch(Exception ignored){}
    }

    private void loadState() {
        try {
            Path state=dir.resolve(STATE);if(!Files.isRegularFile(state))return;
            Map<String,Group> byKey=new HashMap<String,Group>();for(Group g:groups)byKey.put(g.key,g);
            for(String l:Files.readAllLines(state,StandardCharsets.UTF_8)) {
                String[] p=l.split("\t");
                if(p.length>=2&&"done".equals(p[0])){doneKnown="1".equals(p[1]);}
                else if(p.length>=4&&"g".equals(p[0])){Group g=byKey.get(p[1]);if(g!=null){try{g.attempts=Integer.parseInt(p[2]);}catch(NumberFormatException ignored){}g.seen="1".equals(p[3]);}}
            }
        }catch(Exception ignored){}
    }
    private void saveState() {
        try {
            StringBuilder s=new StringBuilder("done\t").append(doneKnown?1:0).append('\n');
            for(Group g:groups)if(g.attempts>0||g.seen)s.append("g\t").append(g.key).append('\t').append(g.attempts).append('\t').append(g.seen?1:0).append('\n');
            Path tmp=dir.resolve(STATE+".tmp");Files.write(tmp,s.toString().getBytes(StandardCharsets.UTF_8));
            try{Files.move(tmp,dir.resolve(STATE),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(Exception e){Files.move(tmp,dir.resolve(STATE),StandardCopyOption.REPLACE_EXISTING);}
        }catch(Exception ignored){}
    }

    /** Keeps at most 12 per-boot files and 4 MB in total; deletes the oldest first, never the current file. */
    private void prune() {
        try {
            File[] all=dir.toFile().listFiles((d,n)->n.startsWith(FILE_PREFIX)&&n.endsWith(".tsv"));if(all==null)return;
            List<File> old=new ArrayList<File>();long total=0;
            for(File f:all){total+=f.length();if(bootFile==null||!f.getName().equals(bootFile.getFileName().toString()))old.add(f);}
            File st=dir.resolve(STATE).toFile();if(st.isFile())total+=st.length();
            Collections.sort(old,(a,b)->a.lastModified()!=b.lastModified()?Long.compare(a.lastModified(),b.lastModified()):a.getName().compareTo(b.getName()));
            int count=all.length;
            while(!old.isEmpty()&&(count>MAX_FILES||total>TOTAL_CAP)){File f=old.remove(0);long len=f.length();if(f.delete()){total-=len;count--;}}
        }catch(Exception ignored){}
    }

    private static String clean(String value){return value==null?"":value.replace('\t',' ').replace('\n',' ').replace('\r',' ');}
    private static long procUptimeMs() {
        try{String s=new String(Files.readAllBytes(Paths.get("/proc/uptime")),StandardCharsets.US_ASCII).trim();return (long)(Double.parseDouble(s.substring(0,s.indexOf(' ')))*1000);}
        catch(Exception e){return System.nanoTime()/1000000;}
    }
    private static String readBootId() {
        try{String s=new String(Files.readAllBytes(Paths.get("/proc/sys/kernel/random/boot_id")),StandardCharsets.US_ASCII).trim();if(!s.isEmpty())return s;}catch(Exception ignored){}
        return "00000000-unknown";
    }
    private static String releaseId() {
        String p=System.getProperty("moi3.release");if(p!=null&&!p.isEmpty())return p;
        try{
            Path r=Paths.get("/vw/moi3-hmi-persistent/RELEASE");if(Files.isRegularFile(r)){String s=new String(Files.readAllBytes(r),StandardCharsets.UTF_8).trim();if(!s.isEmpty())return s.split("\\s+")[0];}
            java.net.URL u=ObservationLogger.class.getProtectionDomain().getCodeSource().getLocation();File f=new File(u.toURI());
            return f.getName()+"-"+Long.toHexString(f.length()^f.lastModified());
        }catch(Throwable ignored){}
        return "unknown";
    }
}

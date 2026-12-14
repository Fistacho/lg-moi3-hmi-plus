package moi3.performance;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Independent destination preferences; never added to the phone's frozen schema. */
final class MapSourceSettings {
    static final int CLUSTER=117,TILE=118;
    private static int cluster=1,tile=0;
    private static byte[] loadedFile;
    private static boolean loaded;
    private MapSourceSettings(){}
    static boolean owns(int kind){return kind==CLUSTER||kind==TILE;}
    static Path path(){
        String explicit=System.getProperty("moi3.map.sources.file","");
        if(!explicit.isEmpty())return Paths.get(explicit);
        String settings=System.getProperty("moi3.cluster.settings.file","");
        if(!settings.isEmpty())return Paths.get(settings).resolveSibling("map-sources.ini");
        return Paths.get(Boolean.getBoolean("moi3.oncar")?"/vw/moi3-hmi-trial/map-sources.ini":System.getProperty("moi3.local.root","")+"/tmp/map-sources.ini");
    }
    static String label(int kind){return TileText.text(kind==CLUSTER?"maps.clusterSource":"maps.tileSource");}
    static String option(int index){return TileText.text(index==0?"maps.native":"maps.androidAuto");}
    static synchronized int selected(int kind){load();return kind==CLUSTER?cluster:tile;}
    static synchronized void reload(){loaded=false;load();}
    private static byte[] read(Path file)throws IOException{
        if(Files.isSymbolicLink(file)||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))throw new IOException("Invalid source settings file");
        try(InputStream in=Files.newInputStream(file)){
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[128];int n;
            while((n=in.read(b))!=-1){if(out.size()+n>512)throw new IOException("Source settings too large");out.write(b,0,n);}
            return out.toByteArray();
        }
    }
    static int[] parse(byte[] bytes){
        if(bytes.length>512)throw new IllegalArgumentException("Source settings too large");
        int[] next={1,0};Set<String> seen=new HashSet<String>();
        for(byte b:bytes)if(b==0||b<0)throw new IllegalArgumentException("Invalid source bytes");
        for(String raw:new String(bytes,StandardCharsets.US_ASCII).split("\n",-1)){
            String line=raw.split("[#;]",2)[0].trim();if(line.isEmpty())continue;
            String[] kv=line.split("=",-1);if(kv.length!=2)throw new IllegalArgumentException("Invalid source line");
            String key=kv[0].trim(),value=kv[1].trim();int at=key.equals("cluster")?0:key.equals("navigation_tile")?1:-1;
            if(at<0||!seen.add(key)||!value.equals("android_auto")&&!value.equals("native_navigation"))throw new IllegalArgumentException("Invalid map source");
            next[at]=value.equals("android_auto")?1:0;
        }
        if(seen.size()!=2)throw new IllegalArgumentException("Both map sources required");return next;
    }
    private static void load(){
        if(loaded)return;loaded=true;loadedFile=null;
        try{Path file=path();if(Files.exists(file,LinkOption.NOFOLLOW_LINKS)){byte[] b=read(file);int[] next=parse(b);cluster=next[0];tile=next[1];loadedFile=b;}
            else{cluster=1;tile=0;}}
        catch(IOException|IllegalArgumentException failure){System.err.println("[MAP SOURCES] Keeping previous sources: "+failure);}
    }
    static synchronized boolean select(int kind,int index)throws IOException{
        load();if(!owns(kind)||index<0||index>1)return false;if(selected(kind)==index)return false;
        Path file=path(),parent=file.toAbsolutePath().getParent();byte[] current=Files.exists(file,LinkOption.NOFOLLOW_LINKS)?read(file):null;
        if(!Arrays.equals(current,loadedFile))throw new IOException("reopen settings; sources changed");
        int nextCluster=kind==CLUSTER?index:cluster,nextTile=kind==TILE?index:tile;
        byte[] bytes=("cluster="+(nextCluster==1?"android_auto":"native_navigation")+"\nnavigation_tile="+(nextTile==1?"android_auto":"native_navigation")+"\n").getBytes(StandardCharsets.US_ASCII);
        Files.createDirectories(parent);Path temp=Files.createTempFile(parent,".map-sources-",".ini");
        try{try(FileOutputStream out=new FileOutputStream(temp.toFile())){out.write(bytes);out.getFD().sync();}
            Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }finally{Files.deleteIfExists(temp);}
        cluster=nextCluster;tile=nextTile;loadedFile=bytes;return true;
    }
}

package moi3.oncar;

import java.io.*;
import java.lang.reflect.*;
import java.net.JarURLConnection;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.*;

/** Startup-only, ordered module registry. All callbacks run on the HMI event thread. */
final class ModuleRegistry {
    static final class Module {
        final String id;final Method tick;boolean disabled;
        Module(String id,Method tick){this.id=id;this.tick=tick;}
    }
    private final List<Module> modules;
    ModuleRegistry(List<Module> modules){this.modules=modules;}
    static String hash(Path path)throws Exception {
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(InputStream input=Files.newInputStream(path)) {
            byte[] bytes=new byte[16384];int length;
            while((length=input.read(bytes))!=-1)digest.update(bytes,0,length);
        }
        StringBuilder result=new StringBuilder();for(byte b:digest.digest())result.append(String.format("%02x",b&255));
        return result.toString();
    }
    private static String required(Properties config,String key) {
        String value=config.getProperty(key,"").trim();
        if(value.isEmpty())throw new IllegalArgumentException("Missing module setting: "+key);
        return value;
    }
    static ModuleRegistry load(Path file)throws Exception {
        file=file.toRealPath();Path root=file.getParent();Properties config=new Properties();
        String expected=System.getProperty("moi3.oncar.modulesSha256");
        if(expected!=null&&!hash(file).equals(expected))throw new IllegalArgumentException("Module configuration hash mismatch");
        try(InputStream input=Files.newInputStream(file)){config.load(input);}
        if(!"1".equals(config.getProperty("format")))throw new IllegalArgumentException("Unsupported module configuration");
        String ids=required(config,"modules");
        Set<String> names=new HashSet<String>(),classes=new HashSet<String>();
        List<Module> loaded=new ArrayList<Module>();
        for(String id:ids.split(",",-1)) {
            if(!id.matches("[a-z][a-z0-9-]{0,47}")||!names.add(id))throw new IllegalArgumentException("Invalid/duplicate module ID: "+id);
            Path jar=root.resolve(required(config,id+".jar")).toRealPath();
            if(!jar.startsWith(root))throw new IllegalArgumentException("Module outside configured root: "+id);
            if(!hash(jar).equals(required(config,id+".sha256")))throw new IllegalArgumentException("Module hash mismatch: "+id);
            String entry;
            try(JarFile archive=new JarFile(jar.toFile())) {
                Attributes attrs=archive.getManifest().getMainAttributes();
                if(!id.equals(attrs.getValue("Moi3-Module-Id"))||!"1".equals(attrs.getValue("Moi3-Module-Api")))
                    throw new IllegalArgumentException("Module metadata mismatch: "+id);
                String requires=attrs.getValue("Moi3-Module-Requires");
                if(requires!=null&&!requires.trim().isEmpty())for(String dependency:requires.split(",",-1))
                    if(!dependency.matches("[a-z][a-z0-9-]{0,47}")||!Arrays.asList(ids.split(",")).contains(dependency)||dependency.equals(id))
                        throw new IllegalArgumentException("Missing/invalid module dependency: "+id+" -> "+dependency);
                entry=attrs.getValue("Moi3-Module-Class");
                Set<String> overrides=new HashSet<String>();
                String declared=attrs.getValue("Moi3-Module-Overrides");
                if(declared!=null&&!declared.isEmpty())overrides.addAll(Arrays.asList(declared.split(",")));
                Set<String> foundOverrides=new HashSet<String>();
                for(Enumeration<JarEntry> entries=archive.entries();entries.hasMoreElements();) {
                    JarEntry item=entries.nextElement();String name=item.getName();if(!name.endsWith(".class"))continue;
                    if(name.startsWith("moi3/oncar/")||name.startsWith("java/")||name.startsWith("javax/")||name.startsWith("sun/")||name.startsWith("jdk/")||name.startsWith("org/osgi/")||!classes.add(name))
                        throw new IllegalArgumentException("Reserved/duplicate module class: "+name);
                    if(name.startsWith("de/vw/")||name.startsWith("org/dsi/")||name.startsWith("com/lge/")) {
                        if(!overrides.contains(name))throw new IllegalArgumentException("Undeclared supplier override: "+name);
                        foundOverrides.add(name);
                    }
                    try(DataInputStream input=new DataInputStream(archive.getInputStream(item))) {
                        if(input.readInt()!=0xcafebabe)throw new IllegalArgumentException("Invalid class: "+name);
                        input.readUnsignedShort();if(input.readUnsignedShort()>52)throw new IllegalArgumentException("Module requires newer Java: "+name);
                    }
                }
                if(!foundOverrides.equals(overrides))throw new IllegalArgumentException("Override declaration differs from contents: "+id);
                if(entry==null||archive.getJarEntry(entry.replace('.','/')+".class")==null)
                    throw new IllegalArgumentException("Entry class is not owned by module: "+id);
            }
            Class<?> type=Class.forName(entry,false,OnCarMain.class.getClassLoader());
            JarURLConnection source=(JarURLConnection)type.getResource("/"+entry.replace('.','/')+".class").openConnection();
            if(!Paths.get(source.getJarFileURL().toURI()).toRealPath().equals(jar))
                throw new IllegalArgumentException("Entry class resolved from another JAR: "+id);
            Method tick=type.getMethod("tick");
            if(!Modifier.isStatic(tick.getModifiers())||tick.getReturnType()!=Void.TYPE)
                throw new IllegalArgumentException("Module must provide public static void tick(): "+id);
            loaded.add(new Module(id,tick));
            System.err.println("[ONCAR MODULE] Verified "+id+" -> "+jar+" entry="+entry);
        }
        return new ModuleRegistry(loaded);
    }
    void tick() {
        for(Module module:modules) {
            if(module.disabled)continue;
            try {module.tick.invoke(null);}
            catch(Throwable error) {
                module.disabled=true;
                Throwable cause=error instanceof InvocationTargetException?((InvocationTargetException)error).getCause():error;
                System.err.println("[ONCAR MODULE] Disabled "+module.id+" after callback failure: "+cause);
                cause.printStackTrace();
            }
        }
    }
}

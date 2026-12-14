package moi3.oncar;

import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

/** Pre-start discovery. Never runs factory main or initializes a module entry class. */
public final class ModuleDiscovery {
    private static final class Candidate {
        Path jar;String id,entry,hash;Set<String> classes=new HashSet<String>(),requires=new HashSet<String>();String error;
    }
    private static Candidate inspect(Path jar,String target)throws Exception {
        Candidate module=new Candidate();module.jar=jar;module.hash=ModuleRegistry.hash(jar);
        try(JarFile archive=new JarFile(jar.toFile())) {
            Attributes attrs=archive.getManifest().getMainAttributes();
            module.id=attrs.getValue("Moi3-Module-Id");module.entry=attrs.getValue("Moi3-Module-Class");
            if(module.id==null||!module.id.matches("[a-z][a-z0-9-]{0,47}"))throw new IllegalArgumentException("invalid module ID");
            if(!"1".equals(attrs.getValue("Moi3-Module-Api")))throw new IllegalArgumentException("unsupported module API");
            String declaredTarget=attrs.getValue("Moi3-Target-Main-SHA256");
            boolean experimental=target.matches("[a-f0-9]{64}")
                &&target.equals(System.getProperty("moi3.oncar.experimentalTargetSha256",""))
                &&declaredTarget!=null&&declaredTarget.matches("[a-f0-9]{64}")
                &&declaredTarget.equals(System.getProperty("moi3.oncar.referenceTargetSha256",""));
            if(!target.equals(declaredTarget)&&!experimental)throw new IllegalArgumentException("different factory build");
            if(!target.equals(declaredTarget))System.err.println("[ONCAR DISCOVERY] EXPERIMENTAL reference="+declaredTarget+" actual="+target+" module="+module.id);
            String requires=attrs.getValue("Moi3-Module-Requires");
            if(requires!=null&&!requires.trim().isEmpty())for(String id:requires.split(",",-1)){
                if(!id.matches("[a-z][a-z0-9-]{0,47}")||id.equals(module.id))throw new IllegalArgumentException("invalid module dependency: "+id);
                module.requires.add(id);
            }
            Set<String> overrides=new HashSet<String>(),found=new HashSet<String>();
            String declared=attrs.getValue("Moi3-Module-Overrides");
            if(declared!=null&&!declared.isEmpty())overrides.addAll(Arrays.asList(declared.split(",")));
            for(Enumeration<JarEntry> entries=archive.entries();entries.hasMoreElements();) {
                JarEntry item=entries.nextElement();String name=item.getName();if(!name.endsWith(".class"))continue;
                if(!module.classes.add(name))throw new IllegalArgumentException("duplicate class entry: "+name);
                if(name.startsWith("moi3/oncar/")||name.startsWith("java/")||name.startsWith("javax/")||name.startsWith("sun/")||name.startsWith("jdk/")||name.startsWith("org/osgi/"))
                    throw new IllegalArgumentException("reserved namespace: "+name);
                if(name.startsWith("de/vw/")||name.startsWith("org/dsi/")||name.startsWith("com/lge/")) {
                    if(!overrides.contains(name))throw new IllegalArgumentException("undeclared supplier override: "+name);
                    found.add(name);
                }
                try(DataInputStream input=new DataInputStream(archive.getInputStream(item))) {
                    if(input.readInt()!=0xcafebabe)throw new IllegalArgumentException("invalid class: "+name);
                    input.readUnsignedShort();if(input.readUnsignedShort()>52)throw new IllegalArgumentException("requires newer Java: "+name);
                }
            }
            if(!found.equals(overrides))throw new IllegalArgumentException("override declaration differs from contents");
            if(module.entry==null||!module.classes.contains(module.entry.replace('.','/')+".class"))
                throw new IllegalArgumentException("entry class not owned by module");
        }
        return module;
    }
    private static void write(Path path,String text)throws Exception {
        Path temp=Files.createTempFile(path.getParent(),"discovery-",".tmp");
        try {Files.write(temp,text.getBytes("UTF-8"));Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);}
        finally {Files.deleteIfExists(temp);}
    }
    private static void rejectMissingDependencies(List<Candidate> modules,List<String> report){
        boolean changed;do{changed=false;Set<String> available=new HashSet<String>();for(Candidate module:modules)if(module.error==null)available.add(module.id);
            for(Candidate module:modules)if(module.error==null&&!available.containsAll(module.requires)){
                module.error="missing/rejected dependency: "+module.requires;report.add("REJECTED "+module.id+": "+module.error);changed=true;
            }
        }while(changed);
    }
    public static void main(String[] args)throws Exception {
        if(args.length!=3)throw new IllegalArgumentException("Expected module-directory session-directory factory-main-jar");
        Path directory=Paths.get(args[0]).toRealPath(),session=Paths.get(args[1]).toAbsolutePath().normalize();
        if(Files.isSymbolicLink(session))throw new IllegalArgumentException("Session directory must not be a symlink");
        Files.createDirectories(session);session=session.toRealPath();
        if(session.startsWith(directory)||directory.startsWith(session))throw new IllegalArgumentException("Separate module and session directories required");
        Path snapshots=session.resolve("snapshots");
        if(Files.isSymbolicLink(snapshots))throw new IllegalArgumentException("Snapshot directory must not be a symlink");
        Files.createDirectories(snapshots);
        // Remove stale activation files first. Any unsuccessful scan must leave no old classpath.
        Files.deleteIfExists(session.resolve("classpath"));Files.deleteIfExists(session.resolve("modules.properties"));
        List<Path> jars=new ArrayList<Path>();List<String> report=new ArrayList<String>();
        try(DirectoryStream<Path> files=Files.newDirectoryStream(directory)) {
            for(Path file:files)if(file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")) {
                if(Files.isRegularFile(file)&&!Files.isSymbolicLink(file))jars.add(file);
                else report.add("REJECTED "+file.getFileName()+": expected regular non-symlink JAR");
            }
        }
        Collections.sort(jars,Comparator.comparing(p->p.getFileName().toString()));
        String target=ModuleRegistry.hash(Paths.get(args[2]));List<Candidate> modules=new ArrayList<Candidate>();
        for(Path source:jars) {
            Path copy=Files.createTempFile(snapshots,"candidate-",".jar");
            try {
                Files.copy(source,copy,StandardCopyOption.REPLACE_EXISTING);
                Candidate module=inspect(copy,target);
                Path snapshot=snapshots.resolve(module.id+"-"+module.hash+".jar");
                Files.move(copy,snapshot,StandardCopyOption.REPLACE_EXISTING);module.jar=snapshot;modules.add(module);
                report.add("CANDIDATE "+source.getFileName()+" id="+module.id);
            } catch(Exception error) {report.add("REJECTED "+source.getFileName()+": "+error);}
            finally {Files.deleteIfExists(copy);}
        }
        // Reject every participant in a conflict, rather than letting filename order choose a winner.
        for(int i=0;i<modules.size();i++)for(int j=i+1;j<modules.size();j++) {
            Candidate a=modules.get(i),b=modules.get(j);
            if(a.id.equals(b.id)||!Collections.disjoint(a.classes,b.classes)) {
                a.error="duplicate module ID/class with "+b.id;b.error="duplicate module ID/class with "+a.id;
            }
        }
        List<Candidate> accepted=new ArrayList<Candidate>();
        rejectMissingDependencies(modules,report);
        for(Candidate module:modules)if(module.error==null)accepted.add(module);else report.add("REJECTED "+module.id+": "+module.error);
        // Verify entry signatures using a temporary loader; no module code is initialized or called.
        URL[] urls=new URL[accepted.size()];for(int i=0;i<urls.length;i++)urls[i]=accepted.get(i).jar.toUri().toURL();
        try(URLClassLoader loader=new URLClassLoader(urls,OnCarMain.class.getClassLoader())) {
            for(Candidate module:accepted)try {
                Class<?> type=Class.forName(module.entry,false,loader);Method tick=type.getMethod("tick");
                JarURLConnection origin=(JarURLConnection)type.getResource("/"+module.entry.replace('.','/')+".class").openConnection();
                if(!Paths.get(origin.getJarFileURL().toURI()).toRealPath().equals(module.jar))
                    throw new IllegalArgumentException("entry resolves from another JAR");
                if(!Modifier.isPublic(type.getModifiers())||!Modifier.isStatic(tick.getModifiers())||tick.getReturnType()!=Void.TYPE)
                    throw new IllegalArgumentException("requires public class with public static void tick()");
            } catch(LinkageError|Exception error) {module.error=error.toString();report.add("REJECTED "+module.id+": "+error);}
        }
        rejectMissingDependencies(accepted,report);
        Properties config=new Properties();config.setProperty("format","1");StringBuilder ids=new StringBuilder(),classpath=new StringBuilder();
        for(Candidate module:accepted) {
            if(module.error!=null)continue;
            if(ids.length()>0){ids.append(',');classpath.append(':');}ids.append(module.id);classpath.append(module.jar);
            config.setProperty(module.id+".jar",session.relativize(module.jar).toString());config.setProperty(module.id+".sha256",module.hash);
            report.add("ACCEPTED "+module.id+" sha256="+module.hash);
        }
        config.setProperty("modules",ids.toString());
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();config.store(bytes,"Generated at boot; do not edit");
        write(session.resolve("modules.properties"),bytes.toString("ISO-8859-1"));
        write(session.resolve("config.sha256"),ModuleRegistry.hash(session.resolve("modules.properties"))+"\n");
        write(session.resolve("discovery-report.txt"),String.join("\n",report)+"\n");
        write(session.resolve("classpath"),classpath.length()==0?"":classpath+"\n");
        for(String line:report)System.err.println("[ONCAR DISCOVERY] "+line);
        System.err.println("[ONCAR DISCOVERY] Enabled modules: "+ids);
    }
}

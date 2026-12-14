package moi3.sound;

import de.vw.mib.asl.framework.api.persistence.ASLPersistenceFactory;
import de.vw.mib.asl.framework.api.persistence2.AbstractPersistable;
import de.vw.mib.asl.internal.sound.SoundPersistence;
import de.vw.mib.asl.sound.persistence.SoundSettingsRoot;
import java.lang.reflect.Field;

/** Read-only inspection of pinned .153 ownership/lock fields; all writes use OEM setters. */
final class OemPreferences implements Preferences.Access {
    private final Field instance=field(SoundPersistence.class,"instance");
    private final Field root=field(SoundPersistence.class,"persistence");
    private final Field owner=field(AbstractPersistable.class,"rootPersistable");
    private final Field tracked=field(AbstractPersistable.class,"isDirtyNotificationHandlingActivated");
    private final Field locked=field(AbstractPersistable.class,"isLocked");
    private static Field field(Class<?> type,String name){
        try{Field field=type.getDeclaredField(name);field.setAccessible(true);return field;}
        catch(Exception failure){throw new IllegalStateException("Unsupported OEM sound persistence layout",failure);}
    }
    private Object get(Field field,Object object){
        try{return field.get(object);}catch(Exception failure){throw new IllegalStateException("OEM sound persistence unavailable",failure);}
    }
    private SoundPersistence existing(){return (SoundPersistence)get(instance,null);}
    public boolean changing(){
        SoundPersistence persistence=existing();
        return persistence==null||persistence.isProfileChangeOngoing()||ASLPersistenceFactory.getPersistenceApi().getPersistenceSyncApi().isProfileChangeRunning();
    }
    public int profile(){return ASLPersistenceFactory.getPersistenceApi().getPersistenceSyncApi().getActiveProfile();}
    public Object record(){SoundPersistence persistence=existing();return persistence==null?null:get(root,persistence);}
    public boolean writable(Object record){
        return record instanceof AbstractPersistable&&get(owner,record)==record&&Boolean.TRUE.equals(get(tracked,record))&&!Boolean.TRUE.equals(get(locked,record));
    }
    public boolean read(Object record,boolean welcome){SoundSettingsRoot value=(SoundSettingsRoot)record;return welcome?value.isWelcomeSoundOn():value.isLeavingSoundOn();}
    public void write(Object record,boolean welcome,boolean value){
        SoundSettingsRoot target=(SoundSettingsRoot)record;
        if(welcome)target.setWelcomeSoundOn(value);else target.setLeavingSoundOn(value);
    }
}

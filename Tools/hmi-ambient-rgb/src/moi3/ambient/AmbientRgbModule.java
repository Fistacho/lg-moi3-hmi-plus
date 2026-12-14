package moi3.ambient;

import moi3.i18n.HmiLanguage;
public final class AmbientRgbModule {
    private static boolean announced;
    private static long languageRevision=-1;
    public static void tick(){
        HmiLanguage.tick();
        if(languageRevision!=HmiLanguage.revision()){languageRevision=HmiLanguage.revision();IndividualColor.refreshLanguage();}
        if(!announced){announced=true;System.out.println("[ambient-rgb] tester adapter installed; no automatic lighting writes");}
        if(!Boolean.getBoolean("moi3.oncar"))try{Class.forName("moi3.ambient.AmbientPreview").getMethod("tick").invoke(null);}catch(ClassNotFoundException absent){}catch(Exception failure){System.err.println("[ambient-preview] "+failure);}
    }
}

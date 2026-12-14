package moi3.performance;

import java.util.*;

/**
 * Parsed themes/&lt;id&gt;/theme.properties. Every dial value that differs between themes lives here.
 * Lookup order for a key: "&lt;gauge&gt;.&lt;key&gt;", "&lt;class&gt;.&lt;key&gt;", "&lt;key&gt;", then the caller's default.
 * Lengths are in design pixels (see design.size); colours are #RRGGBB or #AARRGGBB.
 */
final class ThemeStyle {
    private final Map<String,String> values,overrides;
    private ThemeStyle(Map<String,String> values,Map<String,String> overrides){this.values=values;this.overrides=overrides;}

    /** Copy whose keys win over every file level (gauge, class and global): the user options from the settings screen. */
    ThemeStyle withOverrides(Map<String,String> extra){return new ThemeStyle(values,new HashMap<String,String>(extra));}

    static ThemeStyle parse(String text){
        Map<String,String> map=new HashMap<String,String>();
        for(String line:text.split("\r?\n")){
            String trimmed=line.trim();
            if(trimmed.isEmpty()||trimmed.startsWith("#")||trimmed.startsWith("!"))continue;
            int eq=trimmed.indexOf('=');
            if(eq>0)map.put(trimmed.substring(0,eq).trim(),trimmed.substring(eq+1).trim());
        }
        return new ThemeStyle(map,new HashMap<String,String>());
    }

    boolean has(String key){return values.containsKey(key)||overrides.containsKey(key);}

    private String find(String gauge,String cls,String key){
        String over=overrides.get(key);if(over!=null)return over;
        String value=gauge==null?null:values.get(gauge+"."+key);
        if(value==null&&cls!=null)value=values.get(cls+"."+key);
        return value==null?values.get(key):value;
    }

    double num(String gauge,String cls,String key,double fallback){
        String value=find(gauge,cls,key);
        if(value==null)return fallback;
        try{return Double.parseDouble(value);}catch(NumberFormatException invalid){return fallback;}
    }

    int integer(String gauge,String cls,String key,int fallback){return (int)Math.round(num(gauge,cls,key,fallback));}

    boolean flag(String gauge,String cls,String key,boolean fallback){
        String value=find(gauge,cls,key);
        return value==null?fallback:value.equalsIgnoreCase("true")||value.equals("1")||value.equalsIgnoreCase("yes");
    }

    /** ARGB int; #RRGGBB is opaque. */
    int color(String gauge,String cls,String key,int fallback){
        String value=find(gauge,cls,key);
        return value==null?fallback:parseColor(value,fallback);
    }

    static int parseColor(String text,int fallback){
        String hex=text.startsWith("#")?text.substring(1):text;
        try{
            long parsed=Long.parseLong(hex,16);
            if(hex.length()==6)return (int)(0xFF000000L|parsed);
            if(hex.length()==8)return (int)parsed;
        }catch(NumberFormatException invalid){}
        return fallback;
    }
}

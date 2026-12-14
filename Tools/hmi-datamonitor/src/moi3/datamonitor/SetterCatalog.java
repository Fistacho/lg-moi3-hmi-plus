package moi3.datamonitor;

import java.io.*;
import java.util.*;

/** Exact setter declarations only. Browsing never resolves a service or invokes a method. */
final class SetterCatalog {
    static final class Entry {
        final String id,layer,domain,owner,name,descriptor,location,search;
        Entry(String[] row){id=row[0];layer=row[1];domain=row[2];owner=row[3];name=row[4];descriptor=row[5];location=row[6];search=String.join(" ",row).toLowerCase(Locale.ROOT);}
        String group(){return layer+" / "+domain;}
        String shortOwner(){return owner.substring(owner.lastIndexOf('.')+1);}
        String parameters(){
            List<String> out=new ArrayList<String>();int i=1;
            while(descriptor.charAt(i)!=')') {
                int arrays=0;while(descriptor.charAt(i)=='['){arrays++;i++;}
                char type=descriptor.charAt(i++);String value;
                if(type=='L'){int end=descriptor.indexOf(';',i);value=descriptor.substring(i,end).replace('/','.');i=end+1;
                    if("ASL".equals(layer)&&value.endsWith("$Response"))continue;
                    value=value.substring(value.lastIndexOf('.')+1).replace('$','.');
                }else {String keys="ZBCSIJFD";String[] names={"boolean","byte","char","short","int","long","float","double"};value=names[keys.indexOf(type)];}
                while(arrays-->0)value+="[]";out.add(value);
            }
            return String.join(", ",out);
        }
    }
    final List<Entry> entries=new ArrayList<Entry>();
    SetterCatalog(InputStream stream)throws IOException {
        if(stream==null)throw new FileNotFoundException("Setter catalogue missing");
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,"UTF-8"))){
            if(!"# extended-control-setters-v1".equals(reader.readLine()))throw new IOException("Unknown setter catalogue");
            Set<String> ids=new HashSet<String>();String line;
            while((line=reader.readLine())!=null){String[] row=line.split("\t",-1);if(row.length!=7||!ids.add(row[0]))throw new IOException("Invalid/duplicate setter");entries.add(new Entry(row));}
        }
    }
    static SetterCatalog embedded()throws IOException{return new SetterCatalog(SetterCatalog.class.getResourceAsStream("/moi3/datamonitor/setters.tsv"));}
}

package moi3.datamonitor;

import java.util.*;

/** Bounded ten-row viewport; catalogue is filtered only when controls change. */
public final class MonitorBrowser {
    private static final String[] SCOPES={"Core","Vehicle","All","Observed","MCU"};
    private final Catalog catalog;private int scope,page;private String query="",group="All";
    private List<Catalog.Entry> filtered=Collections.emptyList();private boolean dirty=true;
    private SignalBook previousBook;private long observedVersion=-1;
    public MonitorBrowser(Catalog catalog){this.catalog=catalog;}
    public String scope(){return SCOPES[scope];}public String query(){return query;}public String group(){return group;}
    public void search(String text){query=text.toLowerCase(Locale.ROOT).trim();if(scope==0)scope=2;page=0;dirty=true;}
    public void scope(String name){for(int i=0;i<SCOPES.length;i++)if(SCOPES[i].equalsIgnoreCase(name)){scope=i;group="All";if(i==0)query="";page=0;dirty=true;return;}}
    public void cycleScope(){scope(SCOPES[(scope+1)%SCOPES.length]);}
    public void nextGroup(){
        List<String> groups=new ArrayList<String>(groups());int index=groups.indexOf(group);group=groups.get((index+1)%groups.size());
        if(scope==0)scope=2;page=0;dirty=true;
    }
    public Set<String> groups(){Set<String> result=new TreeSet<String>();for(Catalog.Entry e:catalog.entries)if(scope!=4||"MCU".equals(e.layer))result.add(e.group());
        Set<String> all=new LinkedHashSet<String>();all.add("All");all.addAll(result);return all;}
    public List<Catalog.Entry> entries(SignalBook book) {
        if(dirty||scope==3&&(previousBook!=book||observedVersion!=book.observedRevision())){List<Catalog.Entry> result=new ArrayList<Catalog.Entry>();
            Set<String> observed=scope==3?book.observedIds():Collections.<String>emptySet();
            if(scope==3&&"All".equals(group))for(SignalBook.Signal s:book.core())if(s.count>0) {
                Catalog.Entry core=new Catalog.Entry(new String[]{s.id,"Core","live",s.source,"signal",s.name,s.type,"Curated source adapter","1","0"});
                if(query.isEmpty()||core.search.contains(query))result.add(core);
            }
            for(Catalog.Entry e:catalog.entries)if((scope!=1||e.vehicle)&&(scope!=3||observed.contains(e.id))&&(scope!=4||"MCU".equals(e.layer))
                &&("All".equals(group)||group.equals(e.group()))&&(query.isEmpty()||e.search.contains(query)))result.add(e);
            filtered=result;dirty=false;previousBook=book;observedVersion=book.observedRevision();}
        return filtered;
    }
    public int page(){return page;}public int total(SignalBook book){return scope==0?10:entries(book).size();}
    public int pages(SignalBook book){return Math.max(1,(total(book)+9)/10);}
    public void move(int delta,SignalBook book){page=Math.floorMod(page+delta,pages(book));}
    public int offset(SignalBook book){page=Math.min(page,pages(book)-1);return page*10;}
    Catalog.Entry entry(int row,SignalBook book){List<Catalog.Entry> e=entries(book);int i=offset(book)+row;return i<e.size()?e.get(i):null;}
    List<Catalog.Entry> visibleEntries(SignalBook book) {
        List<Catalog.Entry> result=new ArrayList<Catalog.Entry>();
        if(!"Core".equals(scope()))for(int row=0;row<10;row++){Catalog.Entry e=entry(row,book);if(e!=null)result.add(e);}
        return result;
    }
    Set<String> visibleIds(SignalBook book) {
        Set<String> result=new HashSet<String>();
        if("Core".equals(scope()))for(SignalBook.Signal s:book.core())result.add(s.id);
        else for(Catalog.Entry entry:visibleEntries(book))result.add(entry.id);
        return result;
    }
}

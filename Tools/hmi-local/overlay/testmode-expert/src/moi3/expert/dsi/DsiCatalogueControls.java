package moi3.expert.dsi;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import moi3.expert.Control;

/** Exhaustive generated DSI setter inventory. Unknown argument contracts remain read-only. */
public final class DsiCatalogueControls {
    private static List<Control> controls;

    public static synchronized List<Control> controls() {
        if (controls == null) controls = Collections.unmodifiableList(load());
        return controls;
    }

    public static List<Control> sections() {
        Map<String,Integer> counts = new TreeMap<>();
        for (Control control : controls()) {
            Entry entry = (Entry)control;
            counts.put(entry.domain, counts.containsKey(entry.domain) ? counts.get(entry.domain) + 1 : 1);
        }
        List<Control> result = new ArrayList<>();
        for (Map.Entry<String,Integer> section : counts.entrySet()) result.add(new Section(section.getKey(), section.getValue()));
        return result;
    }

    public static List<Control> controls(String domain) {
        List<Control> result = new ArrayList<>();
        for (Control control : controls()) if (((Entry)control).domain.equals(domain)) result.add(control);
        return result;
    }

    private static List<Control> load() {
        InputStream stream = DsiCatalogueControls.class.getResourceAsStream("/moi3/expert/dsi-setters.tsv");
        if (stream == null) throw new IllegalStateException("Embedded DSI setter catalogue is missing");
        List<Control> result = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] fields = line.split("\\t", -1);
                if (fields.length >= 6 && "DSI".equals(fields[1])) result.add(new Entry(result.size(), fields[2], fields[3], fields[4], fields[5]));
            }
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read embedded DSI setter catalogue", failure);
        }
        Collections.sort(result, (left, right) -> ((Entry)left).sortKey.compareTo(((Entry)right).sortKey));
        return result;
    }

    private static final class Entry implements Control {
        private final String id, label, status, sortKey, domain;
        Entry(int index, String domain, String owner, String method, String descriptor) {
            this.domain = domain;
            id = "dsi." + domain + "." + index;
            String simple = owner.substring(owner.lastIndexOf('.') + 1);
            label = domain + " | " + simple + "." + method;
            status = owner + "." + method + descriptor + " | Inventory only; no reviewed argument adapter/readback";
            sortKey = domain.toLowerCase(Locale.ROOT) + "\u0000" + owner.toLowerCase(Locale.ROOT) + "\u0000" + method.toLowerCase(Locale.ROOT) + "\u0000" + descriptor;
        }
        public String id() { return id; }
        public String label() { return label; }
        public String[] options() { return new String[]{"Inventory only"}; }
        public int selected() { return -1; }
        public boolean available() { return false; }
        public String status() { return status; }
        public void select(int index) { throw new IllegalStateException("Inventory-only DSI setter"); }
    }

    private static final class Section implements Control {
        private final String domain, status;
        Section(String domain, int count) { this.domain = domain; status = count + " setter" + (count == 1 ? "" : "s"); }
        public String id() { return "dsi.section." + domain; }
        public String label() { return domain; }
        public String[] options() { return new String[0]; }
        public int selected() { return -1; }
        public boolean available() { return false; }
        public String status() { return status; }
        public void select(int index) { throw new IllegalStateException("DSI section row"); }
    }
}

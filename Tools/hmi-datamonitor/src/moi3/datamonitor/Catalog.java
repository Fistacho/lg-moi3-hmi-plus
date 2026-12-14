package moi3.datamonitor;

import java.io.*;
import java.util.*;

/** Immutable declaration metadata; no class loading, polling or subscriptions. */
public final class Catalog {
    private static final String ROAD_GRADE = "MCU|I-CAN|0x65F|TSK_Steigung_02";
    private static final String NAVIGATION_GRADE = "Navigation road grade";
    static final String NAVIGATION_WHEEL_CACHE = "Navigation wheel cache";
    private static final String OCU_SATELLITE_SOURCE = "OCU GNSS Ethernet";
    private static final String FAN_STATUS = "CAN|I-CAN|0x187|MO_KLE_FStatus";
    private static final String FAN_COMMAND_1 = "CAN|I-CAN|0x3C7|MO_Kuehlerluefter_1";
    private static final String FAN_COMMAND_2 = "CAN|I-CAN|0x3C7|MO_Kuehlerluefter_2";
    private static final String OIL_LEVEL = "MCU|I-CAN|0x3C7|WIV_Oelstand";
    private static final String ENGINE_SPEED_LIMIT = "CAN|I-CAN|0x670|MO_obere_Drehzahlgrenze";
    private static final String IGNITION_OFF_DURATION = "CAN|I-CAN|0x670|MO_Abstellzeit";
    private static final String GENERATOR_TARGET_VOLTAGE = "CAN|I-CAN|0x663|BEM_UGenSoll";
    private static final String HEATING_POWER_BUDGET = "CAN|I-CAN|0x663|BEM_HL_Kontingentierung";
    private static final String HVAC_POWER_ACTUAL = "CAN|I-CAN|0x1A55552B|KL_IstLeistung";
    private static final String HVAC_POWER_REQUESTED = "CAN|I-CAN|0x1A55552B|KL_Leistung_Klima_Anf";
    private static final String DRIVER_BRAKING = "CAN|I-CAN|0x3EA|EBKV_Fahrer_bremst";
    private static final String COLLISION_TARGET = "CAN|I-CAN|0x3EA|AWV_Zielobjekttyp";
    private static final Map<String,String[]> VEHICLE_STATE_LABELS = new HashMap<>();
    static {
        VEHICLE_STATE_LABELS.put("CAN|I-CAN|0x670|MO_Abstellzeit_Status",
                new String[]{"Not calculated or source missing", "Calculated", "Minimum duration only", "Invalid duration"});
        VEHICLE_STATE_LABELS.put("CAN|I-CAN|0x3BE|MO_HYB_VM_aktiv",
                new String[]{"Combustion engine inactive or source missing", "Combustion engine actively maintained"});
        VEHICLE_STATE_LABELS.put("CAN|I-CAN|0x3DA|Kamera_FSH_aktiv",
                new String[]{"Camera-zone heating inactive or source missing", "Camera-zone heating active"});
        VEHICLE_STATE_LABELS.put("CAN|I-CAN|0x3DA|ECD_Bremslicht",
                new String[]{"No controlled-deceleration brake-light request or source missing",
                        "Controlled deceleration requested brake lights"});
        VEHICLE_STATE_LABELS.put("MCU|I-CAN|0xFD|ESP_Eingriff",
                new String[]{"No stability intervention or source missing", "Stability intervention active"});
        VEHICLE_STATE_LABELS.put("MCU|I-CAN|0x583|ZV_verriegelt_extern_soll",
                new String[]{"No external lock request or source missing", "External lock requested"});
        VEHICLE_STATE_LABELS.put("MCU|I-CAN|0x551|WFS_Schluessel_Fahrberecht",
                new String[]{"No authorized key detected or source missing", "Remote key 1 active", "Remote key 2 active",
                        "Remote key 3 active", "Remote key 4 active", "Remote key 5 active", "Remote key 6 active",
                        "Remote key 7 active", "Remote key 8 active", "Invalid key code", "Invalid key code",
                        "Invalid key code", "Invalid key code", "Invalid key code", "Invalid key code",
                        "Digital key active"});
        VEHICLE_STATE_LABELS.put("MCU|I-CAN|0x5E1|BCM1_OBD_FStatus_ATemp",
                new String[]{"No fault, initializing, sensor absent or source missing", "Short to ground",
                        "Short to positive", "Open circuit", "Signal above range", "Signal below range",
                        "Implausibly high signal", "Implausibly low signal", "Short to positive or open circuit",
                        "Short to ground or open circuit", "Short to ground or positive",
                        "Short to ground, short to positive or open circuit"});
        VEHICLE_STATE_LABELS.put(DRIVER_BRAKING,
                new String[]{"No driver brake application or source missing", "Driver brake application detected"});
        VEHICLE_STATE_LABELS.put(COLLISION_TARGET,
                new String[]{"Unknown target or source missing", "Pedestrian", "Two-wheeler", "Passenger car", "Truck"});
        VEHICLE_STATE_LABELS.put("CAN|I-CAN|0x3DB|KL_Thermomanagement",
                new String[]{"No thermal-management release or source missing", "Low thermal-management release",
                        "Medium thermal-management release", "Full thermal-management release"});
        VEHICLE_STATE_LABELS.put("CAN|I-CAN|0x663|BEM_HL_Regelung_Status",
                new String[]{"Heating power regulation inactive or source missing", "Heating power regulation stage 1",
                        "Heating power regulation stage 2", "Heating power regulation stage 3",
                        "Emergency electrical load shutdown", "Heating power regulation stage 5",
                        "Reserved heating power state", "Default heating power state"});
        VEHICLE_STATE_LABELS.put("CAN|I-CAN|0x663|BEM_STH_Einschaltverbot",
                new String[]{"Parking heater permitted or source missing", "Parking heater or ventilation start inhibited"});
        VEHICLE_STATE_LABELS.put("CAN|I-CAN|0x1A55552B|Kl_Klima_Aktiv",
                new String[]{"High-voltage climate inactive or initializing", "High-voltage climate active"});
    }
    private static final String BRAKE_PRESSURE = "MCU|I-CAN|0x3EA|ESP_Bremsdruck";
    private static final String DISPLAY_HOURS = "MCU|MIB-CAN|0x477|DU_Betriebsdauer_std";
    private static final Set<String> DISPLAY_BYTE_MEASUREMENTS = new HashSet<>(Arrays.asList(
            "MCU|MIB-CAN|0x476|DU_TempSens", "MCU|MIB-CAN|0x476|DU_TempSensMax",
            "MCU|MIB-CAN|0x476|DU_DispDerating", "MCU|MIB-CAN|0x476|DU_KL_30F",
            "MCU|MIB-CAN|0x477|DU_Betriebsdauer_min"));
    public static final class Entry {
        public final String id,layer,domain,owner,kind,name,type,location,search;public final boolean vehicle,provider;
        Entry(String[] p){id=p[0];layer=p[1];domain=p[2];owner=p[3];kind=p[4];name=p[5];type=p[6];location=p[7];
            vehicle="1".equals(p[8]);provider="1".equals(p[9]);search=String.join(" ",p).toLowerCase(Locale.ROOT);}
        public String group(){return layer+" / "+domain;}
        public String lookup(){return layer+"|"+owner+"|"+kind+"|"+name;}
        boolean canField(){return "MCU".equals(layer)||"CAN".equals(layer);}
        boolean replayField(){return canField()||"Ethernet".equals(layer);}
    }
    public final List<Entry> entries=new ArrayList<Entry>();
    final Map<String,List<Entry>> members=new HashMap<String,List<Entry>>();
    final Map<String,String> wiring=new HashMap<String,String>();
    public Catalog(InputStream stream)throws Exception {
        if(stream==null)throw new FileNotFoundException("Embedded catalogue missing");
        try(BufferedReader in=new BufferedReader(new InputStreamReader(stream,"UTF-8"))) {
            if(!"# data-monitor-catalog-v1".equals(in.readLine()))throw new IOException("Wrong catalogue version");
            Set<String> ids=new HashSet<String>();String line;
            while((line=in.readLine())!=null){Entry e=new Entry(line.split("\t",-1));if(!ids.add(e.id))throw new IOException("Duplicate declaration");
                entries.add(e);members.computeIfAbsent(e.lookup(),k->new ArrayList<Entry>()).add(e);}
        }
    }
    static Catalog embedded()throws Exception{return new Catalog(Catalog.class.getResourceAsStream("/moi3/datamonitor/catalog.tsv"));}
    SignalBook readMcuReplay(InputStream stream) throws IOException {
        Map<String,Entry> fields = new HashMap<>();
        for (Entry entry : entries) if (entry.replayField()) fields.put(entry.id, entry);
        SignalBook book = new SignalBook();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"))) {
            if (!"# data-monitor-mcu-replay-v1".equals(reader.readLine())) throw new IOException("Wrong MCU replay version");
            String line;
            while ((line = reader.readLine()) != null) {
                String[] row = line.split("\t", -1);
                Entry field = fields.remove(row[0]);
                String origin = row.length == 4 ? row[3] : "";
                boolean comCache = "MCU COM cache".equals(origin) && field != null && "MCU".equals(field.layer);
                boolean wheelCache = NAVIGATION_WHEEL_CACHE.equals(origin) && field != null && isWheelCounter(field.id);
                boolean audioCache = "Audio Management Gateway_73 raw cache".equals(origin) && field != null
                        && "MCU|I-CAN|0x3DC|MO_Drehzahl_01".equals(field.id);
                boolean obdCache = "MCU OBD cache".equals(origin) && field != null
                        && field.id.matches("CAN\\|I-CAN\\|0x391\\|OBD_(Calc_Load_Val|Abs_Throttle_Pos|Abs_Load_Val)");
                boolean cacheSnapshot = comCache || wheelCache || audioCache || obdCache;
                String source = field == null ? null : cacheSnapshot ? origin : mcuSource(field, origin);
                if ((row.length != 3 && row.length != 4) || source == null || !row[1].matches("[0-9]{1,20}")
                        || !mcuValueAccepted(row[0], source, row[2])) {
                    throw new IOException("Invalid MCU replay row");
                }
                if (OCU_SATELLITE_SOURCE.equals(source) && (!row[1].equals(row[2])
                        || !row[1].matches("[0-9]{1,3}") || Integer.parseInt(row[1]) > 127)) {
                    throw new IOException("Invalid OCU satellite count");
                }
                book.define(field.id, field.name, source);
                String unavailable = mcuUnavailableReason(field.id, row[1], row[2]);
                String detail = mcuSampleDetail(field.id, row[1], unavailable);
                if (cacheSnapshot) detail += ". Freshness unverified.";
                book.recordReplay(field.id, unavailable == null ? row[2] : "--", field.type, detail);
            }
        }
        return book;
    }
    static boolean mcuValueAccepted(String id, String source, String value) {
        if ("--".equals(value)) return (ROAD_GRADE.equals(id) && NAVIGATION_GRADE.equals(source))
                || (BRAKE_PRESSURE.equals(id) && "I-CAN 0x3EA".equals(source))
                || (OIL_LEVEL.equals(id) && ("I-CAN 0x3C7".equals(source) || "MCU raw frame I-CAN".equals(source)
                        || "MCU COM cache".equals(source)))
                || (IGNITION_OFF_DURATION.equals(id) && "CarIF 0x670".equals(source))
                || ((DRIVER_BRAKING.equals(id) || COLLISION_TARGET.equals(id)) && "CarIF 0x3EA".equals(source));
        return value.matches("-?[0-9]{1,24}(\\.[0-9]{1,12})?");
    }
    static String mcuUnavailableReason(String id, String raw, String value) {
        if ("MCU|I-CAN|0x107|MO_Ladedruck".equals(id)) {
            // Motor_04 matrix: 0 is the start/missing-source value, 511 is Fehlerwert.
            if ("0".equals(raw)) return "Source unavailable or initializing";
            if ("511".equals(raw)) return "Source reported an error";
        }
        if (ROAD_GRADE.equals(id) && "--".equals(value)) {
            if ("0".equals(raw) || "255".equals(raw)) return "Reserved road grade code";
            return "Navigation marked road grade unavailable";
        }
        if (BRAKE_PRESSURE.equals(id) && "--".equals(value)) return "Gateway marked brake pressure stale";
        if (OIL_LEVEL.equals(id)) {
            if (raw.length() != 1 || Character.digit(raw.charAt(0), 10) > 8) return "Reserved oil level code";
            if ("--".equals(value)) return "Oil level measurement conditions unmet";
        }
        if (DRIVER_BRAKING.equals(id) && "--".equals(value)) return "Gateway marked driver brake application stale";
        if (COLLISION_TARGET.equals(id)) {
            if ("--".equals(value)) return "Gateway marked collision target stale";
            if ("15".equals(raw)) return "Collision target initializing";
            if (raw.length() > 1 || Character.digit(raw.charAt(0), 10) > 4) return "Reserved collision target code";
        }
        if (FAN_COMMAND_1.equals(id) || FAN_COMMAND_2.equals(id)) {
            if ("0".equals(raw)) return "No PWM command or source missing";
            if ("126".equals(raw)) return "Fan command initializing";
            if ("127".equals(raw)) return "Fan command reported an error";
            if (raw.length() > 3 || Integer.parseInt(raw) > 100) return "Reserved fan command code";
        }
        if (ENGINE_SPEED_LIMIT.equals(id) && "0".equals(raw)) return "Engine speed limit unavailable or initializing";
        if (IGNITION_OFF_DURATION.equals(id) && "--".equals(value)) {
            if ("254".equals(raw)) return "Ignition-off duration initializing";
            if ("255".equals(raw)) return "Reserved ignition-off duration code";
            return "Exact ignition-off duration unavailable; see duration status";
        }
        if (GENERATOR_TARGET_VOLTAGE.equals(id)) {
            if ("0".equals(raw)) return "Voltage target unavailable or initializing";
            if (raw.length() > 2 || Integer.parseInt(raw) > 54) return "Reserved voltage target code";
        }
        if (HEATING_POWER_BUDGET.equals(id)) {
            if ("0".equals(raw)) return "Heating budget unavailable or initializing";
            if (raw.length() > 2 || Integer.parseInt(raw) > 40) return "Reserved heating budget code";
        }
        if (HVAC_POWER_ACTUAL.equals(id) || HVAC_POWER_REQUESTED.equals(id)) {
            if ("0".equals(raw)) return "Zero power or source missing";
            if ("254".equals(raw)) return "Climate power initializing";
            if ("255".equals(raw) && HVAC_POWER_ACTUAL.equals(id)) return "Climate power reported an error";
            if (raw.length() > 3 || Integer.parseInt(raw) > 253) return "Reserved climate power code";
        }
        if (DISPLAY_HOURS.equals(id) || DISPLAY_BYTE_MEASUREMENTS.contains(id)) {
            boolean hours = DISPLAY_HOURS.equals(id);
            if ((hours ? "65534" : "254").equals(raw)) return "Display measurement initializing";
            if ((hours ? "65535" : "255").equals(raw)) return "Display measurement reported an error";
        }
        return null;
    }
    static String mcuSampleDetail(String id, String raw, String unavailable) {
        String reason = unavailable == null ? "Measurement validity unverified" : unavailable;
        String[] labels = VEHICLE_STATE_LABELS.get(id);
        if (labels != null && unavailable == null) {
            int code = raw.length() == 1 ? Character.digit(raw.charAt(0), 10) : -1;
            if (raw.length() == 2 && raw.charAt(0) == '1') {
                int digit = Character.digit(raw.charAt(1), 10);
                if (digit >= 0) code = 10 + digit;
            }
            reason = code >= 0 && code < labels.length ? labels[code] : "Unassigned vehicle state";
        }
        if (FAN_STATUS.equals(id)) {
            switch (raw) {
                case "0": reason = "No fault reported or initializing"; break;
                case "2": reason = "Fault qualification in progress"; break;
                case "3": reason = "Source reports an electronics fault"; break;
                default: reason = "Unassigned radiator-fan status";
            }
        }
        return reason + " (raw " + raw + ")";
    }
    static String mcuSource(Entry field, String origin) {
        if ("Ethernet".equals(field.layer)) return OCU_SATELLITE_SOURCE.equals(origin) && field.id.matches(
                "ETH\\|OCU\\|0xC\\|(receivableSatellites|usedSatellites|visibleSatellites)") ? origin : null;
        if ("CAN".equals(field.layer)) return ("CarIF " + field.owner).equals(origin) ? origin : null;
        if (("MCU raw frame " + field.domain).equals(origin)) return origin;
        if (origin.isEmpty()) return field.domain + " " + field.owner;
        if ("Ethernet".equals(origin) && "0x585".equals(field.owner)) return "Ethernet Systeminfo_01";
        if (NAVIGATION_GRADE.equals(origin) && (ROAD_GRADE.equals(field.id)
                || "MCU|I-CAN|0x65F|TSK_QBit_Steigung".equals(field.id))) return origin;
        if (NAVIGATION_WHEEL_CACHE.equals(origin) && isWheelCounter(field.id)) return origin;
        if (("Navigation wheel IPC".equals(origin) || "Navigation wheel log".equals(origin)) && field.id.matches(
                "MCU\\|I-CAN\\|0x116\\|ESP_((QBit_)?Wegimpuls_(VL|VR|HL|HR)|(VL|VR|HL|HR)_Fahrtrichtung)")) return origin;
        if ("Navigation wheel D-Bus".equals(origin) && field.id.matches(
                "MCU\\|I-CAN\\|0x116\\|ESP_(QBit_Wegimpuls_(VL|VR|HL|HR)|(VL|VR|HL|HR)_Fahrtrichtung)")) return origin;
        if ("Navigation tyre circumference".equals(origin) &&
                "MCU|I-CAN|0x6B8|KBI_Reifenumfang".equals(field.id)) return origin;
        if ("Gateway_73 IPC".equals(origin) && field.id.matches(
                "MCU\\|I-CAN\\|0x3DC\\|(Motor_12_alt|ESP_07_alt|MO_QBit_Drehzahl_01|MO_Drehzahl_01|ESP_Rollenmodus_Deaktivieren)")) return origin;
        if ("MOI3 display record".equals(origin) && (DISPLAY_HOURS.equals(field.id)
                || DISPLAY_BYTE_MEASUREMENTS.contains(field.id) || "MCU|MIB-CAN|0x476|DU_State".equals(field.id))) return origin;
        if (("Parking tone IPC".equals(origin) || "Parking tone log".equals(origin)) && field.id.matches(
                "MCU\\|I-CAN\\|0x54B\\|PH_Ton_(Ausgabe|Pausenlaenge|Richtung|Lautstaerke)")) return origin;
        if ("Exit warning IPC".equals(origin) && field.id.matches(
                "MCU\\|I-CAN\\|0x2A1\\|ASW_Ton_Richtung_(VL|VR|HL|HR)")) return origin;
        if ("Rear touch IPC".equals(origin) && field.id.matches(
                "MCU\\|I-CAN\\|0x16A95525\\|LINDa_(HL|HR)(_SR3)?_Touch_Event")) return origin;
        if ("Waveplayer MCU log".equals(origin) && ("MCU|I-CAN|0x598|LINDa_Touch_Event".equals(field.id)
                || "MCU|I-CAN|0x3EC|MFL_Touch_Event".equals(field.id)
                || "MCU|I-CAN|0x353|DiETa_Touch_Event".equals(field.id)
                || "MCU|I-CAN|0x2A1|ASW_Ton_Richtung_HL".equals(field.id)
                || "MCU|I-CAN|0x16A95525|LINDa_HL_Touch_Event".equals(field.id)
                || "MCU|I-CAN|0x16A95495|LiSi_Touch_Event".equals(field.id))) return origin;
        if ("CarIF 0x3DA".equals(origin) && "0xFD".equals(field.owner)) return origin;
        if ("CarIF 0x3DB".equals(origin) && ("0x5E1".equals(field.owner) || "0x583".equals(field.owner)
                || "0x551".equals(field.owner))) return origin;
        return null;
    }
    private static boolean isWheelCounter(String id) {
        return id.matches("MCU\\|I-CAN\\|0x116\\|ESP_Wegimpuls_(VL|VR|HL|HR)");
    }
    synchronized void wiring(String group,String note){wiring.put(group,note);}
    synchronized String wiring(Entry e){return wiring.getOrDefault(e.group(),e.replayField()?"NO SAMPLE":"NOT WIRED");}
    void observed(SignalBook book,String layer,String owner,String kind,String member,Object value,boolean valid,String note) {
        List<Entry> rows=members.get(layer+"|"+owner+"|"+kind+"|"+member);if(rows==null)return;
        for(Entry e:rows){book.define(e.id,e.name,e.layer+"."+e.domain+"."+e.owner.substring(e.owner.lastIndexOf('.')+1));
            book.observe(e.id,value,"?",valid,true,note,System.nanoTime()/1000000);}
    }
}

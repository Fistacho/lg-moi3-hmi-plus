package moi3.datamonitor;

import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.car.viewoptions.FunctionState;
import de.vw.mib.asl.clientapi.car.viewoptions.vehiclestates.*;
import de.vw.mib.asl.framework.api.dsiproxy.*;
import de.vw.mib.asl.framework.internal.framework.dsi.util.Utils;
import de.vw.mib.rsi.RsiSubscription;
import de.vw.mib.rsi.framework.lowlevel.*;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.function.Supplier;
import org.dsi.ifc.base.DSIListener;
import org.dsi.ifc.carcomfort.*;
import org.dsi.ifc.cardrivingcharacteristics.*;
import org.dsi.ifc.carhybrid.*;
import org.dsi.ifc.carvehiclestates.*;
import org.dsi.ifc.global.CarBCSpeed;
import org.dsi.ifc.global.CarConstants;
import org.dsi.ifc.global.CarViewOption;

/** Passive DSI observation and bounded read-only RSI bindings for a visible test. */
final class VehicleSignalProbe {
    private static final long CONFIG_POLL_MS = 30_000;
    private static final int MAX_CONFIG_KIB = 16;
    private static final int MAX_ROWS = 64;
    private static final String[] TYRE_IDS = {"fl", "fr", "rl", "rr", "tfl", "tfr", "trl", "trr"};
    private static final String[] TYRE_POSITIONS = {"FrontLeft", "FrontRight", "RearLeft", "RearRight"};

    private static final class Source {
        static final Source HIGH = new Source("DSI High",DSICarVehicleStatesListener.class,DynamicVehicleInfoHighFrequent.class,DynamicVehicleInfoHighFrequentViewOptions.class,
            FunctionStateDynamicVehicleInfoHighFrequent.class);
        static final Source MID = new Source("DSI Mid",DSICarVehicleStatesListener.class,DynamicVehicleInfoMidFrequent.class,DynamicVehicleInfoMidFrequentViewOptions.class,
            FunctionStateDynamicVehicleInfoMidFrequent.class);
        static final Source OIL = new Source("DSI oil", DSICarVehicleStatesListener.class, OilLevelData.class, null, null);
        static final Source HYBRID = new Source("Hybrid",DSICarHybridListener.class,BatteryControlChargeState.class,BatteryControlViewOptions.class,null);
        static final Source ENERGY_FLOW = new Source("Hybrid",DSICarHybridListener.class,HybridEnergyFlowState.class,HybridViewOptions.class,null);
        static final Source SEMI_STATIC = new Source("DSI vehicle data", DSICarVehicleStatesListener.class,
            SemiStaticVehicleData.class, SemiStaticDataViewOptions.class, null);
        static final Source SUSPENSION = new Source("DSI chassis",DSICarDrivingCharacteristicsListener.class,SuspensionControlDamperInfo.class,SuspensionControlViewOptions.class,null);
        static final Source TPMS = new Source("TPMS",DSICarComfortListener.class,RDKResidualBatteryLifetime.class,RDKViewOptions.class,null);
        static final Source RSI = new Source("RSI engine","propulsion","valueIndications");
        static final Source TRIP = new Source("RSI trip","drivingstatistic","valueIndications");
        static final Source TYRE_PRESSURE = new Source("ASL tyres",null,null,null,null);
        static final Source TYRE_TEMPERATURE = new Source("DSI tyres",null,null,null,null);

        final String label;
        final Class<?> listener, payload, options, aslOptions;
        final String service, resource;

        Source(String label, Class<?> listener, Class<?> payload, Class<?> options, Class<?> aslOptions) {
            this.label = label;
            this.listener = listener;
            this.payload = payload;
            this.options = options;
            this.aslOptions = aslOptions;
            service = resource = null;
        }

        Source(String label, String service, String resource) {
            this.label = label;
            this.service = service;
            this.resource = resource;
            listener = payload = options = aslOptions = null;
        }

        boolean isRsi() { return service != null; }
        boolean isTile() { return this == TYRE_PRESSURE || this == TYRE_TEMPERATURE; }
        String endpoint() { return "/" + service + "/" + resource; }
    }

    private static final class Spec {
        final Source source;
        final String name, unitKey, expectedUnit, record, property;
        final Field value, option, batteryOk;
        final Method aslOption, aslOptionSet;

        Spec(Source source, String name, String unitKey, String expectedUnit) {
            this(source,name,unitKey,expectedUnit,name,"currentValue");
        }

        Spec(Source source,String name,String unitKey,String expectedUnit,String record,String property) {
            this.source = source;
            this.name = name;
            this.unitKey = unitKey;
            this.expectedUnit = expectedUnit;
            this.record = record;
            this.property = property;
            try {
                String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
                value = source.listener == null ? null : source.payload.getField(name);
                String optionName = source == Source.HYBRID ? "chargeState" : source == Source.ENERGY_FLOW ? "hybridEnergyFlowState" :
                    source == Source.SUSPENSION ? "damperInfo" : source == Source.TPMS && name.startsWith("lifetime") ? "residualBatteryLifetime" : name;
                option = optionalField(source.options,optionName);
                aslOption = optionalMethod(source.aslOptions,"get"+suffix);
                aslOptionSet = optionalMethod(source.aslOptions,"is"+suffix+"Set");
                batteryOk = source == Source.TPMS && name.startsWith("lifetime") ?
                    RDKBatteryState.class.getField("ok" + name.substring("lifetime".length())) : null;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Missing vehicle signal " + name, e);
            }
        }

        String key() {
            if (source.isRsi()) return source.endpoint()+" "+record+" "+property;
            if (source.isTile()) return "tile " + property;
            return source.listener.getName()+" "+source.payload.getName()+" "+name;
        }

        private static Field optionalField(Class<?> type,String name) {
            if(type==null)return null;
            try { Field candidate=type.getField(name);return candidate.getType()==CarViewOption.class?candidate:null; }
            catch(NoSuchFieldException absent){return null;}
        }

        private static Method optionalMethod(Class<?> type,String name) {
            if(type==null)return null;
            try {return type.getMethod(name);}
            catch(NoSuchMethodException absent){return null;}
        }
    }

    private static final List<Spec> KNOWN_SPECS = specs();

    private static List<Spec> specs() {
        List<Spec> specs = new ArrayList<>();
        for (String name : new String[]{
                "currentOutputPower", "currentTorque", "torqueDistributionFrontLeft", "torqueDistributionFrontRight",
                "torqueDistributionRearLeft", "torqueDistributionRearRight", "vehicleSpeed", "realVehicleSpeed", "shiftLight",
                "allWheelDriveTorque", "relAllWheelDriveTorque", "espOversteering", "espUndersteering",
                "espWheelVelocityFrontLeft", "espWheelVelocityFrontRight", "espWheelVelocityRearLeft", "espWheelVelocityRearRight"}) {
            specs.add(new Spec(Source.HIGH, name, null, null));
        }
        for (String name : new String[]{"coastingIsActive", "acceleratorKickDown", "hdcColor", "hdcSpeed", "edsDisplay"}) {
            specs.add(new Spec(Source.MID, name, null, null));
        }
        specs.add(new Spec(Source.RSI, "primaryEngineRelChargingAirPressureIndication", "unitPercent", "percent"));
        specs.add(new Spec(Source.RSI, "primaryEngineMaxChargingAirPressureIndication", "unitPressure", "bar"));
        specs.add(new Spec(Source.RSI, "primaryEngineCurrentOutputPowerIndication", "unitPower", "kW"));
        specs.add(new Spec(Source.RSI, "primaryEngineAbsChargingAirPressureIndication", "unitPressure", "bar"));
        specs.add(new Spec(Source.HYBRID, "batteryClimateState", null, null));
        for (String wheel : new String[]{"FrontLeft", "FrontRight", "RearLeft", "RearRight"}) {
            specs.add(new Spec(Source.TPMS, "lifetime" + wheel, null, null));
        }
        for (String name : new String[]{"espLight", "espPassiveSensing"}) specs.add(new Spec(Source.MID, name, null, null));
        for (String name : new String[]{"currentDamper", "targetDamper", "infoControl"}) specs.add(new Spec(Source.SUSPENSION, name, null, null));
        specs.add(new Spec(Source.HYBRID, "current", null, null));
        for (String name : new String[]{"iCEState", "torqueState", "powerSupplyState"}) specs.add(new Spec(Source.ENERGY_FLOW, name, null, null));
        specs.add(new Spec(Source.SEMI_STATIC, "maxTorque", null, null));
        specs.add(new Spec(Source.TRIP, "shortTermAverageSecondaryEngineConsumptionIndication", "unitConsumption", null));
        return Collections.unmodifiableList(specs);
    }

    static final class Reading {
        final String name, source, value, unit, state, age, detail, history;
        final long samples, changes;

        Reading(Spec spec, Sample sample, long now) {
            boolean engineRole = spec.source == Source.ENERGY_FLOW && spec.name.equals("iCEState");
            if (spec.source == Source.OIL && spec.name.equals("level")) name = "oilLevel";
            else if (engineRole) name = "Combustion engine role";
            else if (spec.source == Source.SEMI_STATIC && spec.name.equals("maxTorque")) name = "Maximum available engine torque";
            else name = spec.source==Source.HYBRID && spec.name.equals("current") ? "batteryChargeCurrent" : spec.name;
            source = spec.source.label;
            value = engineRole && sample.raw instanceof Integer
                ? engineRoleLabel((Integer) sample.raw) + " (" + sample.raw + ")" : display(sample.raw);
            unit = sample.unit;
            samples = sample.samples;
            changes = sample.changes;
            long elapsed = Math.max(0, now - sample.received);
            age = sample.received < 0 ? "--" : String.format(Locale.ROOT, "%.1fs", elapsed / 1000.0);
            String reported = sample.state();
            state = !spec.source.isRsi() && elapsed >= SignalBook.STALE_MS
                && ("Received".equals(reported) || "Support unknown".equals(reported)) ? "Stale" : reported;
            history = sample.seenValid ? "+" : sample.rawChanged ? "~" : sample.seenUnparsed ? "?" : "";
            detail = sample.detail + (sample.optionDetail.isEmpty() ? "" : " | " + sample.optionDetail);
        }

        Reading(Spec spec, SignalBook.Signal signal, long now) {
            name = spec.name;
            source = spec.source.label;
            samples = signal == null ? 0 : signal.count;
            changes = -1;
            age = signal == null ? "--" : signal.age(now);
            detail = signal == null ? "Awaiting source" : signal.source + " | " + signal.flags;
            String reported = signal == null ? "" : signal.state(now);
            boolean temperature = spec.source == Source.TYRE_TEMPERATURE;
            unit = signal == null ? "" : tyreUnit(signal.unit, temperature);
            value = "VALID".equals(reported) ? tyreValue(signal.raw, unit, temperature) : "--";
            if (!"--".equals(value)) state = "Received";
            else if ("STALE".equals(reported)) state = "Stale";
            else if ("UNSUPPORTED".equals(reported)) state = "Unavailable";
            else state = signal == null || signal.received < 0 ? "Waiting" : "Invalid";
            history = "Received".equals(state) ? "+" : "";
        }

        private static String tyreUnit(String raw, boolean temperature) {
            switch (raw) {
                case "enum:0": return temperature ? "°C" : "bar";
                case "enum:1": return temperature ? "°F" : "psi";
                case "enum:2": return temperature ? "" : "kPa";
                default: return "";
            }
        }

        private static String tyreValue(String raw, String unit, boolean temperature) {
            try {
                int reading = Integer.parseInt(raw);
                if (unit.isEmpty()) return "--";
                if (temperature) return Integer.toString(reading);
                // Match the factory pressure conversion used by the Tyres tile.
                if (reading < 0 || reading >= 255) return "--";
                switch (unit) {
                    case "bar": return reading / 10 + "." + reading % 10;
                    case "psi": return Integer.toString(reading / 2);
                    case "kPa": return Integer.toString(reading * 10);
                    default: return "--";
                }
            } catch (NumberFormatException invalid) {
                return "--";
            }
        }
    }

    private static final class Sample {
        Object raw;
        String comparable, lastRawValue;
        String unit = "", detail = "Awaiting source", optionDetail = "", availability = "";
        long samples, changes, received = -1;
        boolean rawValid, missing, checkOptions, dsiOptions;
        boolean seenValid, rawChanged, unparsed, seenUnparsed;

        void record(Object value, String unit, boolean valid, String detail, long now) {
            raw = value;
            this.unit = unit;
            this.detail = detail;
            rawValid = valid;
            unparsed = false;
            missing = false;
            received = now;
            samples++;
            String next = valid ? display(value) + "|" + unit : null;
            if (next != null) {
                rawChanged |= lastRawValue != null && !lastRawValue.equals(next);
                lastRawValue = next;
                seenValid |= !checkOptions || "Available".equals(availability);
            }
            if (next != null && (!checkOptions || availability.isEmpty() || "Available".equals(availability))) {
                if (comparable != null && !comparable.equals(next)) changes++;
                comparable = next;
            } else {
                comparable = null;
            }
        }

        void recordUnparsed(Object value, String detail, long now) {
            String preview = rawPreview(value, 0);
            String type = value instanceof Map ? "Object" : value instanceof List ? "Array" : value.getClass().getSimpleName();
            record(value instanceof Map || value instanceof List ? "[" + type + "]" : preview,
                "", false, type + " " + preview + " | " + detail, now);
            unparsed = seenUnparsed = true;
        }

        void clear(String reason) {
            raw = null;
            unit = "";
            missing = true;
            rawValid = false;
            unparsed = false;
            comparable = null;
            received = -1;
            detail = reason;
        }

        String state() {
            if (checkOptions && !availability.isEmpty() && !"Available".equals(availability)) return availability;
            if (missing) return "Missing";
            if (received < 0) return "Waiting";
            if (unparsed) return "Unparsed";
            if (!rawValid) return "Invalid";
            return checkOptions && availability.isEmpty() ? "Support unknown" : "Received";
        }
    }

    private final Supplier<DSIProxy> dsi;
    private final Supplier<RsiAccess> rsi;
    private final Supplier<CarVehicleStatesViewOptionsAPI.Attributes> asl;
    private final Path config;
    private List<Spec> configured = Collections.emptyList();
    private String[] tileDemand = new String[0];
    private String configText, configStatus = "";
    private long configAt;
    private Session session;

    VehicleSignalProbe() {
        this(() -> DSIProxyFactory.getDSIProxyAPI().getDSIProxy(),
            () -> (RsiAccess) DataMonitor.service(RsiAccess.class.getName()),
            () -> {
                ASLClientAPIRegistry registry = (ASLClientAPIRegistry) DataMonitor.service(ASLClientAPIRegistry.class.getName());
                return registry == null ? null : registry.getAPI(CarVehicleStatesViewOptionsAPI.class, 0).attributes();
            }, Boolean.getBoolean("moi3.oncar") ? Paths.get("/vw/moi3-signal-test.conf") : DataMonitor.path("moi3-signal-test.conf"));
    }

    VehicleSignalProbe(Supplier<DSIProxy> dsi, Supplier<RsiAccess> rsi,
                       Supplier<CarVehicleStatesViewOptionsAPI.Attributes> asl) {
        this(dsi,rsi,asl,null);
    }

    VehicleSignalProbe(Supplier<DSIProxy> dsi,Supplier<RsiAccess> rsi,
                       Supplier<CarVehicleStatesViewOptionsAPI.Attributes> asl,Path config) {
        this.dsi = dsi;
        this.rsi = rsi;
        this.asl = asl;
        this.config = config;
    }

    void reconcile(boolean visible, long now) {
        if (!visible) {
            Session previous = session;
            session = null;
            configAt = 0;
            if (previous != null) previous.close();
            return;
        }
        reload(now);
        if (session == null) session = new Session();
        session.configure(configured);
        session.connect(now);
    }

    List<Reading> readings(long now) {
        Session current = session;
        if (current != null) return current.readings(now);
        List<Reading> readings = new ArrayList<>();
        for (Spec spec : configured) {
            readings.add(spec.source.isTile() ? new Reading(spec, (SignalBook.Signal) null, now)
                : new Reading(spec, new Sample(), now));
        }
        return readings;
    }

    String[] demand() { return session == null ? new String[0] : tileDemand.clone(); }

    String status() {
        return session == null ? "Waiting for view to render" :
            session.dsiStatus + "  |  " + session.rsiStatus() + (configStatus.isEmpty() ? "" : "  |  " + configStatus);
    }

    private void reload(long now) {
        if (config == null || now < configAt) return;
        configAt = now + CONFIG_POLL_MS;
        try {
            String text = readConfig(config);
            if (text.equals(configText)) return;
            configText = text;
            List<Spec> next = parseConfig(text);
            configured = Collections.unmodifiableList(next);
            tileDemand = next.stream().filter(spec -> spec.source.isTile()).map(spec -> spec.property).toArray(String[]::new);
            configStatus = "Config: " + next.size() + " rows";
        } catch (IOException | SecurityException e) {
            configText = null;
            configStatus = "Config: read failed";
        } catch (IllegalArgumentException e) {
            configStatus = "Config: " + e.getMessage();
        }
    }

    private static String readConfig(Path file) throws IOException {
        if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) return "";
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Not a regular config file");
        try (InputStream input = Files.newInputStream(file)) {
            byte[] data = new byte[MAX_CONFIG_KIB * 1024 + 1];
            int length = 0, count;
            while (length < data.length && (count=input.read(data,length,data.length-length)) != -1) length += count;
            if (length == data.length) throw new IOException("Config exceeds " + MAX_CONFIG_KIB + " KiB");
            return new String(data,0,length,StandardCharsets.UTF_8);
        }
    }

    private static List<Spec> parseConfig(String text) {
        List<Spec> result = new ArrayList<>();
        Map<String,Source> endpoints = new HashMap<>();
        Set<String> keys = new HashSet<>();
        String[] lines = text.split("\\R");
        for (int i=0;i<lines.length;i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] fields = line.split("\\s+");
            Spec row;
            try {
                if (fields.length == 4 && fields[0].equals("dsi")) row = configuredDsi(fields,result);
                else if (fields.length == 2 && fields[0].equals("tile")) row = configuredTile(fields[1]);
                else if (fields.length == 6 && fields[0].equals("rsi")) {
                    for (int j=1;j<fields.length;j++) if (!token(fields[j])) throw new IllegalArgumentException();
                    if(fields[1].equals("-")||fields[2].equals("-")||fields[4].equals("-"))throw new IllegalArgumentException();
                    String key="/"+fields[1]+"/"+fields[2];
                    Source source=endpoints.get(key);
                    if(source==null){
                        if(endpoints.size()>=8)throw new IllegalArgumentException();
                        source=Source.RSI.endpoint().equals(key) ? Source.RSI : Source.TRIP.endpoint().equals(key)
                            ? Source.TRIP : new Source("RSI",fields[1],fields[2]);
                        endpoints.put(key,source);
                    }
                    boolean namedValue = fields[4].equals("currentValue") || fields[4].equals("switchValue");
                    String name = namedValue && !fields[3].equals("-") ? fields[3] : fields[4];
                    row=new Spec(source,name,fields[5].equals("-")?null:fields[5],null,fields[3],fields[4]);
                } else throw new IllegalArgumentException();
            } catch (ReflectiveOperationException | RuntimeException | LinkageError invalid) {
                throw new IllegalArgumentException("invalid row "+(i+1));
            }
            if (keys.add(row.key())) {
                if (result.size() >= MAX_ROWS) throw new IllegalArgumentException(MAX_ROWS + " rows maximum");
                result.add(row);
            }
        }
        return result;
    }

    private static boolean token(String value) {
        return "-".equals(value)||value.matches("[A-Za-z_][A-Za-z0-9_.-]{0,95}");
    }

    private static Spec configuredTile(String id) {
        int corner = Arrays.asList(TYRE_IDS).indexOf(id);
        if (corner < 0) throw new IllegalArgumentException();
        boolean temperature = corner >= TYRE_POSITIONS.length;
        Source source = temperature ? Source.TYRE_TEMPERATURE : Source.TYRE_PRESSURE;
        String name = (temperature ? "tyreTemperature" : "tyrePressure") + TYRE_POSITIONS[corner % TYRE_POSITIONS.length];
        return new Spec(source, name, null, null, null, id);
    }

    private static Spec configuredDsi(String[] fields,List<Spec> specs) throws ReflectiveOperationException {
        if (!fields[1].matches("org\\.dsi\\.ifc\\.[a-zA-Z0-9_]+\\.DSI[A-Za-z0-9_]+Listener") ||
            !fields[2].matches("update[A-Za-z0-9_]+") || !fields[3].matches("[A-Za-z][A-Za-z0-9_]*"))
            throw new IllegalArgumentException();
        Class<?> listener=Class.forName(fields[1],false,VehicleSignalProbe.class.getClassLoader());
        if(!listener.isInterface()||!DSIListener.class.isAssignableFrom(listener))throw new IllegalArgumentException();
        Class<?> payload=null;
        for(Method method:listener.getMethods()){
            Class<?>[] parameters=method.getParameterTypes();
            if(method.getName().equals(fields[2])&&parameters.length==2&&parameters[1]==Integer.TYPE &&
                parameters[0].getName().startsWith("org.dsi.ifc.")){
                if(payload!=null)throw new IllegalArgumentException();
                payload=parameters[0];
            }
        }
        if(payload==null)throw new IllegalArgumentException();
        int samePayload=0;
        for(Method method:listener.getMethods()){
            Class<?>[] parameters=method.getParameterTypes();
            if(parameters.length==2&&parameters[0]==payload&&parameters[1]==Integer.TYPE) samePayload++;
        }
        if (samePayload != 1) throw new IllegalArgumentException();
        Set<Class<?>> listeners=new HashSet<>();
        for(Spec spec:specs)if(spec.source.listener!=null)listeners.add(spec.source.listener);
        if(!listeners.contains(listener)&&listeners.size()>=8)throw new IllegalArgumentException();

        Source known = null;
        for (Spec spec : KNOWN_SPECS) {
            if (spec.source.listener != listener || spec.source.payload != payload) continue;
            if (spec.name.equals(fields[3])) return spec;
            known = spec.source;
        }
        Field field=payload.getField(fields[3]);
        Class<?> type=field.getType();
        if (Modifier.isStatic(field.getModifiers()) || !(type.isPrimitive() && type != Character.TYPE || type == String.class))
            throw new IllegalArgumentException();
        if (listener == Source.OIL.listener && payload == Source.OIL.payload) known = Source.OIL;
        return new Spec(known == null ? new Source("DSI",listener,payload,null,null) : known, fields[3], null, null);
    }

    private final class Session {
        List<Spec> specs = Collections.emptyList();
        List<Sample> samples = Collections.emptyList();
        volatile boolean active = true;
        volatile String dsiStatus = "DSI waiting";
        DSIProxy proxy;
        final Map<Class<?>,DSIProxyInterceptor> observing = new LinkedHashMap<>();
        final Map<String,RsiBinding> bindings = new LinkedHashMap<>();
        final Set<Class<?>> wantedListeners = new LinkedHashSet<>();
        long retry;
        boolean highSeeded = true, midSeeded = true;

        void configure(List<Spec> next) {
            if(specs==next)return;
            List<RsiBinding> removed=new ArrayList<>();
            synchronized(this){
                Map<String,Sample> previous=new HashMap<>();
                for(int i=0;i<specs.size();i++)previous.put(sampleKey(specs.get(i)),samples.get(i));
                Map<String,RsiBinding> nextBindings=new LinkedHashMap<>();
                List<Sample> nextSamples=new ArrayList<>();
                wantedListeners.clear();
                for(Spec spec:next){
                    RsiBinding binding=null;
                    if(spec.source.isRsi()){
                        String endpoint=spec.source.endpoint();
                        binding=nextBindings.get(endpoint);
                        if(binding==null){
                            binding=bindings.get(endpoint);
                            if(binding==null)binding=new RsiBinding(spec.source);
                            nextBindings.put(endpoint,binding);
                        }
                    } else if (spec.source.listener != null) wantedListeners.add(spec.source.listener);
                    Sample sample=previous.get(sampleKey(spec));
                    if(sample==null){
                        sample=new Sample();
                        sample.checkOptions=!spec.source.isRsi();
                        if(binding!=null)binding.decode(spec,sample);
                    }
                    nextSamples.add(sample);
                }
                for(RsiBinding binding:bindings.values())if(!nextBindings.containsKey(binding.source.endpoint()))removed.add(binding);
                bindings.clear();
                bindings.putAll(nextBindings);
                specs=next;
                samples=nextSamples;
                highSeeded = !next.stream().anyMatch(spec -> spec.source == Source.HIGH);
                midSeeded = !next.stream().anyMatch(spec -> spec.source == Source.MID);
                retry=0;
            }
            for(RsiBinding binding:removed)binding.close();
        }

        private String sampleKey(Spec spec) {return spec.key()+" "+spec.unitKey;}

        void connect(long now) {
            if (now < retry) return;
            retry = now + 5000;
            for (Class<?> listener : new ArrayList<>(observing.keySet())) {
                if(!wantedListeners.contains(listener))removeObserver(listener);
            }
            if (observing.size() < wantedListeners.size()) {
                try {
                    if (proxy == null) proxy = dsi.get();
                    for (Class<?> listener : wantedListeners) {
                        if (observing.containsKey(listener)) continue;
                        try {
                            DSIProxyInterceptor observer=new DSIProxyInterceptor(){
                                public boolean before(String name,int instance,int method,Object[] args){return true;}
                                public void after(String name,int instance,int method,Object[] args){afterDsi(listener,instance,method,args);}
                            };
                            proxy.addListenerInterceptor(listener,observer);
                            observing.put(listener,observer);
                        } catch (RuntimeException | LinkageError unavailable) {
                            // A missing service must not block the other observers.
                        }
                    }
                } catch (RuntimeException | LinkageError unavailable) {
                    // Retry getting the factory proxy while the view is visible.
                }
            }
            dsiStatus = "DSI " + observing.size() + "/" + wantedListeners.size() + " listening";
            // ViewOptions can arrive before the screen opens. Seed from ASL's cached copy.
            if (!highSeeded || !midSeeded) {
                try {
                    CarVehicleStatesViewOptionsAPI.Attributes attributes = asl.get();
                    if (attributes != null) {
                        if (!highSeeded && attributes.isDynamicVehicleInfoHighFrequentValid()) {
                            highSeeded = seed(Source.HIGH, attributes.getDynamicVehicleInfoHighFrequent());
                        }
                        if (!midSeeded && attributes.isDynamicVehicleInfoMidFrequentValid()) {
                            midSeeded = seed(Source.MID, attributes.getDynamicVehicleInfoMidFrequent());
                        }
                    }
                } catch (RuntimeException | LinkageError unavailable) {
                    // Live DSI ViewOptions are still observed when ASL is unavailable.
                }
            }
            for (RsiBinding binding : bindings.values()) if (binding.subscription == null) binding.open();
        }

        String rsiStatus() {
            int reporting=0;
            for(RsiBinding binding:bindings.values())if(binding.received>=0)reporting++;
            return "RSI " + reporting + "/" + bindings.size() + " reporting";
        }

        private final class RsiBinding {
            final Source source;
            volatile RsiSubscription<RsiResource> subscription;
            boolean pushSeen;
            volatile long received=-1;
            boolean initial;
            Map<String,Map<String,Object>> byName=Collections.emptyMap();
            Map<String,Object> only;
            int count;

            RsiBinding(Source source) { this.source = source; }

            void open() {
                RsiAccess access;
                RsiSubscription<RsiResource> opened;
                RsiParams params = new RsiParamsCreator().setLimit(64).create();
                try {
                    access = rsi.get();
                    opened = access.subscribeToResource(source.service, source.resource, params);
                    synchronized (Session.this) {
                        pushSeen = false;
                        subscription = opened;
                    }
                    opened.thenAccept(rows -> acceptRsi(this, opened, rows, false));
                    opened.onError(error -> failed(opened, false));
                } catch (RuntimeException | LinkageError unavailable) {
                    close();
                    clearRows("RSI resource unavailable: "+source.endpoint());
                    return;
                }
                try {
                    access.readResource(source.service, source.resource, params)
                        .thenAccept(rows -> acceptRsi(this, opened, rows, true)).onError(error -> failed(opened, true));
                } catch (RuntimeException | LinkageError unavailable) {
                    failed(opened, true);
                }
            }

            void failed(RsiSubscription<RsiResource> opened, boolean initial) {
                synchronized (Session.this) {
                    if (!active || subscription != opened || (initial && pushSeen)) return;
                    if (!initial) {
                        pushSeen = true;
                    }
                    if(!initial||received<0)clearRows((initial?"RSI initial read failed: ":"RSI disconnected: ")+source.endpoint());
                }
            }

            void clearRows(String reason) {
                synchronized(Session.this){
                    received=-1;
                    byName=Collections.emptyMap();
                    only=null;
                    for(int i=0;i<specs.size();i++)if(belongs(specs.get(i)))samples.get(i).clear(reason);
                }
            }

            boolean belongs(Spec spec) {return spec.source.isRsi()&&spec.source.endpoint().equals(source.endpoint());}

            void decode(Spec spec,Sample sample) {
                if(received<0)return;
                Map<String,Object> row=spec.record.equals("-")?(count==1?only:null):byName.get(spec.record);
                if(row==null){
                    sample.clear(spec.record.equals("-")&&count>1?"Multiple records; specify a name for "+source.endpoint():"Record absent from "+source.endpoint());
                    return;
                }
                Object value=RsiProbe.present(row.get(spec.property));
                if(value==null){sample.clear("Field absent from "+source.endpoint());return;}
                Object unit=spec.unitKey==null?"raw":RsiProbe.present(row.get(spec.unitKey));
                Object special=RsiProbe.present(row.get("specialState"));
                Object restriction=RsiProbe.present(row.get("restrictionReason"));
                String detail=(initial?"Initial read ":"Subscription ")+source.endpoint()+" | specialState="+display(special)
                    +" | restrictionReason="+display(restriction);
                boolean switchValue = spec.property.equals("switchValue") && !spec.record.equals("-")
                    && (value instanceof Boolean || value instanceof String && !((String)value).trim().isEmpty());
                if (!(value instanceof Number) && !switchValue) {
                    sample.recordUnparsed(value,detail,received);
                    return;
                }
                boolean valid=(switchValue||finite(value))&&unit instanceof String&&!((String)unit).isEmpty()
                    &&(spec.expectedUnit==null||spec.expectedUnit.equals(unit))
                    &&(special==null||"normal".equals(special))&&(restriction==null||"none".equals(restriction));
                sample.record(value,unit instanceof String?(String)unit:"",valid,detail,received);
            }

            void close() {
                RsiSubscription<RsiResource> opened = subscription;
                subscription = null;
                if (opened != null) try {
                    opened.unsubscribe();
                } catch (RuntimeException failure) {
                    System.err.println("[SIGNAL TEST] RSI unsubscribe: " + failure.getClass().getSimpleName());
                }
            }
        }

        private synchronized boolean seed(Source source, Object options) {
            if (options == null) return false;
            for (int i = 0; i < specs.size(); i++) {
                Spec spec = specs.get(i);
                Sample sample = samples.get(i);
                if (spec.source != source || sample.dsiOptions || spec.aslOption==null || spec.aslOptionSet==null) continue;
                try {
                    if (!Boolean.TRUE.equals(spec.aslOptionSet.invoke(options))) continue;
                    FunctionState state = (FunctionState) spec.aslOption.invoke(options);
                    if (state == null) continue;
                    if (state.isIsExistentSet() && !state.getIsExistent()) sample.availability = "Not installed";
                    else if (state.isIsAvailableSet()) sample.availability = state.getIsAvailable() ? "Available" : "Unavailable";
                    if (!sample.availability.isEmpty() && !"Available".equals(sample.availability)) sample.comparable = null;
                    sample.optionDetail = "ASL ViewOptions" + (state.isRestrictionSet() ? " restriction=" + state.getRestriction() : "");
                } catch (ReflectiveOperationException ignored) {
                    // A failed cache read leaves support unknown until DSI delivers an option.
                }
            }
            return true;
        }

        synchronized void afterDsi(Class<?> listener, int instance, int method, Object[] args) {
            if (!active || instance != 0 || args == null || args.length != 2 || !(args[1] instanceof Integer)) return;
            Object payload = args[0];
            int flag = (Integer) args[1];
            boolean valid = flag == DSIListener.ATTRVALIDFLAG_VALID;
            boolean oilOption = payload instanceof CarViewOption && listener == Source.OIL.listener && isOilOption(method);
            long now = VehicleSources.now();
            for (int i = 0; i < specs.size(); i++) {
                Spec spec = specs.get(i);
                if (spec.source.listener!=listener) continue;
                Sample sample = samples.get(i);
                if (spec.source.payload.isInstance(payload)) {
                    Object value = field(spec.value, payload);
                    String detail = spec.value.getType().getSimpleName() + " | validFlag=" + flag;
                    if (value instanceof CarBCSpeed) {
                        CarBCSpeed speed = (CarBCSpeed) value;
                        String unit = DrivingDynamics.speedUnit(speed.speedUnit);
                        sample.record(speed.speedValue, unit, valid && finite(speed.speedValue)
                                && speed.speedValueState == CarConstants.BCVALUESTATE_VALID && !unit.startsWith("enum:"),
                            detail + " | speedValueState=" + speed.speedValueState + " speedUnit=" + speed.speedUnit, now);
                    } else if ("batteryClimateState".equals(spec.name)) {
                        String climate = batteryClimate((Integer) value);
                        sample.record(value, "", valid && climate != null && (Integer) value != DSICarHybrid.BATTERYCONTROLBATTERYCLIMATESTATE_INIT,
                            detail + " | " + (climate == null ? "Unknown climate state" : climate), now);
                    } else if (spec.source == Source.ENERGY_FLOW && "iCEState".equals(spec.name)) {
                        int role = (Integer) value;
                        sample.record(value, "", valid && role >= DSICarHybrid.ICESTATE_INACTIVE
                            && role <= DSICarHybrid.ICESTATE_PASSIVMODE, detail, now);
                    } else if (spec.source == Source.SEMI_STATIC && "maxTorque".equals(spec.name)) {
                        int torque = (Integer) value;
                        sample.record(value, "Nm", valid && torque > 0 && torque <= 2045,
                            detail + " | Display limit from Motor_25", now);
                    } else if (spec.source == Source.HYBRID && "current".equals(spec.name)) {
                        int current = (Integer) value;
                        sample.record(value, "raw", valid && current >= 0 && current <= 240,
                            detail + " | Charging status current; measurement basis unverified", now);
                    } else if (spec.source == Source.OIL) {
                        OilLevelData oil = (OilLevelData) payload;
                        sample.record(value, "raw", valid && value != null, detail
                            + " | oilsystem=" + oil.oilsystem + " bargraph=" + oil.bargraph, now);
                    } else if (spec.batteryOk!=null) {
                        RDKResidualBatteryLifetime lifetime = (RDKResidualBatteryLifetime) payload;
                        int months = DSICarComfort.RDKBATTERYLIFETIMEUNIT_MONTH;
                        int percent = DSICarComfort.RDKBATTERYLIFETIMEUNIT_PERCENT;
                        int number = (Integer) value, unit = lifetime.lifetimeUnit;
                        int maximum = unit == months ? 120 : unit == percent ? 100 : -1;
                        String battery = lifetime.batteryState == null ? "--" : display(field(spec.batteryOk, lifetime.batteryState));
                        sample.record(value, unit == months ? "months" : unit == percent ? "%" : "enum:" + unit,
                            valid && number >= 0 && number <= maximum, detail + " | batteryOK=" + battery
                                + (number == 255 ? " | Unavailable sentinel" : ""), now);
                    } else {
                        sample.record(value, "", valid && (value instanceof Boolean || value instanceof String || finite(value)), detail, now);
                    }
                } else if (oilOption && spec.source == Source.OIL) {
                    applyDsiOption(sample, (CarViewOption) payload, flag, "DSI updateOilLevelViewOption");
                } else if (spec.option!=null && spec.source.options.isInstance(payload)) {
                    CarViewOption option = (CarViewOption) field(spec.option, payload);
                    applyDsiOption(sample, option, flag, "DSI ViewOptions." + spec.option.getName());
                }
            }
        }

        private synchronized void acceptRsi(RsiBinding binding, RsiSubscription<RsiResource> opened, RsiResource rows, boolean initial) {
            if (!active || bindings.get(binding.source.endpoint())!=binding || binding.subscription != opened || rows == null || (initial && binding.pushSeen)) return;
            if (!initial) binding.pushSeen = true;
            Map<String, Map<String, Object>> byName = new HashMap<>();
            Map<String, Object> only = null;
            int count = 0;
            for (Map<String, Object> row : rows) {
                if (row == null) continue;
                only = new HashMap<>(row);
                count++;
                byName.putIfAbsent(display(row.get("name")), only);
                if(count==64)break;
            }
            binding.received=VehicleSources.now();
            binding.initial=initial;
            binding.byName=byName;
            binding.only=only;
            binding.count=count;
            for(int i=0;i<specs.size();i++)if(binding.belongs(specs.get(i)))binding.decode(specs.get(i),samples.get(i));
        }

        synchronized List<Reading> readings(long now) {
            List<Reading> result = new ArrayList<>();
            SignalBook book = TileFeed.nativeBook();
            for (int i = 0; i < specs.size(); i++) {
                Spec spec = specs.get(i);
                result.add(spec.source.isTile() ? new Reading(spec, book == null ? null : book.signal(spec.property), now)
                    : new Reading(spec, samples.get(i), now));
            }
            return result;
        }

        void close() {
            active = false;
            for (Class<?> listener : new ArrayList<>(observing.keySet())) removeObserver(listener);
            for (RsiBinding binding : bindings.values()) binding.close();
        }

        void removeObserver(Class<?> listener) {
            try {
                proxy.removeListenerInterceptor(listener,observing.get(listener));
                observing.remove(listener);
            } catch (RuntimeException failure) {
                System.err.println("[SIGNAL TEST] DSI observer removal: " + failure.getClass().getSimpleName());
            }
        }
    }

    private static Object field(Field field, Object payload) {
        try {
            return field.get(payload);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(field.toString(), e);
        }
    }

    private static boolean isOilOption(int method) {
        try {
            int index = Utils.getTypeIndex(DSICarVehicleStatesListener.class);
            return "updateOilLevelViewOption".equals(Utils.getRuntimeListenerMethodName(index, method));
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static void applyDsiOption(Sample sample, CarViewOption option, int flag, String source) {
        sample.dsiOptions = true;
        sample.availability = flag == DSIListener.ATTRVALIDFLAG_VALID && option != null ? availability(option.state) : "";
        sample.optionDetail = source + " validFlag=" + flag
            + (option == null ? "" : " state=" + option.state + " reason=" + option.reason);
        if (!sample.availability.isEmpty() && !"Available".equals(sample.availability)) sample.comparable = null;
    }

    private static String availability(int value) {
        switch (value) {
            case CarConstants.VIEWOPTIONSTATE_NOT_EXISTING: return "Not installed";
            case CarConstants.VIEWOPTIONSTATE_NOT_ACCESSIBLE: return "Unavailable";
            case CarConstants.VIEWOPTIONSTATE_NORMAL_OPERATION: return "Available";
            default: return "";
        }
    }

    private static String engineRoleLabel(int value) {
        switch (value) {
            case DSICarHybrid.ICESTATE_NOTSUPPORTED: return "Not supported";
            case DSICarHybrid.ICESTATE_INIT: return "Initializing";
            case DSICarHybrid.ICESTATE_INACTIVE: return "Inactive";
            case DSICarHybrid.ICESTATE_GENERATORMODE: return "Generating";
            case DSICarHybrid.ICESTATE_DRIVEMODE: return "Driving";
            case DSICarHybrid.ICESTATE_PASSIVMODE: return "Passive";
            default: return "Unknown";
        }
    }

    private static String batteryClimate(int value) {
        switch (value) {
            case DSICarHybrid.BATTERYCONTROLBATTERYCLIMATESTATE_INIT: return "Initializing";
            case DSICarHybrid.BATTERYCONTROLBATTERYCLIMATESTATE_OFF: return "Off";
            case DSICarHybrid.BATTERYCONTROLBATTERYCLIMATESTATE_COOLING: return "Cooling";
            case DSICarHybrid.BATTERYCONTROLBATTERYCLIMATESTATE_HEATING: return "Heating";
            default: return null;
        }
    }

    private static boolean finite(Object value) {
        return value instanceof Number && Double.isFinite(((Number) value).doubleValue());
    }

    private static String display(Object value) {
        return value == null ? "--" : String.valueOf(value);
    }

    private static String rawPreview(Object value, int depth) {
        if (value instanceof Map) {
            if (depth == 2) return "{...}";
            StringJoiner fields = new StringJoiner(", ", "{", "}");
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (fields.length() >= 90) { fields.add("..."); break; }
                fields.add(rawPreview(entry.getKey(), depth + 1) + ": " + rawPreview(entry.getValue(), depth + 1));
            }
            return truncatePreview(fields.toString());
        }
        if (value instanceof List) {
            if (depth == 2) return "[...]";
            StringJoiner items = new StringJoiner(", ", "[", "]");
            for (Object item : (List<?>) value) {
                if (items.length() >= 90) { items.add("..."); break; }
                items.add(rawPreview(item, depth + 1));
            }
            return truncatePreview(items.toString());
        }
        if (value == null) return "null";
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return truncatePreview(String.valueOf(value)).replace('\n', ' ').replace('\r', ' ');
        }
        return "[" + value.getClass().getSimpleName() + "]";
    }

    private static String truncatePreview(String value) {
        return value.length() <= 110 ? value : value.substring(0, 107) + "...";
    }
}

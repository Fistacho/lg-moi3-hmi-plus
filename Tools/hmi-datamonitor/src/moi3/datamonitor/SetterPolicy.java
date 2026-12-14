package moi3.datamonitor;

/** Low-level writes are reviewed by exact owner, name and descriptor, never by a name prefix. */
final class SetterPolicy {
    private static final String UNITS="org.dsi.ifc.cartimeunitslanguage.DSICarTimeUnitsLanguage";
    static String blocked(SetterCatalog.Entry entry) {
        if("DSI".equals(entry.layer)) {
            if(UNITS.equals(entry.owner)&&"(I)V".equals(entry.descriptor)&&
                ("setPressureUnit".equals(entry.name)||"setTemperatureUnit".equals(entry.name)))return "";
            return "DSI setter needs individual review";
        }
        // These APIs contain parking-brake/ESC, motion, restraint and assistance controls.
        // Keep their declarations visible, but do not expose an arbitrary write path.
        String owner=entry.owner;
        if(owner.contains(".carfas.")||owner.contains(".carparking.")||owner.contains(".settings.brake.")||
            owner.contains(".settings.seats.")||owner.contains(".car.fpa.")||entry.name.toLowerCase(java.util.Locale.ROOT).contains("factorydefault"))
            return "Vehicle-control setter needs individual review";
        return "";
    }
    static String hint(SetterCatalog.Entry entry) {
        if("DSI".equals(entry.layer)&&blocked(entry).isEmpty())return "setPressureUnit".equals(entry.name)?"0 = bar, 1 = psi, 2 = kPa":"0 = Celsius, 1 = Fahrenheit";
        return "JSON array in signature order; callback is supplied automatically";
    }
    static void validate(SetterCatalog.Entry entry,Object[] args) {
        String reason=blocked(entry);if(!reason.isEmpty())throw new IllegalArgumentException(reason);
        if("DSI".equals(entry.layer)) {
            int value=(Integer)args[0],maximum="setPressureUnit".equals(entry.name)?2:1;
            if(value<0||value>maximum)throw new IllegalArgumentException("Value must be 0.."+maximum);
        }
    }
}

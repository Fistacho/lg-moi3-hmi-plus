package moi3.performance;

/** Factory logical image bindings for H42.325.153.
 * Four shape variants: left edge, middle A, middle B, right edge. Skin3 shifts IDs by one.
 * Referenced, complete sets suited to light dial text. White web-content surfaces and masks are excluded.
 * Duplicate artwork is listed once; colour labels describe the actual bitmap palette.
 */
final class TileBackgrounds {
    private TileBackgrounds() {}
    /** Generated logical IDs shift by one in Skin3; physical bitmap IDs are unrelated. */
    static int drivingImageId(int display,int skin){
        int[] positions={0,1,2,2,1,3};
        if(display<0||display>=positions.length||skin!=2&&skin!=3)throw new IllegalArgumentException("Unsupported tile display or skin");
        return LOGICAL[2][positions[display]]+(skin==3?1:0);
    }
    static final int CARBON_FIBRE=32,CUPRA=33;
    // Preference IDs stay stable. Retired choices remain catalogued for stable saved IDs.
    static final int[] AVAILABLE={1,2,3,4,6,7,9,10,11,12,32,33};
    static boolean isAvailable(int id){return indexOf(id)>=0;}
    static int indexOf(int id){for(int i=0;i<AVAILABLE.length;i++)if(AVAILABLE[i]==id)return i;return -1;}
    static int idAt(int index){return index>=0&&index<AVAILABLE.length?AVAILABLE[index]:-1;}
    static String[] labels(){String[] result=new String[AVAILABLE.length];for(int i=0;i<result.length;i++)result[i]=LABELS[AVAILABLE[i]];return result;}
    static String customName(int choice){return choice==3?"black":choice==CARBON_FIBRE?"carbon-fibre":choice==CUPRA?"cupra":null;}
    static final String[] LABELS={
        "Automatic",
        "Near black",
        "Steel blue",
        "Black",
        "Dark purple",
        "Purple waves",
        "Blue waves",
        "Green",
        "Teal",
        "Copper",
        "Dark blue",
        "Charcoal",
        "Slate blue",
        "Teal bands",
        "Teal glow",
        "Teal chevrons",
        "Red asphalt - drift",
        "Green asphalt",
        "Grey asphalt - curve",
        "Grey asphalt - road",
        "Red asphalt - sport",
        "Red asphalt - CUPRA",
        "Grey asphalt - gear",
        "Brown rock",
        "Grey dots",
        "Rainbow lines",
        "Orange lines",
        "Blue dots",
        "Teal lines",
        "Copper dashes",
        "Green dots",
        "Amber dashes",
        "Carbon fibre",
        "Cupra",
    };
    static final int[][] LOGICAL={
        null, // Automatic
        {490,544,588,632}, // Climate
        {489,543,587,631}, // Driving data
        null, // Solid black
        {483,537,581,625}, // Radio / media - loading
        {486,540,584,628}, // Radio
        {484,538,582,626}, // Media
        {519,564,609,653}, // Phone
        {484,570,615,626}, // Phone projection
        {491,545,589,633}, // Tutorial
        {504,558,602,646}, // Intelligent hybrid
        {493,547,591,635}, // Vehicle - loading
        {494,548,592,636}, // Parking
        {522,567,612,656}, // Battery manager
        {523,568,613,657}, // Energy manager
        {524,569,614,658}, // Recuperation
        {497,551,595,639}, // Drive profile - Drift
        {498,552,596,640}, // Drive profile - Eco
        {495,549,593,637}, // Drive profile - Comfort
        {500,554,598,642}, // Drive profile - Normal
        {503,557,601,645}, // Drive profile - Sport
        {496,550,594,638}, // Drive profile - CUPRA
        {499,553,597,641}, // Drive profile - Individual
        {501,555,599,643}, // Drive profile - Offroad
        {480,533,577,622}, // Ambient - neutral
        {479,532,576,621}, // Ambient - Individual
        {478,531,575,620}, // Ambient - Drive Profile
        {477,530,574,619}, // Ambient - Cold
        {476,529,573,618}, // Ambient - Calm
        {475,528,572,617}, // Ambient - Active
        {482,535,579,624}, // Ambient - Wellness
        {481,534,578,623}, // Ambient - Warm
        null, // Authored carbon fibre
        null, // Authored Cupra copper
    };
}

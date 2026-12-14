package moi3.ui;

/**
 * Single source of truth for tile backgrounds. Factory visual positions are
 * distinct from persistent desktop slot IDs. Factory images by visual position:
 * 0 left edge, 1 and 4 = middle A (637 px), 2 and 3 = middle B (606 px), 5 right edge.
 * Nine-slot desktop, tiles 1..9: left, A, B | B, A, B | B, A, right.
 * Native tile adapters and ClimateBackground both derive from this table.
 */
public final class TileSlots {
    public static final String LEFT_EDGE="LEFT_EDGE",A="A",B="B",RIGHT_EDGE="RIGHT_EDGE";
    private static final String[] FACTORY_ROLE={LEFT_EDGE,A,B,B,A,RIGHT_EDGE};
    /** Visual factory position per actual slot 0..8; column (visual%3) equals slot%3. */
    private static final int[] NINE_VISUAL={0,1,2,3,4,2,3,4,5};
    private static boolean nineSlots;
    private TileSlots() {}
    public static void enableNineSlots(){nineSlots=true;}
    public static int display(int slot){
        if(nineSlots&&slot>=0&&slot<9)return NINE_VISUAL[slot];
        return slot>=6&&slot<9?slot-3:slot;
    }
    /** Background role of an actual slot: LEFT_EDGE, A, B or RIGHT_EDGE (null if invalid). */
    public static String role(int slot){int v=display(slot);return v>=0&&v<6?FACTORY_ROLE[v]:null;}
}

package moi3.sportmonitor;

/** Independent selector state for the three instruments. */
final class MonitorState {
    static final String[] NAMES={"Boost pressure","G-meter","Coolant temperature","Power","Oil temperature"};
    private final int[] selected={0,3,4};
    int selected(int column){return selected[column];}
    void cycle(int column,int direction){selected[column]=(selected[column]+direction%NAMES.length+NAMES.length)%NAMES.length;}
    void select(int column,int kind){if(column<0||column>=3||kind<0||kind>=NAMES.length)throw new IllegalArgumentException("Instrument");selected[column]=kind;}
}

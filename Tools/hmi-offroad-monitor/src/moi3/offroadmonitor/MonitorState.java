package moi3.offroadmonitor;

/** Independent selector state for the three instruments. */
final class MonitorState {
    static final String[] NAMES={"Compass","Altitude","Coolant temperature","Oil temperature","Steering angle"};
    private final int[] selected={0,1,4};
    int selected(int column){return selected[column];}
    void cycle(int column,int direction){selected[column]=(selected[column]+direction%NAMES.length+NAMES.length)%NAMES.length;}
    void select(int column,int kind){if(column<0||column>=3||kind<0||kind>=NAMES.length)throw new IllegalArgumentException("Instrument");selected[column]=kind;}
}

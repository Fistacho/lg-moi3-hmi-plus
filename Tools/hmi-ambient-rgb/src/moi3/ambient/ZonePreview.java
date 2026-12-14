package moi3.ambient;

import de.vw.mib.widgets.models.GenericCarAdjusterModel;
import de.vw.mib.widgets.event.PropertyChangedListener;

/** Color only the factory Individual illustration; never change feature activation or brightness. */
final class ZonePreview {
    // H42.325.153 CarAmbienceLightApiModel.updateFeatureColorValues(): base=2, contour=3.
    static final int BASE=2,CONTOUR=3;
    final GenericCarAdjusterModel[] graphics;
    final int[] chosen={-1,-1};
    boolean updating,bound;
    final PropertyChangedListener listener=(widget,id)->{
        if(id==GenericCarAdjusterModel.PID_FEATURE_COLOR_VALUES&&!updating)refresh();
    };

    ZonePreview(GenericCarAdjusterModel... graphics){this.graphics=graphics;}
    void bind(){
        if(bound)return;
        for(GenericCarAdjusterModel graphic:graphics)if(graphic!=null)graphic.addPropertyChangedListener(listener);
        bound=true;refresh();
    }
    void unbind(){
        if(!bound)return;
        for(GenericCarAdjusterModel graphic:graphics)if(graphic!=null)graphic.removePropertyChangedListener(listener);
        bound=false;
    }
    void choose(boolean contour,int rgb){
        if(rgb<0||rgb>0xffffff)throw new IllegalArgumentException("Invalid preview color");
        chosen[contour?1:0]=rgb;refresh();
    }
    void refresh(){
        if(updating)return;
        updating=true;
        try{
            for(GenericCarAdjusterModel graphic:graphics){
                if(graphic==null)continue;
                int[] current=graphic.get_featureColorValues();
                if(current==null)continue;
                int[] next=null;
                for(int zone=0;zone<chosen.length;zone++){
                    int feature=zone==0?BASE:CONTOUR;
                    if(chosen[zone]==-1||feature>=current.length||current[feature]==(0xff000000|chosen[zone]))continue;
                    if(next==null)next=current.clone();
                    next[feature]=0xff000000|chosen[zone];
                }
                if(next!=null)graphic.set_featureColorValues(next);
            }
        }finally{updating=false;}
    }
}

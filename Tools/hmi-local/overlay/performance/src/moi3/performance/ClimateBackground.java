package moi3.performance;
import de.vw.mib.widgets.models.*;
import de.vw.mib.graphics.image.Image;
import de.vw.mib.skin.SkinImagePool;
import de.vw.mib.datapool.LocalDataSet;
import de.vw.mib.view.internal.tree.*;
import java.lang.reflect.*;
/** Resolve documented tile surfaces through the active skin's logical bindings, never physical bitmap IDs. */
final class ClimateBackground {
    static Image resolve(SkinImagePool pool,Image original){
        return resolve(pool,original,1);
    }
    static Image resolve(SkinImagePool pool,Image original,int choice){
        if(!TileBackgrounds.isAvailable(choice))return null;
        if(choice==2)return original;
        // Generated setup can temporarily clear the donor image during cached view re-entry.
        if(original==null)return null;
        int[] driving=TileBackgrounds.LOGICAL[2];
        for(int position=0;position<driving.length;position++)for(int shift=0;shift<=1;shift++){
            Image candidate=image(pool,driving[position]+shift);
            if(candidate!=null&&!candidate.isEmpty()&&original.equals(candidate)){
                return resolveShape(pool,original,choice,position,shift);
            }
        }
        return null;
    }
    private static Image resolveShape(SkinImagePool pool,Image original,int choice,int shape,int shift){
        if(original==null||!TileBackgrounds.isAvailable(choice))return null;
        if(choice==2)return original;
        String custom=TileBackgrounds.customName(choice);
        if(custom!=null)return customImage(custom,shape,original);
        Image selected=image(pool,TileBackgrounds.logicalImageId(choice,shape,shift));
        return selected==null||selected.isEmpty()?null:selected;
    }
    private static Image image(SkinImagePool pool,int id){try{return pool.getImage(id);}catch(RuntimeException unavailable){return null;}}
    private static Image customImage(String name,int shape,Image original){
        de.vw.mib.graphics.image.ScaleImage source=original.getCurrentImage();
        return new Image(new de.vw.mib.graphics.image.ScaleImage("moi3-tile-background:"+name+"-"+shape,source.getInsets(),source.getScaleMode(),source.getImageType()));
    }
    /** Authored tiles already know their factory shape and active skin bindings. */
    static StaticImageModel wrap(SkinImagePool pool,StaticImageModel source,int shape,int shift,boolean nearBlack){
        return (StaticImageModel)Proxy.newProxyInstance(StaticImageModel.class.getClassLoader(),new Class<?>[]{StaticImageModel.class},(proxy,method,args)->{
            int choice=nearBlack?1:TileThemeSettings.effectiveBackground();String name=method.getName();
            if(name.equals("get_image")){
                if(TileBackgrounds.customName(choice)!=null&&TileIcons.uri("Performance")==null)return source.get_image();
                Image selected=resolveShape(pool,source.get_image(),choice,shape,shift);return selected==null?source.get_image():selected;
            }
            try{return method.invoke(source,args);}catch(InvocationTargetException e){throw e.getCause();}
        });
    }
    static StaticImageModel wrap(FlowListModel flow,StaticImageModel source){
        for(WidgetModel child:flow.getChildren())if(child instanceof ListItemModel){
            Object clone=((ListItemModel)child).getCloneData();if(!(clone instanceof CloneData))continue;
            Object controller=((CloneData)clone).nodeController;if(controller==null)continue;
            try{Field field=AbstractNodeController.class.getDeclaredField("localDataSet");field.setAccessible(true);
                LocalDataSet data=(LocalDataSet)field.get(controller);final SkinImagePool pool=data.getSkinImagePool();final Image climate=resolve(pool,source.get_image());
                if(climate==null)continue;
                System.err.println("[PERFORMANCE] Climate background resolved for "+flow.getQualifiedName());
                return (StaticImageModel)Proxy.newProxyInstance(StaticImageModel.class.getClassLoader(),new Class<?>[]{StaticImageModel.class},(proxy,method,args)->{
                    int choice=TileThemeSettings.effectiveBackground();String name=method.getName();
                    if(name.equals("get_image")){
                        if(TileBackgrounds.customName(choice)!=null&&TileIcons.uri("Performance")==null)return source.get_image();
                        Image selected=resolve(pool,source.get_image(),choice);
                        return selected==null?source.get_image():selected;
                    }
                    try{return method.invoke(source,args);}catch(InvocationTargetException e){throw e.getCause();}
                });
            }catch(ReflectiveOperationException|RuntimeException failure){System.err.println("[PERFORMANCE] Climate background unavailable: "+failure);}
        }
        return source;
    }
}

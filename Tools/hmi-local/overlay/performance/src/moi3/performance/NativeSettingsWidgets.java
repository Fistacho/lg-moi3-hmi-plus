package moi3.performance;

import de.vw.mib.widgets.AbstractWidget;
import de.vw.mib.widgets.controller.WidgetController;
import de.vw.mib.widgets.models.*;
import de.vw.mib.widgets.params.WidgetParams;
import de.vw.mib.widgets.ui.WidgetUI;
import java.lang.reflect.*;
import java.util.*;

/** Complete native subtree construction before init, with all widget references rebound. */
final class NativeSettingsWidgets {
    private static final Map<Class<?>,TemplateProperties> NATIVE_PROPERTIES=new HashMap<Class<?>,TemplateProperties>();
    private static final Map<Class<?>,TemplateProperties> ACTION_PROPERTIES=new HashMap<Class<?>,TemplateProperties>();

    private NativeSettingsWidgets() {}
    static WidgetModel copy(WidgetModel donor, AbstractWidget root, Map<WidgetModel,WidgetModel> external) {
        return copy(donor,root,external,null);
    }
    static WidgetModel copy(WidgetModel donor, AbstractWidget root, Map<WidgetModel,WidgetModel> external,String rootName) {
        return copy(donor,root,external,rootName,false);
    }
    static WidgetModel copy(WidgetModel donor, AbstractWidget root, Map<WidgetModel,WidgetModel> external,String rootName,boolean readOnly) {
        return copy(donor,root,external,rootName,readOnly,false);
    }
    static WidgetModel copyAction(WidgetModel donor,AbstractWidget root,String rootName){
        return copy(donor,root,Collections.<WidgetModel,WidgetModel>emptyMap(),rootName,false,true);
    }
    private static WidgetModel copy(WidgetModel donor, AbstractWidget root, Map<WidgetModel,WidgetModel> external,String rootName,boolean readOnly,boolean action) {
        try {
            IdentityHashMap<WidgetModel,WidgetModel> widgets=new IdentityHashMap<WidgetModel,WidgetModel>();
            widgets.putAll(external);allocate(donor,root,widgets,action);initialize(donor,widgets,rootName,readOnly);return widgets.get(donor);
        } catch (ReflectiveOperationException failure) {throw new IllegalStateException("Unsupported native settings template: "+donor.get_name(),failure);}
    }
    private static void allocate(WidgetModel source,AbstractWidget root,Map<WidgetModel,WidgetModel> widgets,boolean action) throws ReflectiveOperationException {
        widgets.put(source,root!=null?root:action&&source instanceof DropDownButtonModel?new de.vw.mib.widgets.Button():(WidgetModel)source.getClass().getConstructor().newInstance());
        if(source instanceof ContainerModel)for(WidgetModel child:((ContainerModel)source).getChildren())allocate(child,null,widgets,action);
    }
    private static void initialize(WidgetModel source,Map<WidgetModel,WidgetModel> widgets,String rootName,boolean readOnly) throws ReflectiveOperationException {
        AbstractWidget target=(AbstractWidget)widgets.get(source);boolean action=source instanceof DropDownButtonModel&&!(target instanceof DropDownButtonModel);
        TemplateProperties properties=templateProperties(source.getClass(),action);
        WidgetParams params=properties.constructor.newInstance();
        Class<?> paramsType=properties.constructor.getDeclaringClass();
        for(Property property:properties.properties)
            property.field.set(params,rebind(property.getter.invoke(source),widgets));
        // Generated animation adapters own non-empty keyframe arrays. They cannot be shared with authored widgets.
        if(params instanceof de.vw.mib.widgets.params.ContainerParams) {
            de.vw.mib.animation.animations.KeyframeAnimation[] animations=((de.vw.mib.widgets.params.ContainerParams)params).keyframeAnimations;
            if(animations!=null&&animations.length!=0)throw new IllegalStateException("Native settings template has generated keyframe ownership");
        }
        // Authored rows own availability. Normalize in params, before setters can start live animations.
        if(rootName!=null&&target instanceof de.vw.mib.widgets.ListItem){params.availableInVariant=true;params.enabled=true;params.visible=true;}
        // Read-only controls must start disabled in params. Changing enabled
        // after installing a dropdown controller can close an uninitialized view.
        if(readOnly&&target instanceof AbstractButtonModel){params.enabled=false;paramsType.getField("interactive").setBoolean(params,false);}
        if(rootName!=null&&rootName.startsWith("Pixel")){
            params.availableInVariant=true;params.enabled=true;params.visible=true;params.alpha=255;
            if(target instanceof TextAreaModel)paramsType.getField("colorForeground").set(params,de.vw.mib.graphics.Color.WHITE);
            if(target instanceof AbstractButtonModel)paramsType.getField("interactive").setBoolean(params,true);
        }
        target.init(params,rootName==null?(source.get_name().startsWith("HMIPlus_")?source.get_name():"HMIPlus_"+source.get_name()):rootName,0);
        if(action){target.setUI(new de.vw.mib.widgets.ui.ButtonUI());target.setController(new de.vw.mib.widgets.controller.DefaultPushButtonController());}
        else{
            if(source.getUI()!=null)target.setUI((WidgetUI)source.getUI().getClass().getConstructor().newInstance());
            if(source.getController()!=null)target.setController((WidgetController)source.getController().getClass().getConstructor().newInstance());
        }
        if(source instanceof ContainerModel) {
            WidgetModel[] old=((ContainerModel)source).getChildren(),children=new WidgetModel[old.length];
            for(int i=0;i<old.length;i++){initialize(old[i],widgets,null,readOnly);children[i]=widgets.get(old[i]);}
            ((ContainerModel)target).setChildren(children);
        }
    }
    private static synchronized TemplateProperties templateProperties(Class<?> source,boolean action) throws ReflectiveOperationException {
        Map<Class<?>,TemplateProperties> cache=action?ACTION_PROPERTIES:NATIVE_PROPERTIES;
        TemplateProperties cached=cache.get(source);
        if(cached!=null)return cached;
        String type=(action?"Button":source.getSimpleName())+"Params";
        Class<?> paramsType;
        try{paramsType=Class.forName("generated.de.vw.mib.widgets.params."+type);}
        catch(ClassNotFoundException absent){paramsType=Class.forName("de.vw.mib.widgets.params."+type);}
        List<Property> properties=new ArrayList<Property>();
        for(Field field:paramsType.getFields()){
            if(Modifier.isStatic(field.getModifiers())||field.getName().equals("generated"))continue;
            Method getter;
            try{getter=source.getMethod("get_"+field.getName());}
            catch(NoSuchMethodException absent){getter=source.getMethod("is_"+field.getName());}
            properties.add(new Property(field,getter));
        }
        TemplateProperties result=new TemplateProperties(paramsType.asSubclass(WidgetParams.class).getConstructor(),properties);
        cache.put(source,result);
        return result;
    }
    private static final class TemplateProperties {
        final Constructor<? extends WidgetParams> constructor;
        final List<Property> properties;
        TemplateProperties(Constructor<? extends WidgetParams> constructor,List<Property> properties){
            this.constructor=constructor;
            this.properties=properties;
        }
    }
    private static final class Property {
        final Field field;
        final Method getter;
        Property(Field field,Method getter){this.field=field;this.getter=getter;}
    }
    private static Object rebind(Object value,Map<WidgetModel,WidgetModel> widgets) {
        if(value instanceof WidgetModel) {
            WidgetModel replacement=widgets.get(value);
            // Native modal ownership is shared, as for the factory brightness and skin dropdowns.
            if(replacement==null&&value instanceof InactiveAreaModel)return value;
            if(replacement==null)throw new IllegalStateException("External native widget reference: "+((WidgetModel)value).get_name());
            return replacement;
        }
        if(value!=null&&value.getClass().isArray()) {
            int length=Array.getLength(value);Object result=Array.newInstance(value.getClass().getComponentType(),length);
            for(int i=0;i<length;i++)Array.set(result,i,rebind(Array.get(value,i),widgets));return result;
        }
        return value;
    }
    static WidgetModel find(WidgetModel root,String name) {
        if(root==null)return null;
        if(name.equals(root.get_name())||("HMIPlus_"+name).equals(root.get_name()))return root;
        if(root instanceof ContainerModel)for(WidgetModel child:((ContainerModel)root).getChildren()){WidgetModel found=find(child,name);if(found!=null)return found;}
        return null;
    }
}

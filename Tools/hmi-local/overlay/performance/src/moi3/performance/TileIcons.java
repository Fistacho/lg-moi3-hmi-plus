package moi3.performance;

import de.vw.mib.graphics.Insets;
import de.vw.mib.graphics.image.Image;
import de.vw.mib.graphics.image.ScaleImage;
import de.vw.mib.graphics.image.spi.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.ByteBuffer;
import java.util.*;

/** Handles module artwork and delegates factory images to the original provider. */
final class TileIcons implements InvocationHandler {
    private static final String DIAL_FACE_PREFIX="moi3-dial-face:";
    private static final String SHIFT_BACKGROUND_PREFIX="moi3-shift-background:";
    private static TileIcons installed;
    private final ImageSPI delegate;
    private final Map<String,byte[]> pixels=new HashMap<String,byte[]>();
    private final Map<String,int[]> sizes=new HashMap<String,int[]>();
    private final Set<ByteBuffer> owned=Collections.newSetFromMap(new IdentityHashMap<ByteBuffer,Boolean>());
    private DialFace cachedFace;
    private PngRgba cachedFaceImage;
    private TileIcons(ImageSPI delegate)throws IOException {
        this.delegate=delegate;
        for(String name:new String[]{"performance","tyres","electrical","vehicle","temperatures","sport","offroad","time","visualizer",
                                     "pictureframe","hmimonitor","signalscope"}) {
            try(InputStream input=TileIcons.class.getResourceAsStream("icons/"+name+".png")) {
                if(input==null)throw new IOException("Missing icon: "+name);
                PngRgba image=PngRgba.read(input);pixels.put("moi3-tile-icon:"+name,image.pixels);sizes.put("moi3-tile-icon:"+name,new int[]{image.width,image.height});
            }
        }
        // Icons of the optional feature families: a missing or unreadable file only leaves that family on its factory icon.
        for(String name:new String[]{"launchtimer"}) {
            try(InputStream input=TileIcons.class.getResourceAsStream("icons/"+name+".png")) {
                if(input==null)continue;
                PngRgba image=PngRgba.read(input);pixels.put("moi3-tile-icon:"+name,image.pixels);sizes.put("moi3-tile-icon:"+name,new int[]{image.width,image.height});
            }catch(IOException|RuntimeException unreadable){System.err.println("[PERFORMANCE] Icon "+name+" unreadable: "+unreadable);}
        }
        for (String name : new String[]{"straight","left","right","slight-left","slight-right",
                                      "sharp-left","sharp-right","uturn-left","uturn-right",
                                      "roundabout-cw","roundabout-ccw","destination"}) {
            try (InputStream input = TileIcons.class.getResourceAsStream("icons/navigation/"+name+".png")) {
                if (input == null) continue;
                PngRgba image = PngRgba.read(input);
                String uri = "moi3-navigation:"+name;
                pixels.put(uri,image.pixels);sizes.put(uri,new int[]{image.width,image.height});
            }
        }
        // Dial icons are shared by every theme; a gauge without an icon file simply shows none.
        for(int kind:ThemeRegistry.GAUGES){
            String name=ThemeRegistry.gauge(kind)+"_icon";
            try(InputStream input=TileIcons.class.getResourceAsStream("icons/dial/"+name+".png")){
                if(input==null)continue;
                PngRgba image=PngRgba.read(input);
                if(image.width>256||image.height>256)throw new IOException("Invalid dial icon dimensions");
                String uri="moi3-dial-icon:"+name;pixels.put(uri,image.pixels);sizes.put(uri,new int[]{image.width,image.height});
            }
        }
        for(String name:new String[]{"black","carbon-fibre","cupra"})for(int shape=0;shape<4;shape++){
            String key=name+"-"+shape;
            try(InputStream input=TileIcons.class.getResourceAsStream("backgrounds/"+key+".png")){
                if(input==null)throw new IOException("Missing authored background: "+key);
                PngRgba image=PngRgba.read(input);
                String uri="moi3-tile-background:"+key;pixels.put(uri,image.pixels);sizes.put(uri,new int[]{image.width,image.height});
            }
        }
    }
    static synchronized String uri(String label) {
        if("Energy".equals(label))label="Electrical";
        else if("Car".equals(label))label="Vehicle";
        else if("Performance".equals(label))label="Sport";
        if(!Arrays.asList("Electrical","Tyres","Sport","Offroad","Vehicle","Temperatures","Time","Visualizer",
                          "PictureFrame","HmiMonitor","SignalScope","LaunchTimer").contains(label))return null;
        try {
            if(installed==null) {
                ImageSPI original=de.vw.mib.graphics.image.internal.ServiceManager.imageSPI;
                if(original==null)throw new IOException("Image service not ready");
                TileIcons handler=new TileIcons(original);
                de.vw.mib.graphics.image.internal.ServiceManager.imageSPI=(ImageSPI)Proxy.newProxyInstance(
                    ImageSPI.class.getClassLoader(),new Class<?>[]{ImageSPI.class},handler);
                installed=handler;
            }
            String result="moi3-tile-icon:"+label.toLowerCase(Locale.ROOT);
            return installed.pixels.containsKey(result)?result:null;
        }catch(Exception error) {
            System.err.println("[PERFORMANCE] Custom icon unavailable; retaining factory icon: "+error);return null;
        }
    }
    /** URI of the shared icons/dial/&lt;gauge&gt;_icon.png; null when the provider is unavailable or the gauge has no icon. */
    static String dialUri(String gauge){
        if(uri("Performance")==null)return null;
        String result="moi3-dial-icon:"+gauge+"_icon";return installed.pixels.containsKey(result)?result:null;
    }
    static String navigationUri(String name) {
        if (uri("Performance") == null) return null;
        String result = "moi3-navigation:" + name;
        return installed.pixels.containsKey(result) ? result : null;
    }
    static Image dialFace(DialFace face){
        if(face==DialFace.BLANK||face.vectorFill()||uri("Performance")==null)return null;
        return new Image(new ScaleImage(DIAL_FACE_PREFIX+face.id,new Insets(),ScaleImage.SCALEMODE_INTERPOLATE));
    }
    static Image shiftBackground(Image template,int shape,int stage){
        if(template==null||template.isEmpty()||uri("Performance")==null)return null;
        ScaleImage source=template.getCurrentImage();
        return new Image(new ScaleImage(SHIFT_BACKGROUND_PREFIX+stage+"-"+shape,source.getInsets(),source.getScaleMode(),source.getImageType()));
    }
    static Image pictureBackground(String pictureUri){
        if(uri("PictureFrame")==null)return null;
        return new Image(new ScaleImage(pictureUri,new Insets(),ScaleImage.SCALEMODE_INTERPOLATE));
    }
    private synchronized NativeImage loadDialFace(DialFace face)throws IOException{
        if(face!=cachedFace){
            try(InputStream input=TileIcons.class.getResourceAsStream("dial-faces/"+face.id+".png")){
                if(input==null)throw new FileNotFoundException("Missing dial face: "+face.id);
                cachedFaceImage=PngRgba.read(input);
                cachedFace=face;
            }
        }
        return nativeImage(cachedFaceImage.pixels,cachedFaceImage.width,cachedFaceImage.height);
    }
    public Object invoke(Object proxy,Method method,Object[] args)throws Throwable {
        String operation=method.getName();
        // StaticImage's normal skin loader passes (skinId, filename), rather than a URI in argument 0.
        if("loadImageFromSkin".equals(operation)&&args!=null&&args.length==2&&args[1] instanceof String){
            String key=(String)args[1];byte[] data=pixels.get(key);
            if(key.startsWith("moi3-tile-background:")&&data!=null)return nativeImage(data,sizes.get(key));
            if(key.startsWith(PictureFramePage.IMAGE_PREFIX))return photoImage(key,operation);
            if(key.startsWith(SHIFT_BACKGROUND_PREFIX)) {
                String value=key.substring(SHIFT_BACKGROUND_PREFIX.length());
                if(value.matches("[1-3]-[0-3]")) {
                    String silhouette="moi3-tile-background:black-"+value.charAt(2);
                    int[] size=sizes.get(silhouette);
                    ByteBuffer color=ShiftLightTheme.warningPixels(pixels.get(silhouette),value.charAt(0)-'0');
                    return nativeImage(color,size[0],size[1]);
                }
            }
            if(key.startsWith(DIAL_FACE_PREFIX)){
                DialFace face=DialFace.fromId(key.substring(DIAL_FACE_PREFIX.length()));
                if(face!=DialFace.BLANK)return loadDialFace(face);
            }
        }
        if(args!=null&&args.length>0&&(args[0] instanceof String||args[0] instanceof org.dsi.ifc.global.ResourceLocator)) {
            String uri=args[0] instanceof String?(String)args[0]:((org.dsi.ifc.global.ResourceLocator)args[0]).url;
            if(uri==null)try{return method.invoke(delegate,args);}catch(InvocationTargetException error){throw error.getCause();}int query=uri.indexOf('?');
            String key=query<0?uri:uri.substring(0,query);
            if(key.startsWith(PictureFramePage.IMAGE_PREFIX))return photoImage(key,operation);
            byte[] data=pixels.get(key);
            if(data!=null) {
                int[] size=sizes.get(key);int width=size[0],height=size[1];
                if("getImageHeaderFromURI".equals(operation)||"getImageHeaderFromResource".equals(operation))return new NativeImageHeader(4,width,height,32,data.length,false,false);
                if("loadImageFromURI".equals(operation)||"loadImageFromResource".equals(operation)) {
                    return nativeImage(data,size);
                }
                throw new UnsupportedOperationException("Unsupported module icon operation: "+operation);
            }
        }
        if("releaseImage".equals(operation))synchronized(owned){if(owned.remove(args[0]))return null;}
        try{return method.invoke(delegate,args);}catch(InvocationTargetException error){throw error.getCause();}
    }
    private Object photoImage(String uri,String operation)throws IOException{
        UsbPictureSource.Bitmap image=PictureFramePage.image(uri);
        if(image==null)throw new FileNotFoundException("Picture Frame image changed");
        switch(operation){
            case "getImageHeaderFromURI":
            case "getImageHeaderFromResource":
                return new NativeImageHeader(4,image.width,image.height,32,image.rgba.length,false,false);
            case "loadImageFromURI":
            case "loadImageFromResource":
            case "loadImageFromSkin":
                return nativeImage(image.rgba,image.width,image.height);
            case "getExifTagsFromURI":
            case "getExifTagsFromResource":
                return Collections.emptyMap(); // Orientation is already applied to the bitmap.
            default:
                throw new UnsupportedOperationException("Unsupported Picture Frame operation: "+operation);
        }
    }
    private NativeImage nativeImage(byte[] data,int[] size){
        return nativeImage(data,size[0],size[1]);
    }
    private NativeImage nativeImage(byte[] data,int width,int height){
        ByteBuffer buffer=ByteBuffer.allocateDirect(data.length);buffer.put(data);buffer.flip();
        return nativeImage(buffer,width,height);
    }
    private NativeImage nativeImage(ByteBuffer buffer,int width,int height){
        synchronized(owned){owned.add(buffer);}
        return new NativeImage(buffer,width,height,NativeImage.FORMAT_RGBA8,false);
    }
}

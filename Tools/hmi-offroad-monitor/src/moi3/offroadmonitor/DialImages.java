package moi3.offroadmonitor;

import de.vw.mib.graphics.Insets;
import de.vw.mib.graphics.image.Image;
import de.vw.mib.graphics.image.ScaleImage;
import de.vw.mib.graphics.image.spi.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.ByteBuffer;
import java.util.*;

/** Own namespace only; all factory images and other modules remain delegated. */
final class DialImages implements InvocationHandler {
    private static final int BASE=0x6e000000;
    private static final int[] IDS={1722,1724,1735,1736,1737,1738,1739,1740,1741,1742,1743,1744,1745,1746,1747,1748,1749,1750,1767,2009,2139};
    private static DialImages installed;
    private final ImageSPI delegate;
    private final Map<Integer,byte[]> pixels=new HashMap<Integer,byte[]>();
    private final Map<Integer,int[]> dimensions=new HashMap<Integer,int[]>();
    private final Set<ByteBuffer> owned=Collections.newSetFromMap(new IdentityHashMap<ByteBuffer,Boolean>());
    private DialImages(ImageSPI delegate)throws IOException {
        this.delegate=delegate;
        for(int id:IDS)try(InputStream stream=DialImages.class.getResourceAsStream("assets/"+id+".png")){
            if(stream==null)throw new IOException("Missing donor dial artwork: "+id);
            PngRgba image=PngRgba.read(stream);pixels.put(BASE+id,image.pixels);dimensions.put(BASE+id,new int[]{image.width,image.height});
        }
    }
    static synchronized void install()throws IOException {
        if(installed!=null)return;
        ImageSPI service=de.vw.mib.graphics.image.internal.ServiceManager.imageSPI;
        if(service==null)throw new IOException("Image service is not ready");
        DialImages provider=new DialImages(service);
        de.vw.mib.graphics.image.internal.ServiceManager.imageSPI=(ImageSPI)Proxy.newProxyInstance(
            ImageSPI.class.getClassLoader(),new Class<?>[]{ImageSPI.class},provider);
        installed=provider;
    }
    static Image image(int donorId){return new Image(new ScaleImage(BASE+donorId,new Insets(),ScaleImage.SCALEMODE_INTERPOLATE));}
    public Object invoke(Object proxy,Method method,Object[] args)throws Throwable {
        if(method.getName().equals("loadImageFromSkin")&&args!=null&&args.length==2&&args[1] instanceof Integer){
            int id=(Integer)args[1];byte[] data=pixels.get(id);
            if(data!=null){
                int[] size=dimensions.get(id);ByteBuffer buffer=ByteBuffer.allocateDirect(data.length);buffer.put(data);buffer.flip();
                synchronized(owned){owned.add(buffer);}
                return new NativeImage(buffer,size[0],size[1],NativeImage.FORMAT_RGBA8,false);
            }
        }
        if(method.getName().equals("releaseImage")&&args!=null&&args.length==1)
            synchronized(owned){if(owned.remove(args[0]))return null;}
        try{return method.invoke(delegate,args);}catch(InvocationTargetException error){throw error.getCause();}
    }
}

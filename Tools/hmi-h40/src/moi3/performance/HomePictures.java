package moi3.performance;

import de.vw.mib.graphics.Insets;
import de.vw.mib.graphics.image.Image;
import de.vw.mib.graphics.image.ScaleImage;
import de.vw.mib.graphics.image.internal.ServiceManager;
import de.vw.mib.graphics.image.spi.ImageSPI;
import de.vw.mib.graphics.image.spi.NativeImage;
import de.vw.mib.graphics.image.spi.NativeImageHeader;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.dsi.ifc.global.ResourceLocator;

/**
 * Dial faces, tile pictures and icons from this module, for the image loader of the factory. The build makes them in the sizes that are
 * shown (tools/HomePictureFiles.java), so the unit does not have to scale them.
 */
final class HomePictures implements InvocationHandler {
    private static final String PREFIX="moi3-home:",FOLDER="home/";
    private static boolean installed;
    private final ImageSPI factory;
    private final Set<ByteBuffer> owned=Collections.newSetFromMap(new IdentityHashMap<ByteBuffer,Boolean>());
    private HomePictures(ImageSPI factory){this.factory=factory;}

    static boolean has(String name){return name.startsWith(HomePhotos.PREFIX)||HomePictures.class.getResource(FOLDER+name+".png")!=null;}
    /** The plain faces are drawn and need no picture. */
    static boolean hasFace(DialFace face){return face==DialFace.BLANK||face.vectorFill()||has(face(face,HomeDials.SIZES[0]));}
    static String face(DialFace face,int size){return "face-"+face.id+"-"+size;}

    static synchronized boolean install(){
        if(!installed){
            ImageSPI factory=ServiceManager.imageSPI;
            if(factory==null)return false;
            ServiceManager.imageSPI=(ImageSPI)Proxy.newProxyInstance(ImageSPI.class.getClassLoader(),new Class<?>[]{ImageSPI.class},new HomePictures(factory));
            installed=true;
        }
        return true;
    }
    /** For a factory widget that takes an address. */
    static String address(String name){return PREFIX+name;}
    /** Null when the picture or the image loader is not there. */
    static Image image(String name){
        if(!has(name)||!install())return null;
        return new Image(new ScaleImage(PREFIX+name,new Insets(),ScaleImage.SCALEMODE_INTERPOLATE));
    }

    public Object invoke(Object proxy,Method method,Object[] args)throws Throwable {
        String address=args==null||args.length==0?null:args[0] instanceof ResourceLocator?((ResourceLocator)args[0]).url:args[0] instanceof String?(String)args[0]:
            args.length>1&&args[1] instanceof String?(String)args[1]:null;
        if(address!=null&&address.startsWith(PREFIX)){
            // The buttons in the menu and the bar ask with the size behind it: ?width=...
            int end=address.indexOf('?');
            UsbPictureSource.Bitmap picture=read(address.substring(PREFIX.length(),end<0?address.length():end));
            switch(method.getName()){
                case "getImageHeaderFromURI":case "getImageHeaderFromResource":
                    return new NativeImageHeader(4,picture.width,picture.height,32,picture.rgba.length,false,false);
                case "getExifTagsFromURI":case "getExifTagsFromResource":return Collections.emptyMap();
                case "loadImageFromSkin":case "loadImageFromURI":case "loadImageFromResource":case "loadThumbnailImageFromURI":case "loadThumbnailImageFromResource":
                    return load(picture);
            }
        }
        if(method.getName().equals("releaseImage"))synchronized(owned){if(owned.remove(args[0]))return null;}
        try{return method.invoke(factory,args);}catch(InvocationTargetException failure){throw failure.getCause();}
    }
    private static UsbPictureSource.Bitmap read(String name)throws IOException {
        if(name.startsWith(HomePhotos.PREFIX)){
            UsbPictureSource.Bitmap photo=HomePhotos.bitmap(name);
            if(photo==null)throw new FileNotFoundException(name);
            return photo;
        }
        try(InputStream in=HomePictures.class.getResourceAsStream(FOLDER+name+".png")){
            if(in==null)throw new FileNotFoundException(name);
            PngRgba picture=PngRgba.read(in);
            return new UsbPictureSource.Bitmap(picture.width,picture.height,picture.pixels);
        }
    }
    private NativeImage load(UsbPictureSource.Bitmap picture){
        ByteBuffer buffer=ByteBuffer.allocateDirect(picture.rgba.length);
        buffer.put(picture.rgba).flip();
        synchronized(owned){owned.add(buffer);}
        return new NativeImage(buffer,picture.width,picture.height,NativeImage.FORMAT_RGBA8,false);
    }
}

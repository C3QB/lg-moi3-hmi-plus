package moi3.performance;

import de.vw.mib.graphics.image.Image;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** The photos of HMI+/Pictures on a USB stick as the background of a tile, cut to its slanted shape. Reading them has its own thread. */
final class HomePhotos {
    /** Names for HomePictures: this, the number of the photo and the shape of the tile. */
    static final String PREFIX="photo-";
    private static final ScheduledThreadPoolExecutor WORKER=new ScheduledThreadPoolExecutor(1,work->{
        Thread thread=new Thread(work,"moi3-home-photos");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });
    private static final long SYMBOL=TimeUnit.SECONDS.toNanos(2);
    private static final Map<Integer,byte[]> edges=new HashMap<Integer,byte[]>();
    private static final Set<UsbPictureSource.Photo> broken=new HashSet<UsbPictureSource.Photo>();
    private static ScheduledFuture<?> polling;
    private static int numbers;
    /** The one on the screen, the one that it replaced (a widget can still ask for it) and the one that is ready to follow. */
    private static volatile Frame shown,before,following;
    private static volatile String message="";
    private static final AtomicInteger steps=new AtomicInteger();
    private static long shownAt,tappedAt=System.nanoTime()-SYMBOL;
    private HomePhotos(){}

    private static final class Frame {
        final UsbPictureSource.Photo photo;
        final UsbPictureSource.Bitmap whole;
        final int number=++numbers;
        final Map<Integer,UsbPictureSource.Bitmap> shapes=new HashMap<Integer,UsbPictureSource.Bitmap>();
        Frame(UsbPictureSource.Photo photo)throws IOException {this.photo=photo;whole=UsbPictureSource.decode(photo);}
        synchronized UsbPictureSource.Bitmap shape(int shape,boolean make){
            UsbPictureSource.Bitmap result=shapes.get(shape);
            if(result==null&&make)shapes.put(shape,result=UsbPictureSource.cover(whole,HomeTileBackground.WIDTH,HomePage.HEIGHT,edge(shape)));
            return result;
        }
    }
    private static synchronized byte[] edge(int shape){
        byte[] result=edges.get(shape);
        if(result==null){
            result=new byte[HomeTileBackground.WIDTH*HomePage.HEIGHT];
            for(int y=0,i=0;y<HomePage.HEIGHT;y++)for(int x=0;x<HomeTileBackground.WIDTH;x++)
                result[i++]=(byte)Math.round(255*HomeTileBackground.cover(HomePageSettings.PER_PAGE+Math.min(shape,2),HomePage.HEIGHT,shape==3,x,y));
            edges.put(shape,result);
        }
        return result;
    }
    /** Left, middle or right tile, or the wider right one of the last page. */
    private static int shape(int display,boolean last){return last&&display%3==2?3:display%3;}

    /** Only while a tile with photos is on the screen. */
    static synchronized void visible(boolean visible){
        if(visible==(polling!=null))return;
        if(visible){shownAt=System.nanoTime();polling=WORKER.scheduleWithFixedDelay(HomePhotos::poll,0,1,TimeUnit.SECONDS);}
        else{polling.cancel(false);polling=null;}
    }
    private static boolean paused(){return !TileThemeSettings.pausedPicture().isEmpty();}
    /** A tap: -1 and 1 for another photo, 0 to stop at this one or to go on. */
    static void tap(int direction){
        Frame now=shown;
        if(now==null)return;
        if(direction!=0)steps.addAndGet(direction);
        else TileThemeSettings.setPausedPicture(paused()?"":now.photo.id);
        synchronized(HomePhotos.class){tappedAt=System.nanoTime();}
        WORKER.execute(HomePhotos::poll);
    }

    /** What is wrong, as a key of the texts, or nothing. */
    static String message(){return shown==null?message:"";}
    /** 0 nothing, 1 playing, 2 stopped: for a moment after a tap. */
    static synchronized int symbol(){return shown==null||System.nanoTime()-tappedAt>SYMBOL?0:paused()?2:1;}
    /** Changes with every photo; 0 is none. */
    static int number(){Frame now=shown;return now==null?0:now.number;}
    static Image image(int display,boolean last){
        Frame now=shown;
        return now==null?null:HomePictures.image(PREFIX+now.number+"-"+shape(display,last));
    }
    /** For the image loader. */
    static UsbPictureSource.Bitmap bitmap(String name){
        for(Frame frame:new Frame[]{shown,before,following})if(frame!=null&&name.startsWith(PREFIX+frame.number+"-"))
            return frame.shape(name.charAt(name.length()-1)-'0',true);
        return null;
    }

    private static void poll(){
        try{
            synchronized(HomePhotos.class){if(polling==null)return;}
            update(UsbPictureSource.scan(Boolean.getBoolean("moi3.oncar")?Paths.get("/"):Paths.get(System.getProperty("moi3.local.root",""),"tmp","moi3-picture-frame")));
        }catch(RuntimeException|LinkageError|OutOfMemoryError failure){
            following=null;
            message="unavailable";
            TileFailures.once("home photos","photos on the home screen not available",failure);
        }
    }
    private static void update(UsbPictureSource.Listing listing){
        List<UsbPictureSource.Photo> photos=listing.photos;
        broken.retainAll(photos);
        if(broken.size()==photos.size()){
            message=!listing.mounted?"noUsb":photos.isEmpty()?"empty":"unavailable";
            shown=before=following=null;
            return;
        }
        Frame now=shown;
        int at=now==null?-1:photos.indexOf(now.photo),move=steps.getAndSet(0);
        long time=System.nanoTime();
        if(at<0){ // The first one, or the stick changed.
            String held=TileThemeSettings.pausedPicture();
            at=0;
            for(int i=0;i<photos.size();i++)if(photos.get(i).id.equals(held))at=i;
            show(load(photos,at,1),time);
        }else if(move!=0){
            show(load(photos,Math.floorMod(at+move,photos.size()),move<0?-1:1),time);
            if(paused()&&shown!=null)TileThemeSettings.setPausedPicture(shown.photo.id);
        }else if(!paused()&&time-shownAt>=TimeUnit.SECONDS.toNanos(TileThemeSettings.pictureSeconds()))show(load(photos,Math.floorMod(at+1,photos.size()),1),time);
        now=shown;
        if(now!=null&&photos.size()>1&&(following==null||following==now))following=load(photos,Math.floorMod(photos.indexOf(now.photo)+1,photos.size()),1);
    }
    private static void show(Frame next,long time){
        shownAt=time;
        if(next==null||next==shown)return;
        before=shown;
        shown=next;
        if(following==next)following=null;
    }
    /** The photo at this place, or else the nearest one in this direction that can be read. */
    private static Frame load(List<UsbPictureSource.Photo> photos,int from,int direction){
        for(int i=0;i<photos.size();i++){
            UsbPictureSource.Photo photo=photos.get(Math.floorMod(from+i*direction,photos.size()));
            if(broken.contains(photo))continue;
            for(Frame ready:new Frame[]{shown,following,before})if(ready!=null&&ready.photo.equals(photo))return ready;
            try{
                Frame frame=new Frame(photo);
                int[] places=HomePageSettings.shown();
                for(int n=0;n<places.length;n++)if(HomePageSettings.tileAt(places[n])==HomePageSettings.PHOTOS)
                    frame.shape(shape(n%HomePageSettings.PER_PAGE,n/HomePageSettings.PER_PAGE>=(places.length-1)/HomePageSettings.PER_PAGE),true);
                return frame;
            }catch(IOException|RuntimeException|LinkageError failure){
                broken.add(photo);
                System.err.println("[HOME PAGE] Photo not read: "+photo.filename+" "+failure);
            }
        }
        return null;
    }
}

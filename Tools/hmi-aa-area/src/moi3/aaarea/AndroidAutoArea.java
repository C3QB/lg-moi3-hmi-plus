package moi3.aaarea;

import generated.de.vw.mib.global.datapool.internal.SkinDataPoolIds;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * Gives Android Auto the area that CarPlay already uses on the 1280x640 display: 1264x626 at 8,14 instead of
 * 1264x595 at 8,45. The factory leaves the difference black.
 *
 * Two places must agree, or touches land beside the picture: the size announced to the phone (skin datapool) and the
 * canvas that shows the video (ANDROIDAUTO_MAIN). The announced density is 165 dpi with the larger area and 203 with the
 * factory one, or the value that the driver chose. Each hook replaces only the exact factory value, so a skin with another
 * layout keeps its own. The preferences are read once per start.
 */
public final class AndroidAutoArea {
    static final int STOCK_HEIGHT=595,STOCK_Y=45,HEIGHT=626,Y=14;
    static final int STOCK_DPI=203,DPI=165,MIN_DPI=120,MAX_DPI=240;
    private static final boolean ACTIVE=!off();
    private static boolean desired=ACTIVE,announced;
    /** The choice of the driver, or 0. */
    private static int chosen=readDpi();
    private static final int ACTIVE_DPI=dpi();
    private AndroidAutoArea() {}

    private static Path file() {
        return Paths.get(System.getProperty("moi3.aaarea.settings.file","/vw/moi3-hmi-trial/aa-area.off"));
    }
    private static boolean off() {
        try {return Files.exists(file(),LinkOption.NOFOLLOW_LINKS);}
        catch(RuntimeException unavailable) {return false;}
    }

    private static Path dpiFile() {
        String name=file().toString();
        return Paths.get((name.endsWith(".off")?name.substring(0,name.length()-4):name)+".dpi");
    }
    private static int readDpi() {
        try {
            Path file=dpiFile();
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>8)return 0;
            int value=Integer.parseInt(new String(Files.readAllBytes(file),StandardCharsets.US_ASCII).trim());
            return value>=MIN_DPI&&value<=MAX_DPI?value:0;
        } catch(IOException|RuntimeException unavailable) {return 0;}
    }

    /** Every integer that a skin sets through AbstractSkinDatapoolUpdater.setLocalSkinInt. */
    public static int skinInt(int id,int value) {
        if(id==SkinDataPoolIds.LAYOUT_ANDROIDAUTO_MAIN_CANVAS_DPI_SKINNABLE_FULLSCREEN_DPI&&value==STOCK_DPI)return ACTIVE_DPI;
        if(ACTIVE&&id==SkinDataPoolIds.LAYOUT_ANDROIDAUTO_MAIN_CANVAS_DIMENSION_FULLSCREEN_HEIGHT&&value==STOCK_HEIGHT)return HEIGHT;
        return value;
    }
    /** Height and y that the ANDROIDAUTO_MAIN dimension script reads for the full-screen canvas. */
    public static int canvasHeight(int value) {return ACTIVE&&value==STOCK_HEIGHT?HEIGHT:value;}
    public static int canvasY(int value) {return ACTIVE&&value==STOCK_Y?Y:value;}

    public static synchronized boolean enabled() {return desired;}
    /** Takes effect at the next HMI start, when both places read it again. */
    public static synchronized void setEnabled(boolean value)throws IOException {
        if(value)Files.deleteIfExists(file());
        else write(file(),"");
        desired=value;
    }
    /** The density for the next HMI start. */
    public static synchronized int dpi() {return chosen!=0?chosen:desired?DPI:STOCK_DPI;}
    public static synchronized void setDpi(int value)throws IOException {
        if(value<MIN_DPI||value>MAX_DPI)throw new IOException("density "+value);
        write(dpiFile(),value+"\n");
        chosen=value;
    }
    private static void write(Path file,String text)throws IOException {
        Files.createDirectories(file.getParent());
        Path temp=Files.createTempFile(file.getParent(),".aa-area-",".tmp");
        try {
            Files.write(temp,text.getBytes(StandardCharsets.US_ASCII));
            Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        } finally {Files.deleteIfExists(temp);}
    }

    /** HMI+ module entry point. The hooks do the work. */
    public static void tick() {
        if(announced)return;
        announced=true;
        System.err.println("[AA AREA] "+(ACTIVE?"1264x626 at 8,14, ":"off, factory size kept, ")+ACTIVE_DPI+" dpi");
    }
}

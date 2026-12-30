package moi3.aaarea;

import generated.de.vw.mib.global.datapool.internal.SkinDataPoolIds;
import java.io.IOException;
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
 * canvas that shows the video (ANDROIDAUTO_MAIN). The announced density changes from 203 to 165 dpi. Each hook replaces
 * only the exact factory value, so a skin with another layout keeps its own. The preference is read once per start.
 */
public final class AndroidAutoArea {
    static final int STOCK_HEIGHT=595,STOCK_Y=45,HEIGHT=626,Y=14;
    static final int STOCK_DPI=203,DPI=165;
    private static final boolean ACTIVE=!off();
    private static boolean desired=ACTIVE,announced;
    private AndroidAutoArea() {}

    private static Path file() {
        return Paths.get(System.getProperty("moi3.aaarea.settings.file","/vw/moi3-hmi-trial/aa-area.off"));
    }
    private static boolean off() {
        try {return Files.exists(file(),LinkOption.NOFOLLOW_LINKS);}
        catch(RuntimeException unavailable) {return false;}
    }

    /** Every integer that a skin sets through AbstractSkinDatapoolUpdater.setLocalSkinInt. */
    public static int skinInt(int id,int value) {
        if(!ACTIVE)return value;
        if(id==SkinDataPoolIds.LAYOUT_ANDROIDAUTO_MAIN_CANVAS_DPI_SKINNABLE_FULLSCREEN_DPI&&value==STOCK_DPI)return DPI;
        if(id==SkinDataPoolIds.LAYOUT_ANDROIDAUTO_MAIN_CANVAS_DIMENSION_FULLSCREEN_HEIGHT&&value==STOCK_HEIGHT)return HEIGHT;
        return value;
    }
    /** Height and y that the ANDROIDAUTO_MAIN dimension script reads for the full-screen canvas. */
    public static int canvasHeight(int value) {return ACTIVE&&value==STOCK_HEIGHT?HEIGHT:value;}
    public static int canvasY(int value) {return ACTIVE&&value==STOCK_Y?Y:value;}

    public static synchronized boolean enabled() {return desired;}
    /** Takes effect at the next HMI start, when both places read it again. */
    public static synchronized void setEnabled(boolean value)throws IOException {
        Path file=file();
        if(value)Files.deleteIfExists(file);
        else {
            Files.createDirectories(file.getParent());
            Path temp=Files.createTempFile(file.getParent(),".aa-area-",".tmp");
            try {Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            finally {Files.deleteIfExists(temp);}
        }
        desired=value;
    }

    /** HMI+ module entry point. The hooks do the work. */
    public static void tick() {
        if(announced)return;
        announced=true;
        System.err.println("[AA AREA] "+(ACTIVE?"1264x626 at 8,14, "+DPI+" dpi":"off, factory size kept"));
    }
}

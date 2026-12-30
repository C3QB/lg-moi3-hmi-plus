package moi3.performance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Switch for the HMI+ page on the H40 home screen. On until the file is there. */
final class HomePageSettings {
    static final int KIND=590;
    private static volatile boolean on=!Files.exists(file());
    private HomePageSettings(){}
    private static Path file(){
        return Paths.get(System.getProperty("moi3.homepage.settings.file",Boolean.getBoolean("moi3.oncar")?
            "/vw/moi3-hmi-trial/home-page.off":System.getProperty("moi3.local.root","")+"/tmp/home-page.off"));
    }
    static boolean checked(){return on;}
    static void toggle(){
        try{
            if(on){Files.createDirectories(file().getParent());Files.write(file(),new byte[0]);}
            else Files.deleteIfExists(file());
            on=!on;
        }catch(IOException|RuntimeException failure){System.err.println("[HOME PAGE] Not saved: "+failure);}
    }
}

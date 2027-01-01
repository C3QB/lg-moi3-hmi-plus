package moi3.performance;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

/** The HMI+ pages on the H40 home screen: on until the file is there, and the tiles that the driver chose for them. */
final class HomePageSettings {
    /** KIND is the switch, the next rows are the places for a tile. A place opens PAGE, where every kind of tile has a row from CHOICE. */
    static final int KIND=590,CHOICE=570,PAGE=24,PLACES=9,PER_PAGE=3;
    static final int OFF=0,SPORT=1,ENGINE=2,MONITOR=3,G_METER=4,TORQUE=5,SPEED=6,VOLTAGE=7,TYRES=8,FUEL=9,CONSUMPTION=10,BATTERY=11,ELECTRIC=12;
    /** In the file, in the order of the numbers above. */
    private static final String[] IDS={"off","sport","engine","monitor","g-meter","torque","speed","voltage","tyres","fuel","consumption","hv-battery","electric"};
    private static final String[] LABELS={"common.off","tile.group.Performance","tile.group.Temperatures","tile.group.HmiMonitor","tile.page.gMeter","tile.page.torque",
        "tile.page.clusterSpeed","tile.page.batteryVoltage","tile.page.tyrePressures","tile.fuel","tiles.fuelConsumption","tile.page.hvBattery","tile.page.electricEnergy"};
    private static final int[] DEFAULT={SPORT,ENGINE,MONITOR};
    private static volatile boolean on=!Files.exists(file("off"));
    private static volatile int[] places=read();
    /** The place that PAGE is for, and where the list of places stood when it was opened. */
    private static int editing=KIND+1,position;
    private HomePageSettings(){}
    private static Path file(String type){
        String name=System.getProperty("moi3.homepage.settings.file",Boolean.getBoolean("moi3.oncar")?
            "/vw/moi3-hmi-trial/home-page.off":System.getProperty("moi3.local.root","")+"/tmp/home-page.off");
        return Paths.get(name.substring(0,name.length()-3)+type);
    }
    private static int[] read(){
        int[] result=Arrays.copyOf(DEFAULT,PLACES);
        try{
            if(!Files.isRegularFile(file("tiles"))||Files.size(file("tiles"))>1000)return result;
            String[] saved=new String(Files.readAllBytes(file("tiles")),StandardCharsets.US_ASCII).trim().split(",");
            // A tile of a later version is unknown here and stays off.
            for(int i=0;i<PLACES;i++)result[i]=i<saved.length?Math.max(OFF,Arrays.asList(IDS).indexOf(saved[i].trim())):OFF;
        }catch(IOException|RuntimeException failure){System.err.println("[HOME PAGE] Tiles not read: "+failure);}
        return result;
    }

    static boolean owns(int kind){return kind==KIND||place(kind)||choice(kind);}
    static boolean choice(int kind){return kind>=CHOICE&&kind<CHOICE+IDS.length;}
    static boolean place(int kind){return kind>KIND&&kind<=KIND+PLACES;}
    static int[] kinds(){
        int[] rows=new int[1+PLACES+IDS.length];
        for(int i=0;i<rows.length;i++)rows[i]=i<=PLACES?KIND+i:CHOICE+i-PLACES-1;
        return rows;
    }
    static int page(int kind){return choice(kind)?PAGE:ClusterSettingsNavigation.TILES;}
    static String title(){return label(editing);}
    static String label(int kind){
        return kind==KIND?TileText.text("tiles.extraTiles"):choice(kind)?option(kind-CHOICE):TileText.format("tiles.extraTile",kind-KIND);
    }
    static int count(){return IDS.length;}
    static String option(int index){return TileText.text(LABELS[index]);}
    /** The tile at this place, for its row. */
    static String value(int kind){return option(places[kind-KIND-1]);}

    static boolean checked(){return on;}
    static boolean checked(int kind){return kind==KIND?on:places[editing-KIND-1]==kind-CHOICE;}
    /** A tap on a row: returns the page to show after it. */
    static int tap(int kind,int listPosition){
        if(kind==KIND)toggle();
        else if(place(kind)){editing=kind;position=listPosition;return PAGE;}
        else select(editing,kind-CHOICE);
        return page(kind);
    }
    static int position(){return position;}
    static void toggle(){
        try{
            if(on){Files.createDirectories(file("off").getParent());Files.write(file("off"),new byte[0]);}
            else Files.deleteIfExists(file("off"));
            on=!on;
        }catch(IOException|RuntimeException failure){System.err.println("[HOME PAGE] Not saved: "+failure);}
    }
    static void select(int kind,int tile){
        if(!place(kind)||tile<0||tile>=IDS.length||places[kind-KIND-1]==tile)return;
        int[] next=places.clone();
        next[kind-KIND-1]=tile;
        StringBuilder text=new StringBuilder();
        for(int value:next)text.append(text.length()==0?"":",").append(IDS[value]);
        try{
            Files.createDirectories(file("tiles").getParent());
            Files.write(file("tiles"),text.append('\n').toString().getBytes(StandardCharsets.US_ASCII));
            places=next;
        }catch(IOException|RuntimeException failure){System.err.println("[HOME PAGE] Not saved: "+failure);}
    }

    /** The tiles from left to right, without the places that are off. */
    static int[] shown(){
        int[] all=places,result=new int[PLACES];
        int count=0;
        if(on)for(int tile:all)if(tile!=OFF)result[count++]=tile;
        return Arrays.copyOf(result,count);
    }
    static boolean shows(int tile){for(int value:shown())if(value==tile)return true;return false;}
}

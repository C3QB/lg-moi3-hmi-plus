package moi3.performance;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

/** The HMI+ pages on the H40 home screen: on until the file is there, and the tiles that the driver chose for them with their colours. */
final class HomePageSettings {
    static final int PLACES=9,PER_PAGE=3;
    /**
     * Rows. KIND is the switch, the next ones are the places for a tile. A place opens PAGE, where every kind of tile has a row from
     * CHOICE. TILE_BACKDROP and TILE_BAR on that page are the colours of this tile, BACKDROP on the page LOOK is the one of all tiles.
     * They open BACKDROP_PAGE, with the rows after BACKDROP, and BAR_PAGE, with the rows after BAR.
     */
    static final int KIND=590,CHOICE=570,BACKDROP=560,TILE_BACKDROP=551,TILE_BAR=552,BAR=540;
    private static final int BACKDROP_LIKE_ALL=550,BAR_LIKE_ALL=540;
    private static final int LOOK=10,PAGE=24,BACKDROP_PAGE=25,BAR_PAGE=26;
    static final int OFF=0,SPORT=1,ENGINE=2,MONITOR=3,G_METER=4,TORQUE=5,SPEED=6,VOLTAGE=7,TYRES=8,FUEL=9,CONSUMPTION=10,BATTERY=11,ELECTRIC=12,SHIFT=13;
    /** In the file, in the order of the numbers above. */
    private static final String[] IDS={"off","sport","engine","monitor","g-meter","torque","speed","voltage","tyres","fuel","consumption","hv-battery","electric","shift-light"};
    private static final String[] LABELS={"common.off","tile.group.Performance","tile.group.Temperatures","tile.group.HmiMonitor","tile.page.gMeter","tile.page.torque",
        "tile.page.clusterSpeed","tile.page.batteryVoltage","tile.page.tyrePressures","tile.fuel","tiles.fuelConsumption","tile.page.hvBattery","tile.page.electricEnergy","tile.page.shiftLight"};
    private static final String[] BACKDROPS={"factory","near-black","steel-blue","dark-purple","green","copper","dark-blue","charcoal","slate-blue"};
    private static final String[] BACKDROP_LABELS={"sound.file.state.factory","tiles.background.1","tiles.background.2","tiles.background.4","tiles.background.7","tiles.background.9",
        "tiles.background.10","tiles.background.11","tiles.background.12"};
    /** In the order of TileThemeSettings.NEEDLE_COLORS. */
    private static final String[] BARS={"orange","red","white","blue","cupra"};
    /** A tile that has no colour of its own. */
    private static final int LIKE_ALL=-1;
    private static final String LIKE_ALL_ID="all",BACKDROP_KEY="background=",BACKDROPS_KEY="backgrounds=",BARS_KEY="bars=";

    /** What the file holds. An instance that is in use never changes. */
    private static final class Chosen {
        int backdrop;
        final int[] tiles=Arrays.copyOf(new int[]{SPORT,ENGINE,MONITOR},PLACES),backdrops=new int[PLACES],bars=new int[PLACES];
        Chosen(){Arrays.fill(backdrops,LIKE_ALL);Arrays.fill(bars,LIKE_ALL);}
        Chosen(Chosen from){
            backdrop=from.backdrop;
            System.arraycopy(from.tiles,0,tiles,0,PLACES);
            System.arraycopy(from.backdrops,0,backdrops,0,PLACES);
            System.arraycopy(from.bars,0,bars,0,PLACES);
        }
    }
    private static volatile boolean on=!Files.exists(file("off"));
    private static volatile Chosen chosen=read();
    /** The place that PAGE is for, if BACKDROP_PAGE is for that tile, and where the lists stood when a page was opened from them. */
    private static int editing=KIND+1,placesPosition,rowsPosition;
    private static boolean forTile;
    private HomePageSettings(){}

    private static Path file(String type){
        String name=System.getProperty("moi3.homepage.settings.file",Boolean.getBoolean("moi3.oncar")?
            "/vw/moi3-hmi-trial/home-page.off":System.getProperty("moi3.local.root","")+"/tmp/home-page.off");
        return Paths.get(name.substring(0,name.length()-3)+type);
    }
    private static Chosen read(){
        Chosen result=new Chosen();
        try{
            if(!Files.isRegularFile(file("tiles"))||Files.size(file("tiles"))>2000)return result;
            String[] lines=new String(Files.readAllBytes(file("tiles")),StandardCharsets.US_ASCII).trim().split("\\s+");
            // A tile or colour of a later version is unknown here: the tile stays off and the colour is the one of all tiles.
            parse(lines[0],IDS,result.tiles,OFF);
            for(String line:lines){
                if(line.startsWith(BACKDROP_KEY))result.backdrop=Math.max(0,Arrays.asList(BACKDROPS).indexOf(line.substring(BACKDROP_KEY.length())));
                if(line.startsWith(BACKDROPS_KEY))parse(line.substring(BACKDROPS_KEY.length()),BACKDROPS,result.backdrops,LIKE_ALL);
                if(line.startsWith(BARS_KEY))parse(line.substring(BARS_KEY.length()),BARS,result.bars,LIKE_ALL);
            }
        }catch(IOException|RuntimeException failure){System.err.println("[HOME PAGE] Tiles not read: "+failure);}
        return result;
    }
    private static void parse(String line,String[] ids,int[] into,int unknown){
        String[] saved=line.split(",");
        for(int i=0;i<PLACES;i++){
            int index=i<saved.length?Arrays.asList(ids).indexOf(saved[i].trim()):-1;
            into[i]=index<0?unknown:index;
        }
    }
    private static String join(String[] ids,int[] values){
        StringBuilder text=new StringBuilder();
        for(int value:values)text.append(text.length()==0?"":",").append(value<0?LIKE_ALL_ID:ids[value]);
        return text.toString();
    }
    private static void save(Chosen next){
        try{
            Files.createDirectories(file("tiles").getParent());
            Files.write(file("tiles"),(join(IDS,next.tiles)+"\n"+BACKDROP_KEY+BACKDROPS[next.backdrop]+"\n"+BACKDROPS_KEY+join(BACKDROPS,next.backdrops)+"\n"
                +BARS_KEY+join(BARS,next.bars)+"\n").getBytes(StandardCharsets.US_ASCII));
            chosen=next;
        }catch(IOException|RuntimeException failure){System.err.println("[HOME PAGE] Not saved: "+failure);}
    }

    // ---- the rows of the settings pages

    static boolean owns(int kind){return kind==KIND||opens(kind)||choice(kind);}
    /** A row that opens a page with choices. */
    static boolean opens(int kind){return place(kind)||kind==BACKDROP||kind==TILE_BACKDROP||kind==TILE_BAR;}
    static boolean choice(int kind){return tile(kind)||color(kind)||bar(kind);}
    private static boolean place(int kind){return kind>KIND&&kind<=KIND+PLACES;}
    private static boolean tile(int kind){return kind>=CHOICE&&kind<CHOICE+IDS.length;}
    private static boolean color(int kind){return kind==BACKDROP_LIKE_ALL||kind>BACKDROP&&kind<=BACKDROP+BACKDROPS.length;}
    private static boolean bar(int kind){return kind>=BAR_LIKE_ALL&&kind<=BAR+BARS.length;}
    /** All rows in their order: the switch, the headings of the other pages, the places, and the rows on those pages. */
    static int[] kinds(int[] headings,int[] others){
        int[] rows=Arrays.copyOf(new int[]{KIND},1+headings.length+PLACES+2+IDS.length+1+BACKDROPS.length+1+BARS.length+others.length);
        int count=1;
        for(int kind:headings)rows[count++]=kind;
        for(int i=1;i<=PLACES;i++)rows[count++]=KIND+i;
        rows[count++]=TILE_BACKDROP;
        rows[count++]=TILE_BAR;
        for(int i=0;i<IDS.length;i++)rows[count++]=CHOICE+i;
        rows[count++]=BACKDROP_LIKE_ALL;
        for(int i=1;i<=BACKDROPS.length;i++)rows[count++]=BACKDROP+i;
        for(int i=0;i<=BARS.length;i++)rows[count++]=BAR+i;
        for(int kind:others)rows[count++]=kind;
        return rows;
    }
    static boolean visible(int kind,int page){
        if(kind==BACKDROP_LIKE_ALL&&!forTile)return false;
        return page==(tile(kind)||kind==TILE_BACKDROP||kind==TILE_BAR?PAGE:color(kind)?BACKDROP_PAGE:bar(kind)?BAR_PAGE:
            kind==BACKDROP?LOOK:ClusterSettingsNavigation.TILES);
    }
    static boolean choices(int page){return page==PAGE||page==BACKDROP_PAGE||page==BAR_PAGE;}
    static int parent(int page){return page==PAGE?ClusterSettingsNavigation.TILES:page==BAR_PAGE||forTile?PAGE:LOOK;}
    /** Where the list of the parent page stood. */
    static int position(int page){return page==PAGE?placesPosition:rowsPosition;}
    static String title(int page){
        if(page==PAGE)return label(editing);
        String name=label(page==BAR_PAGE?TILE_BAR:BACKDROP);
        return page==BAR_PAGE||forTile?TileText.format("tile.pageRow",label(editing),name):name;
    }
    static String label(int kind){
        if(kind==KIND)return TileText.text("tiles.extraTiles");
        if(kind==BACKDROP||kind==TILE_BACKDROP)return TileText.text("tiles.background");
        if(kind==TILE_BAR)return TileText.text("tiles.barColour");
        if(tile(kind))return TileText.text(LABELS[kind-CHOICE]);
        if(color(kind))return backdropName(backdrop(kind));
        if(bar(kind))return barName(kind-BAR-1);
        return TileText.format("tiles.extraTile",kind-KIND);
    }
    private static int backdrop(int kind){return kind==BACKDROP_LIKE_ALL?LIKE_ALL:kind-BACKDROP-1;}
    private static String backdropName(int index){return TileText.text(index<0?"tiles.likeAll":BACKDROP_LABELS[index]);}
    private static String barName(int index){return TileText.text(index<0?"tiles.likeAll":"tiles.colour."+index);}
    private static int edited(){return editing-KIND-1;}
    /** The choice behind a row that opens a page. */
    static String value(int kind){
        Chosen now=chosen;
        return kind==BACKDROP?backdropName(now.backdrop):kind==TILE_BACKDROP?backdropName(now.backdrops[edited()]):
            kind==TILE_BAR?barName(now.bars[edited()]):TileText.text(LABELS[now.tiles[kind-KIND-1]]);
    }
    static boolean checked(int kind){
        Chosen now=chosen;
        if(kind==KIND)return on;
        if(color(kind))return backdrop(kind)==(forTile?now.backdrops[edited()]:now.backdrop);
        return bar(kind)?now.bars[edited()]==kind-BAR-1:now.tiles[edited()]==kind-CHOICE;
    }
    /** A tap on a row: returns the page to show after it. */
    static int tap(int kind,int page,int listPosition){
        if(kind==KIND)toggle();
        else if(place(kind)){placesPosition=listPosition;editing=kind;return PAGE;}
        else if(opens(kind)){
            rowsPosition=listPosition;
            forTile=kind!=BACKDROP;
            return kind==TILE_BAR?BAR_PAGE:BACKDROP_PAGE;
        }else{
            Chosen next=new Chosen(chosen);
            if(tile(kind))next.tiles[edited()]=kind-CHOICE;
            else if(bar(kind))next.bars[edited()]=kind-BAR-1;
            else if(forTile)next.backdrops[edited()]=backdrop(kind);
            else next.backdrop=backdrop(kind);
            save(next);
        }
        return page;
    }
    static boolean checked(){return on;}
    static void toggle(){
        try{
            if(on){Files.createDirectories(file("off").getParent());Files.write(file("off"),new byte[0]);}
            else Files.deleteIfExists(file("off"));
            on=!on;
        }catch(IOException|RuntimeException failure){System.err.println("[HOME PAGE] Not saved: "+failure);}
    }

    // ---- for the home screen

    static int count(){return IDS.length;}
    /** The places that have a tile, from left to right. */
    static int[] shown(){
        int[] tiles=chosen.tiles,result=new int[PLACES];
        int count=0;
        if(on)for(int place=0;place<PLACES;place++)if(tiles[place]!=OFF)result[count++]=place;
        return Arrays.copyOf(result,count);
    }
    static int tileAt(int place){return chosen.tiles[place];}
    static boolean shows(int tile){for(int place:shown())if(tileAt(place)==tile)return true;return false;}
    /** The background at a place, or the one of all tiles for a place without a tile: an index for HomeTileBackground. */
    static int backdropAt(int place){
        Chosen now=chosen;
        int own=place<0?LIKE_ALL:now.backdrops[place];
        return own<0?now.backdrop:own;
    }
    static int barColorAt(int place){
        int own=chosen.bars[place];
        return own<0?ShiftLightTheme.accentColor():TileThemeSettings.NEEDLE_COLORS[own];
    }
}

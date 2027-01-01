package moi3.performance;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

/** The HMI+ pages on the H40 home screen: on until the file is there, and the tiles that the driver chose for them with their look. */
final class HomePageSettings {
    static final int PLACES=9,PER_PAGE=3;
    static final int OFF=0,SPORT=1,ENGINE=2,MONITOR=3,G_METER=4,TORQUE=5,SPEED=6,VOLTAGE=7,TYRES=8,FUEL=9,CONSUMPTION=10,BATTERY=11,ELECTRIC=12,SHIFT=13,
        CLOCK=14,LAUNCH=15,LAUNCH_60=16,LAUNCH_80_120=17,SCOPE=18,PHOTOS=19,COMPASS=20,ALTITUDE=21,STEERING=22;
    /** In the file, in the order of the numbers above. */
    private static final String[] IDS={"off","sport","engine","monitor","g-meter","torque","speed","voltage","tyres","fuel","consumption","hv-battery","electric","shift-light",
        "clock","launch-0-100","launch-0-60","launch-80-120","signal-scope","pictures","compass","altitude","steering"};
    private static final String[] LABELS={"common.off","tile.group.Performance","tile.group.Temperatures","tile.group.HmiMonitor","tile.page.gMeter","tile.page.torque",
        "tile.page.clusterSpeed","tile.page.batteryVoltage","tile.page.tyrePressures","tile.fuel","tiles.fuelConsumption","tile.page.hvBattery","tile.page.electricEnergy","tile.page.shiftLight",
        "tile.group.Time","tile.page.launch100","tile.page.launch60","tile.page.launch80120","tile.group.SignalScope","tile.group.PictureFrame","tile.page.compass","tile.page.altitude","tile.page.steering"};
    /**
     * What a tile looks like. Each of the first four has a choice for all tiles, and a tile can have its own. The others are only for
     * one tile: the two signals of the signal scope, and what the tile shows.
     */
    static final int STYLE=0,FACE=1,BACKDROP=2,COLOR=3,FIRST=4,SECOND=5,TILE=6;
    private static final int LOOKS=7,SHARED=4;
    /** As in TileThemeSettings. */
    static final int DIAL=TileThemeSettings.THEME_STANDARD,RING=TileThemeSettings.THEME_RING,BAR=TileThemeSettings.THEME_BARS;
    /** In the file: the choice for all tiles and the ones of the nine tiles. The colour for all is in TileThemeSettings. */
    private static final String[] ALL_KEYS={"style=","face=","background="},OWN_KEYS={"styles=","faces=","backgrounds=","bars=","signals=","second-signals="};
    private static final String[][] LOOK_IDS={{"dial","ring","bar"},faces(""),
        {"factory","near-black","steel-blue","dark-purple","green","copper","dark-blue","charcoal","slate-blue","carbon-fibre","cupra"},
        {"orange","red","white","blue","cupra","ambient","drive-profile"},HomeSignals.IDS,HomeSignals.IDS,IDS};
    private static final String[][] LOOK_LABELS={{"tiles.theme.0","tiles.theme.1","tiles.theme.2"},faces("tiles.face."),
        {"sound.file.state.factory","tiles.background.1","tiles.background.2","tiles.background.4","tiles.background.7","tiles.background.9","tiles.background.10",
            "tiles.background.11","tiles.background.12","tiles.background.32","tiles.background.33"},
        {"tiles.colour.0","tiles.colour.1","tiles.colour.2","tiles.colour.3","tiles.colour.4","tiles.colour.5","tiles.colour.6"},
        HomeSignals.LABELS,HomeSignals.LABELS,LABELS};
    /** A tile without its own choice. */
    private static final int LIKE_ALL=-1;
    private static final String LIKE_ALL_ID="all";

    /**
     * Rows. KIND is the switch and the next ones are the places for a tile. A place opens PAGE with a row for everything from TILE_LOOK,
     * ALL_LOOK on the page APPEARANCE is the first of the four rows for all tiles. STYLE is a dropdown there; the others open the pages
     * from LOOK_PAGE, each with the rows from row(look, LIKE_ALL). WINDOW and DURATION are the dropdowns of the signal scope and the photos.
     */
    static final int KIND=590,ALL_LOOK=560,TILE_LOOK=ALL_LOOK+LOOKS;
    private static final int WINDOW=TILE_LOOK+LOOKS,DURATION=WINDOW+1;
    private static final int ROWS=640,ROWS_PER_LOOK=40,APPEARANCE=10,PAGE=24,LOOK_PAGE=25;
    /** The order on the page of a tile. */
    private static final int[] PAGE_ROWS={TILE_LOOK+TILE,TILE_LOOK+FIRST,TILE_LOOK+SECOND,WINDOW,DURATION,TILE_LOOK+STYLE,TILE_LOOK+FACE,TILE_LOOK+BACKDROP,TILE_LOOK+COLOR};

    /** What the file holds. An instance that is in use never changes. */
    private static final class Chosen {
        final int[] all={BAR,DialFace.BLANK.ordinal(),0,0,HomeSignals.ENGINE_SPEED,HomeSignals.BOOST,OFF};
        final int[][] own=new int[LOOKS][PLACES];
        final int[] tiles=own[TILE];
        Chosen(){
            for(int[] look:own)Arrays.fill(look,look==tiles?OFF:LIKE_ALL);
            tiles[0]=SPORT;tiles[1]=ENGINE;tiles[2]=MONITOR;
        }
        Chosen(Chosen from){
            System.arraycopy(from.all,0,all,0,LOOKS);
            for(int look=0;look<LOOKS;look++)System.arraycopy(from.own[look],0,own[look],0,PLACES);
        }
    }
    private static volatile boolean on=!Files.exists(file("off"));
    private static volatile Chosen chosen=read();
    /** The place that PAGE is for, if a look page is for that tile, and where the lists stood when a page was opened from them. */
    private static int editing=KIND+1,placesPosition,rowsPosition;
    private static boolean forTile;
    private HomePageSettings(){}

    private static String[] faces(String before){
        DialFace[] faces=DialFace.values();
        String[] result=new String[faces.length];
        for(int i=0;i<result.length;i++)result[i]=before+faces[i].id;
        return result;
    }
    private static Path file(String type){
        String name=System.getProperty("moi3.homepage.settings.file",Boolean.getBoolean("moi3.oncar")?
            "/vw/moi3-hmi-trial/home-page.off":System.getProperty("moi3.local.root","")+"/tmp/home-page.off");
        return Paths.get(name.substring(0,name.length()-3)+type);
    }
    private static Chosen read(){
        Chosen result=new Chosen();
        try{
            if(!Files.isRegularFile(file("tiles"))||Files.size(file("tiles"))>4000)return result;
            String[] lines=new String(Files.readAllBytes(file("tiles")),StandardCharsets.US_ASCII).trim().split("\\s+");
            // A tile or look of a later version is unknown here: the tile stays off and the look is the one of all tiles.
            parse(lines[0],IDS,result.tiles,OFF);
            for(String line:lines)for(int look=0;look<OWN_KEYS.length;look++){
                if(look<ALL_KEYS.length&&line.startsWith(ALL_KEYS[look])){
                    int index=Arrays.asList(LOOK_IDS[look]).indexOf(line.substring(ALL_KEYS[look].length()));
                    if(index>=0)result.all[look]=index;
                }
                if(line.startsWith(OWN_KEYS[look]))parse(line.substring(OWN_KEYS[look].length()),LOOK_IDS[look],result.own[look],LIKE_ALL);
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
        StringBuilder text=new StringBuilder(join(IDS,next.tiles)).append('\n');
        for(int look=0;look<OWN_KEYS.length;look++){
            if(look<ALL_KEYS.length)text.append(ALL_KEYS[look]).append(LOOK_IDS[look][next.all[look]]).append('\n');
            text.append(OWN_KEYS[look]).append(join(LOOK_IDS[look],next.own[look])).append('\n');
        }
        try{
            Files.createDirectories(file("tiles").getParent());
            Files.write(file("tiles"),text.toString().getBytes(StandardCharsets.US_ASCII));
            chosen=next;
        }catch(IOException|RuntimeException failure){System.err.println("[HOME PAGE] Not saved: "+failure);}
    }

    // ---- the rows of the settings pages

    static boolean owns(int kind){return kind==KIND||dropdown(kind)||opens(kind)||choice(kind);}
    static boolean dropdown(int kind){return kind==ALL_LOOK+STYLE||kind==TILE_LOOK+STYLE||kind==WINDOW||kind==DURATION;}
    /** A row that opens a page with choices. */
    static boolean opens(int kind){return place(kind)||kind>=ALL_LOOK&&kind<TILE_LOOK+LOOKS&&!dropdown(kind);}
    static boolean choice(int kind){return look(kind)>=0;}
    private static boolean place(int kind){return kind>KIND&&kind<=KIND+PLACES;}
    /** The row of a choice on a look page; LIKE_ALL is the first one. */
    static int row(int look,int index){return ROWS+look*ROWS_PER_LOOK+index+1;}
    /** The look that a row on a look page belongs to, -1 for another row, and its choice. */
    private static int look(int kind){
        int look=(kind-ROWS)/ROWS_PER_LOOK;
        return kind>=ROWS&&look<LOOKS&&index(kind)<LOOK_IDS[look].length?look:-1;
    }
    private static int index(int kind){return (kind-ROWS)%ROWS_PER_LOOK-1;}
    /** All rows in their order: the switch, the headings of the other pages, the places, the looks for all tiles, and the rows on those pages. */
    static int[] kinds(int[] headings,int[] others){
        int[] rows=new int[1+headings.length+PLACES+SHARED+PAGE_ROWS.length+LOOKS*ROWS_PER_LOOK+others.length];
        int count=0;
        rows[count++]=KIND;
        for(int kind:headings)rows[count++]=kind;
        for(int i=1;i<=PLACES;i++)rows[count++]=KIND+i;
        for(int i=0;i<SHARED;i++)rows[count++]=ALL_LOOK+i;
        for(int kind:PAGE_ROWS)rows[count++]=kind;
        for(int look=STYLE+1;look<LOOKS;look++)for(int i=look<SHARED?LIKE_ALL:0;i<LOOK_IDS[look].length;i++)rows[count++]=row(look,i);
        for(int kind:others)rows[count++]=kind;
        return Arrays.copyOf(rows,count);
    }
    static boolean visible(int kind,int page){
        int look=look(kind);
        if(look>=0)return page==LOOK_PAGE+look&&(index(kind)<0?forTile:available(look,index(kind)));
        if(kind>=TILE_LOOK&&kind<=DURATION)return page==PAGE&&fits(kind,chosen.tiles[edited()]);
        return page==(kind>=ALL_LOOK&&kind<TILE_LOOK?APPEARANCE:ClusterSettingsNavigation.TILES);
    }
    /** A tile has only the rows that change something on it. */
    private static boolean fits(int kind,int tile){
        boolean scope=tile==SCOPE,photos=tile==PHOTOS;
        switch(kind){
            case TILE_LOOK+TILE:return true;
            case TILE_LOOK+FIRST:case TILE_LOOK+SECOND:case WINDOW:return scope;
            case DURATION:return photos;
            case TILE_LOOK+STYLE:return !scope&&!photos;
            case TILE_LOOK+FACE:return !scope&&!photos&&at(STYLE,edited())!=BAR; // Bars have no dial face.
            case TILE_LOOK+COLOR:return !photos;
            default:return true;
        }
    }
    /** A picture that the package does not have cannot be chosen. */
    private static boolean available(int look,int index){
        return look==FACE?HomePictures.hasFace(DialFace.values()[index]):look!=BACKDROP||HomeTileBackground.available(index);
    }
    static boolean choices(int page){return page>=PAGE&&page<LOOK_PAGE+LOOKS;}
    static int parent(int page){return page==PAGE?ClusterSettingsNavigation.TILES:forTile?PAGE:APPEARANCE;}
    /** Where the list of the parent page stood. */
    static int position(int page){return page==PAGE?placesPosition:rowsPosition;}
    static String title(int page){
        if(page==PAGE)return label(editing);
        String name=label((forTile?TILE_LOOK:ALL_LOOK)+page-LOOK_PAGE);
        return forTile?TileText.format("tile.pageRow",label(editing),name):name;
    }
    static String label(int kind){
        if(kind==KIND)return TileText.text("tiles.extraTiles");
        if(look(kind)>=0)return name(look(kind),index(kind));
        if(place(kind))return TileText.format("tiles.extraTile",kind-KIND);
        if(kind==WINDOW)return TileText.text("scope.timeWindow");
        if(kind==DURATION)return TileText.text("tiles.picture.duration");
        switch((kind-ALL_LOOK)%LOOKS){
            case TILE:return TileText.text("tiles.content");
            case FIRST:return TileText.text("scope.first");
            case SECOND:return TileText.text("scope.second");
            case STYLE:return TileText.text("tiles.theme");
            case FACE:return TileText.text("tiles.dialFace");
            case BACKDROP:return TileText.text("tiles.background");
            default:return TileText.text((kind<TILE_LOOK?chosen.all[STYLE]:at(STYLE,edited()))==DIAL?"tiles.pointerColour":"tiles.barColour");
        }
    }
    private static String name(int look,int index){
        String name=TileText.text(index<0?"tiles.likeAll":LOOK_LABELS[look][index]);
        return look==TILE&&launch(index)?TileText.format("tile.pageRow",TileText.text("tile.group.LaunchTimer"),name):name;
    }
    private static int edited(){return editing-KIND-1;}
    private static int forAll(int look){return look==COLOR?TileThemeSettings.needle()-1:chosen.all[look];}
    /** The dropdown of a tile starts with LIKE_ALL. */
    private static int first(int kind){return kind==TILE_LOOK+STYLE?LIKE_ALL:0;}
    private static int[] seconds(int kind){return kind==WINDOW?TileThemeSettings.SCOPE_WINDOWS:kind==DURATION?TileThemeSettings.PICTURE_SECONDS:null;}
    static int count(int kind){return seconds(kind)!=null?seconds(kind).length:LOOK_IDS[STYLE].length-first(kind);}
    static String option(int kind,int index){return seconds(kind)!=null?TileText.format("scope.duration",seconds(kind)[index]):name(STYLE,index+first(kind));}
    static int selected(int kind){
        if(kind==WINDOW)return TileThemeSettings.scopeWindow();
        if(kind==DURATION)return TileThemeSettings.pictureDuration();
        return (kind<TILE_LOOK?chosen.all[STYLE]:chosen.own[STYLE][edited()])-first(kind);
    }
    static void select(int kind,int index){
        if(index<0||index>=count(kind))return;
        if(kind==WINDOW){TileThemeSettings.setScopeWindow(index);return;}
        if(kind==DURATION){TileThemeSettings.setPictureDuration(index);return;}
        Chosen next=new Chosen(chosen);
        if(kind<TILE_LOOK)next.all[STYLE]=index;else next.own[STYLE][edited()]=index+first(kind);
        save(next);
    }
    /** The choice behind a row that opens a page. */
    static String value(int kind){
        if(place(kind))return name(TILE,chosen.tiles[kind-KIND-1]);
        int look=(kind-ALL_LOOK)%LOOKS;
        return name(look,kind<TILE_LOOK?forAll(look):look<SHARED?chosen.own[look][edited()]:at(look,edited()));
    }
    static boolean checked(int kind){
        if(kind==KIND)return on;
        int look=look(kind);
        return look>=0&&index(kind)==(!forTile?forAll(look):look<SHARED?chosen.own[look][edited()]:at(look,edited()));
    }
    /** A tap on a row: returns the page to show after it. */
    static int tap(int kind,int page,int listPosition){
        if(kind==KIND)toggle();
        else if(place(kind)){placesPosition=listPosition;editing=kind;return PAGE;}
        else if(opens(kind)){
            rowsPosition=listPosition;
            forTile=kind>=TILE_LOOK;
            return LOOK_PAGE+(kind-ALL_LOOK)%LOOKS;
        }else if(look(kind)==COLOR&&!forTile)TileThemeSettings.setNeedle(index(kind)+1);
        else{
            Chosen next=new Chosen(chosen);
            if(forTile)next.own[look(kind)][edited()]=index(kind);
            else next.all[look(kind)]=index(kind);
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
    static boolean launch(int tile){return tile>=LAUNCH&&tile<=LAUNCH_80_120;}
    static boolean shows(int tile){for(int place:shown())if(tileAt(place)==tile)return true;return false;}
    /** The look at a place, or the one of all tiles for the place -1. */
    static int at(int look,int place){
        int own=place<0?LIKE_ALL:chosen.own[look][place];
        return own<0?forAll(look):own;
    }
    static DialFace faceAt(int place){
        DialFace face=DialFace.values()[at(FACE,place)];
        return HomePictures.hasFace(face)?face:DialFace.BLANK;
    }
    static int colorAt(int place){return DialStyles.indicatorColor(at(COLOR,place)+1);}
    static boolean showsColor(int needle){for(int place:shown())if(at(COLOR,place)+1==needle)return true;return false;}
}

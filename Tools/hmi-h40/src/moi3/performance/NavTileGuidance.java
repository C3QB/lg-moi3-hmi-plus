package moi3.performance;

import java.nio.file.Path;

/** Android Auto guidance is not ported to H40. NavTileMapBinding calls this on every tick, so the H40 map tile follows from here. */
final class NavTileGuidance {
    static final String STATE_FILE="moi3-aa-cluster-navigation.state";
    private NavTileGuidance(){}
    static int carClockSecond(){return -1;}
    static boolean tick(boolean visible){HomeMapTile.tick();return false;}
    static void refresh(Path folder){}
    static void clear(){}
}

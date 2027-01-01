package moi3.performance;

/** The HMI+ pages on the home screen are only on the H40 HMI: its build replaces this file with the one in hmi-h40/src. */
final class HomePageSettings {
    static final int KIND=590,FACE=1,TILE_LOOK=567;
    private HomePageSettings(){}
    static int[] kinds(int[] headings,int[] others){return others;}
    static boolean owns(int kind){return false;}
    static boolean dropdown(int kind){return false;}
    static boolean opens(int kind){return false;}
    static boolean choice(int kind){return false;}
    static boolean visible(int kind,int page){return false;}
    static boolean choices(int page){return false;}
    static int parent(int page){return page;}
    static int position(int page){return 0;}
    static String title(int page){return "";}
    static String label(int kind){return "";}
    static String value(int kind){return "";}
    static String option(int kind,int index){return "";}
    static int count(int kind){return 0;}
    static int selected(int kind){return 0;}
    static void select(int kind,int index){}
    static int tap(int kind,int page,int listPosition){return page;}
    static boolean checked(int kind){return false;}
    static boolean checked(){return false;}
}

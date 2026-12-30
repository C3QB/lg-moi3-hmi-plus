package moi3.performance;

/** Differences between the H42 HMI and the older H40 HMI, which has another home screen and a 1280-pixel display. */
final class HmiGeneration {
    /** True on H40, which does not have the SEAT tile home screen that the HMI+ tiles and their settings depend on. */
    static final boolean H40=!present("de/vw/mib/appadapter/seat_homescreen/services/TileServiceAPIListenerImpl");
    private HmiGeneration(){}

    private static boolean present(String name){
        String path=name+".class";
        ClassLoader loader=HmiGeneration.class.getClassLoader();
        return (loader==null?ClassLoader.getSystemResource(path):loader.getResource(path))!=null;
    }
    static String headline(){return H40?"headline":"Headline";}
    static String closeButton(){return H40?"ButtonClose 2":"ButtonClose";}
    /** Picks the horizontal position or width that fits this display. */
    static int px(int wide,int narrow){return H40?narrow:wide;}
}

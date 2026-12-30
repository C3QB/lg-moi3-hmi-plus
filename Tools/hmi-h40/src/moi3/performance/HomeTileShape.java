package moi3.performance;

/**
 * Shape of the H40 tiles: 1280 x 640 pixels, three tiles per page, views of 580 x 470. ThemeFit has the H42 numbers, and no
 * H42 tile exists here, so its tables are overwritten. Measured on the screen: art edges, page dots and the screen edges.
 * The HMI+ page uses the places 3 to 5.
 */
final class HomeTileShape {
    private HomeTileShape(){}
    static void use(){
        set(ThemeFit.LEFT_A,0f,106f,98f);
        set(ThemeFit.LEFT_B,0f,-0.2064f,-0.2043f);
        set(ThemeFit.RIGHT_A,562f,558f,450f);
        set(ThemeFit.RIGHT_B,-0.2128f,-0.2149f,0f);
        set(ThemeFit.DOTS_A,531f,527f,420f);
        set(ThemeFit.DOTS_B,-0.2f,-0.2f,0f);
        set(ThemeFit.CLIP_LEFT,92f,0f,0f);
        set(ThemeFit.CLIP_RIGHT,1e9f,1e9f,450f);
        set(ThemeFit.ORIGIN,100f,60f,60f);
        set(ThemeFit.SHEAR,0.2085f,0.2085f,0.2085f);
        // The left tile starts 95 pixels before the screen, the right one ends 99 pixels after it.
        page(ThemeFit.LEFT_A,106f,106f,106f);
        page(ThemeFit.LEFT_B,-0.2064f,-0.2064f,-0.2064f);
        page(ThemeFit.RIGHT_A,558f,558f,481f);
        page(ThemeFit.RIGHT_B,-0.2149f,-0.2149f,0f);
        page(ThemeFit.CLIP_LEFT,95f,0f,0f);
        page(ThemeFit.CLIP_RIGHT,1e9f,1e9f,481f);
    }
    private static void page(float[] table,float left,float middle,float right){table[3]=left;table[4]=middle;table[5]=right;}
    /** Left, middle and right tile, the same on both pages. */
    private static void set(float[] table,float left,float middle,float right){
        for(int i=0;i<table.length;i++)table[i]=i%3==0?left:i%3==1?middle:right;
    }
}

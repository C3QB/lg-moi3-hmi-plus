package moi3.performance;

import de.vw.mib.graphics.Color;
import de.vw.mib.graphics.image.Image;
import de.vw.mib.widgets.StaticImage;

/** A plain background instead of the factory picture of an H40 tile, in the same slanted shape. Only one of the two is drawn. */
final class HomeTileBackground {
    static final int FACTORY=0,YELLOW=0x936D00,RED=0xAB0B20,DARK_RED=0x490610;
    /** In the order of HomePageSettings.BACKDROPS. */
    private static final int[] COLORS={FACTORY,0x1C1D22,0x34506B,0x3B2A52,0x24483C,0x5E3A26,0x1C2F5C,0x33353B,0x3E4A63};
    /** The factory picture starts this much to the right of where ThemeFit counts from. */
    private static final int PICTURE=22;
    private static final int WIDTH=580,CORNER=8,BAND=23;
    /** The right edge of the left, middle and right tile, measured on the screen; the right one ends just before the next page. */
    private static final float[] RIGHT={541f,555.5f,529f};
    /** The right tile of the last page goes on past the edge of the screen. */
    private static final float LAST=620f;
    private static final float LEAN=-0.2149f;
    final StaticImage widget;
    private final StaticImage factory;
    private final ThemeCanvas canvas=new ThemeCanvas();
    private final ThemeScene scene=new ThemeScene();
    private final int display,height;
    private int shown=FACTORY;
    private boolean last;

    HomeTileBackground(StaticImage factory,int display,int x,int height){
        this.factory=factory;
        this.display=display;
        this.height=height;
        widget=ClusterPixelControl.image("HMIPlusHome_Color",new Image(),Color.WHITE,x+PICTURE,0,WIDTH,height);
        widget.setUI(canvas);
        widget.set_visible(false);
    }
    /** For a place of HomePageSettings, or -1 for the empty end of the last page. */
    static int chosen(int place){return COLORS[HomePageSettings.backdropAt(place)];}

    void show(int rgb,boolean lastPage){
        if(canvas.failed())rgb=FACTORY;
        if(rgb==shown&&lastPage==last)return;
        shown=rgb;
        last=lastPage;
        if(rgb!=FACTORY){
            build(scene,display,height,rgb,last);
            if(canvas.publish(scene))widget.repaint();
        }
        widget.set_visible(rgb!=FACTORY);
        if(factory!=null)factory.set_visible(rgb==FACTORY);
    }

    /** Darker at the top and the bottom, like the factory tiles. */
    static void build(ThemeScene scene,int display,int height,int rgb,boolean last){
        scene.reset();
        float right=last&&display%3==2?LAST:RIGHT[display%3];
        for(int top=0;top<height;){
            boolean corner=top<CORNER||top>=height-CORNER;
            int end=corner?top+1:Math.min(top+BAND,height-CORNER);
            // One colour for a corner and the band next to it: the scene has room for 24 colours.
            float place=Math.min(Math.max((top+end)/2f,CORNER+BAND/2f),height-CORNER-BAND/2f)/height;
            float light=1f-.8f*(place-.55f)*(place-.55f);
            int color=0xFF000000|part(rgb>>16,light)<<16|part(rgb>>8,light)<<8|part(rgb,light);
            float in=inset(Math.min(top,height-end));
            scene.quad(left(display,top)+in,top,left(display,end)+in,end,right+LEAN*top-in,top,right+LEAN*end-in,end,color);
            top=end;
        }
    }
    private static int part(int value,float light){return Math.round((value&255)*light);}
    private static float inset(int fromEdge){
        float rest=CORNER-fromEdge;
        return rest<=0?0:CORNER-(float)Math.sqrt(CORNER*CORNER-rest*rest);
    }
    private static float left(int display,float y){return ThemeFit.LEFT_A[display]+ThemeFit.LEFT_B[display]*y;}
}

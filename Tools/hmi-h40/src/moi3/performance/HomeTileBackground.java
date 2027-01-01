package moi3.performance;

import de.vw.mib.graphics.Color;
import de.vw.mib.graphics.image.Image;
import de.vw.mib.widgets.StaticImage;

/** A plain colour or an HMI+ picture instead of the factory picture of an H40 tile, in the same slanted shape. Only one of them is drawn. */
final class HomeTileBackground {
    static final int FACTORY=0,YELLOW=0x936D00,RED=0xAB0B20,DARK_RED=0x490610;
    /** Instead of a colour: one of PICTURES. */
    private static final int CARBON=1,CUPRA=2;
    /** In the order of the backgrounds in HomePageSettings. */
    private static final int[] COLORS={FACTORY,0x1C1D22,0x34506B,0x3B2A52,0x24483C,0x5E3A26,0x1C2F5C,0x33353B,0x3E4A63,CARBON,CUPRA};
    static final String[] PICTURES={null,"carbon-fibre","cupra"};
    /** The factory picture starts this much to the right of where ThemeFit counts from. */
    private static final int PICTURE=22;
    static final int WIDTH=580;
    private static final int CORNER=8,BAND=23;
    /** The right edge of the left, middle and right tile, measured on the screen; the right one ends just before the next page. */
    private static final float[] RIGHT={541f,555.5f,529f};
    /** The right tile of the last page goes on past the edge of the screen. */
    private static final float LAST=620f;
    private static final float LEAN=-0.2149f;
    final StaticImage widget;
    final StaticImage picture;
    private final StaticImage factory;
    private final ThemeCanvas canvas=new ThemeCanvas();
    private final ThemeScene scene=new ThemeScene();
    private final int display,height;
    private int shown=FACTORY;
    private boolean last;
    /** The photo on the tile, or 0. */
    private int photo;

    HomeTileBackground(StaticImage factory,int display,int x,int height){
        this.factory=factory;
        this.display=display;
        this.height=height;
        widget=ClusterPixelControl.image("HMIPlusHome_Color",new Image(),Color.WHITE,x+PICTURE,0,WIDTH,height);
        widget.setUI(canvas);
        widget.set_visible(false);
        picture=ClusterPixelControl.image("HMIPlusHome_Picture",new Image(),Color.WHITE,x+PICTURE,0,WIDTH,height);
        picture.set_visible(false);
    }
    static boolean available(int backdrop){return COLORS[backdrop]==FACTORY||COLORS[backdrop]>=PICTURES.length||HomePictures.has(name(COLORS[backdrop],0,false));}
    /** The right tile of the last page has its own picture, because it is wider. */
    static String name(int picture,int display,boolean lastPage){return "tile-"+PICTURES[picture]+"-"+(lastPage&&display%3==2?3:display%3);}
    /** For a place of HomePageSettings, or -1 for the empty end of the last page. */
    static int chosen(int place){return COLORS[HomePageSettings.at(HomePageSettings.BACKDROP,place)];}

    /** The photo of the photo tile. False when there is none: then show() has to draw the background. */
    boolean showPhoto(boolean lastPage){
        int next=HomePhotos.number();
        if(next==0)return false;
        if(next==photo&&lastPage==last)return true;
        Image image=HomePhotos.image(display,lastPage);
        if(image==null)return false;
        picture.set_image(image);
        photo=next;
        last=lastPage;
        shown=-1;
        picture.set_visible(true);
        widget.set_visible(false);
        if(factory!=null)factory.set_visible(false);
        return true;
    }
    void show(int rgb,boolean lastPage){
        if(canvas.failed())rgb=FACTORY;
        if(rgb==shown&&lastPage==last)return;
        shown=rgb;
        photo=0;
        last=lastPage;
        boolean art=rgb!=FACTORY&&rgb<PICTURES.length;
        if(art){
            Image image=HomePictures.image(name(rgb,display,last));
            if(image==null)art=false;else picture.set_image(image);
            if(!art)rgb=FACTORY;
        }else if(rgb!=FACTORY){
            build(scene,display,height,rgb,last);
            if(canvas.publish(scene))widget.repaint();
        }
        picture.set_visible(art);
        widget.set_visible(rgb!=FACTORY&&!art);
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
    /** The edges that the driver sees, where ThemeFit counts from. */
    static float visibleLeft(int display,float y){return Math.max(ThemeFit.CLIP_LEFT[display],left(display,y)+PICTURE);}
    static float visibleRight(int display,float y){return Math.min(ThemeFit.CLIP_RIGHT[display],RIGHT[display%3]+LEAN*y+PICTURE);}
    /** How much of this pixel the tile covers, with the same corners as build. */
    static float cover(int display,int height,boolean last,int x,int y){
        float middle=y+.5f,in=inset(Math.min(y,height-1-y)),right=(last&&display%3==2?LAST:RIGHT[display%3])+LEAN*middle;
        return Math.max(0,Math.min(1,x+1-left(display,middle)-in))*Math.max(0,Math.min(1,right-in-x));
    }
    static float left(int display,float y){return ThemeFit.LEFT_A[display]+ThemeFit.LEFT_B[display]*y;}
}

package moi3.performance;

import de.vw.mib.graphics.Color;
import de.vw.mib.graphics.image.Image;
import de.vw.mib.widgets.StaticImage;
import de.vw.mib.widgets.models.WidgetModel;
import java.util.List;

/**
 * The gauges of an HMI+ tile as rings or as dials with a pointer, with a dial face behind them: one large one, two next to each
 * other, one above two, or two above two. The places follow the slanted edges of the tile and the edges of the screen.
 */
final class HomeDials {
    /** Diameters: small, next to each other, above two, single with scale numbers around it, and single. */
    static final int[] SIZES={158,176,196,290,340};
    private static final int SMALL=158,PAIR=176,ABOVE=196,NUMBERED=290,SINGLE=340;
    private static final int GAP=14,MOST=4;
    private static final float CAPTION=19f;
    /** Makes the drawing of ThemeRing as large as the outer scale of a dial. */
    private static final float COMPASS=1/400f;
    private final int display;
    private final StaticImage[] faces=new StaticImage[MOST];
    private final String[] shown=new String[MOST];
    /** Centre and diameter of every gauge. */
    private final int[] x=new int[MOST],y=new int[MOST],size=new int[MOST];

    HomeDials(int display,List<WidgetModel> widgets){
        this.display=display;
        for(int i=0;i<MOST;i++){
            faces[i]=ClusterPixelControl.image("HMIPlusHome_Face",new Image(),Color.WHITE,0,0,SIZES[0],SIZES[0]);
            faces[i].set_visible(false);
            widgets.add(faces[i]);
        }
    }
    /** The part of the diameter that is free inside the rim of a face, as a radius. Two faces have a wide rim. */
    private static float inside(DialFace face){
        return !face.replacesOuterRim()?.45f:face==DialFace.MIB2P?.397f:face==DialFace.VW_2?.39f:.415f;
    }
    void hide(){for(StaticImage face:faces)if(face.is_visible())face.set_visible(false);}

    void draw(ThemePanel panel,boolean pointer,DialFace face,int ticks,int width,int height){
        ThemeData data=panel.data;
        int count=place(display,data,x,y,size);
        // A single instrument can have only its drawing on the face: the shift light brings its own scale.
        for(int i=0;i<MOST;i++){
            String name=i<count&&face!=DialFace.BLANK&&!face.vectorFill()?HomePictures.face(face,size[i]):null;
            Image image=name==null||name.equals(shown[i])?null:HomePictures.image(name);
            if(image!=null){
                faces[i].set_image(image);
                faces[i].set_width(size[i]);
                faces[i].set_height(size[i]);
                shown[i]=name;
            }
            boolean visible=name!=null&&name.equals(shown[i]);
            if(visible){
                faces[i].set_x(panel.canvas.get_x()+x[i]-size[i]/2);
                faces[i].set_y(y[i]-size[i]/2);
            }
            if(faces[i].is_visible()!=visible)faces[i].set_visible(visible);
        }
        long look=face.ordinal()+32L*ticks+(pointer?128:0);
        panel.refresh(width,height,look,scene->build(scene,data,panel.palette,pointer,face,ticks,count,x,y,size));
    }

    /** Fills the places of the gauges in the pixels of the drawing and returns how many there are. */
    static int place(int display,ThemeData data,int[] x,int[] y,int[] size){
        if(data.layout==ThemeData.GMETER)return put(0,display,0,1,195,NUMBERED,x,y,size);
        if(instrument(data))return put(0,display,0,1,data.layout==ThemeData.LAUNCH?205:235,SINGLE,x,y,size);
        switch(data.cellCount){
            case 1:return put(0,display,0,1,232,NUMBERED,x,y,size);
            case 2:put(0,display,0,2,225,PAIR,x,y,size);return put(1,display,1,2,225,PAIR,x,y,size);
            case 3:
                put(0,display,0,1,27+ABOVE/2,ABOVE,x,y,size);
                put(1,display,0,2,342,SMALL,x,y,size);
                return put(2,display,1,2,342,SMALL,x,y,size);
            default:
                for(int i=0;i<MOST;i++)put(i,display,i%2,2,i<2?112:308,SMALL,x,y,size);
                return MOST;
        }
    }
    private static int put(int i,int display,int column,int columns,int middle,int diameter,int[] x,int[] y,int[] size){
        float center=(HomeTileBackground.visibleLeft(display,middle)+HomeTileBackground.visibleRight(display,middle))/2f-ThemeFit.ORIGIN[display];
        x[i]=Math.round(center+(column-(columns-1)/2f)*(diameter+GAP));
        y[i]=middle;
        size[i]=diameter;
        return i+1;
    }
    /** One that has its own drawing for a dial. */
    private static boolean instrument(ThemeData data){
        switch(data.layout){
            case ThemeData.GMETER:case ThemeData.SHIFT:case ThemeData.CLOCK:case ThemeData.LAUNCH:case ThemeData.COMPASS:case ThemeData.ALTITUDE:return true;
            default:return false;
        }
    }

    static void build(ThemeScene scene,ThemeData data,ThemePalette palette,boolean pointer,DialFace face,int ticks,int count,int[] x,int[] y,int[] size){
        if(data.layout==ThemeData.GMETER){
            background(scene,face,x[0],y[0],size[0]);
            acceleration(scene,data,palette,face,x[0],y[0],size[0]);
            return;
        }
        if(data.layout==ThemeData.CLOCK&&pointer){
            background(scene,face,x[0],y[0],size[0]);
            clock(scene,data,palette,face,x[0],y[0],size[0]);
            return;
        }
        float instrument=size[0]*(face.replacesOuterRim()?inside(face)/.415f:1f);
        if(data.layout==ThemeData.COMPASS){
            background(scene,face,x[0],y[0],size[0]);
            scene.layerBreak();
            ThemeRing.compass(scene,data,palette,x[0],y[0],instrument*COMPASS);
            return;
        }
        if(data.layout==ThemeData.LAUNCH){ // Below the dial it says which launch this is, so the scale needs no numbers.
            ThemeData.Cell run=data.cell(0);
            String from=run.minText,to=run.maxText;
            run.minText=run.maxText="";
            ThemeRing.buildInstrumentFace(scene,data,palette,face,x[0],y[0],inside(face)<.41f?instrument*.93f:instrument); // Its best time is close to the rim.
            run.minText=from;run.maxText=to;
            scene.text(from+"-"+to+" km/h",x[0],y[0]+size[0]/2f+36f,26f,ThemeScene.CENTER,ThemePalette.CAPTION);
            return;
        }
        if(instrument(data)){ThemeRing.buildInstrumentFace(scene,data,palette,face,x[0],y[0],instrument);return;}
        for(int i=0;i<count;i++)background(scene,face,x[i],y[i],size[i]);
        scene.layerBreak();
        for(int i=0;i<count;i++)gauge(scene,data,data.cell(i),palette,pointer,face,ticks,x[i],y[i],size[i]);
        if(!data.footer.isEmpty())scene.text(data.footer,(x[0]+x[1])/2f-26f,442f,CAPTION,ThemeScene.CENTER,ThemePalette.CAPTION);
    }
    private static void background(ThemeScene scene,DialFace face,float cx,float cy,float d){
        if(!face.vectorFill())return;
        scene.arc(cx,cy,0f,d*.47f,0f,360f,face.fillColor);
        scene.arc(cx,cy,d*.47f-1f,d*.47f+1f,0f,360f,ThemePalette.FAINT);
    }
    /** An analog clock with the hands of AnalogClockHands. */
    private static void clock(ThemeScene scene,ThemeData data,ThemePalette palette,DialFace face,float cx,float cy,float d){
        float outer=d*inside(face);
        if(!face.replacesOuterRim())scene.arc(cx,cy,outer,outer+3f,0f,360f,ThemePalette.FAINT);
        for(int i=0;i<60;i++){
            boolean hour=i%5==0;
            scene.radial(cx,cy,i*6f,outer-d*(hour?.06f:.03f),outer,hour?4.5f:2f,hour?ThemePalette.TEXT:ThemePalette.FAINT);
        }
        if(data.clockSecond<0){scene.text(data.clockText,cx,cy+d*.07f,d*.18f,ThemeScene.CENTER,ThemePalette.CAPTION);return;}
        scene.layerBreak();
        scene.radial(cx,cy,AnalogClockHands.hourDegrees(data.clockSecond),-d*.04f,d*.23f,d*.032f,ThemePalette.TEXT);
        scene.radial(cx,cy,AnalogClockHands.minuteDegrees(data.clockSecond),-d*.04f,d*.35f,d*.022f,ThemePalette.TEXT);
        scene.layerBreak();
        scene.radial(cx,cy,AnalogClockHands.secondDegrees(data.clockSecond),-d*.07f,d*.38f,d*.009f,palette.accent);
        scene.arc(cx,cy,0f,d*.028f,0f,360f,palette.accent);
    }
    /** On the photo tile: what is wrong, or for a moment after a tap if the photos go on. */
    static void photo(ThemeScene scene,int display,String message,int symbol){
        int middle=235;
        float cx=(HomeTileBackground.visibleLeft(display,middle)+HomeTileBackground.visibleRight(display,middle))/2f-ThemeFit.ORIGIN[display];
        if(!message.isEmpty()){
            String text=TileText.text("tile.picture."+message);
            scene.text(text,cx,middle+10f,fit(text,30f,HomeTileBackground.visibleRight(display,middle)-HomeTileBackground.visibleLeft(display,middle)-50f),ThemeScene.CENTER,ThemePalette.TEXT);
        }
        if(symbol==0)return;
        scene.arc(cx,middle,0f,58f,0f,360f,0xB0101216);
        scene.layerBreak();
        if(symbol==1)scene.triangle(cx-17f,middle-27f,cx-17f,middle+27f,cx+29f,middle,0xFFFFFFFF);
        else for(int i=-1;i<=1;i+=2)scene.rect(cx+i*14f-6f,middle-25f,12f,50f,0xFFFFFFFF);
    }
    /** The force as a dot on a grid that fills the dial: the outer circle is 1.2 g, and a higher force stays at it. */
    private static void acceleration(ThemeScene scene,ThemeData data,ThemePalette palette,DialFace face,float cx,float cy,float d){
        final int grid=0xFF686872;
        float outer=d*Math.min(inside(face)-.01f,face.replacesOuterRim()?.395f:.44f),dot=d*.045f;
        scene.arc(cx,cy,outer-1.5f,outer+1.5f,0f,360f,grid);
        // Some faces have an inner circle of their own.
        if(!face.insetRim)scene.arc(cx,cy,outer/2f-1f,outer/2f+1f,0f,360f,grid);
        scene.rect(cx-1f,cy-outer,2f,2*outer,grid);
        scene.rect(cx-outer,cy-1f,2*outer,2f,grid);
        ThemeData.Cell cell=data.cell(0);
        if(cell.present()){
            double reach=Math.min(cell.value/1.2*outer,outer-dot-2f)/Math.max(cell.value,1e-6);
            float x=cx+(float)(data.lateral*reach),y=cy-(float)(data.longitudinal*reach);
            scene.layerBreak();
            scene.line(cx,cy,x,y,4f,palette.mid);
            scene.arc(x,y,0f,dot,0f,360f,palette.accent);
            scene.arc(x,y,0f,dot*.4f,0f,360f,ThemePalette.TRACK);
        }
        float under=cy+d/2f;
        scene.numberUnit(cell.text,cell.unit,cx,under+42f,46f,26f,ThemeScene.CENTER,ThemeKit.figureColor(cell),ThemePalette.CAPTION);
        scene.text(TileText.text("tile.page.gMeter"),cx,under+70f,CAPTION+3f,ThemeScene.CENTER,ThemePalette.CAPTION);
    }
    private static void gauge(ThemeScene scene,ThemeData data,ThemeData.Cell cell,ThemePalette palette,boolean pointer,DialFace face,int ticks,float cx,float cy,float d){
        boolean rim=face.replacesOuterRim();
        float outer=d*inside(face);
        int parts=parts(cell.max-cell.min,cell.signed);
        if(pointer){
            if(!rim)scene.arc(cx,cy,outer,outer+Math.max(2f,d*.011f),-135f,135f,ThemePalette.FAINT);
            // Standard, fine and minimal: marks between two long ones.
            int between=ticks==2?1:(d>=NUMBERED?5:2)*(ticks==1?2:1);
            for(int i=0;i<=parts*between;i++){
                boolean major=i%between==0;
                scene.radial(cx,cy,ThemeKit.ringAngle((float)i/(parts*between)),outer-d*(major?.07f:.04f),outer,Math.max(1.5f,d*(major?.014f:.008f)),major?ThemePalette.TEXT:ThemePalette.FAINT);
            }
            if(data.showMax&&Double.isFinite(cell.peak))scene.radial(cx,cy,ThemeKit.ringAngle(ThemeKit.position(cell,cell.peak)),outer+d*.005f,outer+d*.045f,Math.max(3f,d*.016f),ThemePalette.TEXT);
            if(cell.present()&&Double.isFinite(cell.mark))scene.radial(cx,cy,ThemeKit.ringAngle(ThemeKit.position(cell,cell.mark)),outer-d*.085f,outer+d*.03f,Math.max(3f,d*.018f),ThemePalette.OK);
            scene.layerBreak();
            if(cell.present())scene.radial(cx,cy,ThemeKit.ringAngle(ThemeKit.position(cell,cell.value)),d*.285f,outer+d*.012f,Math.max(4f,d*.026f),palette.accent);
        }else{
            float width=d*(rim?.07f:.08f);
            ThemeKit.ring(scene,cell,palette,cx,cy,outer-width/2f,width,false);
        }
        // The inner circle of some faces leaves less room for the number.
        float room=d*(face.insetRim?.4f:.5f),unitSize=Math.min(30f,Math.max(17f,d*.11f));
        String unit=cell.unit.isEmpty()&&!cell.note.startsWith("max ")?cell.note:cell.unit;
        float number=Math.min(d*.27f,Math.min(fit(cell.text,d,room),fit(cell.widest,d,room)));
        scene.text(cell.text,cx,cy+d*.07f,number,ThemeScene.CENTER,ThemeKit.figureColor(cell));
        // A long unit goes to the open part of the scale.
        boolean low=unit.length()>4;
        scene.text(unit,cx,cy+(low?d*(face.insetRim?.395f:.33f):d*.07f+unitSize*1.15f),low?fit(unit,face.insetRim?d*.09f:unitSize,d*.43f):unitSize,ThemeScene.CENTER,ThemePalette.CAPTION);
        boolean numbers=d>=NUMBERED&&data.showScale&&!cell.minText.isEmpty();
        if(numbers)for(int i=0;i<=parts;i++){
            double angle=Math.toRadians(ThemeKit.ringAngle((float)i/parts));
            scene.text(ThemeKit.faceScale(cell.min+(cell.max-cell.min)*i/parts),cx+(float)Math.sin(angle)*d*.57f,cy-(float)Math.cos(angle)*d*.56f+9f,25f,ThemeScene.CENTER,ThemePalette.CAPTION);
        }
        String caption=cell.label.isEmpty()?cell.tag:cell.label;
        float captionSize=d>=NUMBERED?26f:CAPTION;
        // Without a face the scale is open at the bottom, so the name can move up.
        float under=face==DialFace.BLANK&&d<NUMBERED?d*.45f+captionSize*.35f:d/2f+captionSize*(d>=NUMBERED?1.2f:.85f);
        scene.text(caption,cx,cy+under,fit(caption,captionSize,d+GAP-4),ThemeScene.CENTER,cell.label.isEmpty()&&cell.tagColor!=0?cell.tagColor:ThemePalette.CAPTION);
    }
    private static float fit(String text,float size,float room){
        float width=ThemeScene.width(text,size);
        return width>room?size*room/width:size;
    }
    /** Long marks at round numbers: four to eight parts. */
    private static int parts(double span,boolean signed){
        for(int parts:signed?new int[]{4,6,8}:new int[]{5,4,6,7,8}){
            double step=span/parts,power=Math.pow(10,Math.floor(Math.log10(step))),lead=step/power;
            for(double round:new double[]{1,2,2.5,5})if(Math.abs(lead-round)<1e-6)return parts;
        }
        return 5;
    }
}

package moi3.performance;

/** The signal scope of one place on the home screen: two signals over time, each with its own scale, in the slanted shape of the tile. */
final class HomeScope {
    private static final HomeScope[] ALL=new HomeScope[HomePageSettings.PLACES];
    static{for(int place=0;place<ALL.length;place++)ALL[place]=new HomeScope();}
    /** Line points over the width of the graph: enough for a smooth line and little work for the unit. */
    private static final int POINTS=150;
    private static final float TOP=27f,NAME=34f,GRAPH=136f,PART=203f,EDGE=16f,INSIDE=7f;
    private static final int GRID=0xFF6E757F,ORANGE=0xFFFF8A1E;
    private final SignalScopeHistory[] history={new SignalScopeHistory(),new SignalScopeHistory()};
    private final SignalScopeReadings.Reading[] last=new SignalScopeReadings.Reading[2];
    private final float[] x=new float[SignalScopeHistory.CAPACITY],y=new float[SignalScopeHistory.CAPACITY];
    private long time;
    private HomeScope(){}
    static HomeScope at(int place){return ALL[place];}

    /** From HomeValues, ten times a second, also while another page is shown. */
    synchronized void sample(int place,CarReadings car,int pressureUnit,long now){
        for(int i=0;i<2;i++){
            int signal=HomePageSettings.at(HomePageSettings.FIRST+i,place);
            last[i]=HomeSignals.read(signal,car,pressureUnit);
            history[i].sample(HomeSignals.IDS[signal],last[i],now);
        }
        time=now;
    }
    synchronized void pause(){
        if(time==0)return;
        time=0;
        for(SignalScopeHistory channel:history)channel.pause();
    }
    /** Changes when there is something new to draw. */
    synchronized long revision(){return time;}

    synchronized void draw(ThemeScene scene,int place,int display,ThemePalette palette){
        int seconds=TileThemeSettings.SCOPE_WINDOWS[TileThemeSettings.scopeWindow()];
        for(int i=0;i<2;i++){
            int color=i==0?palette.accent:plain(palette.accent)?ORANGE:ThemePalette.TEXT;
            float top=TOP+i*PART,graph=top+NAME+10f,left=left(display,top),right=right(display,graph+GRAPH),middle=(graph+GRAPH/2f);
            String value=last[i]==null?"--":last[i].text,unit=last[i]==null?"":last[i].unit;
            scene.numberUnit(value,unit,right(display,top+NAME),top+NAME-2f,36f,22f,ThemeScene.RIGHT,last[i]==null?ThemePalette.CAPTION:color,ThemePalette.CAPTION);
            String name=TileText.text(HomeSignals.LABELS[HomePageSettings.at(HomePageSettings.FIRST+i,place)]);
            float room=right(display,top+NAME)-left-ThemeScene.width(value,36f)-ThemeScene.width(unit,22f)-24f,width=ThemeScene.width(name,24f);
            scene.text(name,left,top+NAME-4f,width>room?24f*room/width:24f,ThemeScene.LEFT,ThemePalette.CAPTION);
            left=left(display,graph);
            for(int line=0;line<=2;line++)scene.rect(left,graph+line*GRAPH/2f-.75f,right-left,1.5f,GRID);
            for(int line=0;line<=4;line++)scene.rect(left+line*(right-left)/4f-.75f,graph,1.5f,GRAPH,GRID);
            line(scene,i,seconds,left,right,graph,color);
        }
        float end=TOP+PART+NAME+10f+GRAPH;
        scene.text("\u2212"+seconds+" s",left(display,end-GRAPH),end+24f,20f,ThemeScene.LEFT,ThemePalette.CAPTION);
        scene.text("0 s",right(display,end),end+24f,20f,ThemeScene.RIGHT,ThemePalette.CAPTION);
    }
    private void line(ThemeScene scene,int channel,int seconds,float left,float right,float top,int color){
        int count=time==0?0:history[channel].project(time,seconds,POINTS,x,y);
        float width=right-left,height=GRAPH-2*INSIDE,beforeX=0,beforeY=0;
        boolean joined=false;
        for(int i=0;i<count;i++){
            if(Float.isNaN(x[i])){joined=false;continue;}
            float atX=left+x[i]*width,atY=top+INSIDE+(1f-y[i])*height;
            if(joined)scene.line(beforeX,beforeY,atX,atY,3.5f,color);
            else scene.rect(atX-1.75f,atY-1.75f,3.5f,3.5f,color);
            beforeX=atX;beforeY=atY;
            joined=true;
        }
    }
    /** White or gray, as the second line is. */
    private static boolean plain(int color){
        int red=color>>16&255,green=color>>8&255,blue=color&255;
        return Math.max(red,Math.max(green,blue))-Math.min(red,Math.min(green,blue))<40;
    }
    /** Inside the slanted edges for everything from top to bottom: they lean to the left, so the left one counts at the top and the right one at the bottom. */
    private static float left(int display,float top){return HomeTileBackground.visibleLeft(display,top)+EDGE-ThemeFit.ORIGIN[display];}
    private static float right(int display,float bottom){return HomeTileBackground.visibleRight(display,bottom)-EDGE-ThemeFit.ORIGIN[display];}
}

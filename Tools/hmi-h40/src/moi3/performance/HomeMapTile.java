package moi3.performance;

import de.vw.mib.graphics.Dimension;
import de.vw.mib.graphics.Graphics3D;
import de.vw.mib.graphics.Rectangle;
import de.vw.mib.viewmanager.internal.ViewHandler;
import de.vw.mib.widgets.internal.ServiceManager;
import de.vw.mib.widgets.models.*;
import de.vw.mib.widgets.ui.WidgetUI;
import java.util.*;

/**
 * Puts the phone map in the large map tile of the H40 home screen. H40 shows the factory map in a view of the navigation app, not in a
 * cloned list item as on H42. NavTileMapBinding still decides which map belongs in the tile.
 */
final class HomeMapTile {
    private static final int NATIVE=NavTileMapBinding.NATIVE,AA=NavTileMapBinding.AA;
    /** Factory layout of NAV2_MAP_TILE_LARGE: the canvas and its opening, as x, y, width, height. */
    private static final int[] SCREEN={-268,-65,1280,640},TILE={0,0,560,470};
    /** The whole phone surface and its middle. */
    private static final int[] FULL={0,0,1280,480,640,240};
    private static final Set<ViewHandler> views=Collections.newSetFromMap(new WeakHashMap<ViewHandler,Boolean>());
    private static final Map<CanvasModel,HomeMapTile> tiles=new WeakHashMap<CanvasModel,HomeMapTile>();
    private static String lastFailure;

    private final WidgetModel area,compass;
    private final int width,height,x,y,scale;
    private final float aspect;

    private HomeMapTile(CanvasModel canvas,WidgetModel area,WidgetModel compass){
        this.area=area;this.compass=compass;
        width=canvas.get_displayableWidth();height=canvas.get_displayableHeight();
        x=canvas.get_displayableOffsetX();y=canvas.get_displayableOffsetY();
        scale=canvas.get_scalemode();aspect=canvas.get_aspectratio();
    }

    static void register(ViewHandler handler,String viewPackage,String viewName){
        if(handler==null||!"generated.de.vw.mib.appui.nav2.internal.view".equals(viewPackage)||viewName==null)return;
        String name=viewName.split("@",2)[0];
        if(!name.equals("Nmtl_FDD9")&&!name.equals("NAV2_MAP_TILE_LARGE"))return;
        if(views.add(handler))System.err.println("[NAV TILE] Registered map view "+name);
        NavTileMapBinding.startWatch();
    }

    /** The view has widgets only after its setup, so look for its map on the tick. */
    static void tick(){
        for(ViewHandler handler:new ArrayList<ViewHandler>(views)){
            WidgetModel view;
            try{view=handler==null?null:handler.getView();}catch(RuntimeException notCreated){continue;}
            if(view==null)continue;
            WidgetModel map=NativeSettingsWidgets.find(view,"CanvasMap"),area=NativeSettingsWidgets.find(view,"Container_MapArea"),
                compass=NativeSettingsWidgets.find(view,"Container_SwitchMapFPK_Compass");
            if(!(map instanceof CanvasModel)||!(area instanceof ContainerModel)||compass==null||map.getParent()!=area)continue;
            CanvasModel canvas=(CanvasModel)map;
            HomeMapTile tile=tiles.get(canvas);
            if(tile==null){
                if(canvas.get_displayable()!=NATIVE)continue;
                tiles.put(canvas,tile=new HomeMapTile(canvas,area,compass));
            }
            if(canvas.getUI()!=null&&!(canvas.getUI() instanceof Painter))canvas.setUI(new Painter(canvas.getUI()));
            tile.apply(canvas,NavTileMapBinding.surface());
            tile.hold(canvas);
        }
    }

    private void apply(CanvasModel canvas,int target){
        if(canvas.get_displayable()==target){
            // A new cockpit position moves the picture on the shared surface.
            if(target==AA){frame(canvas);canvas.repaint();}
            return;
        }
        restore(canvas);
        if(target!=NATIVE){
            try{
                Dimension size=ServiceManager.displayManager.getDisplayableSize(0,target);
                if(size==null||size.width!=FULL[2]||size.height!=FULL[3]){canvas.repaint();return;}
                canvas.set_displayable(target);
                canvas.set_aspectratio(CanvasModel.ASPECT_RATIO_AUTO);
                frame(canvas);
                lastFailure=null;
            }catch(Exception unavailable){
                String failure=String.valueOf(unavailable);
                if(!failure.equals(lastFailure))System.err.println("[NAV TILE] Native source retained: "+failure);
                lastFailure=failure;restore(canvas);
            }
        }
        canvas.repaint();
    }

    /**
     * The canvas is a whole screen behind a small opening. Never move or resize it: after a swipe the unit can still use the hole it
     * made for the old place, which cuts a strip off the map. Choose the part of the phone map that belongs behind the opening instead:
     * its middle in its own size, or a little larger when the surface has too few rows or columns with map.
     */
    private static void frame(CanvasModel canvas){
        int[] map=canvas.get_displayable()==AA?ClusterMapSettings.picture():FULL;
        if(map[2]<TILE[2]/2||map[3]<TILE[3]/2)map=FULL;
        // One pixel less at every edge: the unit smooths the picture and rounds the part it takes.
        int x=map[0]+1,y=map[1]+1,w=map[2]-2,h=map[3]-2;
        float scale=Math.min(1f,Math.min(w/(float)TILE[2],h/(float)TILE[3])),width=TILE[2]*scale,height=TILE[3]*scale;
        float left=Math.max(x,Math.min(map[4]-width/2,x+w-width)),top=Math.max(y,Math.min(map[5]-height/2,y+h-height));
        // Stretch maps this size, which is larger than the surface, onto the widget. The opening shows only existing rows of it.
        canvas.set_displayableWidth(Math.round(SCREEN[2]*scale));canvas.set_displayableHeight(Math.round(SCREEN[3]*scale));
        canvas.set_scalemode(CanvasModel.SCALEMODE_STRETCH);
        canvas.set_displayableOffsetX(Math.round(left+(SCREEN[0]-TILE[0])*scale));
        canvas.set_displayableOffsetY(Math.round(top+(SCREEN[1]-TILE[1])*scale));
    }

    /** The factory swaps map and compass when its map moves to the cockpit. Its choice stays readable from the compass. */
    private void hold(CanvasModel canvas){
        if(canvas.get_displayable()==NATIVE)return;
        frame(canvas);
        if(compass.is_availableInVariant())compass.set_availableInVariant(false);
        if(!area.is_visible())area.set_visible(true);
    }

    private void restore(CanvasModel canvas){
        if(canvas.get_displayable()!=AA&&canvas.get_displayable()!=NavTileMapBinding.CARPLAY)return;
        canvas.set_displayable(NATIVE);canvas.set_displayableWidth(width);canvas.set_displayableHeight(height);
        canvas.set_displayableOffsetX(x);canvas.set_displayableOffsetY(y);canvas.set_scalemode(scale);canvas.set_aspectratio(aspect);
        compass.set_availableInVariant(true); // First: an unavailable widget always reports itself as invisible.
        area.set_visible(!compass.is_visible());
    }

    /**
     * The factory also draws the home screen without its tiles as limits, for example for the blurred picture behind a message. Its own
     * map is a whole screen and fits there; the phone map would appear over the whole screen. Draw it only inside a tile.
     */
    static final class Painter implements WidgetUI{
        private final WidgetUI factory;
        private final Rectangle opening=new Rectangle();
        private boolean hidden;
        Painter(WidgetUI factory){this.factory=factory;}
        public void init(){factory.init();}
        public void deInit(){factory.deInit();}
        public WidgetModel getWidget(){return factory.getWidget();}
        public void setWidget(WidgetModel widget){factory.setWidget(widget);}
        public void paint(Graphics3D graphics,ViewModel view,WidgetModel widget,Rectangle bounds,Rectangle parent,boolean box,float alpha,int flags){
            CanvasModel canvas=(CanvasModel)widget;
            boolean outside=false;
            if(canvas.get_displayable()!=NATIVE){
                graphics.getScissor(opening);
                outside=opening.width>TILE[2]+16||opening.height>TILE[3]+16;
            }
            if(outside!=hidden){
                hidden=outside;
                System.err.println("[NAV TILE] Phone map "+(outside?"held back, opening ":"shown again, opening ")+opening.width+"x"+opening.height);
                if(canvas.isDisplayableEnabled())show(canvas.get_displayable(),!outside);
            }
            if(!outside)factory.paint(graphics,view,widget,bounds,parent,box,alpha,flags);
        }
        private static void show(int displayable,boolean visible){
            try{ServiceManager.displayManager.setDisplayableVisible(0,displayable,visible);}
            catch(Exception unavailable){System.err.println("[NAV TILE] "+unavailable);}
        }
    }
}

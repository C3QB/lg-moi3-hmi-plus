package moi3.performance;

import de.vw.mib.animation.control.AnimatedPropertiesAccessor;
import de.vw.mib.event.HMIEvent;
import de.vw.mib.event.TouchEvent;
import de.vw.mib.event.dispatcher.FrameworkEventDispatcher;
import de.vw.mib.graphics.Color;
import de.vw.mib.graphics.Graphics3D;
import de.vw.mib.graphics.Rectangle;
import de.vw.mib.graphics.image.Image;
import de.vw.mib.view.internal.LifeCycleViewHandler;
import de.vw.mib.viewmanager.internal.ViewHandler;
import de.vw.mib.widgets.AbstractList;
import de.vw.mib.widgets.Button;
import de.vw.mib.widgets.ListItem;
import de.vw.mib.widgets.StaticImage;
import de.vw.mib.widgets.TextArea;
import de.vw.mib.widgets.WidgetList;
import de.vw.mib.widgets.controller.DefaultListItemController;
import de.vw.mib.widgets.controller.DefaultPushButtonController;
import de.vw.mib.widgets.event.OutEventAdapter;
import de.vw.mib.widgets.interfaces.WidgetCloneFactory;
import de.vw.mib.widgets.interfaces.WidgetCloneable;
import de.vw.mib.widgets.list.ListItemTransfer;
import de.vw.mib.widgets.models.ContainerModel;
import de.vw.mib.widgets.models.ListItemModel;
import de.vw.mib.widgets.models.ViewModel;
import de.vw.mib.widgets.models.WidgetModel;
import de.vw.mib.widgets.params.ButtonParams;
import de.vw.mib.widgets.params.ListItemParams;
import de.vw.mib.widgets.params.TextAreaParams;
import de.vw.mib.widgets.ui.ButtonUI;
import de.vw.mib.widgets.ui.ListItemUI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Extra pages after the factory pages of the H40 home screen, with HMI+ tiles that the driver chooses. The home screen is one paged list of
 * tiles, and the factory calls every page after its second one "none", so it leaves the page alone. The
 * factory tiles keep their place on the screen; some get another width where that does not show, see install().
 */
final class HomePage {
    static final int HEIGHT=470;
    private static final String LIST="WidgetList";
    private static final String[] SLOTS={"ScreenAreaTileS1","ScreenAreaTileS2","ScreenAreaTileS3","ScreenAreaTileS4","ScreenAreaTileS5","ScreenAreaTileS6"};
    /** Where a tile picture starts in its place, as for the factory tiles; the slanted edges of two neighbours share the space between. */
    private static final int[] SHIFT={-30,-30,-29};
    /** TILES is the number on one page, PLACES on all HMI+ pages together. */
    private static final int TILES=HomePageSettings.PER_PAGE,PLACES=HomePageSettings.PLACES,SCREEN=1280,CONTENT=400,TITLE_END=58;
    /** Events of the home screen for the list. The factory has two pages, so for it these are "show page 2" and "show page 1". */
    private static final int NEXT_PAGE=2100000012,PREVIOUS_PAGE=2100000013;
    private static final AtomicBoolean pending=new AtomicBoolean();
    private static volatile Handler shown;
    private static int calls;
    private HomePage(){}

    static boolean isTarget(String viewPackage,String viewName){
        // The unit adds an identity to the name: H15@e9bd083b.
        if(viewName==null||!"generated.de.vw.mib.appui.homescreen.internal.view".equals(viewPackage))return false;
        String name=viewName.split("@",2)[0];
        return "H15".equals(name)||"HOMESCREEN_1_5".equals(name);
    }
    static ViewHandler wrap(ViewHandler factory){return factory instanceof LifeCycleViewHandler?new Handler(factory):factory;}

    /** From HomeValues, ten times a second. Tiles that nobody sees are not drawn. */
    static void changed(){
        Handler handler=shown;
        if(handler==null||!handler.visible&&++calls%3!=0||!pending.compareAndSet(false,true))return;
        FrameworkEventDispatcher dispatcher=HomeValues.service(FrameworkEventDispatcher.class);
        if(dispatcher==null){pending.set(false);return;}
        dispatcher.invoke(()->{pending.set(false);tick();});
    }
    /** On the HMI thread; also once a second from the module loader, for the monitor on a car without vehicle values. */
    static void tick(){
        Handler handler=shown;
        if(handler!=null)handler.refresh();
    }

    private static final class Tile extends ListItem {
        final Page page;final int place;
        ThemePanel panel;
        HomeTileBackground background;
        HomeDials dials;
        /** The parts of a photo tile that can be tapped: the photo before, stop or go on, and the next one. */
        final Button[] zones=new Button[TILES];
        private final ShiftCue cue=new ShiftCue();
        Tile(Page page,int place){this.page=page;this.place=place;}
        @Override public void init(ViewModel view){page.hook();super.init(view);}
        void draw(){
            int[] chosen=HomePageSettings.shown();
            boolean last=place/TILES>=(chosen.length-1)/TILES;
            if(place>=chosen.length){ // The end of the last page: only the background.
                if(panel.active())panel.hideAll();
                dials.hide();
                for(Button zone:zones)if(zone.is_visible())zone.set_visible(false);
                background.show(HomeTileBackground.chosen(-1),last);
                return;
            }
            if(!panel.active())panel.show();
            int own=chosen[place],tile=HomePageSettings.tileAt(own);
            panel.data.showScale=TileThemeSettings.showValues();
            panel.data.showMax=TileThemeSettings.showMinMax();
            HomeValues.fill(tile,panel.data,panel.state,cue);
            boolean photos=tile==HomePageSettings.PHOTOS;
            for(Button zone:zones)if(zone.is_visible()!=photos)zone.set_visible(photos);
            if(photos||tile==HomePageSettings.SCOPE){
                dials.hide();
                panel.palette.set(HomePageSettings.colorAt(own),false);
                int display=TILES+place%TILES;
                if(!photos||!background.showPhoto(last))background.show(HomeTileBackground.chosen(own),last);
                if(photos){
                    String message=HomePhotos.message();
                    int symbol=HomePhotos.symbol();
                    panel.refresh(HomeTileBackground.WIDTH,HEIGHT,ThemeData.mix(symbol,message),scene->HomeDials.photo(scene,display,message,symbol));
                }else panel.refresh(HomeTileBackground.WIDTH,HEIGHT,HomeScope.at(own).revision()*31+own,scene->HomeScope.at(own).draw(scene,own,display,panel.palette));
                return;
            }
            int stage=tile==HomePageSettings.SHIFT?panel.data.stage:0;
            background.show(stage==0?HomeTileBackground.chosen(own):stage==1?HomeTileBackground.YELLOW:
                cue.redBright(System.nanoTime())?HomeTileBackground.RED:HomeTileBackground.DARK_RED,last);
            panel.palette.set(HomePageSettings.colorAt(own),false);
            int style=HomePageSettings.at(HomePageSettings.STYLE,own);
            if(style==HomePageSettings.BAR){
                dials.hide();
                if(HomePageSettings.launch(tile))panel.data.cell(0).maxText+=" km/h";
                panel.refresh(true,CONTENT,HEIGHT,TITLE_END,0f,0f,0f,false);
            }else dials.draw(panel,style==HomePageSettings.DIAL,HomePageSettings.faceAt(own),TileThemeSettings.ticks(),HomeTileBackground.WIDTH,HEIGHT);
        }
    }

    /** The tiles in the factory list. The list copies tiles and fills the copies, which the factory code can only do for its own. */
    private static final class Page {
        final WidgetList list;
        final List<Tile> tiles=new ArrayList<Tile>();
        private final int[] width=new int[TILES],shift=SHIFT.clone(),art=new int[TILES],artWidth=new int[TILES];
        private final Image[] back=new Image[TILES];
        /** HMI+ pages that the list has now. */
        private int pages;
        private WidgetCloneFactory stockFactory,factory;
        private ListItemTransfer stockTransfer,transfer;

        Page(WidgetList list){
            this.list=list;
            factory=new WidgetCloneFactory(){
                public WidgetCloneable createWidgetCloneable(WidgetCloneable original){
                    return original instanceof Tile?make(((Tile)original).place):stockFactory.createWidgetCloneable(original);
                }
                public void destroyWidgetCloneable(WidgetCloneable original){
                    if(original instanceof Tile)tiles.remove(original);else stockFactory.destroyWidgetCloneable(original);
                }
            };
            transfer=(target,template,index)->target instanceof Tile||stockTransfer.transferData(target,template,index);
        }
        void hook(){
            if(list.getWidgetCloneFactory()!=factory){stockFactory=list.getWidgetCloneFactory();list.setWidgetCloneFactory(factory);}
            if(list.getListItemTransfer()!=transfer){stockTransfer=list.getListItemTransfer();list.setListItemTransfer(transfer);}
        }
        Tile make(int place){
            Tile tile=new Tile(this,place);
            ListItemParams p=new ListItemParams();
            int column=place%TILES;
            p.width=width[column];p.height=HEIGHT;p.layoutable=false;p.visible=place/TILES<pages;
            tile.init(p,"HMIPlusHome_"+place,0);
            tile.setUI(new ListItemUI());
            tile.setController(new DefaultListItemController());
            List<WidgetModel> widgets=new ArrayList<WidgetModel>();
            tile.dials=new HomeDials(TILES+column,widgets);
            tile.panel=ThemePanel.create(VehicleReadings.RSI_POWER,CONTENT,Math.round(ThemeFit.ORIGIN[TILES+column]),label(),TILES+column,widgets);
            for(WidgetModel widget:widgets)widget.set_x(widget.get_x()+shift[column]);
            StaticImage picture=back[column]==null?null:ClusterPixelControl.image("HMIPlusHome_Back",back[column],Color.WHITE,art[column],0,artWidth[column],HEIGHT);
            tile.background=new HomeTileBackground(picture,TILES+column,shift[column],HEIGHT);
            widgets.add(0,tile.background.widget);
            widgets.add(0,tile.background.picture);
            if(picture!=null)widgets.add(0,picture);
            int left=Math.round(HomeTileBackground.visibleLeft(TILES+column,0))+shift[column],part=(Math.round(HomeTileBackground.visibleRight(TILES+column,HEIGHT))+shift[column]-left)/TILES;
            for(int i=0;i<TILES;i++)widgets.add(tile.zones[i]=zone(left+i*part,part,i-1));
            tile.setChildren(widgets.toArray(new WidgetModel[0]));
            tile.draw();
            tiles.add(tile);
            return tile;
        }
        private static Button zone(int x,int width,int direction){
            ButtonParams p=new ButtonParams();
            p.x=x;p.width=width;p.height=HEIGHT;p.layoutable=false;p.visible=false;p.interactive=true;p.activated=true;p.eventSender="HMIPlusHome_Photo";
            Button button=new Button();
            button.init(p,"HMIPlusHome_Photo",0);
            // A button without a picture takes no taps, so it has its own drawing, of nothing.
            button.setUI(new ButtonUI(){
                @Override public void paint(Graphics3D graphics,ViewModel view,WidgetModel widget,Rectangle clip,Rectangle bounds,boolean debug,float alpha,int effect){}
            });
            button.setController(new DefaultPushButtonController());
            button.getController().addOutEventListener(new OutEventAdapter(){
                @Override public void outHMIEventFired(String event){if("released".equals(event)&&button.is_visible())HomePhotos.tap(direction);}
            });
            return button;
        }
        private static TextArea label(){
            TextAreaParams p=new TextAreaParams();
            p.text="";p.layoutable=false;p.colorBackground=new Color(0);p.colorForeground=Color.WHITE;
            TextArea text=new TextArea();
            text.init(p,"HMIPlusHome_Label",0);
            return text;
        }
        /**
         * The list puts page n at n times its own width, but stops at the end of the last page. That end is where the factory
         * has its second page, and with a page behind it the second one would move. So the pages get the width of that place:
         * the tiles at the right end become narrower outside the screen, and the first tile of a page starts a little later.
         */
        void install(){
            WidgetModel[] stock=list.getChildren(),slots=new WidgetModel[SLOTS.length],next=Arrays.copyOf(stock,stock.length+PLACES);
            for(WidgetModel child:stock)for(int i=0;i<SLOTS.length;i++)if(SLOTS[i].equals(child.get_name()))slots[i]=child;
            for(WidgetModel slot:slots)if(slot==null)throw new IllegalStateException("tile missing");
            int gap=list.get_spacingHorizontal(),end=2*gap,row=2*gap;
            for(int i=0;i<TILES;i++){end+=slots[i].get_width();row+=slots[TILES+i].get_width();}
            int place=Math.min(list.get_width()+list.get_spacingPage(),end+gap+row-list.get_width()),page=place-list.get_spacingPage();
            int start=end+gap-place,right=page-row+slots[5].get_width()-start;
            if(gap!=list.get_spacingPage()||start<0||start>100||page>end||list.get_x()+page<SCREEN||slots[5].get_width()<right)
                throw new IllegalStateException("another layout: list "+list.get_x()+" "+list.get_width()+" "+gap+" "+list.get_spacingPage()+", pages "+end+" "+row);
            // The factory cuts a tile into its slanted shape with a tile picture of the skin. That picture is the background here.
            for(int i=0;i<TILES;i++){back[i]=shape(slots[TILES+i]);artWidth[i]=slots[TILES+i].get_width();}
            art[0]=start;
            WidgetModel inside=((ContainerModel)slots[TILES]).getChildren()[0];
            list.set_width(page);
            slots[2].set_width(slots[2].get_width()-(end-page));
            inside.set_x(inside.get_x()+start);
            slots[TILES].set_width(slots[TILES].get_width()+start);
            slots[5].set_width(right);
            for(int i=0;i<TILES;i++)width[i]=slots[TILES+i].get_width();
            shift[0]+=start;
            for(int i=0;i<PLACES;i++)next[stock.length+i]=make(i);
            list.setChildren(next);
        }
        private static Image shape(WidgetModel slot){
            ContainerModel item=(ContainerModel)slot;
            return item.is_alphaImageEnabled()?item.get_alphaImage():((ContainerModel)item.getChildren()[0]).get_alphaImage();
        }
        /** Only when the switch is on and behind two full factory pages: some units and moments have other tiles. */
        void follow(){
            boolean two=true;
            for(WidgetModel child:list.getChildren())if(!(child instanceof Tile)&&child instanceof ListItemModel)
                two&=(child.is_visible()&&child.is_availableInVariant())==Arrays.asList(SLOTS).contains(child.get_name());
            int wanted=two?(HomePageSettings.shown().length+TILES-1)/TILES:0;
            if(wanted==pages)return;
            pages=wanted;
            if(list.getViewport().x>step()*(1+pages))list.setViewportX(0);
            for(Tile tile:new ArrayList<Tile>(tiles))tile.set_visible(tile.place/TILES<pages);
            System.err.println("[HOME PAGE] "+(pages>0?"Shown, pages "+pages:two?"Switched off":"Hidden, the home screen has other tiles now"));
        }
        /** Halfway to this page or further; the first page is 0. */
        boolean reached(int page){return pages>0&&list.getViewport().x*2>step()*(page*2-1);}
        /** From one page to the next. */
        private int step(){return list.get_width()+list.get_spacingPage();}
        /** The factory call for a step back, but to the first tile. */
        void first(){
            AbstractList.disableListSelection();
            list.snap(0,1);
        }
        /** An HMI+ page is on the screen, or a part of it during a swipe. */
        boolean visible(){return pages>0&&list.getViewport().x+list.get_width()>2*step()+150;}
        /** The tile is on the page in view or next to it. */
        boolean near(Tile tile){return Math.abs(list.getViewport().x-step()*(2+tile.place/TILES))<=step();}
    }

    /** The factory handler of the home screen with one step more after its setup. */
    private static final class Handler implements ViewHandler {
        private final ViewHandler factory;
        private Page page;
        private boolean failed;
        volatile boolean visible;
        Handler(ViewHandler factory){this.factory=factory;}
        public String getName(){return factory.getName();}
        public ViewModel getView(){return factory.getView();}
        public void create(){factory.create();}
        public void setup(){
            factory.setup();
            page=null;
            try{
                WidgetModel list=find(factory.getView(),LIST);
                if(!(list instanceof WidgetList))throw new IllegalStateException("no tile list");
                HomeTileShape.use();
                Page next=new Page((WidgetList)list);
                next.install();
                page=next;
                failed=false;
                System.err.println("[HOME PAGE] Ready");
            }catch(Exception|LinkageError failure){fail(failure);}
        }
        public void init(boolean reset){factory.init(reset);}
        public void activate(){
            factory.activate();
            if(page==null)return;
            HmiMonitorPage.visible(HomePageSettings.shows(HomePageSettings.MONITOR)); // Stays on, so the monitor also shows the minute before the page was opened.
            shown=this;
            refresh();
        }
        public void deactivate(){
            if(shown==this){shown=null;HomePhotos.visible(false);}
            visible=false;
            factory.deactivate();
        }
        public void deinit(){factory.deinit();}
        public void teardown(){page=null;factory.teardown();}
        public void destroy(){factory.destroy();}
        public boolean consumeEvent(HMIEvent event){
            int id=event==null||page==null?0:event.getId();
            // The factory repeats "next page" when its second page is there. It was the last one, so nothing happened.
            if(id==NEXT_PAGE&&page.reached(1))return true;
            // The home button asks for the first page with "previous page", which is the second one from here.
            if(id==PREVIOUS_PAGE&&page.reached(2)){page.first();return true;}
            return factory.consumeEvent(event);
        }
        public boolean consumeEvent(TouchEvent event){return factory.consumeEvent(event);}
        public boolean isFastAccessible(){return factory.isFastAccessible();}
        public AnimatedPropertiesAccessor getAnimatedPropertiesAccessor(){return factory.getAnimatedPropertiesAccessor();}

        void refresh(){
            if(page==null||failed)return;
            if(HomePageSettings.checked())HomeValues.start();
            try{
                page.follow();
                visible=page.visible();
                boolean photos=false;
                if(visible)for(Tile tile:page.tiles){
                    int[] places=HomePageSettings.shown();
                    photos|=tile.place<places.length&&HomePageSettings.tileAt(places[tile.place])==HomePageSettings.PHOTOS&&page.near(tile);
                }
                HomePhotos.visible(photos);
                if(visible)for(Tile tile:new ArrayList<Tile>(page.tiles))if(page.near(tile))tile.draw();
            }catch(RuntimeException|LinkageError failure){fail(failure);}
        }
        private void fail(Throwable failure){
            failed=true;
            System.err.println("[HOME PAGE] Off: "+failure);
            StackTraceElement[] at=failure.getStackTrace();
            for(int i=0;i<at.length&&i<6;i++)System.err.println("[HOME PAGE]   "+at[i]);
            try{if(page!=null)for(Tile tile:page.tiles){tile.panel.hideAll();tile.dials.hide();}}catch(RuntimeException|LinkageError ignored){}
        }
    }

    private static WidgetModel find(WidgetModel from,String name){
        if(name.equals(from.get_name())&&from instanceof WidgetList)return from;
        if(from instanceof ContainerModel)for(WidgetModel child:((ContainerModel)from).getChildren()){
            WidgetModel found=find(child,name);
            if(found!=null)return found;
        }
        return null;
    }
}

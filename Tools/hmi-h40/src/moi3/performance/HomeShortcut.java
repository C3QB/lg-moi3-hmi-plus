package moi3.performance;

import de.vw.mib.asl.framework.internal.framework.ServiceManager;
import de.vw.mib.cio.CioActionParameters;
import de.vw.mib.cio.CioDictionary;
import de.vw.mib.cio.CioDispatcher;
import de.vw.mib.cio.CioExecutor;
import de.vw.mib.cio.CioFactory;
import de.vw.mib.cio.CioIntent;
import de.vw.mib.cio.CioVisualizationAccessor;
import de.vw.mib.cio.ContentInformationObject;
import de.vw.mib.event.dispatcher.FrameworkEventDispatcher;
import de.vw.mib.timer.Timer;

/**
 * HMI+ as an app in the factory main menu. The factory then also offers it behind the + buttons of the bar at the bottom, as it does
 * with its web apps, and keeps the chosen place by the identity of the button: a hash of the names here, so never change them.
 */
final class HomeShortcut implements CioExecutor {
    private static final String NAME="HMIPlus";
    /** Kind of button, name, and picture. */
    private static final String[][] BUTTONS={{"SEAT-WebappMainMenu","HMIPlusMainMenu","icon-menu"},{"SEAT-WebappMenuBar","HMIPlusMenuBar","icon-bar"}};
    private static final long STEP=100;
    private static final int STEPS=50,TRIES=300;
    private static int tries;
    private static boolean done;
    private static Timer opening;
    private HomeShortcut(){}

    /** Once a second on the HMI thread, until the factory services are there. */
    static void tick(){
        if(done)return;
        try{
            CioFactory factory=HomeValues.service(CioFactory.class);
            // This service comes last; without it a button cannot get its picture.
            if(factory==null||HomeValues.service(CioVisualizationAccessor.class)==null||!HomePictures.install()){
                if(++tries>=TRIES){done=true;System.err.println("[SHORTCUT] Off: the menu services did not start");}
                return;
            }
            done=true;
            HomeShortcut executor=new HomeShortcut();
            for(String[] button:BUTTONS){
                ContentInformationObject made=factory.createCio(NAME,NAME).setCioName(button[1]).setCioIntentName(NAME).register("MenuAction",button[0],executor);
                made.setCustomTextOfVisualization("HMI+");
                made.setCustomDynamicImage(HomePictures.address(button[2]));
            }
            System.err.println("[SHORTCUT] Ready");
        }catch(RuntimeException|LinkageError failure){
            done=true;
            System.err.println("[SHORTCUT] Off: "+failure);
        }
    }

    public boolean onCioIntentRegistration(ContentInformationObject button){return ALLOW_REGISTRATION;}
    /** A tap on the button: the factory opens its System settings, and HMI+ goes on from there as soon as that screen is active. */
    public void execute(ContentInformationObject button,CioActionParameters parameters){
        try{
            CioIntent settings=HomeValues.service(CioDictionary.class).getCioIntent("ShowContent","HMI_SYSTEMSETUP");
            if(settings==null)throw new IllegalStateException("no System settings");
            HomeValues.service(CioDispatcher.class).dispatch(settings);
            FrameworkEventDispatcher dispatcher=HomeValues.service(FrameworkEventDispatcher.class);
            if(opening!=null)opening.stop();
            int[] steps={0};
            Timer[] own={null};
            own[0]=opening=ServiceManager.timerManager.createTimer("HMI+ shortcut",STEP,true,()->dispatcher.invoke(()->{
                if(opening!=own[0])return;
                boolean open=false;
                try{open=ClusterSettingsNavigation.showHome()||TileSettingsPanel.showHome();}
                catch(RuntimeException|LinkageError failure){steps[0]=STEPS;System.err.println("[SHORTCUT] Not opened: "+failure);}
                if(open||++steps[0]>=STEPS){own[0].stop();opening=null;}
            }),ServiceManager.aslThreadSwitch);
            opening.start();
        }catch(RuntimeException|LinkageError failure){System.err.println("[SHORTCUT] Not opened: "+failure);}
    }
}

package moi3.performance;

import de.vw.mib.asl.api.car.ASLCarFactory;
import de.vw.mib.asl.framework.internal.framework.ServiceManager;
import de.vw.mib.timer.Timer;
import org.osgi.framework.ServiceReference;

/** The car values of the HMI+ page, ten times a second on the thread of the factory backend. It never sends anything to the car. */
final class HomeValues {
    private static final long PERIOD=100;
    /** The car services can start after the home screen: a try every second, for a minute. */
    private static final int AGAIN=10,TRIES=600;
    static volatile SportValues values=SportValues.NONE,engine=SportValues.NO_ENGINE;
    private static boolean started;
    private final CarReadings car=new CarReadings();
    private Timer timer;
    private boolean open,quiet;
    private int calls;
    private HomeValues(){}

    /** Once the home screen is there. The values then run on, for their highest value. */
    static synchronized void start(){
        if(started||ServiceManager.timerManager==null||ServiceManager.aslThreadSwitch==null)return;
        started=true;
        try{
            HomeValues own=new HomeValues();
            own.timer=ServiceManager.timerManager.createTimer("HMI+ car values",PERIOD,true,own::read,ServiceManager.aslThreadSwitch);
            own.timer.start();
        }catch(RuntimeException|LinkageError failure){System.err.println("[HOME PAGE] No car values: "+failure);}
    }
    private void read(){
        if(!open){
            if(calls++%AGAIN!=0)return;
            try{car.open();open=true;}
            catch(RuntimeException|LinkageError failure){if(calls>TRIES)fail(failure);return;}
        }
        if(!quiet)try{car.openTemperatures();}
        catch(RuntimeException|LinkageError failure){quiet=true;System.err.println("[HOME PAGE] No engine temperatures: "+failure);}
        try{
            values=SportValues.read(car,ASLCarFactory.getSportApi().getSportService().getBoostPressureUnit(),values);
            engine=SportValues.readEngine(car,engine);
            HomePage.changed();
        }catch(RuntimeException|LinkageError failure){fail(failure);}
    }
    private void fail(Throwable failure){
        timer.stop();
        try{car.close();}catch(RuntimeException|LinkageError ignored){} // Possibly the service that failed.
        values=SportValues.NONE;
        engine=SportValues.NO_ENGINE;
        System.err.println("[HOME PAGE] No car values: "+failure);
    }

    static <T> T service(Class<T> type){
        if(com.lge.mib3oi.dsi.base.ServiceManager.bundleContext==null)return null;
        ServiceReference reference=com.lge.mib3oi.dsi.base.ServiceManager.bundleContext.getServiceReference(type.getName());
        return reference==null?null:type.cast(com.lge.mib3oi.dsi.base.ServiceManager.bundleContext.getService(reference));
    }
}

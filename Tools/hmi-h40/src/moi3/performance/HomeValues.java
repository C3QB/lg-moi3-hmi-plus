package moi3.performance;

import de.vw.mib.asl.api.car.ASLCarFactory;
import de.vw.mib.asl.framework.internal.framework.ServiceManager;
import de.vw.mib.timer.Timer;
import org.osgi.framework.ServiceReference;

/** The car values of the HMI+ pages, ten times a second on the thread of the factory backend. It never sends anything to the car. */
final class HomeValues {
    private static final long PERIOD=100;
    /** The car services can start after the home screen: a try every second, for a minute. */
    private static final int AGAIN=10,TRIES=600;
    /** One for every tile of HomePageSettings; the array is replaced and never changed. */
    private static volatile SportValues[] values=none();
    private static volatile HomeValues current;
    private static boolean started;
    private final CarReadings car=new CarReadings();
    private final CarLevels levels=new CarLevels();
    private Timer timer;
    private boolean open,quiet;
    private int calls;
    private HomeValues(){}

    private static SportValues[] none(){
        SportValues[] result=new SportValues[HomePageSettings.count()];
        for(int tile=0;tile<result.length;tile++)result[tile]=SportValues.read(tile,new CarReadings(),new CarLevels(),0,null);
        result[HomePageSettings.SPORT]=SportValues.NONE;
        result[HomePageSettings.ENGINE]=SportValues.NO_ENGINE;
        return result;
    }

    /** Once the home screen is there. The values then run on, for their highest value. */
    static synchronized void start(){
        if(started||ServiceManager.timerManager==null||ServiceManager.aslThreadSwitch==null)return;
        started=true;
        try{
            HomeValues own=new HomeValues();
            own.timer=ServiceManager.timerManager.createTimer("HMI+ car values",PERIOD,true,own::read,ServiceManager.aslThreadSwitch);
            own.timer.start();
            current=own;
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
            levels.open();
            int unit=ASLCarFactory.getSportApi().getSportService().getBoostPressureUnit();
            SportValues[] next=values.clone();
            for(int place:HomePageSettings.shown()){
                int tile=HomePageSettings.tileAt(place);
                SportValues read=SportValues.read(tile,car,levels,unit,values[tile]);
                if(read!=null)next[tile]=read;
            }
            values=next;
            HomePage.changed();
        }catch(RuntimeException|LinkageError failure){fail(failure);}
    }
    private void fail(Throwable failure){
        timer.stop();
        try{car.close();}catch(RuntimeException|LinkageError ignored){} // Possibly the service that failed.
        current=null;
        values=none();
        System.err.println("[HOME PAGE] No car values: "+failure);
    }

    /** What a tile shows now, on the HMI thread. */
    static void fill(int tile,ThemeData data,ThemeReadings.State state,ShiftCue cue){
        HomeValues own=current;
        switch(tile){
            case HomePageSettings.MONITOR:
                data.begin(ThemeData.MONITOR,4);
                ThemeReadings.applyMonitor(data,HmiMonitorPage.latestSnapshot(),TileTheme.WORDS);
                break;
            case HomePageSettings.G_METER:acceleration(data,state,own==null?Double.NaN:own.car.lateral(),own==null?Double.NaN:own.car.longitudinal());break;
            case HomePageSettings.VOLTAGE:voltage(data.cell(0),data,own==null?Double.NaN:own.car.voltage());break;
            case HomePageSettings.TYRES:tyres(data,own==null?null:own.levels);break;
            case HomePageSettings.SHIFT:shift(data,own==null?null:own.car,cue);break;
            default:values[tile].fill(data);
        }
    }
    private static void acceleration(ThemeData data,ThemeReadings.State state,double lateral,double longitudinal){
        data.begin(ThemeData.GMETER,1);
        double total=Math.hypot(lateral,longitudinal);
        if(Double.isNaN(total))return;
        ThemeData.Cell cell=data.cell(0);
        cell.value=total;
        cell.text=ThemeData.fixed(total,2,".");
        cell.unit="g";
        data.lateral=lateral;
        data.longitudinal=longitudinal;
        data.lateralText=ThemeData.fixed(lateral,2,".");
        data.longitudinalText=ThemeData.fixed(longitudinal,2,".");
        long now=System.nanoTime()/1000000;
        if(-lateral>=state.peakLeft||now-state.peakLeftAt>2000){state.peakLeft=Math.max(0,-lateral);state.peakLeftAt=now;}
        if(lateral>=state.peakRight||now-state.peakRightAt>2000){state.peakRight=Math.max(0,lateral);state.peakRightAt=now;}
        data.peakLeft=state.peakLeft;
        data.peakRight=state.peakRight;
    }
    /** The bar ends at 8000 rpm; the colours start at the engine speeds of the settings page. */
    private static void shift(ThemeData data,CarReadings car,ShiftCue cue){
        data.begin(ThemeData.SHIFT,1);
        double rpm=car==null?Double.NaN:car.engineSpeed(),speed=car==null?Double.NaN:car.speed();
        ThemeData.Cell cell=data.cell(0);
        cell.value=rpm;
        cell.text=ThemeData.fixed(rpm,0,".");
        cell.unit="rpm";
        cell.max=VehicleReadings.RPM_MAX;
        data.speedText=ThemeData.fixed(speed,0,".");
        data.speedUnit=car!=null&&car.milesPerHour()?"mph":"km/h";
        int red=ShiftRpmSettings.calibration().redRpm;
        data.redline=red>0&&red<VehicleReadings.RPM_MAX?(double)red/VehicleReadings.RPM_MAX:2; // Past the end: no red part
        data.stage=cue.update(rpm,System.nanoTime()).ordinal();
        if(data.stage==2)data.cue=TileText.text("theme.shift");
    }
    private static void voltage(ThemeData.Cell cell,ThemeData data,double volts){
        data.begin(ThemeData.SCALAR,1);
        cell.value=volts;
        cell.text=ThemeData.fixed(volts,1,".");
        cell.unit="V";
        cell.min=10;cell.max=15;
        cell.minText="10";cell.maxText="15";
        cell.figure=72f; // Leaves room for the name above it.
        cell.tag=TileText.text("tile.page.batteryVoltage");
    }
    private static final String[] WHEELS={"tile.position.frontLeft","tile.position.frontRight","tile.position.rearLeft","tile.position.rearRight"};
    private static void tyres(ThemeData data,CarLevels levels){
        data.begin(ThemeData.TYRES,4);
        for(int i=0;i<4;i++){
            ThemeData.Cell cell=data.cell(i);
            cell.label=ThemeKit.up(TileTheme.WORDS,WHEELS[i]);
            String measured=levels==null?"--":levels.tyre(i,false),target=levels==null?"--":levels.tyre(i,true);
            double wanted=ThemeReadings.number(target);
            cell.text=measured;
            cell.value=ThemeReadings.number(measured);
            cell.max=wanted>0?wanted*1.4:cell.present()?cell.value*1.4:1;
            if(cell.present()){
                cell.unit=levels.tyreUnit();
                if(wanted>0){cell.mark=wanted;cell.note="/ "+target;}
            }
            ThemeKit.normal(cell);
        }
    }

    static <T> T service(Class<T> type){
        if(com.lge.mib3oi.dsi.base.ServiceManager.bundleContext==null)return null;
        ServiceReference reference=com.lge.mib3oi.dsi.base.ServiceManager.bundleContext.getServiceReference(type.getName());
        return reference==null?null:type.cast(com.lge.mib3oi.dsi.base.ServiceManager.bundleContext.getService(reference));
    }
}

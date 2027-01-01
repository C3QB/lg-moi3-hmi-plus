package moi3.performance;

import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.car.offroad.CarOffroadAPI;
import de.vw.mib.asl.clientapi.car.offroad.CoolantTemperature;
import de.vw.mib.asl.clientapi.car.offroad.OilTemperature;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxy;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxyFactory;
import de.vw.mib.asl.framework.api.dsiproxy.DSIServiceStateListener;
import org.dsi.ifc.base.DSIListener;
import org.dsi.ifc.carvehiclestates.DSICarVehicleStates;
import org.dsi.ifc.carvehiclestates.DSICarVehicleStatesListener;
import org.dsi.ifc.carvehiclestates.DynamicVehicleInfoHighFrequent;
import org.dsi.ifc.carvehiclestates.DynamicVehicleInfoHighFrequentViewOptions;
import org.dsi.ifc.carvehiclestates.DynamicVehicleInfoMidFrequent;
import org.dsi.ifc.carvehiclestates.DynamicVehicleInfoMidFrequentViewOptions;
import org.dsi.ifc.carvehiclestates.OilLevelData;
import org.dsi.ifc.carvehiclestates.SemiStaticVehicleData;
import org.dsi.ifc.global.CarBCSpeed;
import org.dsi.ifc.global.CarConstants;
import org.dsi.ifc.global.CarViewOption;

/**
 * The engine and acceleration values that the factory Sport screens use, read at their source. The factory Sport service only
 * starts on a car with those screens. This class only listens.
 */
final class CarReadings implements DSICarVehicleStatesListener,DSIServiceStateListener {
    private static final int[] ATTRIBUTES={DSICarVehicleStates.ATTR_DYNAMICVEHICLEINFOHIGHFREQUENTVIEWOPTIONS,
        DSICarVehicleStates.ATTR_DYNAMICVEHICLEINFOHIGHFREQUENT,DSICarVehicleStates.ATTR_DYNAMICVEHICLEINFOMIDFREQUENTVIEWOPTIONS,
        DSICarVehicleStates.ATTR_DYNAMICVEHICLEINFOMIDFREQUENT,DSICarVehicleStates.ATTR_SEMISTATICVEHICLEDATA,DSICarVehicleStates.ATTR_OILLEVELDATA};
    private static final double GRAVITY=9.81,POWER=9549;
    private DSIProxy proxy;
    private DSICarVehicleStates states;
    private DynamicVehicleInfoHighFrequentViewOptions options;
    private DynamicVehicleInfoHighFrequent now;
    private SemiStaticVehicleData limits;
    private double voltage=Double.NaN;
    private int oilLevel=-1;
    private boolean sawPressure,sawRelative,sawPower,sawTorque,sawAcceleration,sawSteering;
    private boolean reverse;
    private long receivedAt;
    private String loggedOptions;
    private boolean logged;

    private CarOffroadAPI temperatures;
    private DynamicVehicleInfoMidFrequentViewOptions middle;
    private double gearboxOil=Double.NaN,engineOil=Double.NaN,coolant=Double.NaN;
    private boolean fahrenheit;
    /** The temperatures of the factory off-road screens. A car without them says that they do not exist, or says nothing. */
    private final CarOffroadAPI.Listener offroad=new CarOffroadAPI.Listener.Adapter(){
        @Override public void updateCoolantTemperature(boolean valid,CoolantTemperature t){
            store(true,valid&&t!=null&&t.getExistent()&&t.getValid()?t.getValue():Double.NaN,t!=null&&t.getUnit()==1);
        }
        @Override public void updateOilTemperature(boolean valid,OilTemperature t){
            store(false,valid&&t!=null&&t.getExistent()&&t.getValid()?t.getValue():Double.NaN,t!=null&&t.getUnit()==1);
        }
    };

    private synchronized void store(boolean water,double value,boolean inFahrenheit){
        if(inFahrenheit)value=(value-32)/1.8;
        boolean first=Double.isNaN(water?coolant:engineOil);
        if(!Double.isNaN(value))fahrenheit=inFahrenheit;
        if(water)coolant=value;else engineOil=value;
        if(first&&!Double.isNaN(value))System.err.println("[HOME PAGE] "+(water?"Coolant ":"Engine oil ")+Math.round(value)+" C");
    }

    /** The client services can start later than the home screen, so the backend asks until they are there. */
    void openTemperatures(){
        if(temperatures!=null||proxy==null)return;
        ASLClientAPIRegistry registry=HomeValues.service(ASLClientAPIRegistry.class);
        if(registry==null)return;
        CarOffroadAPI api=registry.getAPI(CarOffroadAPI.class,0);
        if(api==null)return;
        temperatures=api;
        api.attributes().subscribe(offroad,CarOffroadAPI.Attributes.CoolantTemperature);
        api.attributes().subscribe(offroad,CarOffroadAPI.Attributes.OilTemperature);
    }

    void open(){
        proxy=DSIProxyFactory.getDSIProxyAPI().getDSIProxy();
        states=(DSICarVehicleStates)proxy.getService(null,DSICarVehicleStates.class);
        proxy.addServiceStateListener(DSICarVehicleStates.class,this);
    }
    void close(){
        if(temperatures!=null){
            temperatures.attributes().unsubscribe(offroad,CarOffroadAPI.Attributes.CoolantTemperature);
            temperatures.attributes().unsubscribe(offroad,CarOffroadAPI.Attributes.OilTemperature);
            temperatures=null;
        }
        if(proxy==null)return;
        proxy.removeServiceStateListener(DSICarVehicleStates.class,this);
        states.clearNotification(this);
        proxy=null;
        synchronized(this){now=null;}
    }
    /** The proxy drops a registration for a service that has not started, so wait for it. */
    public void registered(String name,int instance){
        System.err.println("[HOME PAGE] Vehicle data service started");
        states.setNotification(ATTRIBUTES,this);
    }
    public synchronized void unregistered(String name,int instance){now=null;}
    public void asyncException(int code,String message,int request){System.err.println("[HOME PAGE] Vehicle data error "+code+" "+message);}

    public synchronized void updateDynamicVehicleInfoHighFrequentViewOptions(DynamicVehicleInfoHighFrequentViewOptions value,int valid){
        options=valid==DSIListener.ATTRVALIDFLAG_VALID?value:null;
        String text=value==null?"none":"boost="+state(value.absChargingAirPressure)+" relativeBoost="+state(value.relChargingAirPressure)+" power="+state(value.currentOutputPower)
            +" torque="+state(value.currentTorque)+" rpm="+state(value.engineSpeed)+" lateral="+state(value.lateralAcceleration)+" longitudinal="+state(value.longitudinalAcceleration)
            +" pedal="+state(value.acceleratorPosition)+" brake="+state(value.brakePressure);
        text+=" valid="+valid;
        if(!text.equals(loggedOptions)){loggedOptions=text;System.err.println("[HOME PAGE] Car offers (state/reason, 0=not there) "+text);}
    }
    public synchronized void updateDynamicVehicleInfoMidFrequentViewOptions(DynamicVehicleInfoMidFrequentViewOptions value,int valid){
        middle=valid==DSIListener.ATTRVALIDFLAG_VALID?value:null;
    }
    public synchronized void updateDynamicVehicleInfoMidFrequent(DynamicVehicleInfoMidFrequent value,int valid){
        int oil=valid==DSIListener.ATTRVALIDFLAG_VALID&&value!=null?value.gearboxOilTemperature:0;
        // Zero can also mean that the car does not have this sensor.
        double next=oil!=0&&oil>-50&&oil<200||oil==0&&middle!=null&&there(middle.gearboxOilTemperature)?oil:Double.NaN;
        if(Double.isNaN(gearboxOil)&&!Double.isNaN(next))System.err.println("[HOME PAGE] Gearbox oil "+oil+" C");
        gearboxOil=next;
        reverse=valid==DSIListener.ATTRVALIDFLAG_VALID&&value!=null&&value.automaticGearShiftTransMode==DSICarVehicleStates.GEARTRANSMISSIONMODE_POSITION_R;
        voltage=valid==DSIListener.ATTRVALIDFLAG_VALID&&value!=null&&value.batteryVoltage>4&&value.batteryVoltage<20?value.batteryVoltage:Double.NaN;
    }
    /** The factory shows the oil level in eight steps, on cars that measure it. */
    public synchronized void updateOilLevelData(OilLevelData value,int valid){
        oilLevel=valid==DSIListener.ATTRVALIDFLAG_VALID&&value!=null&&value.oilsystem&&value.bargraph&&value.level>=0&&value.level<=8?value.level:-1;
    }
    public synchronized void updateSemiStaticVehicleData(SemiStaticVehicleData value,int valid){
        limits=valid==DSIListener.ATTRVALIDFLAG_VALID?value:null;
        System.err.println("[HOME PAGE] Limits "+(value==null?"none":value.maxChargingAirPressure+" bar "+value.maxOutputPower+" kW "+value.maxTorque+" Nm")+" valid="+valid);
    }
    public synchronized void updateDynamicVehicleInfoHighFrequent(DynamicVehicleInfoHighFrequent value,int valid){
        now=valid==DSIListener.ATTRVALIDFLAG_VALID?value:null;
        if(value==null)return;
        receivedAt=System.nanoTime()/1000000;
        if(now!=null){
            sawSteering|=value.wheelAngle!=0;
            sawPressure|=value.absChargingAirPressure>0.3f;
            sawRelative|=value.relChargingAirPressure>0;
            sawPower|=value.currentOutputPower>0;
            sawTorque|=value.currentTorque>0;
            sawAcceleration|=value.lateralAcceleration!=0||value.longitudinalAcceleration!=0;
        }
        if(!logged){
            logged=true;
            System.err.println("[HOME PAGE] Values boost="+value.absChargingAirPressure+" relativeBoost="+value.relChargingAirPressure+" power="+value.currentOutputPower
                +" torque="+value.currentTorque+" rpm="+value.engineSpeed+" lateral="+value.lateralAcceleration+" longitudinal="+value.longitudinalAcceleration+" valid="+valid);
        }
    }
    private static String state(CarViewOption option){return option==null?"-":option.state+"/"+option.reason;}
    private static boolean there(CarViewOption option){return option!=null&&option.state!=0;}

    /** Not a number: this car does not have the value. A value counts as present when the car announces it or once it moved. */
    synchronized double boost(){return now!=null&&hasBoost()&&now.absChargingAirPressure>0.3f&&now.absChargingAirPressure<6.3f?now.absChargingAirPressure:Double.NaN;}
    synchronized boolean hasBoost(){return sawPressure||options!=null&&there(options.absChargingAirPressure);}
    synchronized double relativeBoost(){return now!=null&&hasRelativeBoost()&&now.relChargingAirPressure>=0?now.relChargingAirPressure:Double.NaN;}
    synchronized boolean hasRelativeBoost(){return sawRelative||options!=null&&there(options.relChargingAirPressure);}
    /** kW, from torque and engine speed on a car that sends no power. */
    synchronized double power(){
        if(now==null)return Double.NaN;
        if(sawPower)return Math.max(0,now.currentOutputPower);
        if(sawTorque&&now.engineSpeed>0)return Math.max(0,now.currentTorque*(double)now.engineSpeed/POWER);
        return options!=null&&there(options.currentOutputPower)?Math.max(0,now.currentOutputPower):Double.NaN;
    }
    synchronized boolean hasPower(){return sawPower||sawTorque||options!=null&&(there(options.currentOutputPower)||there(options.currentTorque));}
    /** The factory takes the lateral value as g and the longitudinal one as m/s2. */
    synchronized double g(){return now!=null&&hasG()?Math.hypot(now.lateralAcceleration,now.longitudinalAcceleration/GRAVITY):Double.NaN;}
    /** Both in g; right and forward are positive. The car sends left as positive. */
    synchronized double lateral(){return now!=null&&hasG()?0-now.lateralAcceleration:Double.NaN;}
    synchronized double longitudinal(){return now!=null&&hasG()?now.longitudinalAcceleration/GRAVITY:Double.NaN;}
    synchronized boolean hasG(){return sawAcceleration||options!=null&&there(options.lateralAcceleration)&&there(options.longitudinalAcceleration);}
    synchronized double engineSpeed(){return now!=null&&now.engineSpeed>=0&&now.engineSpeed<10000?now.engineSpeed:Double.NaN;}
    synchronized double torque(){return now!=null&&(sawTorque||options!=null&&there(options.currentTorque))?now.currentTorque:Double.NaN;}
    private static boolean known(CarBCSpeed speed){return speed!=null&&speed.speedValueState==CarConstants.BCVALUESTATE_VALID&&speed.speedValue>=0&&speed.speedValue<400;}
    /** The real speed, or the one of the cockpit on a car that sends only that. */
    private CarBCSpeed speedSource(){return now==null?null:known(now.realVehicleSpeed)?now.realVehicleSpeed:known(now.vehicleSpeed)?now.vehicleSpeed:null;}
    synchronized double speed(){CarBCSpeed speed=speedSource();return speed==null?Double.NaN:speed.speedValue;}
    synchronized boolean milesPerHour(){CarBCSpeed speed=speedSource();return speed!=null&&speed.speedUnit==CarConstants.SPEEDUNIT_MPH;}
    synchronized double kilometresPerHour(){return milesPerHour()?speed()*1.609344:speed();}
    /** When the car sent the values, in milliseconds. */
    synchronized long receivedAt(){return receivedAt;}
    /** Only known for an automatic gearbox. */
    synchronized boolean reverse(){return reverse;}
    /** Degrees of the steering wheel; right is positive. The car sends left as positive. */
    synchronized double steering(){return now!=null&&(sawSteering||options!=null&&there(options.wheelAngle))&&Math.abs(now.wheelAngle)<=900?0-now.wheelAngle:Double.NaN;}
    /** Degrees per second, as the car sends it. */
    synchronized double yaw(){return now!=null&&options!=null&&there(options.yawRate)&&Math.abs(now.yawRate)<=200?now.yawRate:Double.NaN;}
    synchronized double accelerator(){return now!=null&&options!=null&&there(options.acceleratorPosition)&&now.acceleratorPosition>=0&&now.acceleratorPosition<=100?now.acceleratorPosition:Double.NaN;}
    synchronized double brake(){return now!=null&&options!=null&&there(options.brakePressure)&&now.brakePressure>=0&&now.brakePressure<400?now.brakePressure:Double.NaN;}
    synchronized double voltage(){return voltage;}
    /** Steps of eight, or not a number. */
    synchronized double oilLevel(){return oilLevel<0?Double.NaN:oilLevel;}
    synchronized double gearboxOil(){return gearboxOil;}
    synchronized boolean hasGearboxOil(){return !Double.isNaN(gearboxOil);}
    synchronized double engineOil(){return engineOil;}
    synchronized boolean hasEngineOil(){return !Double.isNaN(engineOil);}
    synchronized double coolant(){return coolant;}
    synchronized boolean fahrenheit(){return fahrenheit;}
    synchronized double maxBoost(){return limits!=null&&limits.maxChargingAirPressure>0?limits.maxChargingAirPressure:3;}
    synchronized double maxTorque(){return limits!=null&&limits.maxTorque>0?limits.maxTorque:250;}
    synchronized double maxPower(){return limits!=null&&limits.maxOutputPower>0?limits.maxOutputPower:100;}
}

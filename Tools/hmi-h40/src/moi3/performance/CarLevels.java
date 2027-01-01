package moi3.performance;

import de.vw.mib.asl.framework.api.dsiproxy.DSIProxyFactory;
import de.vw.mib.asl.framework.api.dsiproxy.DSIServiceStateListener;
import org.dsi.ifc.base.DSIBase;
import org.dsi.ifc.base.DSIListener;
import org.dsi.ifc.carcomfort.DSICarComfort;
import org.dsi.ifc.carcomfort.DSICarComfortListener;
import org.dsi.ifc.carcomfort.RDKTireDisplayData;
import org.dsi.ifc.carcomfort.RDKWheelPressures;
import org.dsi.ifc.carhybrid.BatteryControlChargeState;
import org.dsi.ifc.carhybrid.DSICarHybrid;
import org.dsi.ifc.carhybrid.DSICarHybridListener;
import org.dsi.ifc.carkombi.BCTankLevel;
import org.dsi.ifc.carkombi.DSICarKombi;
import org.dsi.ifc.carkombi.DSICarKombiListener;
import org.dsi.ifc.global.CarBCConsumption;
import org.dsi.ifc.global.CarBCCurrentRange;
import org.dsi.ifc.global.CarConstants;

/**
 * The slow values: fuel, range, consumption, tyre pressure and the drive battery of a hybrid. A service is asked once a tile
 * needs it. This class only listens. On a hybrid the first engine of the trip computer burns fuel and the second one is electric.
 */
final class CarLevels implements DSICarKombiListener,DSICarHybridListener,DSICarComfortListener {
    static final int NOW=0,SHORT=1,LONG=2;
    private static final int UNKNOWN=-1;
    private static final String[] UNITS=new String[26];
    static{
        UNITS[CarConstants.CONSUMPTIONUNIT_LP100KM]="l/100km";UNITS[CarConstants.CONSUMPTIONUNIT_KMPL]="km/l";UNITS[CarConstants.CONSUMPTIONUNIT_LPH]="l/h";
        UNITS[CarConstants.CONSUMPTIONUNIT_MPG_UK]=UNITS[CarConstants.CONSUMPTIONUNIT_MPG_US]="mpg";UNITS[CarConstants.CONSUMPTIONUNIT_GPH]="gal/h";
        UNITS[CarConstants.CONSUMPTIONUNIT_KGP100KM]="kg/100km";UNITS[CarConstants.CONSUMPTIONUNIT_KMPKG]="km/kg";UNITS[CarConstants.CONSUMPTIONUNIT_KGPH]="kg/h";
        UNITS[CarConstants.CONSUMPTIONUNIT_M3P100KM]="m\u00b3/100km";UNITS[CarConstants.CONSUMPTIONUNIT_KMPM3]="km/m\u00b3";UNITS[CarConstants.CONSUMPTIONUNIT_M3PH]="m\u00b3/h";
        UNITS[CarConstants.CONSUMPTIONUNIT_KWHP100KM]="kWh/100km";UNITS[CarConstants.CONSUMPTIONUNIT_KMPKWH]="km/kWh";UNITS[CarConstants.CONSUMPTIONUNIT_MPKWH]="mi/kWh";
        UNITS[CarConstants.CONSUMPTIONUNIT_KWHPH]="kW";
    }
    /** A number with the unit that the car sends with it. */
    static final class Value {
        static final Value NONE=new Value(Double.NaN,"");
        final double number;final String unit;
        Value(double number,String unit){this.number=number;this.unit=unit;}
    }

    private final Source kombi=new Source(DSICarKombi.class,DSICarKombi.ATTR_BCCURRENTCONSUMPTION1,DSICarKombi.ATTR_BCCURRENTCONSUMPTION2,
        DSICarKombi.ATTR_BCCURRENTRANGE1,DSICarKombi.ATTR_BCCURRENTRANGE2,DSICarKombi.ATTR_BCSHORTTERMAVERAGECONSUMPTION1,DSICarKombi.ATTR_BCSHORTTERMAVERAGECONSUMPTION2,
        DSICarKombi.ATTR_BCLONGTERMAVERAGECONSUMPTION1,DSICarKombi.ATTR_BCLONGTERMAVERAGECONSUMPTION2,DSICarKombi.ATTR_BCTANKLEVEL1);
    private final Source hybrid=new Source(DSICarHybrid.class,DSICarHybrid.ATTR_HYBRIDCHARGE,DSICarHybrid.ATTR_BATTERYCONTROLCHARGESTATE);
    private final Source comfort=new Source(DSICarComfort.class,DSICarComfort.ATTR_RDKTIREDISPLAY);
    private final Value[] fuel={Value.NONE,Value.NONE,Value.NONE},electric={Value.NONE,Value.NONE,Value.NONE};
    private Value fuelRange=Value.NONE,electricRange=Value.NONE;
    private int tank=UNKNOWN,hybridCharge=UNKNOWN,chargeLevel=UNKNOWN,chargeCurrent=UNKNOWN;
    private RDKWheelPressures pressures,wanted;

    /** Registers this listener when the service is there; the proxy drops a registration that comes too early. */
    private final class Source implements DSIServiceStateListener {
        private final Class<?> type;private final int[] attributes;
        private DSIBase service;
        private boolean tried;
        Source(Class<?> type,int... attributes){this.type=type;this.attributes=attributes;}
        void open(){
            if(tried)return;
            tried=true;
            try{
                service=DSIProxyFactory.getDSIProxyAPI().getDSIProxy().getService(null,type);
                DSIProxyFactory.getDSIProxyAPI().getDSIProxy().addServiceStateListener(type,this);
            }catch(RuntimeException|LinkageError failure){System.err.println("[HOME PAGE] No "+type.getSimpleName()+": "+failure);}
        }
        public void registered(String name,int instance){
            System.err.println("[HOME PAGE] "+type.getSimpleName()+" started");
            service.setNotification(attributes,CarLevels.this);
        }
        public void unregistered(String name,int instance){forget(this);}
    }
    private synchronized void forget(Source source){
        if(source==kombi){
            for(int i=0;i<fuel.length;i++)fuel[i]=electric[i]=Value.NONE;
            fuelRange=electricRange=Value.NONE;
            tank=UNKNOWN;
        }else if(source==hybrid)hybridCharge=chargeLevel=chargeCurrent=UNKNOWN;
        else pressures=wanted=null;
    }

    /** For the tiles that are on a page now. */
    void open(){
        for(int place:HomePageSettings.shown()){
            int tile=HomePageSettings.tileAt(place);
            if(tile==HomePageSettings.FUEL||tile==HomePageSettings.CONSUMPTION||tile==HomePageSettings.BATTERY||tile==HomePageSettings.ELECTRIC)kombi.open();
            if(tile==HomePageSettings.BATTERY)hybrid.open();
            if(tile==HomePageSettings.TYRES)comfort.open();
        }
    }
    public void asyncException(int code,String message,int request){System.err.println("[HOME PAGE] Vehicle data error "+code+" "+message);}

    private static boolean valid(int flag,int state){return flag==DSIListener.ATTRVALIDFLAG_VALID&&state==CarConstants.BCVALUESTATE_VALID;}
    private static Value consumption(CarBCConsumption value,int flag){
        String unit=value==null||value.consumptionUnit<0||value.consumptionUnit>=UNITS.length?null:UNITS[value.consumptionUnit];
        return unit!=null&&valid(flag,value.state)&&Math.abs(value.consumptionValue)<1000?new Value(value.consumptionValue,unit):Value.NONE;
    }
    private static Value range(CarBCCurrentRange value,int flag){
        String unit=value==null?"":value.currentRangeUnit==CarConstants.DISTANCEUNIT_KM?"km":value.currentRangeUnit==CarConstants.DISTANCEUNIT_MI?"mi":"";
        return !unit.isEmpty()&&valid(flag,value.state)&&value.currentRangeValue>=0&&value.currentRangeValue<0xffff?new Value(value.currentRangeValue,unit):Value.NONE;
    }
    private static int percent(int value,boolean valid){return valid&&value>=0&&value<=100?value:UNKNOWN;}

    public synchronized void updateBCCurrentConsumption1(CarBCConsumption value,int valid){fuel[NOW]=consumption(value,valid);}
    public synchronized void updateBCShortTermAverageConsumption1(CarBCConsumption value,int valid){fuel[SHORT]=consumption(value,valid);}
    public synchronized void updateBCLongTermAverageConsumption1(CarBCConsumption value,int valid){fuel[LONG]=consumption(value,valid);}
    public synchronized void updateBCCurrentConsumption2(CarBCConsumption value,int valid){electric[NOW]=consumption(value,valid);}
    public synchronized void updateBCShortTermAverageConsumption2(CarBCConsumption value,int valid){electric[SHORT]=consumption(value,valid);}
    public synchronized void updateBCLongTermAverageConsumption2(CarBCConsumption value,int valid){electric[LONG]=consumption(value,valid);}
    public synchronized void updateBCCurrentRange1(CarBCCurrentRange value,int valid){fuelRange=range(value,valid);}
    public synchronized void updateBCCurrentRange2(CarBCCurrentRange value,int valid){electricRange=range(value,valid);}
    public synchronized void updateBCTankLevel1(BCTankLevel value,int valid){tank=value==null?UNKNOWN:percent(value.tankLevelValue,valid(valid,value.state));}
    public synchronized void updateHybridCharge(int value,int valid){hybridCharge=percent(value,valid==DSIListener.ATTRVALIDFLAG_VALID);}
    public synchronized void updateBatteryControlChargeState(BatteryControlChargeState value,int valid){
        boolean known=valid==DSIListener.ATTRVALIDFLAG_VALID&&value!=null&&value.chargeState!=DSICarHybrid.BATTERYCONTROLCHARGESTATE_INIT;
        chargeLevel=known?percent(value.currentChargeLevel,true):UNKNOWN;
        // Up to 240 these are amperes; higher numbers have another meaning.
        chargeCurrent=known&&value.current>=0&&value.current<=240?value.current:UNKNOWN;
    }
    public synchronized void updateRDKTireDisplay(RDKTireDisplayData value,int valid){
        boolean known=valid==DSIListener.ATTRVALIDFLAG_VALID&&value!=null;
        pressures=known?value.wheelPressures:null;
        wanted=known?value.requiredWheelPressures:null;
    }

    private static double number(int value){return value==UNKNOWN?Double.NaN:value;}
    synchronized Value consumption(boolean electricMotor,int term){return (electricMotor?electric:fuel)[term];}
    synchronized Value range(boolean electricMotor){return electricMotor?electricRange:fuelRange;}
    synchronized double tank(){return number(tank);}
    /** Two sources with the same meaning; one of them stays 0 on a car that only fills the other. */
    synchronized double charge(){return number(Math.max(hybridCharge,chargeLevel));}
    synchronized double chargeCurrent(){return number(chargeCurrent);}
    /** Front left, front right, rear left, rear right, as the factory shows it: bar with one decimal, or whole psi and kPa. */
    synchronized String tyre(int wheel,boolean target){
        RDKWheelPressures from=target?wanted:pressures;
        if(from==null)return "--";
        int raw=wheel==0?from.frontLeft:wheel==1?from.frontRight:wheel==2?from.rearLeft:from.rearRight;
        return raw<=0?"--":TyrePressure.reading(Integer.toString(raw),"enum:"+from.pressureUnit);
    }
    synchronized String tyreUnit(){return pressures==null?"":TyrePressure.unit("enum:"+pressures.pressureUnit);}
}

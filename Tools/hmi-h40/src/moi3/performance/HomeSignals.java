package moi3.performance;

/** What the signal scope of the home screen can show: the values that the other tiles read. */
final class HomeSignals {
    static final int ENGINE_SPEED=0,BOOST=1;
    /** In the settings file, in the order of read(). */
    static final String[] IDS={"engine-speed","boost-pressure","relative-boost","power","torque","speed","accelerator","brake-pressure","g-meter",
        "lateral-acceleration","longitudinal-acceleration","steering-angle","yaw-rate","battery-voltage","coolant","oil","gearbox-oil","altitude"};
    static final String[] LABELS={"tile.page.engineSpeed","tile.page.boost","tile.page.relativeBoost","tile.page.power","tile.page.torque","tile.page.clusterSpeed",
        "tile.page.accelerator","tile.page.brakePressure","tile.page.gMeter","tile.page.lateralAcceleration","tile.page.longitudinalAcceleration","tile.page.steering",
        "tile.page.yaw","tile.page.batteryVoltage","tile.temperature.coolant","tile.temperature.oil","tile.temperature.gearbox","tile.page.altitude"};
    private static final int ALTITUDE=17;
    private HomeSignals(){}

    static boolean position(int signal){return signal==ALTITUDE;}

    /** Null when the car does not send it now. */
    static SignalScopeReadings.Reading read(int signal,CarReadings car,int pressureUnit){
        int unit=pressureUnit<0||pressureUnit>=SportValues.UNITS.length?0:pressureUnit;
        switch(signal){
            case ENGINE_SPEED:return reading(signal,car.engineSpeed(),0,"rpm");
            case BOOST:return reading(signal,car.boost()*SportValues.SCALE[unit],SportValues.DECIMALS[unit],SportValues.UNITS[unit]);
            case 2:return reading(signal,car.relativeBoost(),0,"%");
            case 3:return reading(signal,car.power(),0,"kW");
            case 4:return reading(signal,car.torque(),0,"Nm");
            case 5:return reading(signal,car.speed(),0,car.milesPerHour()?"mph":"km/h");
            case 6:return reading(signal,car.accelerator(),0,"%");
            case 7:return reading(signal,car.brake(),0,"bar");
            case 8:return reading(signal,car.g(),2,"g");
            case 9:return reading(signal,car.lateral(),2,"g");
            case 10:return reading(signal,car.longitudinal(),2,"g");
            case 11:return reading(signal,car.steering(),0,"\u00b0");
            case 12:return reading(signal,car.yaw(),1,"\u00b0/s");
            case 13:return reading(signal,car.voltage(),1,"V");
            case 14:return temperature(signal,car.coolant(),car.fahrenheit());
            case 15:return temperature(signal,car.engineOil(),car.fahrenheit());
            case 16:return temperature(signal,car.gearboxOil(),car.fahrenheit());
            case ALTITUDE:return reading(signal,HomePosition.altitude(),0,HomePosition.altitudeUnit());
            default:return null;
        }
    }
    private static SignalScopeReadings.Reading temperature(int signal,double celsius,boolean fahrenheit){
        return reading(signal,fahrenheit?celsius*1.8+32:celsius,0,fahrenheit?"\u00b0F":"\u00b0C");
    }
    private static SignalScopeReadings.Reading reading(int signal,double value,int decimals,String unit){
        return SignalScopeReadings.Reading.parse(IDS[signal],ThemeData.fixed(value,decimals,"."),unit);
    }
}

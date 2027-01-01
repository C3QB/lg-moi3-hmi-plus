package moi3.performance;

import de.vw.mib.asl.ASLTimeAndDateServiceTarget;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.navigation.baseservice.CarPosition;
import de.vw.mib.asl.clientapi.navigation.baseservice.NavigationBaseServiceAPI;
import de.vw.mib.asl.clientapi.navigation.baseservice.PhysicalValue;

/** Heading and altitude of the factory navigation, and the time of the factory clock. This class only listens. */
final class HomePosition {
    private static NavigationBaseServiceAPI api;
    private static ASLTimeAndDateServiceTarget clock;
    private static boolean failed;
    private static volatile double heading=Double.NaN,altitude=Double.NaN;
    private static volatile String unit="m";
    private static final NavigationBaseServiceAPI.Listener listener=new NavigationBaseServiceAPI.Listener.Adapter(){
        @Override public void updateCarPosition(boolean valid,CarPosition value){
            double next=valid&&value!=null&&value.isHeadingSet()&&value.isValiditySet()&&value.getValidity()==NavigationBaseServiceAPI.Enumerations.LocationValidation.VALID?
                value.getHeading():Double.NaN;
            heading=next>=0&&next<=360?next%360:Double.NaN;
        }
        @Override public void updateAltitude(boolean valid,PhysicalValue value){
            double next=!valid||value==null?Double.NaN:value.isValueDoubleSet()?value.getValueDouble():value.isValueSet()?value.getValue():Double.NaN;
            String its=value!=null&&value.isUnitSet()?value.getUnit():"";
            boolean known="m".equals(its)||"ft".equals(its);
            if(known)unit=its;
            altitude=known&&next>-1500&&next<30000?next:Double.NaN;
        }
    };
    private HomePosition(){}

    /** The client services can start later than the home screen, so the caller asks again until they are there. */
    static synchronized void open(){
        if(api!=null||failed)return;
        try{
            ASLClientAPIRegistry registry=HomeValues.service(ASLClientAPIRegistry.class);
            NavigationBaseServiceAPI next=registry==null?null:registry.getAPI(NavigationBaseServiceAPI.class,0);
            if(next==null)return;
            api=next;
            next.attributes().subscribe(listener,NavigationBaseServiceAPI.Attributes.CarPosition);
            next.attributes().subscribe(listener,NavigationBaseServiceAPI.Attributes.Altitude);
            listener.updateCarPosition(next.attributes().isCarPositionValid(),next.attributes().getCarPosition());
            listener.updateAltitude(next.attributes().isAltitudeValid(),next.attributes().getAltitude());
            System.err.println("[HOME PAGE] Navigation position ready");
        }catch(RuntimeException|LinkageError failure){failed=true;System.err.println("[HOME PAGE] No navigation position: "+failure);}
    }
    /** Degrees from north, clockwise. Not a number without a valid position. */
    static double heading(){return heading;}
    static double altitude(){return altitude;}
    static String altitudeUnit(){return unit;}

    /** The second of the day on the clock of the car, or -1. */
    static synchronized int second(){
        try{
            if(clock==null)clock=HomeValues.service(ASLTimeAndDateServiceTarget.class);
            int[] time=clock==null?null:clock.getCurrentDateAndTimeAsIntArray();
            if(time==null||time.length<6||time[0]<2000||time[3]<0||time[3]>23||time[4]<0||time[4]>59||time[5]<0||time[5]>59)return -1;
            return time[3]*3600+time[4]*60+time[5];
        }catch(RuntimeException|LinkageError unavailable){return -1;}
    }
}

import de.vw.mib.asl.framework.api.dsiproxy.*;
import java.lang.reflect.*;
import java.util.*;
import org.dsi.ifc.cardrivingcharacteristics.*;
import org.dsi.ifc.generalvehiclestates.DSIGeneralVehicleStatesListener;
import org.dsi.ifc.powermanagement.*;

/** The vehicle services may start later than HMI+, or restart. As in the factory proxy, an early registration is lost. */
public final class DrivingProfileTest {
    static final Set<String> running = new HashSet<>();
    static final Map<String, DSIServiceStateListener> waiting = new HashMap<>();
    static final Map<String, Object> listeners = new HashMap<>();
    static int errors, lost;
    static void check(boolean ok, String what) { System.out.println((ok ? "  ok    " : "  FAIL  ") + what); if (!ok) errors++; }

    static Object service(Class<?> type) {
        return Proxy.newProxyInstance(DrivingProfileTest.class.getClassLoader(), new Class<?>[]{type}, (self, m, a) -> {
            if (m.getName().equals("setNotification")) { if (running.contains(type.getName())) listeners.put(type.getName(), a[1]); else lost++; }
            return null;
        });
    }
    static void start(Class<?> type) { running.add(type.getName()); waiting.get(type.getName()).registered(type.getName(), 0); }
    static Object state(Object backend) throws Exception { Method m = backend.getClass().getMethod("read"); m.setAccessible(true); return m.invoke(backend); }
    static boolean flag(Object state, String name) throws Exception { Field f = state.getClass().getDeclaredField(name); f.setAccessible(true); return f.getBoolean(state); }

    public static void main(String[] args) throws Exception {
        DSIProxy proxy = (DSIProxy) Proxy.newProxyInstance(DrivingProfileTest.class.getClassLoader(), new Class<?>[]{DSIProxy.class}, (self, m, a) -> {
            if (m.getName().equals("getService")) return service((Class<?>) a[1]);
            if (m.getName().equals("addServiceStateListener")) {
                String name = ((Class<?>) a[0]).getName();
                waiting.put(name, (DSIServiceStateListener) a[1]);
                if (running.contains(name)) ((DSIServiceStateListener) a[1]).registered(name, 0);
            }
            return null;
        });
        running.add(DSIPowerManagement.class.getName());
        Constructor<?> make = Class.forName("moi3.performance.DrivingProfileBackend").getDeclaredConstructor(DSIProxy.class);
        make.setAccessible(true);
        Object backend = make.newInstance(proxy);
        check(lost == 0 && listeners.size() == 1, "only the running service is registered at first");
        start(DSICarDrivingCharacteristics.class);
        start(org.dsi.ifc.generalvehiclestates.DSIGeneralVehicleStates.class);
        check(lost == 0 && listeners.size() == 3, "the late services are registered when they start");
        ((DSICarDrivingCharacteristicsListener) listeners.get(DSICarDrivingCharacteristics.class.getName())).updateCharismaActiveProfile(2, 1);
        ((DSIGeneralVehicleStatesListener) listeners.get("org.dsi.ifc.generalvehiclestates.DSIGeneralVehicleStates")).updateVehicleStandstill(true, 1);
        check(flag(state(backend), "profileValid") && flag(state(backend), "standstill"), "profile and standstill arrive");
        waiting.get(DSICarDrivingCharacteristics.class.getName()).unregistered("", 0);
        check(!flag(state(backend), "profileValid"), "a stopped service makes the profile unknown");
        listeners.clear();
        start(DSICarDrivingCharacteristics.class);
        check(listeners.size() == 1, "registered again after a restart");
        System.out.println("RESULT " + (errors == 0 ? "passed" : errors + " failed"));
        System.exit(errors == 0 ? 0 : 1);
    }
}

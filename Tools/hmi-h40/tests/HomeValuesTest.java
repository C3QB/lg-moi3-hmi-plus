import java.lang.reflect.*;
import java.util.Locale;

/** What the HMI+ page shows for cars that send different values. */
public final class HomeValuesTest {
    static int errors;
    static void check(boolean ok, String what) { System.out.println((ok ? "  ok    " : "  FAIL  ") + what); if (!ok) errors++; }
    static Object get(Object target, String name) throws Exception {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) try {
            Field f = c.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(target);
        } catch (NoSuchFieldException inherited) { }
        throw new NoSuchFieldException(name);
    }

    /** What the car sends: absolute pressure in bar, power in kW, torque in Nm, lateral g, longitudinal m/s2. */
    static Object car(boolean announced, float boost, int relative, float power, int torque, int rpm, float lateral, float longitudinal) throws Exception {
        Class<?> type = Class.forName("moi3.performance.CarReadings");
        Constructor<?> create = type.getDeclaredConstructor();
        create.setAccessible(true);
        org.dsi.ifc.carvehiclestates.DSICarVehicleStatesListener car = (org.dsi.ifc.carvehiclestates.DSICarVehicleStatesListener) create.newInstance();
        if (announced) {
            org.dsi.ifc.carvehiclestates.DynamicVehicleInfoHighFrequentViewOptions options = new org.dsi.ifc.carvehiclestates.DynamicVehicleInfoHighFrequentViewOptions();
            for (Field f : options.getClass().getFields()) if (f.getType() == org.dsi.ifc.global.CarViewOption.class) f.set(options, new org.dsi.ifc.global.CarViewOption(2, 0));
            car.updateDynamicVehicleInfoHighFrequentViewOptions(options, 1);
            car.updateSemiStaticVehicleData(new org.dsi.ifc.carvehiclestates.SemiStaticVehicleData(2f, 85), 1);
        }
        org.dsi.ifc.carvehiclestates.DynamicVehicleInfoHighFrequent v = new org.dsi.ifc.carvehiclestates.DynamicVehicleInfoHighFrequent();
        v.absChargingAirPressure = boost;
        v.relChargingAirPressure = (byte) relative;
        v.currentOutputPower = power;
        v.currentTorque = torque;
        v.engineSpeed = rpm;
        v.lateralAcceleration = lateral;
        v.longitudinalAcceleration = longitudinal;
        car.updateDynamicVehicleInfoHighFrequent(v, 1);
        return car;
    }

    static Object values(Object car, Object before) throws Exception {
        Class<?> values = Class.forName("moi3.performance.SportValues");
        Method read = values.getDeclaredMethod("read", car.getClass(), int.class, values);
        read.setAccessible(true);
        return read.invoke(null, car, 0, before);
    }

    static String rows(Object values) throws Exception {
        StringBuilder text = new StringBuilder();
        for (Object row : (Object[]) get(values, "rows")) text.append(text.length() == 0 ? "" : ", ").append(get(row, "label").toString().substring(10)).append(String.format(Locale.ROOT, " %.2f ", get(row, "value"))).append(get(row, "unit"));
        return text.toString();
    }

    static void readings(Object none) throws Exception {
        String[][] cases = {
            {rows(values(car(true, 1.38f, 40, 71f, 160, 4200, 0.3f, 3.924f), none)), "boost 1.38 bar, power 71.00 kW, gMeter 0.50 g"},
            {rows(values(car(false, 0f, 35, 0f, 150, 3000, 0f, 0f), none)), "relativeBoost 35.00 %, power 47.13 kW, engineSpeed 3000.00 rpm"},
            {rows(values(car(false, 0f, 0, 0f, 0, 900, 0f, 0f), none)), "boost NaN bar, engineSpeed 900.00 rpm, gMeter NaN g"}};
        String[] names = {"a car with everything", "a car without pressure, power and acceleration", "a car with engine speed only"};
        for (int i = 0; i < cases.length; i++) check(cases[i][0].equals(cases[i][1]), names[i] + ": " + cases[i][0]);
    }

    public static void main(String[] args) throws Exception {
        Field none = Class.forName("moi3.performance.SportValues").getDeclaredField("NONE");
        none.setAccessible(true);
        readings(none.get(null));
        System.out.println("RESULT " + (errors == 0 ? "passed" : errors + " failed"));
        System.exit(errors == 0 ? 0 : 1);
    }
}

package moi3.performance;

import de.vw.mib.viewmanager.internal.ViewHandler;
import de.vw.mib.widgets.WidgetList;
import de.vw.mib.widgets.models.*;
import java.io.File;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import org.dsi.ifc.carvehiclestates.*;
import org.dsi.ifc.global.*;

/** Adds the HMI+ pages to the factory home screen and shows every tile at every place, for cars with and without the values. */
public final class HomePageTest {
    static int failed;
    static WidgetList list;
    static ViewHandler home;

    static void check(boolean ok, String what) {
        if (!ok) failed++;
        System.out.println((ok ? "  ok    " : "  FAIL  ") + what);
    }

    static Object get(Object target, String name) throws Exception {
        Field field = (target instanceof Class ? (Class<?>) target : target.getClass()).getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target instanceof Class ? null : target);
    }

    static List<?> tiles() throws Exception { return new ArrayList<Object>((List<?>) get(get(home, "page"), "tiles")); }

    static void choose(int... chosen) {
        for (int i = 0; i < HomePageSettings.PLACES; i++) {
            HomePageSettings.tap(HomePageSettings.KIND + 1 + i, 0, 0);
            HomePageSettings.tap(HomePageSettings.CHOICE + (i < chosen.length ? chosen[i] : HomePageSettings.OFF), 0, 0);
        }
    }

    /** What the tile says now, or "" for an empty place. */
    static String text(Object tile) throws Exception {
        StringBuilder text = new StringBuilder();
        for (WidgetModel child : ((ContainerModel) tile).getChildren())
            if (child instanceof TextAreaModel && child.is_visible()) text.append(text.length() == 0 ? "" : " ").append(((TextAreaModel) child).get_text());
        return text.toString();
    }

    static void pages(int count) throws Exception {
        HomePage.tick();
        list.validateList();
        int shown = 0, step = list.get_width() + list.get_spacingPage();
        StringBuilder wrong = new StringBuilder();
        for (Object tile : tiles()) if (((WidgetModel) tile).is_visible()) shown++;
        for (int page = 0; page < count; page++) {
            int first = 6 + page * 3, x = list.getItemX(first), last = list.getItemX(first + 2) + list.getChildren()[list.getChildren().length - 9 + page * 3 + 2].get_width();
            if (x != (2 + page) * step || last != x + list.get_width()) wrong.append(" page ").append(3 + page).append(" from ").append(x).append(" to ").append(last);
        }
        check(shown == count * 3 && wrong.length() == 0, count + " HMI+ pages, each as wide as a factory page (" + step + ")" + (shown == count * 3 ? "" : " shown " + shown) + wrong);
    }

    static void feed() throws Exception {
        Object own = get(HomeValues.class, "current");
        CarReadings car = (CarReadings) get(own, "car");
        CarLevels levels = (CarLevels) get(own, "levels");
        DynamicVehicleInfoHighFrequentViewOptions options = new DynamicVehicleInfoHighFrequentViewOptions();
        for (Field f : options.getClass().getFields()) if (f.getType() == CarViewOption.class) f.set(options, new CarViewOption(2, 0));
        car.updateDynamicVehicleInfoHighFrequentViewOptions(options, 1);
        DynamicVehicleInfoHighFrequent fast = new DynamicVehicleInfoHighFrequent();
        fast.absChargingAirPressure = 1.38f;
        fast.currentOutputPower = 71;
        fast.currentTorque = 160;
        fast.engineSpeed = 4200;
        fast.lateralAcceleration = 0.3f;
        fast.longitudinalAcceleration = 3.924f;
        fast.acceleratorPosition = 64;
        fast.brakePressure = 12;
        fast.realVehicleSpeed = new CarBCSpeed();
        fast.realVehicleSpeed.speedValue = 87;
        fast.realVehicleSpeed.speedValueState = 1;
        car.updateDynamicVehicleInfoHighFrequent(fast, 1);
        DynamicVehicleInfoMidFrequent middle = new DynamicVehicleInfoMidFrequent();
        middle.batteryVoltage = 14.2f;
        middle.gearboxOilTemperature = 82;
        car.updateDynamicVehicleInfoMidFrequent(middle, 1);
        for (int i = 0; i < 2; i++) {
            CarBCConsumption use = new CarBCConsumption(), average = new CarBCConsumption();
            use.state = average.state = 1;
            use.consumptionUnit = average.consumptionUnit = i == 0 ? CarConstants.CONSUMPTIONUNIT_LP100KM : CarConstants.CONSUMPTIONUNIT_KWHP100KM;
            use.consumptionValue = i == 0 ? 7.4f : -12.5f;
            average.consumptionValue = i == 0 ? 5.8f : 15.1f;
            CarBCCurrentRange range = new CarBCCurrentRange();
            range.state = 1;
            range.currentRangeValue = i == 0 ? 517 : 49;
            if (i == 0) { levels.updateBCCurrentConsumption1(use, 1); levels.updateBCShortTermAverageConsumption1(average, 1); levels.updateBCLongTermAverageConsumption1(average, 1); levels.updateBCCurrentRange1(range, 1); }
            else { levels.updateBCCurrentConsumption2(use, 1); levels.updateBCShortTermAverageConsumption2(average, 1); levels.updateBCLongTermAverageConsumption2(average, 1); levels.updateBCCurrentRange2(range, 1); }
        }
        org.dsi.ifc.carkombi.BCTankLevel tank = new org.dsi.ifc.carkombi.BCTankLevel();
        tank.state = 1;
        tank.tankLevelValue = 62;
        levels.updateBCTankLevel1(tank, 1);
        org.dsi.ifc.carhybrid.BatteryControlChargeState charge = new org.dsi.ifc.carhybrid.BatteryControlChargeState();
        charge.chargeState = 2;
        charge.currentChargeLevel = 60;
        charge.current = 16;
        levels.updateHybridCharge(0, 1);
        levels.updateBatteryControlChargeState(charge, 1);
        org.dsi.ifc.carcomfort.RDKTireDisplayData tyres = new org.dsi.ifc.carcomfort.RDKTireDisplayData();
        tyres.wheelPressures = new org.dsi.ifc.carcomfort.RDKWheelPressures();
        tyres.requiredWheelPressures = new org.dsi.ifc.carcomfort.RDKWheelPressures();
        tyres.wheelPressures.frontLeft = tyres.wheelPressures.frontRight = tyres.wheelPressures.rearLeft = tyres.wheelPressures.rearRight = 23;
        tyres.requiredWheelPressures.frontLeft = tyres.requiredWheelPressures.frontRight = tyres.requiredWheelPressures.rearLeft = tyres.requiredWheelPressures.rearRight = 24;
        levels.updateRDKTireDisplay(tyres, 1);
        SportValues[] rows = ((SportValues[]) get(HomeValues.class, "values")).clone();
        for (int tile = 0; tile < rows.length; tile++) { SportValues read = SportValues.read(tile, car, levels, 0, rows[tile]); if (read != null) rows[tile] = read; }
        Field values = HomeValues.class.getDeclaredField("values");
        values.setAccessible(true);
        values.set(null, rows);
    }

    static int size(Object tile, String label) throws Exception {
        for (WidgetModel child : ((ContainerModel) tile).getChildren())
            if (child instanceof TextAreaModel && child.is_visible() && ((TextAreaModel) child).get_text().equals(label)) return ((TextAreaModel) child).get_font().getSize();
        return 0;
    }

    /** The name of a row keeps its size while the number gets wider. */
    static void steady() throws Exception {
        CarLevels levels = (CarLevels) get(get(HomeValues.class, "current"), "levels");
        Field values = HomeValues.class.getDeclaredField("values");
        values.setAccessible(true);
        choose(HomePageSettings.CONSUMPTION);
        Set<Integer> sizes = new TreeSet<>();
        for (float use : new float[]{0.6f, 9.9f, 12.6f, 19.9f}) {
            CarBCConsumption value = new CarBCConsumption();
            value.state = 1;
            value.consumptionValue = use;
            levels.updateBCCurrentConsumption1(value, 1);
            SportValues[] rows = ((SportValues[]) values.get(null)).clone();
            rows[HomePageSettings.CONSUMPTION] = SportValues.read(HomePageSettings.CONSUMPTION, new CarReadings(), levels, 0, null);
            values.set(null, rows);
            HomePage.tick();
            sizes.add(size(tiles().get(0), TileText.text("tile.page.instantConsumption")));
        }
        check(sizes.size() == 1 && sizes.iterator().next() >= 20, "the name of a row keeps one text size: " + sizes);
    }

    static WidgetModel background(Object tile) throws Exception { return (WidgetModel) get(get(tile, "background"), "widget"); }
    static int color(Object tile) throws Exception { return (Integer) get(get(tile, "background"), "shown"); }

    /** The shift light colours the whole tile, and the chosen background comes back after it. */
    static void shift() throws Exception {
        CarReadings car = (CarReadings) get(get(HomeValues.class, "current"), "car");
        choose(HomePageSettings.SPORT, HomePageSettings.SHIFT);
        HomePage.tick();
        check(!background(tiles().get(0)).is_visible() && !background(tiles().get(1)).is_visible(), "factory background at first");
        HomePageSettings.tap(HomePageSettings.BACKDROP, 0, 0);
        HomePageSettings.tap(HomePageSettings.BACKDROP + 3, 0, 0);
        ShiftRpmSettings.select(ShiftRpmSettings.YELLOW, 5001);
        ShiftRpmSettings.select(ShiftRpmSettings.RED, 6001);
        StringBuilder seen = new StringBuilder();
        for (int rpm : new int[]{3000, 5200, 6100, 5950, 5500, 3000}) {
            DynamicVehicleInfoHighFrequent fast = new DynamicVehicleInfoHighFrequent();
            fast.engineSpeed = rpm;
            car.updateDynamicVehicleInfoHighFrequent(fast, 1);
            HomePage.tick();
            int shown = color(tiles().get(1));
            seen.append(shown == HomeTileBackground.YELLOW ? "yellow " : shown == HomeTileBackground.RED ? "red " : shown == HomeTileBackground.chosen(0) ? "blue " : "? ");
        }
        check(seen.toString().equals("blue yellow red red yellow blue ") && color(tiles().get(0)) == HomeTileBackground.chosen(0), "shift light: " + seen);
        HomePageSettings.tap(HomePageSettings.KIND + 2, 0, 0);
        HomePageSettings.tap(HomePageSettings.TILE_BACKDROP, 0, 0);
        HomePageSettings.tap(HomePageSettings.BACKDROP + 6, 0, 0);
        HomePageSettings.tap(HomePageSettings.TILE_BAR, 0, 0);
        HomePageSettings.tap(HomePageSettings.BAR + 4, 0, 0);
        HomePage.tick();
        int blue = ((ThemePanel) get(tiles().get(1), "panel")).palette.accent, all = ((ThemePanel) get(tiles().get(0), "panel")).palette.accent;
        check(color(tiles().get(1)) != color(tiles().get(0)) && blue == 0xFF3F8CFF && all != blue, "the second tile has its own background and bar colour");
        de.vw.mib.widgets.StaticImage picture = ClusterPixelControl.image("Picture", new de.vw.mib.graphics.image.Image(), de.vw.mib.graphics.Color.WHITE, 0, 0, 580, 470);
        HomeTileBackground both = new HomeTileBackground(picture, 3, 0, 470);
        boolean one = picture.is_visible() && !both.widget.is_visible();
        both.show(0x34506B, false);
        one &= !picture.is_visible() && both.widget.is_visible();
        both.show(HomeTileBackground.FACTORY, false);
        check(one && picture.is_visible() && !both.widget.is_visible(), "one background per tile: the colour or the factory picture");
        check(!(Boolean) get(home, "failed"), "no errors");
        HomePageSettings.tap(HomePageSettings.BACKDROP, 0, 0);
        HomePageSettings.tap(HomePageSettings.BACKDROP + 1, 0, 0);
        HomePage.tick();
        check(!background(tiles().get(0)).is_visible(), "factory background again");
        for (int display = 3; display < 6; display++) { // for a look at the shape
            ThemeScene scene = new ThemeScene();
            HomeTileBackground.build(scene, display, 470, 0x34506B, System.getProperty("last") != null);
            if (System.getProperty("shapes") == null) continue;
            int step = list.get_width() + list.get_spacingPage();
            System.out.println("PLACE " + display + " " + (list.getAbsX() + list.getItemX(6 + display - 3) - 2 * step + background(tiles().get(display - 3)).get_x()));
            for (int i = 0; i < scene.layers; i++) {
                StringBuilder line = new StringBuilder("SHAPE " + display + " " + Integer.toHexString(scene.colors[i]));
                for (int v = 0; v < scene.used[i]; v++) line.append(' ').append(scene.vertices[i][v]);
                System.out.println(line);
            }
        }
    }

    /** Every tile once at the left, in the middle and at the right. */
    static void all(String car) throws Exception {
        int step = list.get_width() + list.get_spacingPage();
        for (int tile = HomePageSettings.SPORT; tile < HomePageSettings.count(); tile++) {
            choose(tile, tile, tile);
            HomePage.tick();
            list.setViewportX(2 * step);
            HomePage.tick();
            Set<String> texts = new TreeSet<>();
            for (Object one : tiles()) if (((WidgetModel) one).is_visible()) texts.add(text(one));
            check(!(Boolean) get(home, "failed") && texts.size() == 1 && !texts.contains(""), car + ", " + HomePageSettings.label(HomePageSettings.CHOICE + tile) + ": " + texts);
        }
    }

    /** The app behind the home screen is not there, so every value that it asks for is empty. */
    static final class AnyValue extends de.vw.mib.app.appadapter.CellValue {
        @Override public boolean asBoolean() { return false; }
        @Override public int asInt() { return 0; }
        @Override public byte asByte() { return 0; }
        @Override public short asShort() { return 0; }
        @Override public long asLong() { return 0; }
        @Override public float asFloat() { return 0; }
        @Override public double asDouble() { return 0; }
        @Override public String asString() { return ""; }
        @Override public Object asObject() { return null; }
    }

    @SuppressWarnings("unchecked") public static void main(String[] args) throws Exception {
        Class<?> screens = Class.forName("SettingsPageTest");
        Method services = screens.getDeclaredMethod("services", File.class), factory = screens.getDeclaredMethod("factory", File.class, int.class);
        services.setAccessible(true);
        factory.setAccessible(true);
        Field app = screens.getDeclaredField("application");
        app.setAccessible(true);
        app.set(null, "HomeScreen");
        Field fixed = screens.getDeclaredField("FIXED");
        fixed.setAccessible(true);
        ((Map<Object, Object>) fixed.get(null)).put(de.vw.mib.app.appadapter.CellValue.class, new AnyValue());
        services.invoke(null, new File(System.getProperty("main.jar")));
        home = ((de.vw.mib.view.internal.LocalViewHandlerFactory) factory.invoke(null, new File(args[0]), 1)).createViewHandler("H15");
        home.create();
        home.setup();
        list = (WidgetList) NativeSettingsWidgets.find(home.getView(), "WidgetList");
        check(get(home, "page") != null && tiles().size() == 9, "nine places behind the factory tiles");
        // The unit shows six of the factory tiles.
        for (WidgetModel child : list.getChildren()) if (child instanceof ListItemModel && !child.get_name().startsWith("HMIPlusHome")) {
            boolean slot = child.get_name().startsWith("ScreenAreaTileS") && child.get_name().charAt(15) <= '6' && child.get_name().length() == 16;
            child.set_visible(slot);
            child.set_availableInVariant(slot);
            ((ListItemModel) child).setListItemControl(new de.vw.mib.datapool.LocalListItemControl(slot ? 1 : 0));
        }
        home.init(true);
        home.activate();
        pages(1);
        choose(1, 0, 2, 9, 11);
        pages(2);
        List<String> texts = new ArrayList<>();
        list.setViewportX(3 * (list.get_width() + list.get_spacingPage()));
        HomePage.tick();
        for (Object tile : tiles()) if (((WidgetModel) tile).is_visible()) texts.add(text(tile));
        check(texts.size() == 6 && !texts.get(3).isEmpty() && texts.get(4).isEmpty() && texts.get(5).isEmpty(), "places that are off are skipped, the end of the last page stays empty");
        choose(1, 2, 3, 4, 5, 6, 7, 8, 9);
        pages(3);
        list.setViewportX(4 * (list.get_width() + list.get_spacingPage()));
        choose(1);
        pages(1);
        check(list.getViewport().x == 0, "back to the first page when the page in view is gone");
        choose();
        pages(0);
        all("no values");
        Constructor<HomeValues> create = HomeValues.class.getDeclaredConstructor();
        create.setAccessible(true);
        Field current = HomeValues.class.getDeclaredField("current");
        current.setAccessible(true);
        current.set(null, create.newInstance());
        feed();
        all("car");
        steady();
        shift();
        System.out.println("RESULT " + (failed == 0 ? "passed" : failed + " failed"));
        System.exit(failed == 0 ? 0 : 1);
    }
}

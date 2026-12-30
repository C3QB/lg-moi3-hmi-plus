package moi3.performance;

import de.vw.mib.graphics.Dimension;
import de.vw.mib.graphics.Rectangle;
import de.vw.mib.graphics.display.DisplayManager;
import de.vw.mib.viewmanager.internal.ViewHandler;
import de.vw.mib.widgets.internal.ServiceManager;
import de.vw.mib.widgets.models.*;
import java.io.File;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.Arrays;

/** Puts the phone map in the factory map tile of the H40 home screen, and the factory map back. */
public final class MapTileTest {
    static int failed;
    static Rectangle from, to;
    static Dimension size = new Dimension(1280, 480);

    static void check(boolean ok, String what) {
        if (!ok) failed++;
        System.out.println((ok ? "  ok    " : "  FAIL  ") + what);
    }

    static void feed(Path folder, int active) throws Exception {
        Files.write(folder.resolve("cluster-map.state"), ("boot=b\nactive=" + active + "\n").getBytes("US-ASCII"));
        Method read = NavTileMapBinding.class.getDeclaredMethod("readState", Path.class, String.class);
        read.setAccessible(true);
        read.invoke(null, folder, "b");
        NavTileMapBinding.tick();
    }

    static String state(CanvasModel map, WidgetModel area, WidgetModel compass) {
        return map.get_displayable() + " " + map.get_x() + "," + map.get_y() + " " + map.get_width() + "x" + map.get_height() + " " + map.get_displayableWidth() + "x"
            + map.get_displayableHeight() + " " + map.get_scalemode() + " " + map.get_aspectratio() + " map=" + area.is_visible() + " compass=" + (compass.is_visible() && compass.is_availableInVariant());
    }

    /** One paint: the canvas position on the screen, seen through the tile. Returns the hole that the unit makes, inside the canvas. */
    static Rectangle paint(CanvasModel map, int left, int top, int width, int height) throws Exception {
        Rectangle hole = new Rectangle(map.validateDisplayableViewport(new Rectangle(map.get_x(), 65 + map.get_y(), map.get_width(), map.get_height()), new Rectangle(left, top, width, height), 1f));
        from = ((de.vw.mib.widgets.Canvas) map).getSourceRectangle();
        to = ((de.vw.mib.widgets.Canvas) map).getDestinationRectangle();
        return hole;
    }

    public static void main(String[] args) throws Exception {
        Path folder = Files.createTempDirectory("tile");
        System.setProperty("moi3.map.sources.file", folder.resolve("map-sources.ini").toString());
        Class<?> screens = Class.forName("SettingsPageTest");
        Method services = screens.getDeclaredMethod("services", File.class), factory = screens.getDeclaredMethod("factory", File.class, int.class);
        services.setAccessible(true);
        factory.setAccessible(true);
        Field app = screens.getDeclaredField("application");
        app.setAccessible(true);
        app.set(null, "Nav2");
        services.invoke(null, new File(args[0], "jar/MIBHMI-STD-H40.272.324-bin.jar"));
        DisplayManager stock = ServiceManager.displayManager;
        ServiceManager.displayManager = (DisplayManager) Proxy.newProxyInstance(MapTileTest.class.getClassLoader(), new Class<?>[]{DisplayManager.class}, (p, m, a) -> {
            if (m.getName().equals("getDisplayableSize")) return (Integer) a[1] == 19 ? new Dimension(1280, 640) : size;
            return m.invoke(stock, a);
        });
        ViewHandler tile = ((de.vw.mib.view.internal.LocalViewHandlerFactory) factory.invoke(null, new File(args[0]), 1)).createViewHandler("Nmtl_FDD9");
        NavTileMapBinding.tick();
        tile.create();
        tile.setup();
        CanvasModel map = (CanvasModel) NativeSettingsWidgets.find(tile.getView(), "CanvasMap");
        WidgetModel area = NativeSettingsWidgets.find(tile.getView(), "Container_MapArea"), compass = NativeSettingsWidgets.find(tile.getView(), "Container_SwitchMapFPK_Compass");
        String before = state(map, area, compass);
        Rectangle hole = paint(map, 0, 65, 560, 470);
        feed(folder, 1);
        check(state(map, area, compass).equals(before) && map.get_displayable() == 19, "factory map stays while Navigation is the source (" + before + ")");
        MapSourceSettings.select(MapSourceSettings.TILE, MapSourceSettings.ANDROID_AUTO);
        size = null;
        NavTileMapBinding.tick();
        check(state(map, area, compass).equals(before), "factory map stays while the unit has no picture size");
        size = new Dimension(1280, 480);
        // The home screen is still opening the tile when the picture is swapped, as in the car.
        area.set_width(232);
        area.set_height(50);
        NavTileMapBinding.tick();
        area.set_width(560);
        area.set_height(470);
        System.out.println("  tile: " + state(map, area, compass));
        Rectangle phone = paint(map, 0, 65, 560, 470);
        System.out.println("  picture " + from + " -> screen " + to + ", hole " + phone);
        check(map.get_displayable() == 7005 && to.equals(new Rectangle(0, 65, 560, 470)), "phone map fills the tile, also when it was still opening");
        check(phone.equals(hole) && map.get_x() == -268 && map.get_y() == -65 && map.get_width() == 1280 && map.get_height() == 640,
            "the map keeps its place, so the hole is the same as for the factory map");
        // The cockpit position moves the Android Auto picture 24 rows up on its surface, so the last 24 rows are black.
        Rectangle rows = new Rectangle(0, 0, 1280, 456);
        check(rows.contains(from), "Android Auto: no black rows in the tile with the vertical position at -24");
        check(Math.abs(from.x + from.width / 2 - 640) <= 2 && Math.abs(from.width * to.height - from.height * to.width) <= 2 * to.width && from.width >= 535,
            "the middle of the phone map is shown without distortion, at most a little larger");
        String[] keys = {"offset_y=40", "offset_y=-120", "offset_x=160", "margin_left=558", "margin_top=100\nmargin_bottom=30", "offset_y=0"};
        Method parse = ClusterMapSettings.class.getDeclaredMethod("parse", String.class);
        Field current = ClusterMapSettings.class.getDeclaredField("values");
        parse.setAccessible(true);
        current.setAccessible(true);
        Object standard = current.get(null);
        boolean inside = true;
        for (String key : keys) {
            current.set(null, parse.invoke(null, "[image]\n" + key + "\npreserve_aspect_ratio=true\n"));
            NavTileMapBinding.tick();
            paint(map, 0, 65, 560, 470);
            int[] p = ClusterMapSettings.picture();
            boolean ok = to.equals(new Rectangle(0, 65, 560, 470)) && (new Rectangle(p[0], p[1], p[2], p[3]).contains(from) || p[3] < 235)
                && Math.abs(from.width * to.height - from.height * to.width) <= 2 * to.width;
            System.out.println("  " + key.replace("\n", " ") + ": map " + Arrays.toString(p) + ", tile takes " + from);
            inside &= ok;
        }
        current.set(null, standard);
        NavTileMapBinding.tick();
        check(inside, "other positions and margins: only rows and columns with map");
        // Swiping the tile up and down hides the map, shows it in a part of the opening and paints it before HMI+ looks again.
        boolean steady = true;
        paint(map, 0, 65, 560, 470);
        Rectangle picture = new Rectangle(from);
        for (int round = 0; round < 3; round++) {
            area.set_visible(false);
            NavTileMapBinding.tick();
            for (int y = 488; y >= 65; y -= 47) {
                paint(map, 0, y, 560, 535 - y);
                steady &= rows.contains(from) && Math.abs(from.x - picture.x) <= 1 && Math.abs(from.y + from.height - picture.y - picture.height) <= 1;
            }
            area.set_visible(true);
            steady &= paint(map, 0, 65, 560, 470).equals(hole);
            NavTileMapBinding.tick();
            steady &= paint(map, 0, 65, 560, 470).equals(hole) && map.get_displayable() == 7005;
        }
        check(steady, "same picture in the same hole after swiping up and down");
        int shift = map.get_displayableOffsetX();
        map.set_displayableOffsetX(0);
        NavTileMapBinding.tick();
        check(map.get_displayableOffsetX() == shift, "a changed picture offset is corrected");
        // The painter: only inside a tile.
        int[] painted = {0};
        Rectangle[] opening = {new Rectangle(0, 65, 468, 470)};
        StringBuilder shown = new StringBuilder();
        check(map.getUI() instanceof HomeMapTile.Painter, "the map has the painter of HMI+");
        de.vw.mib.widgets.ui.WidgetUI ui = new HomeMapTile.Painter((de.vw.mib.widgets.ui.WidgetUI) Proxy.newProxyInstance(MapTileTest.class.getClassLoader(),
            new Class<?>[]{de.vw.mib.widgets.ui.WidgetUI.class}, (p, m, a) -> { if (m.getName().equals("paint")) painted[0]++; return null; }));
        de.vw.mib.graphics.Graphics3D g = (de.vw.mib.graphics.Graphics3D) Proxy.newProxyInstance(MapTileTest.class.getClassLoader(),
            new Class<?>[]{de.vw.mib.graphics.Graphics3D.class}, (p, m, a) -> { if (m.getName().equals("getScissor")) ((Rectangle) a[0]).setBounds(opening[0]); return null; });
        map.enableDisplayable();
        DisplayManager before3 = ServiceManager.displayManager;
        ServiceManager.displayManager = (DisplayManager) Proxy.newProxyInstance(MapTileTest.class.getClassLoader(), new Class<?>[]{DisplayManager.class}, (p, m, a) -> {
            if (m.getName().equals("setDisplayableVisible")) shown.append(a[1]).append(a[2]).append(' ');
            return m.invoke(before3, a);
        });
        for (Rectangle one : new Rectangle[]{opening[0], new Rectangle(0, 65, 560, 470), new Rectangle(0, 0, 1280, 640), new Rectangle(0, 0, 1280, 640), new Rectangle(0, 65, 468, 470)}) {
            opening[0] = one;
            ui.paint(g, tile.getView(), map, one, one, false, 1f, 0);
        }
        check(painted[0] == 3 && shown.toString().equals("7005false 7005true "), "drawn in the tile, held back while the whole home screen is drawn (" + painted[0] + ", " + shown + ")");
        map.set_displayable(19);
        opening[0] = new Rectangle(0, 0, 1280, 640);
        ui.paint(g, tile.getView(), map, opening[0], opening[0], false, 1f, 0);
        check(painted[0] == 4, "the factory map is always drawn");
        ServiceManager.displayManager = before3;
        map.set_displayable(7005);
        NavTileMapBinding.tick();
        area.set_visible(false);
        compass.set_visible(true);
        NavTileMapBinding.tick();
        check(area.is_visible() && !compass.is_availableInVariant(), "phone map stays when the factory switches to its compass");
        feed(folder, 0);
        check(map.get_displayable() == 19 && !area.is_visible() && compass.is_visible() && compass.is_availableInVariant(), "without a phone map: factory compass again");
        compass.set_visible(false);
        area.set_visible(true);
        feed(folder, 1);
        check(map.get_displayable() == 7005, "phone map again");
        MapSourceSettings.select(MapSourceSettings.TILE, MapSourceSettings.NATIVE);
        NavTileMapBinding.tick();
        check(state(map, area, compass).equals(before), "Navigation as source: tile exactly as before");
        System.out.println(failed == 0 ? "RESULT passed" : "RESULT " + failed + " FAILED");
        System.exit(failed == 0 ? 0 : 1);
    }
}

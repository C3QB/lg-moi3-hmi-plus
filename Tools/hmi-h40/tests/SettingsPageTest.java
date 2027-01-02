import de.vw.mib.app.AppHmiEnvironment;
import de.vw.mib.app.AppUIDataAccess;
import de.vw.mib.app.AppUILogger;
import de.vw.mib.app.framework.AppDefinition;
import de.vw.mib.hmi.internal.CommonHmiServices;
import de.vw.mib.mcf.*;
import de.vw.mib.skin.SkinClassLoader;
import de.vw.mib.skin.internal.SkinDataReader;
import de.vw.mib.view.internal.*;
import de.vw.mib.view.internal.skin.ViewSkinDataReaderImpl;
import de.vw.mib.view.internal.tree.builder.factories.*;
import de.vw.mib.view.internal.tree.builder.nodecontroller.*;
import de.vw.mib.view.internal.tree.builder.widgettree.*;
import de.vw.mib.viewmanager.internal.ViewHandler;
import de.vw.mib.widgets.models.*;
import java.io.File;
import java.lang.reflect.*;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.*;
import java.util.*;

/** Builds the factory H40 settings screens on a PC and operates the HMI+ pages in them. Services are stand-ins. */
public final class SettingsPageTest {
    static String application = "SystemSettings";
    static final Map<Class<?>, Object> FIXED = new HashMap<>();

    @SuppressWarnings("unchecked") static <T> T mock(Class<T> type) {
        if (FIXED.containsKey(type)) return (T) FIXED.get(type);
        return (T) Proxy.newProxyInstance(SettingsPageTest.class.getClassLoader(), new Class<?>[]{type}, (p, m, a) -> {
            if (m.getName().equals("toString")) return "mock " + type.getSimpleName();
            if (m.getName().equals("hashCode")) return System.identityHashCode(p);
            if (m.getName().equals("equals")) return p == a[0];
            report(a);
            return answer(m.getReturnType());
        });
    }

    static int errors;

    /** The HMI hands its exceptions to the logger or error handler: never lose them. */
    static void report(Object[] args) {
        if (args != null) for (Object a : args) if (a instanceof Throwable) {
            errors++;
            if (errors < 6) ((Throwable) a).printStackTrace(System.out);
        }
    }

    static Object answer(Class<?> r) {
        if (FIXED.containsKey(r)) return FIXED.get(r);
        if (r == void.class) return null;
        if (r == boolean.class) return false;
        if (r == int.class) return 0;
        if (r == long.class) return 0L;
        if (r == short.class) return (short) 0;
        if (r == byte.class) return (byte) 0;
        if (r == char.class) return (char) 0;
        if (r == float.class) return 0f;
        if (r == double.class) return 0d;
        if (r == String.class) return "";
        if (r.isArray()) {
            Object array = Array.newInstance(r.getComponentType(), r.getComponentType().isPrimitive() || r.getComponentType() == String.class || r.getComponentType() == de.vw.mib.graphics.image.Image.class ? 40 : 0);
            if (r.getComponentType() == String.class) Arrays.fill((String[]) array, "");
            return array;
        }
        if (r == de.vw.mib.app.appadapter.CellValue.class) return new de.vw.mib.app.appadapter.CellValue().withDefaultString("");
        if (r.isInterface()) return mock(r);
        return null;
    }

    interface Special { Object call(Method m, Object[] a) throws Throwable; }
    static de.vw.mib.skin.SkinAnimationPool ANIMATIONS;
    static final Object PASS = new Object();

    @SuppressWarnings("unchecked") static <T> T mock(Class<T> type, Special special) {
        return (T) Proxy.newProxyInstance(SettingsPageTest.class.getClassLoader(), new Class<?>[]{type}, (p, m, a) -> {
            Object r = special.call(m, a);
            if (r != PASS) return r;
            if (m.getName().equals("toString")) return "mock " + type.getSimpleName();
            if (m.getName().equals("hashCode")) return System.identityHashCode(p);
            if (m.getName().equals("equals")) return p == a[0];
            report(a);
            return answer(m.getReturnType());
        });
    }

    /** Every package keeps its services in static fields of its own ServiceManager. */
    static void services(File jar) throws Exception {
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(jar)) {
            for (java.util.zip.ZipEntry e : Collections.list(z.entries())) {
                if (!e.getName().endsWith("/internal/ServiceManager.class")) continue;
                Class<?> c = Class.forName(e.getName().substring(0, e.getName().length() - 6).replace('/', '.'), false, SettingsPageTest.class.getClassLoader());
                try {
                    for (Field f : c.getDeclaredFields()) if (Modifier.isStatic(f.getModifiers()) && !Modifier.isFinal(f.getModifiers()) && f.getType().isInterface()) {
                        f.setAccessible(true);
                        if (f.get(null) == null) f.set(null, mock(f.getType()));
                    }
                } catch (Throwable skipped) {
                    System.out.println("services skipped: " + c.getName() + " " + skipped);
                }
            }
        }
    }

    static String generated() { return "generated.de.vw.mib.appui." + application.toLowerCase() + ".internal."; }

    static LocalViewHandlerFactory factory(File hmi, int skin) throws Exception {
        MultiObjectSwapperReaderImpl app = open(new File(hmi, "res/appdata.mcf"));
        MultiObjectSwapperReaderImpl look = open(new File(hmi, "Resources/skin" + skin + "/view/skindata.mcf"));
        if (System.getProperty("keys") != null) for (String k : new TreeSet<>(app.getAllAvailableKeys())) if (k.toLowerCase().contains("systemsett")) System.out.println(k);
        URLClassLoader views = new URLClassLoader(new URL[]{new File(hmi, "Resources/skin" + skin + "/viewhandler.jar").toURI().toURL()}, SettingsPageTest.class.getClassLoader());
        AppDefinition definition = mock(AppDefinition.class, (m, a) -> m.getName().startsWith("getApp") && m.getReturnType() == String.class ? application : PASS);
        AppData data = mock(AppData.class, (m, a) -> {
            switch (m.getName()) {
                case "getReader": return app;
                case "isOpen": return true;
                case "readFromKey": return app.getFromKey((String) a[0]);
                default: return PASS;
            }
        });
        SkinClassLoader loader = mock(SkinClassLoader.class, (m, a) -> {
            if (m.getName().equals("getInstance")) return views.loadClass((String) a[0]).getDeclaredConstructor().newInstance();
            return m.getName().equals("getSkin") ? (Object) skin : PASS;
        });
        de.vw.mib.log4mib.LoggerFactory logs = mock(de.vw.mib.log4mib.LoggerFactory.class);
        de.vw.mib.introspection.SystemUIDataAccess types = new de.vw.mib.introspection.internal.SystemUIDataAccessImpl(logs);
        CommonHmiServices common = mock(CommonHmiServices.class, (m, a) -> {
            Class<?> r = m.getReturnType();
            if (r == AppData.class) return data;
            if (r == SkinClassLoader.class) return loader;
            if (r == de.vw.mib.introspection.SystemUIDataAccess.class) return types;
            if (r == SkinDataReader.class) return mock(SkinDataReader.class, (n, b) -> n.getName().equals("readSynchronized") ? look.getFromKey((String) b[1]) : PASS);
            return PASS;
        });
        // The skin's real animation data: HMI+ refuses to copy rows that own animations.
        de.vw.mib.skin.internal.SkinAnimationPoolImpl animations = new de.vw.mib.skin.internal.SkinAnimationPoolImpl();
        Method update = de.vw.mib.skin.internal.SkinAnimationPoolUpdaterImpl.class.getDeclaredMethod("updateAnimationData", int.class);
        update.setAccessible(true);
        update.invoke(new de.vw.mib.skin.internal.SkinAnimationPoolUpdaterImpl(0, mock(CommonHmiServices.class, (m, a) -> {
            if (m.getReturnType() == de.vw.mib.skin.SkinAnimationPool.class) return animations;
            return m.invoke(common, a);
        })), skin);
        ANIMATIONS = animations;
        AppUILogger logger = new AppUILogger(logs, definition);
        AppUIDataAccess ui = new de.vw.mib.app.internal.AppUIDataAccessImpl(definition, common, logger);
        de.vw.mib.datapool.internal.LocalHmiDatapool[] pool = {null};
        AppHmiEnvironment env = mock(AppHmiEnvironment.class, (m, a) -> {
            if (m.getReturnType() == de.vw.mib.datapool.LocalDataSet.class) return mock(de.vw.mib.datapool.LocalDataSet.class, (n, b) -> n.getName().equals("getLocalHmiDatapool") ? pool[0] : PASS);
            switch (m.getName()) {
                case "getAppInstance": return definition;
                case "getAppUIDataAccess": return ui;
                case "getAppUiLogger": return logger;
                case "makeUniqueViewName": return a[0];
                default: return PASS;
            }
        });
        for (Method m : Class.forName(generated() + "LocalHmiDatapoolFactory").getDeclaredMethods())
            if (m.getReturnType() == de.vw.mib.datapool.internal.LocalHmiDatapool.class && Modifier.isStatic(m.getModifiers())) pool[0] = (de.vw.mib.datapool.internal.LocalHmiDatapool) m.invoke(null, env);
        InstanceFactory instances = new InstanceFactoryImpl();
        ViewHandlerServices services = mock(ViewHandlerServices.class, (m, a) -> {
            Class<?> r = m.getReturnType();
            if (r == InstanceFactory.class) return instances;
            if (r == de.vw.mib.skin.SkinAnimationPool.class) return animations;
            if (r == ListControlCache.class) return new ListControlCache();
            if (r == de.vw.mib.script.ScriptWidgetUtility.class) return new de.vw.mib.script.ScriptWidgetUtility();
            return PASS;
        });
        ViewHandlerAppServicesImpl apps = new ViewHandlerAppServicesImpl(env, mock(de.vw.mib.app.esam.EsamServiceForViews.class),
                mock(de.vw.mib.event.dispatcher.apps.ViewEventDispatcher.class), new ViewSkinDataReaderImpl(definition, common),
                new WidgetTreeBuilderImpl(instances, ui, logger), new ViewCounter());
        apps.setNodeControllerTreeBuilder(new NodeControllerTreeBuilderImpl(services, apps, loader, data));
        return new LocalViewHandlerFactory(services, apps, generated() + "view", new String[0]);
    }

    /** The unit reads content files with native code; the HMI jar has a Java reader for the same format. */
    static MultiObjectSwapperReaderImpl open(File file) throws Exception {
        de.vw.mib.content.io.objects.ObjectArrayContentFileReader reader = new de.vw.mib.content.io.objects.ObjectArrayContentFileReader(mock(de.vw.mib.log4mib.Logger.class));
        reader.open(file, 0, false);
        MultiObjectSwapperReaderImpl result = new MultiObjectSwapperReaderImpl(mock(de.vw.mib.file.FileManager.class, (m, a) -> {
            if (m.getName().equals("openContentFile")) return 1;
            return m.getName().equals("loadObjectArrayFromContentFile") ? reader.readObjectArray((Integer) a[1]) : PASS;
        }));
        result.open(file.toPath(), false);
        return result;
    }

    static void print(WidgetModel w, String indent, int depth) {
        String text = w instanceof AbstractTextModel ? " \"" + ((AbstractTextModel) w).get_text() + "\"" : "";
        System.out.println(indent + w.getClass().getSimpleName() + " " + w.get_name() + " [" + w.get_x() + "," + w.get_y() + " " + w.get_width() + "x" + w.get_height() + "]" + (w.is_visible() ? "" : " hidden") + (w.is_availableInVariant() ? "" : " off") + text);
        if (depth > 0 && w instanceof ContainerModel) for (WidgetModel c : ((ContainerModel) w).getChildren()) print(c, indent + "  ", depth - 1);
    }

    // ---- using the page ------------------------------------------------------------------------------

    static int failed;

    static void check(boolean ok, String what) {
        if (!ok) failed++;
        System.out.println((ok ? "  PASS  " : "  FAIL  ") + what);
    }

    static WidgetModel find(WidgetModel w, String name) {
        if (name.equals(w.get_name())) return w;
        if (w instanceof ContainerModel) for (WidgetModel c : ((ContainerModel) w).getChildren()) {
            WidgetModel r = find(c, name);
            if (r != null) return r;
        }
        return null;
    }

    static String text(WidgetModel w) {
        StringBuilder b = new StringBuilder();
        texts(w, b);
        return b.toString();
    }

    static void texts(WidgetModel w, StringBuilder b) {
        if (w instanceof TextAreaModel && w.is_visible() && w.is_availableInVariant() && !((TextAreaModel) w).get_text().isEmpty()) b.append(b.length() == 0 ? "" : " | ").append(((TextAreaModel) w).get_text());
        if (w instanceof ContainerModel) for (WidgetModel c : ((ContainerModel) w).getChildren()) texts(c, b);
    }

    /** What the unit does when a button is tapped: its controller reports "released". */
    static void tap(WidgetModel button) throws Exception {
        Field f = de.vw.mib.widgets.controller.AbstractWidgetController.class.getDeclaredField("outEventListeners");
        f.setAccessible(true);
        int n = 0;
        for (de.vw.mib.collections.copyonwrite.CowList<?> l = (de.vw.mib.collections.copyonwrite.CowList<?>) f.get(button.getController()); l != null && l.size() > 0; l = l.tail(), n++)
            ((de.vw.mib.widgets.event.OutEventListener) l.head()).outHMIEventFired("released");
        if (n == 0) throw new IllegalStateException("nobody listens to " + button.get_name());
    }

    /** The module loader calls this once per second on the HMI thread. */
    static void second() throws Exception {
        moi3.features.SettingsRuntime.tick();
    }

    static String read(File f) throws Exception { return f.exists() ? new String(Files.readAllBytes(f.toPath()), "US-ASCII") : ""; }

    static WidgetModel row(ViewHandler screen, int kind) { return find(screen.getView(), "HMIPlus_Settings_" + kind); }

    static void press(ViewHandler screen, int kind, String button) throws Exception {
        if (!rows(screen).contains(row(screen, kind))) throw new IllegalStateException("row " + kind + " is not on this page");
        tap(find(row(screen, kind), button));
    }

    /** Chooses an entry of a drop-down list, the way the list does it for its cloned rows. */
    static void choose(ViewHandler screen, int kind, int index) throws Exception {
        ListItemModel item = (ListItemModel) find(screen.getView(), "HMIPlus_Settings_" + kind + "_Option");
        ((de.vw.mib.widgets.AbstractTemplateList) item.getParent()).getListItemTransfer().transferData(item, 0, index);
        tap(find(item, "HMIPlus_Button"));
    }

    /** Opens every list of this page with its row at every height, the way a tap does, and looks where the factory puts it. */
    static final List<de.vw.mib.animation.animations.Animation> MOVING = new ArrayList<>();
    static long clock = 1000;
    static int moved;

    /** Drop-downs unfold on the unit. Without this clock they would open at once, and a wrong place during the movement stays hidden. */
    static void animate() {
        de.vw.mib.widgets.internal.ServiceManager.animationManager = mock(de.vw.mib.animation.control.AnimationManager.class, (m, a) -> {
            de.vw.mib.animation.animations.Animation one = a != null && a.length > 0 && a[0] instanceof de.vw.mib.animation.animations.Animation ? (de.vw.mib.animation.animations.Animation) a[0] : null;
            if (one == null) return PASS;
            if (m.getName().equals("startAnimation")) {
                MOVING.remove(one);
                MOVING.add(one);
                one.start(clock);
            } else if (m.getName().equals("stopAnimation") && MOVING.remove(one)) one.stop();
            return null;
        });
    }

    static void finish() {
        for (int frame = 0; frame < 100 && !MOVING.isEmpty(); frame++) {
            clock += 40;
            for (de.vw.mib.animation.animations.Animation one : new ArrayList<>(MOVING)) {
                if (!MOVING.contains(one)) continue;
                moved++;
                ((de.vw.mib.animation.animations.AbstractAnimation) one).animate(clock, 40);
                if (one.isStopped()) MOVING.remove(one);
            }
        }
        for (de.vw.mib.animation.animations.Animation one : new ArrayList<>(MOVING)) if (MOVING.remove(one)) one.stop();
    }

    static void lists(ViewHandler screen) throws Exception {
        animate();
        moved = 0;
        Method layout = de.vw.mib.widgets.DropDown.class.getDeclaredMethod("updateLayout");
        layout.setAccessible(true);
        WidgetListModel page = (WidgetListModel) find(screen.getView(), "WidgetList");
        int bar = 512, opened = 0, lowest = 0;
        String wrong = "";
        for (WidgetModel row : rows(screen)) {
            WidgetModel button = find(row, "HMIPlus_DropDownButton");
            if (!(button instanceof DropDownButtonModel) || ((DropDownButtonModel) button).get_dropDownRef() == null) continue;
            DropDownModel list = ((DropDownButtonModel) button).get_dropDownRef();
            if (!list.get_name().startsWith("HMIPlus_DropDown")) continue;
            opened++;
            int home = row.get_y(), start = button.getAbsY() - home;
            for (int y = page.getAbsY(); y < bar; y += 13) {
                row.set_y(y - start);
                tap(button);
                ((de.vw.mib.widgets.controller.DropDownButtonController) button.getController()).fire_openDropDown();
                finish();
                int top = list.getAbsY(), bottom = top + list.get_height();
                layout.invoke(list); // a later layout has to leave it in the same place
                finish();
                if (list.getAbsY() != top || list.get_height() <= 0) wrong += " " + list.get_name() + " moved " + top + ">" + list.getAbsY();
                lowest = Math.max(lowest, bottom);
                if (button.getAbsY() != y || !list.is_visible() || top < 0 || bottom > bar + 4) wrong += " " + list.get_name() + " row " + button.getAbsY() + " list " + top + "-" + bottom;
                ((de.vw.mib.widgets.controller.DropDownButtonController) button.getController()).fire_closeDropDown();
                finish();
            }
            row.set_y(home);
        }
        check(opened > 0 && wrong.isEmpty(), opened + " lists open between the top and the button bar from every height, after " + moved + " animation steps (lowest " + lowest + ")" + (wrong.length() > 600 ? wrong.substring(0, 600) : wrong));
    }

    static void back(ViewHandler screen) throws Exception {
        WidgetModel b = find(screen.getView(), "HMIPlus_Category_Back");
        if (!b.is_visible()) throw new IllegalStateException("no back button");
        tap(b);
    }

    static List<WidgetModel> rows(ViewHandler screen) {
        List<WidgetModel> r = new ArrayList<>();
        for (WidgetModel w : ((ContainerModel) find(screen.getView(), "WidgetList")).getChildren())
            if (w instanceof ListItemModel && w.is_availableInVariant()) r.add(w);
        return r;
    }

    /** -Ddraw=FOLDER: a plain drawing of each page in the screen's real size, to check that everything fits. */
    static void draw(ViewHandler screen, File folder) throws Exception {
        List<WidgetModel> rows = rows(screen);
        int height = 160;
        for (WidgetModel w : rows) height += w.get_height() + 4;
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(1280, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = image.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        java.awt.Font font = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, new File(folder, "font.ttf"));
        draw(g, font, find(screen.getView(), "headline"), 0, 0);
        int y = 150;
        for (WidgetModel w : rows) {
            g.setColor(new java.awt.Color(0x303030));
            g.drawRect(66, y, w.get_width(), w.get_height());
            draw(g, font, w, 66, y - w.get_y());
            y += w.get_height() + 4;
        }
        String title = text(find(screen.getView(), "headline")).replaceAll("[^A-Za-z]+", "_");
        javax.imageio.ImageIO.write(image, "png", new File(folder, title + ".png"));
    }

    static void draw(java.awt.Graphics2D g, java.awt.Font font, WidgetModel w, int x, int y) {
        if (!w.is_visible() || !w.is_availableInVariant()) return;
        x += w.get_x();
        y += w.get_y();
        if (w instanceof AbstractButtonModel && w.get_name().startsWith("Pixel")) { g.setColor(java.awt.Color.DARK_GRAY); g.drawRect(x, y, w.get_width(), w.get_height()); }
        if (w instanceof SliderModel) { g.setColor(java.awt.Color.ORANGE); g.drawRect(x, y + w.get_height() / 2 - 2, w.get_width(), 4); }
        if (w instanceof TextAreaModel && !((TextAreaModel) w).get_text().isEmpty()) {
            TextAreaModel t = (TextAreaModel) w;
            float size = t.get_font() == null || t.get_font().getSize() < 5 ? 30 : t.get_font().getSize();
            g.setFont(font.deriveFont(size));
            int wide = g.getFontMetrics().stringWidth(t.get_text());
            boolean fits = wide <= t.get_width();
            g.setColor(new java.awt.Color(0x404060));
            g.drawRect(x, y, t.get_width(), t.get_height());
            g.setColor(fits ? java.awt.Color.WHITE : java.awt.Color.RED);
            int left = t.get_alignmentHorizontal() == AbstractTextModel.ALIGNMENTHORIZONTAL_CENTER ? (t.get_width() - wide) / 2 : t.get_alignmentHorizontal() == AbstractTextModel.ALIGNMENTHORIZONTAL_LEFT ? 0 : t.get_width() - wide;
            g.drawString(t.get_text(), x + left, y + t.get_height() / 2 + size / 3);
            if (!fits) System.out.println("  TOO WIDE by " + (wide - t.get_width()) + ": " + t.get_text());
        }
        if (w instanceof ContainerModel) for (WidgetModel c : ((ContainerModel) w).getChildren()) draw(g, font, c, x, y);
    }

    static void show(ViewHandler screen) throws Exception {
        if (System.getProperty("draw") != null) draw(screen, new File(System.getProperty("draw")));
        System.out.println("  page: " + text(find(screen.getView(), "headline")));
        for (WidgetModel w : rows(screen)) System.out.println("    " + w.get_name() + ": " + text(w));
    }

    public static void main(String[] args) throws Exception {
        int skin = Integer.parseInt(args[1]);
        Files.deleteIfExists(Paths.get(System.getProperty("moi3.homepage.settings.file").replace(".off", ".tiles"))); // of the run before
        String language = args.length > 2 ? args[2] : "en_GB";
        File folder = Files.createTempDirectory("page").toFile();
        File values = new File(folder, "settings/cluster-map.ini"), sources = new File(folder, "settings/map-sources.ini");
        File active = new File(folder, "cluster.ini"), area = new File(folder, "settings/aa-area.off");
        Files.copy(Paths.get(System.getProperty("cluster.ini")), active.toPath());
        System.setProperty("moi3.cluster.settings.file", values.getPath());
        System.setProperty("moi3.cluster.config.file", active.getPath());
        System.setProperty("moi3.aaarea.settings.file", area.getPath());
        File ready = new File(folder, "ready"), fps = new File(folder, "settings/cluster-quality.profile"), selection = new File(folder, "settings/map-selection.ini"), carplay = new File(folder, "settings/carplay.ini");
        System.setProperty("moi3.carplay.ready.file", ready.getPath());
        File theme = new File(folder, "settings/tile-theme.properties");
        System.setProperty("moi3.tile.theme.file", theme.getPath());
        System.setProperty("moi3.shiftlight.settings.file", new File(folder, "settings/shift-light.properties").getPath());
        System.setProperty("moi3.oncar", "true");
        services(new File(System.getProperty("main.jar")));
        de.vw.mib.widgets.internal.ServiceManager.bundleContext = mock(org.osgi.framework.BundleContext.class, (m, a) -> {
            if (m.getName().equals("getServiceReference")) return mock(org.osgi.framework.ServiceReference.class, (n, b) -> n.getName().equals("toString") ? a[0] : PASS);
            if (!m.getName().equals("getService")) return PASS;
            if (a[0].toString().endsWith("ConfigurationManager")) return mock(de.vw.mib.configuration.ConfigurationManager.class, (n, b) -> n.getName().equals("getCurrentGuiLanguage") ? language : PASS);
            return PASS;
        });
        LocalViewHandlerFactory factory = factory(new File(args[0]), skin);
        ViewHandler menu = factory.createViewHandler("Ssm"), screen = factory.createViewHandler("Ssd");
        for (ViewHandler v : new ViewHandler[]{menu, screen}) {
            v.create();
            v.setup();
        }
        System.out.println("skin " + skin);
        check(find(menu.getView(), "HMIPlus_Entry") != null, "HMI+ entry in System settings");
        check(find(screen.getView(), "HMIPlus_Settings_501") != null, "HMI+ rows in the Screen settings");
        int factoryRows = rows(screen).size();
        menu.init(true);
        menu.activate();
        second();
        tap(find(find(menu.getView(), "HMIPlus_Entry"), "HMIPlus_Button"));
        screen.init(true);
        screen.activate();
        second();
        show(screen);
        check(rows(screen).size() == 5, "home page: display, maps, vehicle, updates, credits");
        File hidden = new File(System.getProperty("moi3.homepage.settings.file"));
        press(screen, 500, "HMIPlus_Button");
        show(screen);
        check(rows(screen).size() == 12, "display page: the switch of the HMI+ pages, appearance, shift light and nine tiles");
        File tiles = new File(hidden.getPath().replace(".off", ".tiles"));
        press(screen, 594, "HMIPlus_DropDownButton");
        show(screen);
        check(rows(screen).size() == 4, "page of tile 4: content, style, background, colour");
        press(screen, 573, "HMIPlus_DropDownButton");
        show(screen);
        check(rows(screen).size() == 23 && ((AbstractButtonModel) find(row(screen, 881), "HMIPlus_Button")).is_activated(), "content of tile 4: off and 22 tiles");
        press(screen, 892, "HMIPlus_Button");
        check(rows(screen).size() == 23 && ((AbstractButtonModel) find(row(screen, 892), "HMIPlus_Button")).is_activated()
            && !((AbstractButtonModel) find(row(screen, 881), "HMIPlus_Button")).is_activated(), "the page stays open and the mark moves");
        back(screen);
        check(text(row(screen, 573)).split(" \\| ").length == 2, "on the page of tile 4: " + text(row(screen, 573)));
        back(screen);
        check(read(tiles).startsWith("sport,engine,monitor,hv-battery,off,off,off,off,off\nstyle=bar\n"), "tile 4: saved as " + read(tiles).trim());
        check(text(row(screen, 594)).split(" \\| ").length == 2, "tile 4: " + text(row(screen, 594)));
        press(screen, 593, "HMIPlus_DropDownButton");
        show(screen);
        press(screen, 573, "HMIPlus_DropDownButton");
        show(screen);
        check(((AbstractButtonModel) find(row(screen, 884), "HMIPlus_Button")).is_activated() && !((AbstractButtonModel) find(row(screen, 892), "HMIPlus_Button")).is_activated(), "content of tile 3: " + text(find(screen.getView(), "headline")));
        press(screen, 899, "HMIPlus_Button");
        back(screen);
        show(screen);
        check(rows(screen).size() == 6, "a signal scope has its signals and time window: " + text(row(screen, 571)) + ", " + text(row(screen, 572)));
        press(screen, 571, "HMIPlus_DropDownButton");
        show(screen);
        check(rows(screen).size() == 18 && ((AbstractButtonModel) find(row(screen, 801), "HMIPlus_Button")).is_activated(), "signals of the scope, the engine speed at first");
        press(screen, 806, "HMIPlus_Button");
        back(screen);
        lists(screen);
        choose(screen, 574, 2);
        check(read(tiles).contains("\nsignals=all,all,speed,all") && read(theme).contains("scope.seconds=60"), "signal and time window: saved; " + text(row(screen, 571)) + ", " + text(row(screen, 574)));
        press(screen, 573, "HMIPlus_DropDownButton");
        press(screen, 900, "HMIPlus_Button");
        back(screen);
        show(screen);
        check(rows(screen).size() == 3, "a photo tile has its time per photo: " + text(row(screen, 575)));
        press(screen, 573, "HMIPlus_DropDownButton");
        press(screen, 884, "HMIPlus_Button");
        back(screen);
        back(screen);
        check(rows(screen).size() == 12, "back button: display page");
        press(screen, 594, "HMIPlus_DropDownButton");
        lists(screen);
        choose(screen, 567, 1);
        second();
        show(screen);
        check(rows(screen).size() == 5, "tile theme of tile 4: " + text(row(screen, 567)) + ", and now it has a dial face");
        press(screen, 568, "HMIPlus_DropDownButton");
        show(screen);
        int faces = rows(screen).size();
        check(faces == 20 || faces == 4, "dial faces: " + (faces - 1));
        press(screen, 681 + 3, "HMIPlus_Button");
        back(screen);
        press(screen, 569, "HMIPlus_DropDownButton");
        show(screen);
        check(rows(screen).size() == (faces == 20 ? 12 : 10) && ((AbstractButtonModel) find(row(screen, 720), "HMIPlus_Button")).is_activated(), "background of tile 4: like all tiles at first");
        press(screen, 726, "HMIPlus_Button");
        back(screen);
        press(screen, 570, "HMIPlus_DropDownButton");
        show(screen);
        check(rows(screen).size() == 8, "colour of tile 4");
        press(screen, 762, "HMIPlus_Button");
        back(screen);
        check(read(tiles).contains("backgrounds=all,all,all,copper,all") && read(tiles).contains("bars=all,all,all,red,all") && read(tiles).contains("styles=all,all,all,dial,all") && read(tiles).contains("faces=all,all,all,black-tint,all"), "look of tile 4: saved; " + text(row(screen, 567)) + ", " + text(row(screen, 568)) + ", " + text(row(screen, 569)) + ", " + text(row(screen, 570)));
        back(screen);
        check(rows(screen).size() == 12, "display page after the colours of a tile");
        press(screen, 7, "HMIPlus_Button");
        show(screen);
        check(rows(screen).size() == 7, "appearance page: style, face, background, colour, ticks, values, min/max");
        lists(screen);
        choose(screen, 560, 1);
        check(read(tiles).contains("\nstyle=ring\n"), "tile theme of all tiles: " + text(row(screen, 560)));
        choose(screen, 560, 2);
        choose(screen, 5, 1);
        press(screen, 563, "HMIPlus_DropDownButton");
        show(screen);
        check(rows(screen).size() == 7, "colour of all tiles");
        press(screen, 764, "HMIPlus_Button");
        back(screen);
        press(screen, 3, "HMIPlus_Button");
        press(screen, 6, "HMIPlus_Button");
        String look = read(theme);
        check(look.contains("tickMode=1") && look.contains("needleColor=4") && look.contains("showDialValues=false") && look.contains("showGaugeMinMax=false"), "ticks, colour, values and min/max: saved; row " + text(row(screen, 563)));
        press(screen, 562, "HMIPlus_DropDownButton");
        show(screen);
        check(rows(screen).size() == (faces == 20 ? 11 : 9), "background page");
        press(screen, 724, "HMIPlus_Button");
        check(read(tiles).contains("sport,engine,monitor,hv-battery,") && read(tiles).contains("background=dark-purple"), "background: saved with the tiles");
        back(screen);
        check(text(row(screen, 562)).split(" \\| ").length == 2 && rows(screen).size() == 7, "back on the appearance page: " + text(row(screen, 562)));
        back(screen);
        press(screen, 13, "HMIPlus_Button");
        show(screen);
        check(rows(screen).size() == 2, "shift light page: yellow and red");
        back(screen);
        check(rows(screen).size() == 12, "display page again");
        press(screen, 590, "HMIPlus_Button");
        check(hidden.exists(), "HMI+ page off: saved");
        check(!row(screen, 594).is_enabled(), "tiles are grey while the pages are off");
        press(screen, 590, "HMIPlus_Button");
        check(!hidden.exists(), "HMI+ page on again");
        back(screen);
        press(screen, 501, "HMIPlus_Button");
        show(screen);
        check(rows(screen).size() == 3, "maps page: sources, Android Auto settings");
        choose(screen, 117, 0);
        check(read(sources).contains("cluster=native_navigation"), "map source: factory navigation");
        second();
        check(!row(screen, 139).is_enabled(), "Android Auto settings are grey with the factory map");
        choose(screen, 117, 1);
        check(read(sources).contains("cluster=android_auto"), "map source: Android Auto");
        choose(screen, 118, 1);
        check(read(sources).contains("navigation_tile=android_auto"), "home screen map tile: Android Auto");
        choose(screen, 118, 0);
        check(read(sources).contains("navigation_tile=native_navigation"), "home screen map tile: factory navigation");
        second();
        press(screen, 139, "HMIPlus_Button");
        second();
        show(screen);
        check(rows(screen).size() == 20, "Android Auto page (" + rows(screen).size() + " rows)");
        press(screen, 138, "HMIPlus_Button");
        check(area.exists(), "full-screen Android Auto off: saved");
        press(screen, 138, "HMIPlus_Button");
        check(!area.exists(), "full-screen Android Auto on again");
        File density = new File(area.getPath().replace(".off", ".dpi"));
        String dpi = text(row(screen, 137));
        press(screen, 137, "PixelPlus");
        press(screen, 137, "PixelPlus");
        check(dpi.contains("203 dpi") && read(density).equals("210\n"), "Android Auto DPI: " + dpi + " to " + text(row(screen, 137)));
        press(screen, 137, "PixelMinus");
        press(screen, 137, "PixelMinus");
        check(read(density).equals("203\n"), "Android Auto DPI back to 203");
        check(text(row(screen, 122)).contains("30 fps"), "frame rate: 30 fps at first (" + text(row(screen, 122)) + ")");
        choose(screen, 122, 1);
        second();
        check(read(fps).equals("720 20\n") && text(row(screen, 122)).contains("20 fps"), "frame rate 20 fps: saved");
        String before = text(row(screen, 103));
        press(screen, 103, "PixelPlus");
        check(read(values).contains("offset_y=-23"), "vertical position + : saved (" + before + " -> " + text(row(screen, 103)) + ")");
        press(screen, 103, "PixelMinus");
        check(read(values).contains("offset_y=-24"), "vertical position - : saved");
        SliderModel slider = (SliderModel) find(row(screen, 104), "PixelSlider");
        boolean apart = true;
        for (String name : new String[]{"PixelMinus", "PixelPlus"}) {
            WidgetModel key = find(row(screen, 104), name), sign = find(row(screen, 104), name + "Label");
            apart &= !sign.is_layoutable() && sign.get_x() >= key.get_x() && sign.get_x() + sign.get_width() <= key.get_x() + key.get_width();
            apart &= key.get_x() + key.get_width() <= slider.get_x() || key.get_x() >= slider.get_x() + slider.get_width();
            for (WidgetModel part : ((ContainerModel) key).getChildren()) apart &= part.get_width() <= key.get_width() && part.get_height() <= key.get_height();
        }
        check(apart, "minus and plus with their pictures stay clear of the slider");
        Field f = de.vw.mib.widgets.controller.AbstractWidgetController.class.getDeclaredField("outEventListeners");
        f.setAccessible(true);
        for (de.vw.mib.collections.copyonwrite.CowList<?> l = (de.vw.mib.collections.copyonwrite.CowList<?>) f.get(slider.getController()); l.size() > 0; l = l.tail()) {
            ((de.vw.mib.widgets.event.OutEventListener) l.head()).outIntegerEventFired("valueChanged", 40);
            check(read(values).contains("margin_top=0"), "dragging does not save yet");
            ((de.vw.mib.widgets.event.OutEventListener) l.head()).outHMIEventFired("released");
        }
        check(read(values).contains("margin_top=40"), "top margin saved on release");
        press(screen, 100, "HMIPlus_Button");
        check(read(values).contains("hide_turn_card=false"), "hide turn card off");
        second();
        System.out.println("  status: " + text(row(screen, 115)));
        choose(screen, 111, 3);
        check(read(values).contains("stall_timeout_seconds=5"), "drop-down list: stall timeout 5 s");
        press(screen, 119, "HMIPlus_DropDownButton");
        check(new File(folder, "settings/cluster-map.restart").exists(), "restart of the cockpit map requested");
        Files.copy(values.toPath(), Paths.get(System.getProperty("saved")), StandardCopyOption.REPLACE_EXISTING);
        lists(screen);
        choose(screen, 116, 1);
        check(read(values).contains("margin_top=0") && read(values).contains("hide_turn_card=true"), "reset to the defaults");
        check(values.length() <= 1023, "settings file fits the renderer's limit (" + values.length() + " bytes)");
        back(screen);
        check(rows(screen).size() == 3, "back to the maps page");
        ready.createNewFile();
        back(screen);
        press(screen, 501, "HMIPlus_Button");
        second();
        check(rows(screen).size() == 4 && !row(screen, 140).is_enabled(), "CarPlay settings appear when the CarPlay service runs, grey until it is the source");
        choose(screen, 117, 2);
        check(read(selection).contains("cluster=carplay") && read(sources).contains("cluster=android_auto"), "map source: Apple CarPlay, in its own file");
        second();
        press(screen, 140, "HMIPlus_Button");
        second();
        show(screen);
        check(rows(screen).size() == 9 && row(screen, 148) == null, "CarPlay page without the reconnect row (" + rows(screen).size() + " rows)");
        lists(screen);
        choose(screen, 143, 1);
        choose(screen, 150, 0);
        check(read(carplay).contains("preset=0") && read(carplay).contains("scene=map,"), "CarPlay view and safe area: saved");
        back(screen);
        choose(screen, 117, 1);
        check(read(selection).contains("cluster=android_auto"), "map source back to Android Auto");
        back(screen);
        for (int page : new int[]{502, 503, 506}) {
            press(screen, page, "HMIPlus_Button");
            second();
            show(screen);
            check(!rows(screen).isEmpty(), "page " + page + " opens");
            back(screen);
        }
        screen.deactivate();
        screen.deinit();
        screen.init(true);
        screen.activate();
        second();
        check(rows(screen).size() == factoryRows && row(screen, 501).is_availableInVariant() == false, "Screen settings opened normally: " + factoryRows + " factory rows, nothing of HMI+");
        check(!find(screen.getView(), "HMIPlus_Category_Back").is_visible(), "factory back button");
        for (ViewHandler v : new ViewHandler[]{screen, menu}) {
            v.deactivate();
            v.deinit();
            v.teardown();
            v.destroy();
        }
        check(errors == 0, "no errors reported to the HMI (" + errors + ")");
        System.out.println("RESULT skin " + skin + " " + language + ": " + (failed == 0 ? "all passed" : failed + " FAILED"));
        System.exit(failed == 0 ? 0 : 1);
    }
}

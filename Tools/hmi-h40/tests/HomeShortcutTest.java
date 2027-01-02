package moi3.performance;

import de.vw.mib.app.appadapter.AppAdapterSystemServices;
import de.vw.mib.app.framework.assembly.*;
import de.vw.mib.appadapter.seat_menubar.dependecies.DependencyProvider;
import de.vw.mib.appadapter.seat_menubar.hmiList.AppBarListItem;
import de.vw.mib.appadapter.seat_menubar.hmiList.HMIListManager;
import de.vw.mib.appadapter.seat_menubar.services.appBar.AppBarModelApiServiceImpl;
import de.vw.mib.appadapter.seat_menubar.services.appBar.AppBarPersistanceCommunicator;
import de.vw.mib.appadapter.seat_menubar.services.globalProperties.GlobalProperties;
import de.vw.mib.appadapter.seat_menubar.services.views.ViewManagerService;
import de.vw.mib.appadapter.seat_menubar.utils.SeatLogger;
import de.vw.mib.asl.clientapi.ASLClientAPI;
import de.vw.mib.cio.*;
import de.vw.mib.cio.framework.CioVisualizationService;
import de.vw.mib.cio.framework.diag.CioDiagListener;
import de.vw.mib.event.dispatcher.FrameworkEventDispatcher;
import de.vw.mib.graphics.image.spi.*;
import de.vw.mib.log4mib.Logger;
import de.vw.mib.view.internal.LocalViewHandlerFactory;
import de.vw.mib.viewmanager.internal.ViewHandler;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Consumer;
import org.osgi.framework.*;

/** Registers the HMI+ button with the real button service of the factory, puts it in the real bar with the + button, restarts and taps it. */
public final class HomeShortcutTest {
    interface Call { Object call(Method method, Object[] args) throws Throwable; }
    static final Object PASS = new Object();
    static Method mock;
    static int failed;

    static void check(boolean ok, String what) {
        if (!ok) failed++;
        System.out.println((ok ? "  ok    " : "  FAIL  ") + what);
    }

    @SuppressWarnings("unchecked") static <T> T mock(Class<T> type, Call special) {
        Object plain = type.isInterface() ? plain(type) : null;
        return (T) Proxy.newProxyInstance(HomeShortcutTest.class.getClassLoader(), new Class<?>[]{type}, (p, m, a) -> {
            Object result = special.call(m, a);
            return result != PASS ? result : m.invoke(plain, a);
        });
    }
    static <T> T plain(Class<T> type) {
        try { return type.cast(mock.invoke(null, type)); } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
    }
    static Object make(String type, Object... args) throws Exception {
        for (Constructor<?> c : Class.forName(type).getDeclaredConstructors()) if (c.getParameterCount() == args.length) { c.setAccessible(true); return c.newInstance(args); }
        throw new NoSuchMethodException(type);
    }
    static void call(Object target, String name, Object arg) throws Exception {
        for (Method m : target.getClass().getDeclaredMethods()) if (m.getName().equals(name) && m.getParameterCount() == 1) { m.setAccessible(true); m.invoke(target, arg); }
    }

    /** What the persistence keeps over a restart. */
    static long[] saved;

    /** One run of the HMI: the services of the buttons and the bar. */
    static final class Run {
        final Map<String, Object> services = new HashMap<>();
        final CioDictionary dictionary;
        final CioDispatcher dispatcher;
        final Object accessor;
        final List<String> dispatched = new ArrayList<>();
        List<CioIntent> offered = new ArrayList<>();
        List<CioIntent> bar = new ArrayList<>();
        final AppBarModelApiServiceImpl service;
        Consumer<ASLClientAPI.LongList> order;

        Run() throws Exception {
            Logger logger = plain(Logger.class);
            de.vw.mib.configuration.ConfigurationManager configuration = plain(de.vw.mib.configuration.ConfigurationManager.class);
            CioIntentClassData[] classes = Arrays.stream(new String[]{"MenuAction", "ShowContent", "PlusButtonSEATMenuBar"}).map(name -> mock(CioIntentClassData.class, (m, a) -> m.getReturnType() == String.class ? name : PASS)).toArray(CioIntentClassData[]::new);
            AppDefinitionDataProvider known = mock(AppDefinitionDataProvider.class, (m, a) -> m.getName().equals("getCioIntentClasses") ? classes : PASS);
            dictionary = (CioDictionary) make("de.vw.mib.cio.internal.Dictionary", logger, known, configuration);
            Object ids = make("de.vw.mib.cio.internal.IdService");
            CioFactory factory = (CioFactory) make("de.vw.mib.cio.internal.Factory", logger, configuration, dictionary, ids);
            CioVisualizationService looks = mock(CioVisualizationService.class, (m, a) -> m.getName().equals("getVisualization") ? CioIntentVisualizationImpl.DEFAULT : PASS);
            accessor = make("de.vw.mib.cio.internal.ScriptWidgetService", logger, dictionary, looks, plain(FrameworkEventDispatcher.class), plain(CioDiagListener.class), ids);
            call(factory, "injectAppDefinitionFactory", mock(de.vw.mib.cio.app.framework.AppDefinitionFactory.class, (m, a) -> null));
            call(factory, "injectScriptWidgetService", accessor);
            dispatcher = (CioDispatcher) make("de.vw.mib.cio.internal.Dispatcher", logger);
            CioExecutor screens = mock(CioExecutor.class, (m, a) -> { if (m.getName().equals("execute")) dispatched.add(((CioIntent) a[0]).getUsage()); return m.getReturnType() == boolean.class ? false : null; });
            factory.createCio("SystemSettings", "SystemSettings").setCioName("Content").setCioIntentName("Setup").register("ShowContent", "HMI_SYSTEMSETUP", screens);
            factory.createCio("SEAT-MenuBar", "SEAT-MenuBar").setCioName("Plus").setCioIntentName("SEAT-PlusButtonMenuBar").register("PlusButtonSEATMenuBar", screens);
            factory.createCio("Phone", "Phone").setCioName("Phone").setCioIntentName("PhoneButton").register("MenuAction", "SEAT-MenuBar", screens);
            services.put(CioFactory.class.getName(), factory);
            services.put(CioDictionary.class.getName(), dictionary);
            services.put(CioDispatcher.class.getName(), dispatcher);
            AppAdapterSystemServices system = mock(AppAdapterSystemServices.class, (m, a) -> m.getName().equals("getCioDictionary") ? dictionary : m.getName().equals("getCioDispatcher") ? dispatcher : PASS);
            GlobalProperties screen = mock(GlobalProperties.class, (m, a) -> m.getName().equals("getBankSize") ? GlobalProperties.BankSize.NORMAL : m.getReturnType() == String.class ? "" : PASS);
            SeatLogger quiet = plain(SeatLogger.class);
            AppBarPersistanceCommunicator keep = new AppBarPersistanceCommunicator() {
                public void subscribeToAppBarOrder(Consumer<ASLClientAPI.LongList> listener) { order = listener; if (saved != null) order.accept(list(saved)); }
                public void setAppBar(List<Long> chosen) { saved = chosen.stream().mapToLong(Long::longValue).toArray(); if (order != null) order.accept(list(saved)); }
            };
            DependencyProvider parts = new DependencyProvider() {
                public AppAdapterSystemServices systemServices() { return system; }
                public Logger logger() { return logger; }
                @Override public generated.de.vw.mib.appadapter.seatmenubar.AppBarModelApiCallback appBarCallback() { return plain(generated.de.vw.mib.appadapter.seatmenubar.AppBarModelApiCallback.class); }
                @Override public <T extends ASLClientAPI> T getApi(Class<T> type) { return plain(type); }
                @Override public SeatLogger seatLogger(String prefix) { return quiet; }
                @Override public SeatLogger seatLogger() { return quiet; }
                @Override public AppBarPersistanceCommunicator appBarPresistanceComunicator() { return keep; }
                @Override public HMIListManager hmiListManager(GlobalProperties p) {
                    return new HMIListManager(this, p) {
                        @Override public void setReady() {}
                        @Override public void notifyEditMenuList(List<CioIntent> buttons) { offered = new ArrayList<>(buttons); }
                        @Override public void notifyAppBarList(List<AppBarListItem> items) { bar = new ArrayList<>(); for (AppBarListItem item : items) bar.add(item.getCioIntent().get()); }
                    };
                }
            };
            service = new AppBarModelApiServiceImpl(parts, mock(ViewManagerService.class, (m, a) -> { if (m.getName().equals("openAppContext")) { dispatcher.dispatch((CioIntent) a[0]); return null; } return PASS; }), screen);
        }
        void ready() throws Exception {
            Method ready = AppBarModelApiServiceImpl.class.getDeclaredMethod("onReady");
            ready.setAccessible(true);
            ready.invoke(service);
        }
        int place() { for (int i = 0; i < bar.size(); i++) if (bar.get(i).getCioIntentName().equals("HMIPlus")) return i; return -1; }
    }
    static ASLClientAPI.LongList list(long[] values) { return mock(ASLClientAPI.LongList.class, (m, a) -> {
        switch (m.getName()) { case "size": return values.length; case "isEmpty": return values.length == 0; case "get": return values[(Integer) a[0]]; case "toArray": return values.clone(); default: return PASS; } }); }

    static Run current;
    static void shortcutAgain() throws Exception {
        for (String name : new String[]{"done", "tries"}) { Field f = HomeShortcut.class.getDeclaredField(name); f.setAccessible(true); if (f.getType() == int.class) f.setInt(null, 0); else f.setBoolean(null, false); }
    }

    public static void main(String[] args) throws Exception {
        Class<?> screens = Class.forName("SettingsPageTest");
        mock = screens.getDeclaredMethod("mock", Class.class);
        mock.setAccessible(true);
        Method start = screens.getDeclaredMethod("services", File.class), factory = screens.getDeclaredMethod("factory", File.class, int.class);
        start.setAccessible(true);
        factory.setAccessible(true);
        start.invoke(null, new File(System.getProperty("main.jar")));
        List<Runnable> timers = new ArrayList<>();
        FrameworkEventDispatcher now = mock(FrameworkEventDispatcher.class, (m, a) -> { if (m.getName().equals("invoke")) { ((Runnable) a[0]).run(); return null; } return PASS; });
        de.vw.mib.asl.framework.internal.framework.ServiceManager.timerManager = mock(de.vw.mib.timer.TimerManager.class, (m, a) -> {
            if (!m.getName().equals("createTimer")) return PASS;
            Runnable job = (Runnable) Arrays.stream(a).filter(Runnable.class::isInstance).findFirst().get();
            return mock(de.vw.mib.timer.Timer.class, (n, b) -> { if (n.getName().equals("start")) timers.add(job); if (n.getName().equals("stop")) timers.remove(job); return PASS; });
        });
        de.vw.mib.widgets.internal.ServiceManager.bundleContext = mock(BundleContext.class, (m, a) -> {
            if (m.getName().equals("getServiceReference") && a[0] instanceof String) return current.services.containsKey(a[0]) ? mock(ServiceReference.class, (n, b) -> n.getName().equals("toString") ? a[0] : PASS) : null;
            return m.getName().equals("getService") ? current.services.get(a[0].toString()) : PASS;
        });

        current = new Run();
        current.services.put(FrameworkEventDispatcher.class.getName(), now);
        saved = new long[]{current.dictionary.getCioIntent("MenuAction", "SEAT-MenuBar").getCioIntentId()};
        current.ready();
        HomeShortcut.tick();
        check(current.offered.isEmpty(), "waits for the last factory service");
        current.services.put(CioVisualizationAccessor.class.getName(), current.accessor);
        HomeShortcut.tick();
        check(current.offered.size() == 1 && current.offered.get(0).getCioIntentName().equals("HMIPlus"), "the + button offers HMI+ once");
        check(current.place() < 0 && current.bar.size() > 2, "the bar does not change by itself: " + names());
        for (CioIntent button : current.dictionary.getCioIntents("MenuAction")) if (button.getCioIntentName().equals("HMIPlus")) {
            // The address as the button widget of the factory asks for it.
            org.dsi.ifc.global.ResourceLocator asked = de.vw.mib.widgets.image.ResourceUtil.appendImageInfoAsQueryParams(
                ((de.vw.mib.cio.framework.ScriptWidgetCioService) current.accessor).getResourceLocator(button.getCioIntentId()), 162, 104, true);
            String icon = ((de.vw.mib.properties.values.ResourceDescriptor) asked).getUri();
            check(icon.contains("?width="), "asked for " + icon);
            ImageSPI loader = de.vw.mib.graphics.image.internal.ServiceManager.imageSPI;
            NativeImageHeader header = loader.getImageHeaderFromURI(icon);
            NativeImage picture = loader.loadImageFromURI(icon, 1, null);
            check(((de.vw.mib.cio.framework.ScriptWidgetCioService) current.accessor).getText(button.getCioIntentId()).equals("HMI+") && picture.width == (button.getUsage().endsWith("Bar") ? 162 : 107) && header.width == picture.width, button.getUsage() + ": name and picture " + picture.width + "x" + picture.height);
        }
        current.service._mda_replaceMenuBarItem(0, 2);
        check(current.place() == 2, "chosen for the third place: " + names());

        current = new Run();
        current.services.put(FrameworkEventDispatcher.class.getName(), now);
        current.services.put(CioVisualizationAccessor.class.getName(), current.accessor);
        current.ready();
        shortcutAgain();
        HomeShortcut.tick();
        check(current.place() == 2, "same place after a restart: " + names());

        LocalViewHandlerFactory views = (LocalViewHandlerFactory) factory.invoke(null, new File(args[0]), 1);
        ViewHandler menu = views.createViewHandler("Ssm"), screen = views.createViewHandler("Ssd");
        for (ViewHandler view : new ViewHandler[]{menu, screen}) { view.create(); view.setup(); }
        current.service._mda_openedAppContext(2);
        check(current.dispatched.equals(Arrays.asList("HMI_SYSTEMSETUP")) && timers.size() == 1, "a tap opens the System settings of the factory");
        timers.get(0).run();
        check(timers.size() == 1, "waits until they are there");
        menu.init(true);
        menu.activate();
        for (int i = 0; i < 5 && !timers.isEmpty(); i++) timers.get(0).run();
        check(timers.isEmpty() && ClusterSettingsNavigation.peekRequest() == ClusterSettingsNavigation.HOME, "goes on to HMI+");
        menu.deactivate();
        screen.init(true);
        screen.activate();
        check(page(screen) == ClusterSettingsNavigation.HOME, "HMI+ page open");
        TileSettingsPanel.showHome();
        current.service._mda_openedAppContext(2);
        timers.get(0).run();
        check(timers.isEmpty() && page(screen) == ClusterSettingsNavigation.HOME, "a tap while HMI+ is open stays on its first page");
        System.out.println("RESULT " + (failed == 0 ? "passed" : failed + " failed"));
        System.exit(failed == 0 ? 0 : 1);
    }
    static int page(ViewHandler screen) throws Exception {
        Method state = TileSettingsPanel.class.getDeclaredMethod("stateOf", de.vw.mib.widgets.models.ViewModel.class);
        state.setAccessible(true);
        Object found = state.invoke(null, screen.getView());
        Field page = found.getClass().getDeclaredField("page");
        page.setAccessible(true);
        return page.getInt(found);
    }
    static List<String> names() { List<String> names = new ArrayList<>(); for (CioIntent one : current.bar) names.add(one.getCioIntentName()); return names; }
}

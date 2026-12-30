package moi3.performance;

import de.vw.mib.viewmanager.internal.ViewHandler;

/** The hook in LocalViewHandlerFactory.createViewHandler, with the H40 home screen besides the settings pages. It never throws. */
public final class SettingsHook {
    private SettingsHook(){}

    public static de.vw.mib.widgets.interfaces.WidgetCloneFactory cloneFactory(de.vw.mib.widgets.interfaces.WidgetCloneFactory factory){
        try{return TileSettingsPanel.cloneFactory(factory);}
        catch(Throwable failure){return factory;}
    }

    public static ViewHandler wrap(ViewHandler handler,String viewPackage,String viewName){
        try{
            HomeMapTile.register(handler,viewPackage,viewName);
            if(HomePage.isTarget(viewPackage,viewName))return HomePage.wrap(handler);
            return SettingsViewHandler.wrap(handler,viewPackage,viewName);
        }catch(Throwable failure){return handler;}
    }
}

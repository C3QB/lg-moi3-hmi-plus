package moi3.performance;

import moi3.i18n.HmiLanguage;

/** The part of PerformanceExtension.tickModules that does not depend on the H42 Home tiles. */
public final class SettingsExtension {
    private SettingsExtension(){}
    public static void tick(){
        StartStopSettings.tick();
        HmiLanguage.tick();
        TileSettingsPanel.tick();
        DialStyles.refreshAmbientColor(HomePageSettings.showsColor(TileThemeSettings.AMBIENT_NEEDLE));
        HomeShortcut.tick();
        HomePage.tick();
    }
}

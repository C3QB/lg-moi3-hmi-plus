package moi3.features;

/** HMI+ settings and vehicle preferences on the H40 HMI, which has no SEAT tile home screen. */
public final class SettingsRuntime {
    static{moi3.performance.HmiLog.install();}
    public static void tick()throws Exception{moi3.performance.HmiLog.attach();moi3.performance.SettingsExtension.tick();}
}

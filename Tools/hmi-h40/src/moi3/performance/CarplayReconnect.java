package moi3.performance;

/** H40 has no reconnectService request. AppConnectAPI.reconnectAppConnectDevice could replace it; not tried, so the row is hidden. */
final class CarplayReconnect {
    private CarplayReconnect(){}
    static boolean available(){return false;}
    static String request(){return "maps.status.restartFailed";}
}

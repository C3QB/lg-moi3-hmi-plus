// Copyright (c) 2026 jilleb, https://github.com/jilleb/lg-moi3-hmi-plus
package moi3.performance;

import de.vw.mib.asl.baseservice.phoneconnectionmanager.PhoneConnectionManagerBaseServiceAPI;
import de.vw.mib.asl.internal.smartphoneintegration.common.DeviceASLExtended;
import de.vw.mib.asl.internal.smartphoneintegration.processor.Processor;
import de.vw.mib.asl.internal.smartphoneintegration.target.HsmTarget;

/** Reconnects the current CarPlay phone through the factory connection manager. */
final class CarplayReconnect {
    private CarplayReconnect(){}
    static boolean available(){return true;}
    static String request(){
        try{
            Processor processor=Processor.getInstance();
            HsmTarget target=processor.getTarget();
            if(target==null||target.getGlobalProperties()==null)return "vehicle.status.temporary";
            DeviceASLExtended device=target.getGlobalProperties().getCurrentConnectedDevice();
            if(device==null)return "vehicle.status.temporary";
            int service=processor.mapTechnologyToServiceType(device.getCurrentConnectedTechnology());
            if(service!=PhoneConnectionManagerBaseServiceAPI.Enumerations.ServiceType.SERVICETYPE_CARPLAY)return "vehicle.status.temporary";
            String id=device.getUniqueDeviceID();
            PhoneConnectionManagerBaseServiceAPI manager=target.getPhoneConnectionManagerBaseService();
            if(manager==null||id==null||id.isEmpty())return "vehicle.status.temporary";
            manager.requests().reconnectService(new PhoneConnectionManagerBaseServiceAPI.Response.Adapter(),id,service);
            return "maps.status.restartRequested";
        }catch(RuntimeException|LinkageError failure){
            System.err.println("[CARPLAY SETTINGS] CarPlay reconnect: "+failure);
            return "maps.status.restartFailed";
        }
    }
}

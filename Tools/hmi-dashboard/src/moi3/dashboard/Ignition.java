package moi3.dashboard;

import de.vw.mib.asl.framework.api.dsiproxy.DSIProxyFactory;
import org.dsi.ifc.base.DSIListener;
import org.dsi.ifc.powermanagement.ClampSignal;
import org.dsi.ifc.powermanagement.DSIPowerManagement;
import org.dsi.ifc.powermanagement.DSIPowerManagementListener;

/** Read-only: whether the ignition is on, the way HMI+ reads it for the driving profile. */
final class Ignition {
    private static final long RETRY_MS=5000;
    private static volatile Boolean on;private static DSIPowerManagement source;private static long tried=Long.MIN_VALUE/2;
    private static final DSIPowerManagementListener listener=new DSIPowerManagementListener() {
        public void updateClampSignal(ClampSignal value,int valid){on=valid==DSIListener.ATTRVALIDFLAG_VALID&&value!=null?Boolean.valueOf(value.clamp15):null;}
        public void asyncException(int code,String message,int request){on=null;}
    };
    private Ignition(){}
    /** Null while unknown. HMI thread. */
    static Boolean on() {
        long now=DashboardScreen.now();
        if(source==null&&now-tried>=RETRY_MS) {
            tried=now;
            try {
                DSIPowerManagement found=(DSIPowerManagement)DSIProxyFactory.getDSIProxyAPI().getDSIProxy().getService(null,DSIPowerManagement.class);
                if(found!=null){found.setNotification(DSIPowerManagement.ATTR_CLAMPSIGNAL,listener);source=found;}
            }catch(Exception|LinkageError error){System.err.println("[DASHBOARD] ignition unavailable: "+error);}
        }
        return on;
    }
}

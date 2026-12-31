package moi3.dashboard;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.carparking.systemstates.CarParkingSystemStatesAPI;
import org.osgi.framework.ServiceReference;

/** Read-only: whether the car shows its parking or camera screen, so that the dashboard can make way at once. */
final class ParkingScreen {
    private static final long RETRY_MS=5000;private static final int ACTIVE=CarParkingSystemStatesAPI.Attributes.IsParkingActivated;
    private static volatile boolean open;private static CarParkingSystemStatesAPI api;private static long tried=Long.MIN_VALUE/2;
    private static final CarParkingSystemStatesAPI.Listener listener=new CarParkingSystemStatesAPI.Listener.Adapter() {
        @Override public void updateIsParkingActivated(boolean valid,boolean active){open=valid&&active;if(open)DashboardModule.cameraOpened();}
    };
    private ParkingScreen(){}
    /** False while unknown, because the dashboard would otherwise never open. */
    static boolean open(){return open;}
    /** HMI thread, on every refresh: watched only while the dashboard is open or about to open. */
    static void watch(boolean wanted) {
        try {
            if(!wanted){if(api!=null){CarParkingSystemStatesAPI old=api;api=null;open=false;old.attributes().unsubscribe(listener,ACTIVE);}return;}
            long now=DashboardScreen.now();if(api!=null||now-tried<RETRY_MS||ServiceManager.bundleContext==null)return;
            tried=now;ServiceReference reference=ServiceManager.bundleContext.getServiceReference(ASLClientAPIRegistry.class.getName());
            ASLClientAPIRegistry registry=reference==null?null:(ASLClientAPIRegistry)ServiceManager.bundleContext.getService(reference);
            CarParkingSystemStatesAPI found=registry==null?null:registry.getAPI(CarParkingSystemStatesAPI.class,ASLClientAPIRegistry.DEFAULT_INSTANCE);
            if(found!=null){api=found;found.attributes().subscribe(listener,ACTIVE);}
        }catch(Exception|LinkageError error){System.err.println("[DASHBOARD] parking screen: "+error);}
    }
}

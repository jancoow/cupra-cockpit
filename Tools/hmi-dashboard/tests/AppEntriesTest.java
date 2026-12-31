package moi3.dashboard;

import de.vw.mib.graphics.image.spi.ImageSPI;
import de.vw.mib.graphics.image.spi.NativeImage;
import de.vw.mib.properties.values.ResourceDescriptor;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/** Logic of the main menu entries that needs no head unit. */
public final class AppEntriesTest {
    public static void main(String[] args)throws Exception {
        order();pending();icons();
        AppEntries.tick(()->{},()->{});AppEntries.remove(); // Without HMI services nothing happens.
        System.out.println("AppEntriesTest passed");
    }
    private static void order() {
        AppEntries.Order order=new AppEntries.Order();
        check(!order.misplaced(new long[]{7,1,2,3},1,2,3),"at the end");
        check(!order.misplaced(new long[]{7,1,3},1,2,3),"one entry missing");
        check(!order.misplaced(new long[]{},1,2,3),"empty list");
        check(order.misplaced(new long[]{1,2,3,7},1,2,3),"factory entry behind");
        check(order.misplaced(new long[]{7,1,3,2},1,2,3),"swapped");
        order.attempted(new long[]{1,2,3,7});
        check(!order.misplaced(new long[]{1,2,3,7},1,2,3),"no second attempt");
        check(!order.misplaced(new long[]{1,7,2,3},1,2,3),"no second attempt for the same members");
        check(order.misplaced(new long[]{1,2,3,7,8},1,2,3),"new factory entry");
    }
    private static void pending() {
        AppEntries.Pending pending=new AppEntries.Pending();Runnable open=()->{};
        check(!pending.active()&&pending.poll(true,false,0)==null,"idle");
        pending.start(open,100);
        check(pending.poll(false,false,10)==null&&pending.poll(true,true,20)==null&&pending.active(),"waits for Home without the menu");
        check(pending.poll(true,false,30)==open&&!pending.active(),"opens once");
        pending.start(open,100);
        check(pending.poll(false,true,100)==null&&!pending.active(),"dropped at the deadline");
        pending.start(open,100);pending.clear();check(pending.poll(true,false,1)==null,"cleared");
    }
    private static void icons()throws Exception {
        for(String file:new String[]{"icon-race.png","icon-trips.png"})try(InputStream input=AppEntries.class.getResourceAsStream(file)) {
            check(input!=null,file+" on the class path");
            AppEntries.Png png=AppEntries.Png.read(input);int solid=0;
            for(int i=3;i<png.rgba.length;i+=4)if(png.rgba[i]==(byte)255)solid++;
            check(png.width==128&&png.height==128&&solid>500&&solid<8000&&png.rgba[3]==0,file+" pixels");
        }
        List<String> passed=new ArrayList<String>();
        ImageSPI previous=(ImageSPI)Proxy.newProxyInstance(ImageSPI.class.getClassLoader(),new Class<?>[]{ImageSPI.class},(self,method,values)->{
            passed.add(method.getName());if(method.getName().startsWith("load"))throw new IOException("factory");return null;});
        ImageSPI icons=AppEntries.Icons.wrap(previous);
        NativeImage image=icons.loadImageFromURI(new ResourceDescriptor("moi3-dashboard-icon:race").getUri(),0,null);
        check(image.getWidth()==128&&image.getBuffer().remaining()==128*128*4&&passed.isEmpty(),"own icon");
        check(icons.getImageHeaderFromURI("moi3-dashboard-icon:trips")!=null&&passed.isEmpty(),"own header");
        icons.releaseImage(image.getBuffer());check(passed.isEmpty(),"own bitmap stays away from the factory");
        icons.releaseImage(ByteBuffer.allocateDirect(4));check(passed.size()==1,"factory bitmap passed on");
        // The menu adds the wanted size to the address, exactly like this.
        String sized=((ResourceDescriptor)de.vw.mib.widgets.image.ResourceUtil.appendImageInfoAsQueryParams(new ResourceDescriptor("moi3-dashboard-icon:race"),96,96,true)).getUri();
        check(sized.indexOf('?')>0,"size added: "+sized);
        check(icons.getImageHeaderFromURI(sized)!=null&&icons.loadImageFromURI(sized,0,null)!=null&&passed.size()==1,"icon with a size");
        try{icons.loadImageFromURI("factory.png",0,null);check(false,"factory error lost");}catch(IOException error){check("factory".equals(error.getMessage()),"factory error unchanged");}
        try{AppEntries.Png.read(new ByteArrayInputStream(new byte[20]));check(false,"bad file accepted");}catch(IOException expected){}
    }
    private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
}

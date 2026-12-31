package moi3.dashboard;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** Offline painter for preview pictures. Never packaged for the car. */
final class Preview implements Painter {
    private final Graphics2D g;private final Font font,heavy;final BufferedImage image=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_RGB);
    /** -Dlang=nl draws the pages in that language. */
    static {
        String lang=System.getProperty("lang");
        if(lang!=null)try{java.lang.reflect.Method set=moi3.i18n.HmiLanguage.class.getDeclaredMethod("updateLanguage",String.class);set.setAccessible(true);set.invoke(null,lang);}catch(ReflectiveOperationException error){throw new IllegalStateException(error);}
    }
    /** -Dlook=modern -Dtheme=night draws them in that look and theme. */
    static{for(Theme theme:Theme.ALL)if(theme.key.equals(System.getProperty("theme")))Theme.now=theme;for(Look look:Look.ALL)if(look.key.equals(System.getProperty("look")))Look.now=look;}
    Preview(File fontFile)throws Exception{font=Font.createFont(Font.TRUETYPE_FONT,fontFile);heavy=Font.createFont(Font.TRUETYPE_FONT,new File(fontFile.getParentFile(),"SeatBcn-Web-Black.ttf"));g=image.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);}
    static void save(Page page,Readings readings,File fontFile,File out)throws Exception{Preview p=new Preview(fontFile);page.draw(p,readings);if(page instanceof DashboardPage&&!((DashboardPage)page).wide())DashboardScreen.navigation(p,DashboardScreen.MAIN);if(page instanceof TripsPage)DashboardScreen.navigation(p,DashboardScreen.TRIPS);if(page instanceof SettingsPage)DashboardScreen.navigation(p,DashboardScreen.SETTINGS);javax.imageio.ImageIO.write(p.image,"png",out);}
    private void color(int c){g.setColor(new Color(c,true));}
    public void rect(float x,float y,float w,float h,int c){color(c);g.fill(new Rectangle2D.Float(x,y,w,h));}
    public void quad(float a,float b,float c,float d,float e,float f,float h,float i,int color){color(color);Path2D p=new Path2D.Float();p.moveTo(a,b);p.lineTo(c,d);p.lineTo(e,f);p.lineTo(h,i);p.closePath();g.fill(p);}
    public void line(float[] q,float w,int c){if(q.length<4)return;color(c);g.setStroke(new BasicStroke(w,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));Path2D p=new Path2D.Float();p.moveTo(q[0],q[1]);for(int i=2;i+1<q.length;i+=2)p.lineTo(q[i],q[i+1]);g.draw(p);}
    public void arc(float x,float y,float r,float w,float s,float a,int c){color(c);g.setStroke(new BasicStroke(w,BasicStroke.CAP_BUTT,BasicStroke.JOIN_ROUND));g.draw(new Arc2D.Float(x-r,y-r,2*r,2*r,90-s,-a,Arc2D.OPEN));}
    public void disc(float x,float y,float r,int c){color(c);g.fill(new Ellipse2D.Float(x-r,y-r,2*r,2*r));}
    public void text(String t,float x,float y,float size,int align,int c){text(font,t,x,y,size,align,c);}
    public void heavy(String t,float x,float y,float size,int align,int c){text(heavy,t,x,y,size,align,c);}
    private void text(Font face,String t,float x,float y,float size,int align,int c){color(c);g.setFont(face.deriveFont(size));FontMetrics m=g.getFontMetrics();float w=m.stringWidth(t);g.drawString(t,align==LEFT?x:align==CENTER?x-w/2:x-w,y+m.getAscent()*size/m.getHeight());}
}

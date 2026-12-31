package moi3.dashboard;

/** Shared shapes and text sizes; the colours are in Theme, the choices of shape in Look. */
final class Style {
    static final int NAVIGATION_TOP=630;
    /** Corner cut off a group of buttons, and the radius of a round button. */
    static final int CUT=11,CORNER=14;
    private Style(){}
    static void background(Painter p){p.rect(0,0,Painter.WIDTH,Painter.HEIGHT,Theme.now.background);}
    /** Horizontal bar; an unavailable value leaves only the track. */
    static void bar(Painter p,float x,float y,float width,float height,double fraction,int color){
        p.rect(x,y,width,height,Theme.now.track);
        if(!Double.isNaN(fraction)&&fraction>0)p.rect(x,y,(float)(width*Math.min(1,fraction)),height,color);
    }
    /** A quarter circle as steps: how far in, and how far down, for a radius of 1. */
    private static final int STEPS=6;private static final float[] IN=new float[STEPS+1],DOWN=new float[STEPS+1];
    static{for(int i=0;i<=STEPS;i++){double angle=Math.PI/2*i/STEPS;IN[i]=(float)(1-Math.sin(angle));DOWN[i]=(float)(1-Math.cos(angle));}}
    /** Rounded rectangle from strips of one colour, which the car draws as one mesh, on a faint wider one that softens the edge. */
    static void round(Painter p,float x,float y,float width,float height,float radius,int color){
        if(!(width>0&&height>0))return;
        strips(p,x-.6f,y-.6f,width+1.2f,height+1.2f,radius+.6f,color&0xFFFFFF|0x4D000000);strips(p,x,y,width,height,radius,color);
    }
    /** The strips overlap a little, so that no seam can show between them. */
    private static void strips(Painter p,float x,float y,float width,float height,float radius,int color){
        float r=Math.min(radius,Math.min(width,height)/2),right=x+width,end=y+height;
        for(int i=0;i<STEPS;i++){float a=IN[i]*r,b=IN[i+1]*r;p.quad(x+a,y+DOWN[i]*r,right-a,y+DOWN[i]*r,right-b,y+DOWN[i+1]*r+.5f,x+b,y+DOWN[i+1]*r+.5f,color);}
        if(height>2*r)p.rect(x,y+r,width,height-2*r,color);
        for(int i=STEPS;i>0;i--){float a=IN[i]*r,b=IN[i-1]*r;p.quad(x+a,end-DOWN[i]*r-.5f,right-a,end-DOWN[i]*r-.5f,right-b,end-DOWN[i-1]*r,x+b,end-DOWN[i-1]*r,color);}
    }
    /** Covers the corners of a picture so that it looks rounded. */
    static void roundCorners(Painter p,float x,float y,float width,float height,float r,int behind){
        float right=x+width,end=y+height;
        for(int i=0;i<STEPS;i++){
            float a=IN[i]*r,b=IN[i+1]*r,from=i==0?-1:DOWN[i]*r,to=DOWN[i+1]*r;
            p.quad(x-1,y+from,x+a,y+from,x+b,y+to,x-1,y+to,behind);p.quad(right+1,y+from,right-a,y+from,right-b,y+to,right+1,y+to,behind);
            p.quad(x-1,end-from,x+a,end-from,x+b,end-to,x-1,end-to,behind);p.quad(right+1,end-from,right-a,end-from,right-b,end-to,right+1,end-to,behind);
        }
    }
    /** Part of a bar; with round ends where the theme has them. */
    static void piece(Painter p,float x,float y,float width,float height,int color){if(Look.now.round)round(p,x,y,width,height,99,color);else p.rect(x,y,width,height,color);}
    /** Text that stands out: heavy, except in a look without any heavy text. */
    static void strong(Painter p,String text,float x,float y,float size,int align,int color){if(Look.now.bare)p.text(text,x,y,size,align,color);else p.heavy(text,x,y,size,align,color);}
    /** What is on a button that is not chosen. */
    static int quiet(){return Look.now.bare?Theme.now.muted:Theme.now.text;}
    /** What is on a chosen button. */
    static int chosen(){return filled()?Theme.now.onAccent:Theme.now.accentText;}
    static int tabText(){return Look.now.round?Theme.now.onAccent:Look.now.bare?Theme.now.accentText:Theme.now.text;}
    /** One of a few parts of a page, at the top right. */
    static void tab(Painter p,float x,float y,float width,float height,String label,boolean active){
        if(Look.now.round)round(p,x+2,y+4,width-4,height-8,CORNER,active?Theme.now.accent:Theme.now.panel);
        p.text(label,x+width/2,y+(Look.now.round?16:14),30,Painter.CENTER,active?tabText():Theme.now.muted);
        if(Look.now.bare){if(active)p.disc(x+width/2,y+height-6,2.5f,Theme.now.accent);}
        else if(Look.now.slanted)p.rect(x,y+height-4,width,active?4:1,active?Theme.now.accent:Theme.now.track);
    }
    /** One of the main figures. */
    static void figure(Painter p,String text,float x,float y,float size,int align,int color){if(Look.now.light)p.text(text,x,y,size,align,color);else p.heavy(text,x,y,size,align,color);}
    /** Whether a chosen button is filled with the accent. */
    static boolean filled(){return Look.now.round||Look.now.slanted&&Theme.now.filled;}
    /** Surface under a group of things. */
    static void card(Painter p,float x,float y,float width,float height){if(Look.now.bare)return;if(Look.now.round)round(p,x,y,width,height,22,Theme.now.panel);else p.rect(x,y,width,height,Theme.now.panel);}

    /** Straight button. A corner is cut off at the start and the end of a group; behind is the colour of what lies under it. */
    static void block(Painter p,float[] c,int color,int behind,boolean first,boolean last){
        if(Look.now.bare)return;
        if(Look.now.round){round(p,c[0]+2,c[1]+2,c[2]-4,c[3]-4,CORNER,color);return;}
        float x=c[0],y=c[1],right=x+c[2],end=y+c[3],cut=CUT;p.rect(x,y,c[2],c[3],color);
        if(first)p.quad(x,y,x+cut,y,x,y+cut,x,y+cut,behind);
        if(last)p.quad(right,end,right-cut,end,right,end-cut,right,end-cut,behind);
    }
    /** Widths of A to Z in the heavy face, in hundredths of the size. */
    private static final int[] CAPITALS={78,69,76,79,57,56,83,76,33,57,71,53,93,78,86,70,86,71,71,64,77,73,110,74,72,63};
    /** The same for a to z, used where a theme writes whole words in them. */
    private static final int[] LETTERS={70,71,59,71,67,43,70,67,33,35,63,39,97,67,69,71,71,48,51,47,66,63,90,61,63,55};
    /** Width of a text in the heavy face, slightly too large for anything but capitals; a page cannot measure text. */
    static float heavyWidth(String text,float size){
        int width=0;
        for(int i=0;i<text.length();i++){
            char c=text.charAt(i);width+=c>='A'&&c<='Z'?CAPITALS[c-'A']:Look.now.light&&c>='a'&&c<='z'?LETTERS[c-'a']:c==' '?21:c=='-'?47:c=='.'?32:c=='m'||c=='w'?97:82;
        }
        return width*size/100;
    }
    /** Largest size from size down to smallest at which the text fits. */
    static float fitSize(String text,float width,float size,float smallest){
        float needed=heavyWidth(text,size);return needed<=width?size:Math.max(smallest,(float)Math.floor(size*width/needed));
    }
    /** The text, cut off with a full stop when it is too long. */
    static String fit(String text,float width,float size){
        if(heavyWidth(text,size)<=width)return text;
        int end=text.length()-1;while(end>1&&heavyWidth(text.substring(0,end)+".",size)>width)end--;
        return text.substring(0,Math.max(1,end)).trim()+".";
    }
}

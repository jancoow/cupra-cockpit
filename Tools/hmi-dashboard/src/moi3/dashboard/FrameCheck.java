package moi3.dashboard;

/** Painter that draws nothing and only tells whether a frame would look different, to the nearest pixel. */
final class FrameCheck implements Painter {
    private long hash;
    void begin(){hash=17;}
    long result(){return hash;}
    private void add(long value){hash=hash*1000003+value;}
    private void add(float value){add((long)Math.round(value));}
    public void rect(float x,float y,float width,float height,int color){add(1);add(x);add(y);add(width);add(height);add(color);}
    public void quad(float x1,float y1,float x2,float y2,float x3,float y3,float x4,float y4,int color){add(2);add(x1);add(y1);add(x2);add(y2);add(x3);add(y3);add(x4);add(y4);add(color);}
    public void line(float[] points,float width,int color){add(3);for(float point:points)add(point);add(color);}
    public void arc(float x,float y,float radius,float width,float start,float sweep,int color){add(4);add(x);add(y);add(radius);add(start);add(sweep);add(color);}
    public void disc(float x,float y,float radius,int color){add(5);add(x);add(y);add(radius);add(color);}
    public void text(String text,float x,float y,float size,int align,int color){add(6);add(text==null?0:text.hashCode());add(x);add(y);add(size);add(align);add(color);}
    public void heavy(String text,float x,float y,float size,int align,int color){add(7);text(text,x,y,size,align,color);}
}

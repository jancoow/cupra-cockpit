package moi3.dashboard;

/** The few shapes every page uses. The car and the offline preview each implement it. Pixels on a 1560 x 700 screen; colours are 0xAARRGGBB. */
interface Painter {
    int WIDTH=1560,HEIGHT=700,LEFT=0,CENTER=1,RIGHT=2;
    void rect(float x,float y,float width,float height,int color);
    /** Filled convex quadrilateral, corners in order. */
    void quad(float x1,float y1,float x2,float y2,float x3,float y3,float x4,float y4,int color);
    /** Open line through x,y pairs. */
    void line(float[] points,float width,int color);
    /** Angles in degrees, clockwise from 12 o'clock. */
    void arc(float centerX,float centerY,float radius,float width,float start,float sweep,int color);
    void disc(float centerX,float centerY,float radius,int color);
    /** y is the top of the text line, size its pixel height. align positions the text relative to x. */
    void text(String text,float x,float y,float size,int align,int color);
    /** Same as text, in the heavy face, for the main figures. */
    void heavy(String text,float x,float y,float size,int align,int color);
}

package moi3.dashboard;

import de.vw.mib.graphics.Color4f;
import de.vw.mib.graphics.Graphics3D;
import de.vw.mib.graphics.GraphicsException;
import de.vw.mib.graphics.Rectangle;
import de.vw.mib.graphics.buffer.Buffer.Usage;
import de.vw.mib.graphics.drawable.text.TextDrawable;
import de.vw.mib.graphics.effect.color.ColorEffect;
import de.vw.mib.graphics.font.Font;
import de.vw.mib.graphics.font.spi.style.GlyphStyle;
import de.vw.mib.graphics.math.Transform;
import de.vw.mib.graphics.math.algebra.Matrix4f;
import de.vw.mib.graphics.mesh.*;
import de.vw.mib.graphics.mesh.VertexFormat.VertexAttribute.DataType;
import de.vw.mib.graphics.mesh.VertexFormat.VertexAttribute.Semantic;
import de.vw.mib.widgets.internal.ServiceManager;
import java.io.IOException;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Draws pages with Graphics3D. Neighbouring shapes of one colour share a triangle strip; meshes and text drawables are
 * reused by their position in the frame and uploaded only when they change. Use: begin, draw the page, end.
 */
final class NativePainter implements Painter {
    private static final String FONT="SeatBcn-Web-Regular.ttf",HEAVY="SeatBcn-Web-Black.ttf";
    /** A faint, slightly wider pass softens curved and slanted edges. */
    private static final float SOFT_WIDTH=1.2f,SOFT_ALPHA=.3f;
    private final List<Mesh> meshes=new ArrayList<Mesh>();
    private final List<Text> texts=new ArrayList<Text>();
    /** Measuring a text is slow and most texts repeat, so widths are kept. */
    private final java.util.Map<String,Float> widths=new java.util.LinkedHashMap<String,Float>(64,.75f,true){protected boolean removeEldestEntry(java.util.Map.Entry<String,Float> eldest){return size()>400;}};
    private final Rectangle box=new Rectangle();
    private final Style style=new Style();
    private float[] strip=new float[1024];
    private int used,color,meshSlot,textSlot;
    private Graphics3D graphics;private Font regular,heavy;
    private float alpha,scale;

    void begin(Graphics3D target,float widgetAlpha,float pixelScale){graphics=target;alpha=widgetAlpha;scale=pixelScale;used=meshSlot=textSlot=0;}
    void end(){flush();graphics=null;}
    void dispose() {
        for(Mesh mesh:meshes)mesh.mesh.dispose();
        for(Text text:texts)text.drawable.dispose();
        meshes.clear();texts.clear();widths.clear();regular=heavy=null;graphics=null;
    }

    public void rect(float x,float y,float width,float height,int argb) {
        if(width>0&&height>0)quad(x,y,x+width,y,x+width,y+height,x,y+height,argb);
    }
    public void quad(float x1,float y1,float x2,float y2,float x3,float y3,float x4,float y4,int argb) {
        add(new float[]{x1,y1,x2,y2,x4,y4,x3,y3},argb);
    }
    public void line(float[] points,float width,int argb) {
        if(points==null||points.length<4||!(width>0))return;
        add(ribbon(points,width+SOFT_WIDTH),soft(argb));add(ribbon(points,width),argb);
    }
    public void arc(float centerX,float centerY,float radius,float width,float start,float sweep,int argb) {
        if(!(radius>0)||!(width>0)||sweep==0||Float.isNaN(sweep))return;
        add(ring(centerX,centerY,radius,width+SOFT_WIDTH,start,sweep),soft(argb));add(ring(centerX,centerY,radius,width,start,sweep),argb);
    }
    public void disc(float centerX,float centerY,float radius,int argb) {
        if(!(radius>0))return;
        add(ring(centerX,centerY,(radius+SOFT_WIDTH/2)/2,radius+SOFT_WIDTH/2,0,360),soft(argb));add(ring(centerX,centerY,radius/2,radius,0,360),argb);
    }
    public void text(String value,float x,float y,float size,int align,int argb){text(false,value,x,y,size,align,argb);}
    public void heavy(String value,float x,float y,float size,int align,int argb){text(true,value,x,y,size,align,argb);}
    private void text(boolean strong,String value,float x,float y,float size,int align,int argb) {
        // The factory renderer rejects a text without any visible glyph.
        if(value==null||value.trim().isEmpty()||!(size>0)||Float.isNaN(x+y))return;
        flush();
        try {
            Font font=strong?heavy:regular;
            if(font==null){font=ServiceManager.fontManager.getFontFromCurrentSkin(strong?HEAVY:FONT);if(strong)heavy=font;else regular=font;}
            int pixels=Math.max(1,Math.round(size*scale));
            style.font=font.getFontId();style.size=pixels;
            float left=x*scale;
            if(align!=LEFT){
                String key=(strong?"h":"r")+pixels+"|"+value;Float width=widths.get(key);
                if(width==null){font.getBoundingBox(value,style,box);width=box.width/(float)(1<<Font.PRECISION);widths.put(key,width);}
                left-=align==CENTER?width/2:width;}
            // Text is drawn from its baseline; the ratio does not depend on the unit of the font metrics.
            float ascent=Math.abs(font.getAscender(pixels)),height=Math.abs(font.getHeight(pixels));
            float baseline=y*scale+pixels*(height>0&&ascent>0?Math.min(1,ascent/height):.8f);
            if(textSlot==texts.size())texts.add(new Text(graphics.getDrawableManager().createTextDrawable()));
            Text slot=texts.get(textSlot++);TextDrawable text=slot.drawable;float opacity=alpha*(argb>>>24)/255f;
            if(slot.font!=font){text.setFont(font);slot.font=font;}
            if(slot.size!=pixels){text.setSize(pixels);slot.size=pixels;}
            if(!value.equals(slot.value)){text.setText(value);slot.value=value;}
            if(slot.color!=argb||slot.opacity!=opacity){text.setColor(new Color4f(argb|0xFF000000));text.setAlpha(opacity);slot.color=argb;slot.opacity=opacity;}
            text.draw(Math.round(left),Math.round(baseline));
        } catch(GraphicsException unreadable) {/* Without a visible glyph, such as a title of odd spaces: this text is left out. */}
        catch(IOException error){throw new IllegalStateException("Dashboard text",error);}
    }

    private static int soft(int argb){return Math.round((argb>>>24)*SOFT_ALPHA)<<24|argb&0xFFFFFF;}
    private static float[] ring(float cx,float cy,float radius,float width,float start,float sweep) {
        int steps=Math.max(2,(int)Math.ceil(Math.abs(sweep)/3));
        float[] out=new float[(steps+1)*4];float inner=Math.max(0,radius-width/2),outer=radius+width/2;
        for(int i=0;i<=steps;i++) {
            double angle=Math.toRadians(start+sweep*i/steps);float sin=(float)Math.sin(angle),cos=(float)Math.cos(angle);
            out[i*4]=cx+sin*inner;out[i*4+1]=cy-cos*inner;out[i*4+2]=cx+sin*outer;out[i*4+3]=cy-cos*outer;
        }
        return out;
    }
    /** Line with mitred corners; the mitre is limited so a sharp corner cannot spike. */
    private static float[] ribbon(float[] points,float width) {
        int count=points.length/2;float[] out=new float[count*4];float px=0,py=0;
        for(int i=0;i<count;i++) {
            float x=points[i*2],y=points[i*2+1],nx=px,ny=py;
            if(i<count-1) {
                float dx=points[i*2+2]-x,dy=points[i*2+3]-y,length=(float)Math.sqrt(dx*dx+dy*dy);
                if(length>0){nx=-dy/length;ny=dx/length;}
            }
            if(i==0||px==0&&py==0){px=nx;py=ny;}
            float mx=px+nx,my=py+ny,square=mx*mx+my*my,factor=square<.5f?0:2/square;
            float ox=(factor==0?nx:mx*factor)*width/2,oy=(factor==0?ny:my*factor)*width/2;
            out[i*4]=x+ox;out[i*4+1]=y+oy;out[i*4+2]=x-ox;out[i*4+3]=y-oy;px=nx;py=ny;
        }
        return out;
    }
    private void add(float[] vertices,int argb) {
        for(float value:vertices)if(Float.isNaN(value)||Float.isInfinite(value))return;
        if(argb>>>24==0)return;
        if(used>0&&(argb!=color||used+vertices.length>16384))flush();
        color=argb;
        if(strip.length<used+vertices.length+4)strip=Arrays.copyOf(strip,(used+vertices.length+4)*2);
        // Repeated vertices continue the strip without filling the gap.
        if(used>0){strip[used]=strip[used-2];strip[used+1]=strip[used-1];strip[used+2]=vertices[0]*scale;strip[used+3]=vertices[1]*scale;used+=4;}
        for(float value:vertices)strip[used++]=value*scale;
    }
    private void flush() {
        if(used==0)return;
        try {
            Mesh mesh=meshSlot<meshes.size()?meshes.get(meshSlot):null;
            if(mesh==null||mesh.capacity<used/2) {
                Mesh next=new Mesh(graphics.getMeshManager(),(used/2+127)/128*128);
                if(mesh==null)meshes.add(next);else{meshes.set(meshSlot,next);mesh.mesh.dispose();}
                mesh=next;
            }
            meshSlot++;mesh.upload(strip,used);mesh.draw(graphics,color,alpha);used=0;
        } catch(GraphicsException error){used=0;throw new IllegalStateException("Dashboard shape",error);}
    }

    /** One text with the settings it already has; setting them again would lay it out again. */
    private static final class Text {
        final TextDrawable drawable;Font font;int size,color;float opacity=-1;String value;
        Text(TextDrawable drawable){this.drawable=drawable;}
    }
    /** Dynamic triangle strip in the factory colour effect. */
    private static final class Mesh {
        final BufferMesh mesh;final VertexBuffer buffer;final Primitives primitives;final ByteBuffer bytes;final int capacity;
        final Transform view=new Transform();final Matrix4f projection=new Matrix4f(),combined=new Matrix4f();final Color4f tint=new Color4f(0);
        float[] last=new float[0];int count;
        Mesh(MeshManager manager,int capacity)throws GraphicsException {
            this.capacity=capacity;VertexFormat format=new VertexFormat();format.addVertexAttribute(DataType.FLOAT,2,false,Semantic.POSITION);
            bytes=ByteBuffer.allocateDirect(capacity*format.getVertexSize()).order(ByteOrder.nativeOrder());
            primitives=new Primitives(Primitives.Type.TRIANGLE_STRIP,0,capacity-1);
            buffer=manager.createVertexBuffer(capacity,format,Usage.DYNAMIC);
            try{mesh=manager.createMesh(Collections.singletonList(primitives),capacity,Collections.singletonList(buffer),new VertexBufferStreamMapping(buffer));}
            catch(GraphicsException error){buffer.dispose();throw error;}
        }
        void upload(float[] vertices,int used)throws GraphicsException {
            boolean same=count==used/2;
            for(int i=0;same&&i<used;i++)same=last[i]==vertices[i];
            if(same)return;
            if(last.length<used)last=new float[capacity*2];
            System.arraycopy(vertices,0,last,0,used);
            ((Buffer)bytes).clear();for(int i=0;i<used;i++)bytes.putFloat(vertices[i]);((Buffer)bytes).flip();
            buffer.setContent(0,bytes);count=used/2;primitives.setMaxVertex(count-1);
        }
        void draw(Graphics3D g,int argb,float alpha)throws GraphicsException {
            g.getViewTransformation(view);Matrix4f modelView=view.getAsMatrix();g.getProjectionTransformation(projection);
            ColorEffect effect=g.getEffectManager().getColorEffect();effect.setModelViewMatrix(modelView);
            if(effect.isModelViewProjectionMatrixRequired()){projection.mul(modelView,combined);effect.setModelViewProjectionMatrix(combined);}
            else effect.setProjectionMatrix(projection);
            new Color4f(argb).modulateAlpha(alpha,tint);effect.setColor(tint);effect.bind();
            BufferMesh previous=g.getMesh();boolean culling=g.isCullingEnabled();g.setCullingEnabled(false);
            try{g.setMesh(mesh);g.draw(primitives);}finally{g.setMesh(previous);g.setCullingEnabled(culling);}
        }
    }
    /** Plain glyphs, matching what TextDrawable renders for a text without a layout. */
    private static final class Style implements GlyphStyle {
        int font,size;
        public int getFontId(){return font;}
        public int getFontSize(){return size;}
        public boolean isUnderline(){return false;}
        public boolean isStrikeOut(){return false;}
        public boolean isOverline(){return false;}
        public boolean isItalic(){return false;}
        public boolean isBold(){return false;}
        public boolean isByteCodeHintingDisabled(){return false;}
        public boolean isHintingDisabled(){return false;}
    }
}

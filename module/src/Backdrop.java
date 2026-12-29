package dev.edgeglass.module;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.WindowManager;
import java.lang.reflect.Method;

/**
 * Chromium renders in its own SurfaceControl. Put blur regions on Edge's existing
 * window, so SurfaceFlinger composites live web pixels without reading them back.
 * No secondary windows, bitmap copies, screenshot APIs or extra permissions.
 */
final class Backdrop extends View {
    // Keep the total at ten or fewer. On PLQ110 a larger region list can
    // silently drop both the status gradient and the toolbar after scrolling.
    private static final int BANDS=7;
    private final Bar bar;
    private final Drawable[] regions=new Drawable[3+BANDS];
    private final int[] corners=new int[3];
    private final Paint fallback=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF frame=new RectF();
    private Method corner;
    private boolean initialized,enabled,active,failed,logged;
    private int lastHeight=-1,lastWidth=-1,lastTop=-1;
    private boolean lastUnderlap;
    private final WindowManager wm;
    private final java.util.function.Consumer<Boolean> listener=value->{
        enabled=value;sync();
    };

    Backdrop(Bar bar){
        super(bar.getContext());this.bar=bar;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        wm=bar.owner.activity.getWindowManager();
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        try{
            enabled=wm.isCrossWindowBlurEnabled();
            wm.addCrossWindowBlurEnabledListener(listener);
        }catch(Throwable ignored){}
    }
    private void createRegions()throws Exception{
        Object root=getRootSurfaceControl();
        if(root==null)root=bar.owner.decor.getParent();
        Method create=root.getClass().getMethod("createBackgroundBlurDrawable");
        Method radius=null;
        for(int i=0;i<regions.length;i++){
            Drawable region=regions[i]=(Drawable)create.invoke(root);
            region.setVisible(false,false);
            if(radius==null){
                radius=region.getClass().getMethod("setBlurRadius",int.class);
                corner=region.getClass().getMethod("setCornerRadius",float.class);
            }
            radius.invoke(region,Math.min(100,bar.dp(i<3?bar.owner.opts.barBlur:bar.owner.opts.statusBlur)));
        }
        initialized=true;
    }
    void begin(){
        if(active)return;
        active=true;
        if(!initialized&&!failed){
            try{createRegions();}catch(Throwable t){fail(t);}
        }
        sync();
    }
    private void fail(Throwable t){
        if(!failed)bar.owner.surface("Window blur "+(t.getCause()==null?t:t.getCause()).getClass().getSimpleName());
        failed=true;hide();
    }
    private void hide(){
        lastHeight=-1;
        for(Drawable d:regions)if(d!=null)d.setVisible(false,false);
    }
    void stop(){active=false;hide();invalidate();}
    private void place(int index,int l,int t,int r,int b,int alpha)throws Exception{
        Drawable d=regions[index];
        if(alpha==0||r<=l||b<=t){
            d.setVisible(false,false);
            return;
        }
        // BackgroundBlurDrawable builds its path in setBounds only when visible.
        // Restore visibility first, including on the first frame after resuming.
        d.setVisible(true,false);
        if(d.getAlpha()!=alpha)d.setAlpha(alpha);
        if(index<3&&corners[index]!=b-t){
            corners[index]=b-t;
            corner.invoke(d,(b-t)*.5f);
        }
        d.setBounds(l,t,r,b);
    }
    void sync(){
        if(!active)return;
        if(failed||!enabled||!initialized||!isShown()){
            hide();invalidate();return;
        }
        try{
            for(int i=0;i<3;i++){
                View v=bar.panes[i];
                float x=v.getX()+v.getWidth()*.5f,y=v.getY()+v.getHeight()*.5f;
                float rx=v.getWidth()*.5f*v.getScaleX(),ry=v.getHeight()*.5f*v.getScaleY();
                place(i,Math.round(x-rx),Math.round(y-ry),Math.round(x+rx),Math.round(y+ry),
                    bar.docked?0:Math.round(v.getAlpha()*255));
            }
            int height=bar.top.getHeight(),solid=Math.round(height*.65f);
            if(lastHeight!=height||lastWidth!=getWidth()||lastUnderlap!=bar.underlap||lastTop!=bar.surfaceTop){
                lastHeight=height;lastWidth=getWidth();lastUnderlap=bar.underlap;
                lastTop=bar.surfaceTop;
                // Equal radii share one blur. Only the opacity falls off near the page edge.
                for(int k=0;k<BANDS;k++){
                    int y=k==0?0:solid+(height-solid)*(k-1)/(BANDS-1);
                    int end=solid+(height-solid)*k/(BANDS-1);
                    float mix=k/(float)BANDS;
                    int alpha=bar.underlap?Math.round(255*(1-mix)):0;
                    place(k+3,0,Math.max(y,bar.surfaceTop),getWidth(),end,alpha);
                }
            }
            if(!logged&&getWidth()>1){
                logged=true;bar.owner.surface("Window blur regions active");
            }
        }catch(Throwable t){fail(t);}
        invalidate();
    }
    @Override protected void onDraw(Canvas canvas){
        if(active&&enabled&&initialized&&!failed&&canvas.isHardwareAccelerated()){
            for(Drawable region:regions)if(region.isVisible())region.draw(canvas);
            return;
        }
        // Preserve contrast when power saving temporarily disables blur.
        if(bar.underlap){
            fallback.setColor(bar.light?0xddffffff:0xdd101419);
            canvas.drawRect(0,bar.surfaceTop,getWidth(),bar.upperFill.getHeight(),fallback);
        }
        if(bar.docked)return;
        fallback.setColor(bar.light?0xffffffff:0xff18232f);
        for(View v:bar.panes){
            if(v.getAlpha()<.01f)continue;
            float x=v.getX()+v.getWidth()*.5f,y=v.getY()+v.getHeight()*.5f;
            float rx=v.getWidth()*.5f*v.getScaleX(),ry=v.getHeight()*.5f*v.getScaleY();
            frame.set(x-rx,y-ry,x+rx,y+ry);fallback.setAlpha(Math.round(v.getAlpha()*206));
            canvas.drawRoundRect(frame,ry,ry,fallback);
        }
    }
    @Override protected void onDetachedFromWindow(){
        stop();
        try{wm.removeCrossWindowBlurEnabledListener(listener);}catch(Throwable ignored){}
        super.onDetachedFromWindow();
    }
}

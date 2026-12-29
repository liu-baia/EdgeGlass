package dev.edgeglass.module;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.*;
import static dev.edgeglass.module.Logic.*;

final class Bar extends FrameLayout {
    final Session owner;
    final float d;
    final View top;
    final View upperFill,lowerFill;
    final Backdrop backdrop;
    final Paint loadPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    boolean docked,underlap;
    boolean light;
    int surfaceTop;
    private int pageColor,oldHeight;
    private float load;
    final View[] panes=new View[3], controls=new View[3];
    final Drag[] motion=new Drag[3];
    final Glyph tab,site,refresh,back;
    final FrameLayout address;
    final TextView domain;
    private final int[] location=new int[2];
    private int left,right,bottom,status,h,gap,width,mid,midX,barY,button;
    private boolean materialReady,registered,topReady;
    private float progress;
    boolean small,loading;
    private ValueAnimator animator;
    int dp(float n){return Math.round(n*d);}
    private void add(View v){addView(v,new FrameLayout.LayoutParams(1,1));}
    Bar(Session s){
        super(s.activity);
        owner=s;d=s.density;
        setClipChildren(false);setClipToPadding(false);setMotionEventSplittingEnabled(false);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        lowerFill=new View(getContext());add(lowerFill);
        lowerFill.setVisibility(GONE);
        backdrop=new Backdrop(this);add(backdrop);
        // Draw after the window blur. At a partially exposed Surface boundary,
        // sampling outside the web texture would otherwise leave a dark seam.
        upperFill=new View(getContext()){
            private final Paint fill=new Paint();
            private int cached;
            private final int feather=dp(s.opts.statusBlur*1.55f);
            @Override protected void onDraw(Canvas canvas){
                if(surfaceTop<=0)return;
                if(cached!=pageColor){
                    cached=pageColor;
                    fill.setShader(new LinearGradient(0,0,0,feather,pageColor,pageColor&0xffffff,Shader.TileMode.CLAMP));
                }
                canvas.translate(0,surfaceTop);
                fill.setAlpha(255);
                canvas.drawRect(0,-surfaceTop,getWidth(),0,fill);
                if(underlap){
                    fill.setAlpha(Math.min(255,surfaceTop*510/feather));
                    canvas.drawRect(0,0,getWidth(),feather,fill);
                }
            }
        };
        upperFill.setWillNotDraw(false);add(upperFill);
        top=new View(getContext());add(top);
        top.setAlpha(0);
        upperFill.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        top.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        if(!s.opts.immersive){top.setVisibility(GONE);upperFill.setVisibility(GONE);}
        for(int i=0;i<3;i++){
            motion[i]=new Drag(this,i);
            View v=panes[i]=new View(getContext());
            v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            v.setBackgroundColor(0);
            v.setOutlineProvider(new ViewOutlineProvider(){
                public void getOutline(View view,Outline outline){
                    int w=view.getWidth(),height=view.getHeight();
                    if(w==height)outline.setOval(0,0,w,height);
                    else outline.setRoundRect(0,0,w,height,height*.5f);
                }
            });
            add(v);
        }
        controls[0]=back=new Glyph(getContext(),BACK);add(back);
        controls[1]=tab=new Glyph(getContext(),TABS);add(tab);
        controls[2]=address=new FrameLayout(getContext());add(address);
        for(View control:controls)control.setTranslationZ(4*d);
        site=new Glyph(getContext(),SITE);refresh=new Glyph(getContext(),RELOAD);
        domain=new TextView(getContext());
        domain.setGravity(Gravity.CENTER);domain.setSingleLine(true);
        domain.setEllipsize(TextUtils.TruncateAt.START);domain.setTextColor(0xfffafdff);
        domain.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        domain.setTextSize(14);domain.setTextDirection(TEXT_DIRECTION_LTR);
        domain.setAutoSizeTextTypeUniformWithConfiguration(11,15,1,android.util.TypedValue.COMPLEX_UNIT_DIP);
        loadPaint.setColor(0xff0588ee);
        loadPaint.setStrokeWidth(dp(2.6f));loadPaint.setStrokeCap(Paint.Cap.ROUND);
        address.addView(domain);address.addView(site);address.addView(refresh);
        bindButton(back,0,BACK,HISTORY,"返回，长按查看历史");
        bindButton(tab,1,TABS,NEW_TAB,"标签页，长按新建");
        bindButton(domain,2,EDIT,RESTORE,"地址栏");
        bindButton(site,2,SITE,NONE,"网站信息");
        bindButton(refresh,2,RELOAD,NONE,"刷新");
    }
    private void bindButton(View v,int group,int click,int hold,String desc){
        v.setContentDescription(desc);v.setFocusable(true);
        v.setOnClickListener(button->request(small?EXPAND:click));
        if(hold!=NONE)v.setOnLongClickListener(button->{request(small?EXPAND:hold);return true;});
        v.setOnTouchListener(motion[group]);
    }
    void request(int action){post(()->owner.action(action));}
    void showLoading(boolean lightBackground){
        loading=true;
        layoutMode(false,lightBackground?0xffffffff:0xff141820);
        domain.setText("正在加载…");
        domain.setContentDescription("正在加载网页");
        domain.setTextColor(light?0xff1b1c20:0xfffafdff);
        domain.setEnabled(false);
        progress(0);
        surfaceTop=0;underlap=false;
        upperFill.setVisibility(INVISIBLE);top.setAlpha(0);
        insets();compact(true,false);
        backdrop.begin();
    }
    void layoutMode(boolean dock,int color){
        if(Color.alpha(color)<220)color=0xffffffff;
        if(pageColor==color && docked==dock)return;
        boolean nextLight=Color.luminance(color)>.42f;
        if(light!=nextLight){materialReady=false;topReady=false;}
        light=nextLight;pageColor=color;docked=dock;
        lowerFill.setVisibility(dock?VISIBLE:GONE);
        lowerFill.setBackgroundColor(color);
        upperFill.invalidate();
        back.style(light,false);tab.style(light,false);site.style(light,false);refresh.style(light,load>0);
        if(light)domain.getPaint().clearShadowLayer();else domain.setShadowLayer(dp(2),0,1,0x7710202c);
        requestLayout();
    }
    void statusGap(int pixels){
        if(!owner.opts.immersive)return;
        int gap=Math.max(0,Math.min(status,pixels));
        boolean enabled=gap<status;
        if(surfaceTop==gap&&underlap==enabled)return;
        surfaceTop=gap;
        underlap=enabled;
        upperFill.setVisibility(gap==0?INVISIBLE:VISIBLE);
        upperFill.invalidate();
        top.setAlpha(enabled?1f-gap/(float)status:0f);
        backdrop.sync();
    }
    int bottomSpace(WindowInsets insets){
        int navigation=insets.getInsets(WindowInsets.Type.navigationBars()|WindowInsets.Type.displayCutout()).bottom;
        return navigation+dp(owner.opts.bottom+46+11);
    }
    boolean progress(float value){
        float next=value>0&&value<1?value:0;
        if(next!=load){
            load=next;refresh.style(light,load>0);
            refresh.setContentDescription(load>0?"停止加载":"刷新");
            invalidate();
        }
        return load>0;
    }
    @Override protected void dispatchDraw(Canvas canvas){
        super.dispatchDraw(canvas);
        if(load<=0)return;
        View v=panes[2];
        float half=v.getWidth()*v.getScaleX()*.5f;
        float radius=v.getHeight()*v.getScaleY()*.5f;
        float left=v.getX()+v.getWidth()*.5f-half+radius;
        float y=v.getY()+v.getHeight()*.5f+radius-loadPaint.getStrokeWidth()*.5f;
        canvas.drawLine(left,y,left+2*(half-radius)*load,y,loadPaint);
    }
    void bind(String host,boolean http,boolean incognito,String number){
        if(!host.contentEquals(domain.getText()))domain.setText(host);
        String desc=(incognito?"InPrivate · ":"")+(http?"HTTP · ":"")+host+(small?"，点按展开":"，点按编辑，长按恢复原生栏");
        if(!desc.contentEquals(domain.getContentDescription()))domain.setContentDescription(desc);
        String tabs=(incognito?"InPrivate ":"")+number+" 标签页，长按新建";
        if(!tabs.contentEquals(tab.getContentDescription()))tab.setContentDescription(tabs);
        site.setContentDescription(http?"HTTP 非加密连接，网站信息":"网站信息");
        site.state("",http,incognito);tab.state(number,false,incognito);
        back.state("",false,incognito);refresh.state("",false,incognito);
        int color=incognito?(light?0xff6636a0:0xffe6d4ff):(light?0xff1b1c20:0xfffafdff);
        if(domain.getCurrentTextColor()!=color)domain.setTextColor(color);
    }
    void insets(){
        WindowInsets wi=getRootWindowInsets();if(wi==null)return;
        Insets ins=wi.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        getLocationInWindow(location);
        int b=Math.max(0,ins.bottom-Math.max(0,owner.decor.getHeight()-getHeight()-location[1]));
        int st=Math.max(0,ins.top-location[1]);
        if(b!=bottom||st!=status||left!=ins.left||right!=ins.right){
            bottom=b;status=st;left=ins.left;right=ins.right;requestLayout();
        }
        if(owner.opts.immersive&&!topReady){
            topReady=true;
            top.post(()->{
                if(top.isAttachedToWindow())owner.surface("Gradient material "+Material.top(top,!light));
            });
        }
    }
    private void place(View v,int x,int y,int w,int height){
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)v.getLayoutParams();
        if(lp.width==w&&lp.height==height&&lp.leftMargin==x&&lp.topMargin==y)return;
        lp.gravity=Gravity.LEFT|Gravity.TOP;lp.width=w;lp.height=height;lp.leftMargin=x;lp.topMargin=y;
        v.setLayoutParams(lp);
    }
    protected void onMeasure(int wSpec,int hSpec){
        int w=MeasureSpec.getSize(wSpec),total=MeasureSpec.getSize(hSpec);
        int safe=Math.max(0,w-left-right);
        width=Math.max(1,Math.min(dp(460),safe-dp(safe<dp(355)?16:32)));
        int x=left+(safe-width)/2;
        h=dp(46);
        if(oldHeight!=h){materialReady=false;oldHeight=h;}
        gap=Math.max(dp(4),Math.min(dp(8),(width-2*h-dp(165))/2));
        mid=Math.max(1,width-2*(gap+h));midX=x+h+gap;
        barY=total-bottom-h-dp(owner.opts.bottom);
        button=Math.min(dp(39),mid/3);
        place(backdrop,0,0,w,total);
        if(docked){
            int start=barY-dp(11)-1;
            place(lowerFill,0,start,w,total-start);
        }
        if(owner.opts.immersive){
            place(top,0,0,w,status+dp(owner.opts.statusExtra));
            place(upperFill,0,0,w,status+dp(owner.opts.statusBlur*1.55f));
        }
        for(int i=0;i<3;i++){
            int px=i==0?x:i==1?x+width-h:midX,size=i==2?mid:h;
            place(panes[i],px,barY,size,h);place(controls[i],px,barY,size,h);
        }
        place(site,0,0,button,h);place(refresh,mid-button,0,button,h);
        layoutLabel();
        super.onMeasure(wSpec,hSpec);
    }
    private void layoutLabel(){
        int margin=progress>=.99f?Math.max(dp(10),(mid-compactWidth())/2+dp(7)):button;
        place(domain,margin,0,Math.max(1,mid-margin*2),h);
    }
    private int compactWidth(){
        return Math.min(mid,Math.max(dp(108),Math.min(dp(158),dp(32+domain.length()*6.6f))));
    }
    protected void onLayout(boolean changed,int x,int y,int r,int b){
        super.onLayout(changed,x,y,r,b);
        if(!materialReady&&panes[2].getWidth()>1){
            materialReady=true;
            post(()->{
                if(!isAttachedToWindow())return;
                String result=Material.panes(panes,d,light,!registered);
                if(!registered||!"accepted".equals(result))owner.surface("Material "+result);
                registered=true;
            });
        }
        transformAll();
    }
    void compact(boolean value,boolean animate){
        if(animate&&small==value)return;
        if(animator!=null)animator.cancel();
        small=value;
        float dest=value?1f:0f;
        if(!animate || progress==dest){fraction(dest);return;}
        animator=ValueAnimator.ofFloat(progress,dest);
        animator.setDuration(value?255:235);animator.setInterpolator(new PathInterpolator(.24f,.52f,.26f,1));
        animator.addUpdateListener(a->fraction((float)a.getAnimatedValue()));animator.start();
    }
    private void fraction(float value){
        boolean before=progress>=.99f;
        progress=value;
        if(before!=(value>=.99f))layoutLabel();
        float opacity=Math.max(0,1-progress*2.4f);
        site.setAlpha(opacity);refresh.setAlpha(opacity);
        for(View v:new View[]{site,refresh,back,tab})v.setVisibility(value>=.99f?INVISIBLE:VISIBLE);
        transformAll();
    }
    private void transformAll(){
        for(int i=0;i<3;i++)transformPane(i);
        backdrop.sync();
    }
    void transform(int i){transformPane(i);backdrop.sync();}
    private void transformPane(int i){
        if(mid<1)return;
        float[] p=motion[i].pos;
        boolean center=i==2;
        float offset=center?0:(i==0?1:-1)*progress*(gap+dp(5)+(mid-compactWidth())*.5f);
        float opacity=center?1:Math.max(0,Math.min(1,(.94f-progress)*1.85f));
        // The OEM fusion chain still uses a transparent neighbour's position.
        // Park the circles outside fusion range as soon as they have faded out.
        if(!center&&opacity==0)offset=0;
        float y=p[1]+progress*dp(11);
        float shrink=center?1:1-.31f*progress;
        View pane=panes[i],control=controls[i];
        pane.setTranslationX(p[0]+offset);control.setTranslationX(p[0]+offset);
        pane.setTranslationY(y);control.setTranslationY(y);
        float sx=center?1-progress*(1-compactWidth()/(float)mid):shrink;
        pane.setScaleX(p[2]*sx);pane.setScaleY(p[3]*(center?1-.345f*progress:shrink));
        control.setScaleX(p[2]*(center?1-.21f*progress:shrink));control.setScaleY(p[3]*(center?1-.21f*progress:shrink));
        if(!center)pane.setVisibility(opacity==0?INVISIBLE:VISIBLE);
        else if(pane.getClipToOutline()!=(progress>=.94f))pane.setClipToOutline(progress>=.94f);
        pane.setAlpha(opacity);control.setAlpha(opacity);pane.invalidate();
    }
    void reset(){
        backdrop.stop();
        compact(false,false);
        for(Drag m:motion)m.cancel();
    }
    @Override protected void onDetachedFromWindow(){reset();super.onDetachedFromWindow();}
}

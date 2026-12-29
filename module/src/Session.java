package dev.edgeglass.module;

import android.app.Activity;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import static dev.edgeglass.module.Logic.*;

/** One visible, tabbed Edge window. All view changes are reversible. */
final class Session implements Runnable, ViewTreeObserver.OnPreDrawListener {
    private final Entry module;
    final Activity activity;
    final Options opts;
    final FrameLayout decor;
    final float density;
    private final Scroll scroll=new Scroll(),documentScroll=new Scroll();
    private final ScrollFeed feed=new ScrollFeed();
    private final TabEvents events;
    private final Rect rect=new Rect();
    private final ArrayList<Mask> masks=new ArrayList<>();
    private int reservedTop;
    private int originalTop,appliedTop;
    private int originalBottom,appliedBottom,reservedBottom;
    private boolean docked,covered;
    private Boolean overrideDock;
    private Object pageTab;
    private String pageHost;
    private View content;
    private int scrollY,safeTop,shift;
    private float baseTranslation,appliedTranslation;
    private boolean immersivePage,tallPage;
    private static final int DARK_STATUS=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
    private int oldIcons,appliedIcons=-1;
    private Object observedTab;
    private boolean nativePage,dirty,preparing,muted;
    private final Runnable cancelPreparation=()->navigationChanged(true);
    private final ArrayList<Clip> clips=new ArrayList<>();
    private boolean suspended;
    private final int[] coordinates=new int[2];
    private final Runnable reportBounds=()->report();
    private final ArrayList<View> blockers=new ArrayList<>();
    private static final String[] BLOCKERS={"tab_switcher_view_holder","hub_main_container","find_toolbar",
        "omnibox_suggestions_dropdown","tab_modal_dialog_container","overflow_view_mask","bottom_sheet",
        "tab_group_ui_dialog_container","modal_dialog_view","app_menu_content_container","action_mode_bar",
        "edge_splash_screen_view","edge_ntp_snapshot","ntp_snapshot","non_ntp_snapshot","instant_search_container"};
    private long nextScan;
    private int oldStatus,oldNavigation;
    private boolean closed,active,fitted,scheduled,resizingFailed,announced;
    private Edge edge;
    private Bar bar;
    private Object bypass;
    private int attempts;
    private final Runnable sync=()->{if(!closed){decorRemove();run();}};
    private void decorRemove(){decor.removeCallbacks(this);scheduled=false;}
    Session(Entry m,Activity a,Options o){
        module=m;activity=a;opts=o;density=a.getResources().getDisplayMetrics().density;
        decor=(FrameLayout)a.getWindow().getDecorView();
        events=new TabEvents(this,m);
    }
    void start(){
        decor.getViewTreeObserver().addOnPreDrawListener(this);
        decor.post(this);
    }
    void suspend(){
        feed.release();
        suspended=true;decorRemove();decor.removeCallbacks(sync);decor.removeCallbacks(reportBounds);
        resetScroll();
        if(bar!=null)for(Drag d:bar.motion)d.cancel();
    }
    boolean reuse(Options next){
        if(closed||!next.enabled||opts.immersive!=next.immersive||opts.collapse!=next.collapse||
                opts.statusExtra!=next.statusExtra||opts.statusBlur!=next.statusBlur||opts.barBlur!=next.barBlur||
                opts.resize!=next.resize||opts.bounce!=next.bounce||opts.bottom!=next.bottom)return false;
        suspended=false;scheduled=false;nextScan=0;bypass=null;
        if(active){
            applyMasks();
            bar.backdrop.sync();
            decor.postDelayed(reportBounds,450);
        }
        wake();return true;
    }
    void close(){
        if(closed)return;
        closed=true;
        decor.removeCallbacks(sync);decorRemove();
        if(decor.getViewTreeObserver().isAlive())decor.getViewTreeObserver().removeOnPreDrawListener(this);
        detach();
    }
    private void detach(){
        try{disable();}finally{
            events.bind(null);observedTab=null;
            if(edge!=null)module.observe(edge.holder,null);
            if(content!=null){module.observe(content,null);content=null;}
            if(bar!=null)decor.removeView(bar);
            bar=null;edge=null;blockers.clear();nextScan=0;
        }
    }
    private View find(String id){
        int n=activity.getResources().getIdentifier(id,"id",Options.EDGE);
        return n==0?null:activity.findViewById(n);
    }
    private boolean bind()throws Exception{
        View holder=find("compositor_view_holder"),controls=find("control_container"),nav=find("edge_nav_bar_composited_view");
        if(holder==null || controls==null || holder.getHeight()==0 || controls.getWidth()==0)return false;
        View url=controls.findViewById(activity.getResources().getIdentifier("url_bar","id",Options.EDGE));
        View toolbar=controls.findViewById(activity.getResources().getIdentifier("toolbar","id",Options.EDGE));
        if(!(url instanceof TextView) || toolbar==null || !toolbar.getClass().getName().endsWith("ToolbarPhone"))return false;
        if(nav==null)nav=Edge.named(find("coordinator"),".EdgeBottomNavBarResourceFrameLayout");
        edge=new Edge(activity,holder,controls,nav,url);
        module.observe(holder,this);
        bar=new Bar(this);
        bar.setVisibility(View.GONE);
        decor.addView(bar,new FrameLayout.LayoutParams(-1,-1));
        return true;
    }
    private void scan(){
        blockers.clear();
        for(String id:BLOCKERS){
            View v=edge.find(id);if(v!=null&&!(v instanceof ViewStub))blockers.add(v);
        }
        nextScan=SystemClock.uptimeMillis()+950;
    }
    private boolean blocked(){
        if(edge==null || edge.url.hasFocus() || !edge.holder.isShown())return true;
        WindowInsets insets=decor.getRootWindowInsets();
        if(insets==null || insets.isVisible(WindowInsets.Type.ime()) || !insets.isVisible(WindowInsets.Type.statusBars()))return true;
        if((activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_FULLSCREEN)!=0)return true;
        for(int i=0;i<blockers.size();i++){
            View v=blockers.get(i);
            if(v.isShown()&&v.getAlpha()>.02f&&v.getHeight()>0&&v.getGlobalVisibleRect(rect)&&rect.height()>8*density)return true;
        }
        return false;
    }
    private void wake(){
        if(!closed&&!scheduled&&!suspended){scheduled=true;decor.post(sync);}
    }
    // Suppress both the Android views and their cached compositor layers before
    // the first web frame. Never display the requested URL as a committed origin.
    void navigationStarted(Object tab,String event,Object value)throws Exception{
        if(closed||suspended||edge==null||tab!=observedTab||tab==bypass)return;
        if(!active&&edge.webRequest(event,value)&&tab==edge.currentTab()){
            if(!preparing)module.note("Web transition prepared");
            preparing=true;
            maskChrome();
            decor.removeCallbacks(cancelPreparation);
            // A cancelled external navigation can be missing its stop callback.
            decor.postDelayed(cancelPreparation,12000);
        }
        navigationChanged(false);
    }
    void navigationChanged(boolean finished){
        if(closed)return;
        if(finished)endPreparation();
        dirty=true;wake();
    }
    private void endPreparation(){
        preparing=false;decor.removeCallbacks(cancelPreparation);
    }
    private void loading(boolean show){
        if(bar==null||bar.loading==show)return;
        if(show){
            WindowInsetsController c=activity.getWindow().getInsetsController();
            boolean light=c==null||(c.getSystemBarsAppearance()&DARK_STATUS)!=0;
            bar.setVisibility(View.VISIBLE);
            bar.showLoading(light);
        }else{
            bar.loading=false;
            bar.domain.setEnabled(true);
            bar.setVisibility(View.GONE);
            bar.reset();
        }
    }
    private void applyMasks(){
        boolean editing=edge.url.hasFocus();
        for(int i=0;i<masks.size();i++){
            Mask mask=masks.get(i);
            if(editing&&mask.v==edge.control)mask.restore();
            else mask.apply();
        }
    }
    // Transient browser UI can cover the floating controls without reviving the two
    // independent native bars. Only the actual focused omnibox needs its View back.
    private void cover(boolean value){
        if(covered==value)return;
        covered=value;
        if(value){
            resetScroll();
            feed.release();
            statusIcons(false);
            bar.setVisibility(View.INVISIBLE);bar.backdrop.stop();
            for(Drag d:bar.motion)d.cancel();
        }else bar.setVisibility(View.VISIBLE);
    }
    @Override public boolean onPreDraw(){
        if(!closed&&edge!=null)try{
            if(muted)applyMasks();
            if(!suspended&&activity.hasWindowFocus()){
                Object tab=edge.currentTab();
                if(dirty||tab!=observedTab||nativePage!=edge.isNative(tab)){
                    // A tab change can precede the posted callbacks by one frame.
                    decor.removeCallbacks(sync);sync.run();
                }
                if(active){
                    boolean next=blocked();
                    if(next!=covered){if(next)cover(true);wake();}
                    if(!covered)statusIcons(true);
                }
            }
        }catch(Throwable t){module.fault("preDraw",t);wake();}
        return true;
    }
    @Override public void run(){
        if(closed||suspended)return;
        if(activity.isDestroyed()||activity.isFinishing()){close();return;}
        int delay=280;
        try{
            if(!activity.hasWindowFocus()){delay=120;return;}
            if(edge!=null&&(!edge.control.isAttachedToWindow()||!edge.holder.isAttachedToWindow()
                ||!edge.url.isAttachedToWindow()||(edge.nav!=null&&!edge.nav.isAttachedToWindow())))detach();
            if(edge==null&&!bind()){
                if(++attempts==20)module.note("Waiting for Edge phone toolbar; native UI retained");
                delay=attempts<20?180:1500;return;
            }
            long now=SystemClock.uptimeMillis();
            if(now>=nextScan){
                if(edge.nav==null&&edge.find("edge_nav_bar_composited_view")!=null){detach();delay=20;return;}
                scan();
            }
            Object tab=edge.currentTab();
            if(tab!=observedTab){
                endPreparation();
                observedTab=tab;events.bind(tab);
                if(bypass!=tab)bypass=null;
            }
            nativePage=edge.isNative(tab);dirty=false;
            if(tab==null||tab==bypass||nativePage||!edge.update(tab)){
                if(preparing&&tab!=null&&tab!=bypass&&!active){
                    applyMasks();loading(!blocked());return;
                }
                disable();return;
            }
            endPreparation();
            if(blocked()){
                loading(false);
                if(active){applyMasks();cover(true);reserveStatus();}
                else if(muted)applyMasks();
                return;
            }
            boolean newPage=pageTab!=edge.lastTab||!edge.host.equals(pageHost);
            if(newPage){
                pageTab=edge.lastTab;pageHost=edge.host;overrideDock=null;
            }
            // A Chromium Surface may report no scroll range while loading any long page.
            // Reserve an input area only for known chat sites or explicit user choice.
            boolean nextDock=overrideDock!=null?overrideDock:Logic.chat(edge.host);
            boolean changed=!active||newPage;
            docked=nextDock;
            boolean fromLoading=bar.loading;
            if(!active)enable();
            cover(false);
            View current=edge.contentView();
            if(content!=current){
                if(content!=null)module.observe(content,null);
                content=current;
                if(content!=null)module.observe(content,this);
                changed=true;
            }
            int offset=edge.offset(content);
            if(changed){
                scrollY=Math.max(0,offset);resetScroll();tallPage=false;
            }else if(offset!=scrollY)scrolled(offset);
            // A fixed-height document needs the whole visible area. Opt in once
            // a document spans the screen, never in response to crossing y=0.
            if(!tallPage&&!scroll.watch&&!documentScroll.watch&&content!=null&&edge.range(content)>decor.getHeight())
                tallPage=true;
            feed.bind((opts.immersive||opts.collapse)&&tallPage&&!docked?content:null,module);
            bar.layoutMode(docked,edge.pageColor());
            if(fromLoading){bar.loading=false;bar.domain.setEnabled(true);}
            bar.bind(edge.host,edge.http,edge.incognito,edge.tabCount());
            if(changed)bar.compact(false,fromLoading);
            bar.insets();
            statusIcons(true);
            reserveStatus();
            bar.backdrop.begin();
            if(bar.progress(edge.loadProgress()))delay=75;
        }catch(Throwable t){
            module.fault("window",t);close();
        }finally{
            if(!closed){decor.removeCallbacks(this);decor.postDelayed(this,delay);}
        }
    }
    private void mute(View view){
        if(view==null)return;
        Mask m=new Mask(view);masks.add(m);m.apply();
    }
    private void maskChrome(){
        if(muted){applyMasks();return;}
        muted=true;
        module.navigation(activity,edge.nav,true);
        mute(edge.control);mute(edge.nav);
        mute(edge.find("edge_bottom_patch_view"));mute(edge.find("toolbar_progress_bar_container"));
        if(opts.immersive)mute(edge.find("edge_top_patch_view"));
        applyMasks();
    }
    private void releaseChrome(){
        if(!muted)return;
        module.navigation(activity,edge.nav,false);
        for(Mask m:masks)m.restore();
        masks.clear();muted=false;
    }
    private void statusIcons(boolean own){
        if(!opts.immersive)return;
        WindowInsetsController controller=activity.getWindow().getInsetsController();
        if(controller==null)return;
        int current=controller.getSystemBarsAppearance()&DARK_STATUS;
        if(own){
            if(appliedIcons<0||current!=appliedIcons)oldIcons=current;
            appliedIcons=bar.light?DARK_STATUS:0;
            if(current!=appliedIcons)controller.setSystemBarsAppearance(appliedIcons,DARK_STATUS);
        }else if(appliedIcons>=0){
            if(current==appliedIcons&&current!=oldIcons)controller.setSystemBarsAppearance(oldIcons,DARK_STATUS);
            appliedIcons=-1;
        }
    }
    private void enable(){
        Window w=activity.getWindow();oldStatus=w.getStatusBarColor();oldNavigation=w.getNavigationBarColor();
        active=true;covered=false;
        maskChrome();
        if(opts.resize&&!resizingFailed){
            fitted=module.fit(activity,edge.control,true);resizingFailed=!fitted;
        }
        if(opts.immersive)w.setStatusBarColor(0);
        w.setNavigationBarColor(0);
        bar.setVisibility(View.VISIBLE);
        decor.postDelayed(reportBounds,480);
        if(!announced){module.note("Phone overlay attached, resize="+fitted+" collapse="+opts.collapse);announced=true;}
    }
    private void report(){
        if(!active||closed||edge==null)return;
        edge.holder.getLocationInWindow(coordinates);
        module.note("viewport y="+coordinates[1]+" height="+edge.holder.getHeight()+
                " reserved="+reservedTop+" bottom="+reservedBottom+" darkIcons="+(appliedIcons==DARK_STATUS));
    }
    private void clipForUnderlap(boolean enable){
        if(!enable){
            for(Clip clip:clips)clip.restore();
            clips.clear();return;
        }
        if(!clips.isEmpty())return;
        View base=edge.find("edge_to_edge_base_layout");
        for(ViewParent parent=edge.holder.getParent();parent instanceof ViewGroup group&&parent!=decor;parent=parent.getParent()){
            clips.add(new Clip(group));
            if(group==base)break;
        }
    }
    // Keep the compositor's measured size constant during scrolling. Translate
    // its surface and input coordinates together without relaying out the page.
    private void moveSurface(int pixels){
        View host=edge.holder;
        float current=host.getTranslationY();
        if(shift==0||current!=appliedTranslation)baseTranslation=current;
        shift=pixels;appliedTranslation=baseTranslation+pixels;
        if(current!=appliedTranslation)host.setTranslationY(appliedTranslation);
    }
    private void positionSurface(){
        int gap=immersivePage?Math.max(0,safeTop-Math.round(scrollY*.5f)):0;
        moveSurface(gap);
        bar.statusGap(immersivePage?gap:safeTop);
    }
    private void reserveStatus(){
        WindowInsets wi=decor.getRootWindowInsets();if(wi==null)return;
        safeTop=wi.getInsets(WindowInsets.Type.statusBars()|WindowInsets.Type.displayCutout()).top;
        View host=edge.holder;
        if(!(host.getLayoutParams() instanceof ViewGroup.MarginLayoutParams lp))return;
        if(host.isLayoutRequested())return;
        host.getLocationInWindow(coordinates);
        if(host.getTranslationY()!=appliedTranslation)shift=0;
        int unshifted=coordinates[1]-shift;
        int old=lp.topMargin;
        if(reservedTop!=0&&old!=appliedTop)reservedTop=0;
        int base=unshifted-reservedTop;
        immersivePage=opts.immersive&&!covered&&!docked&&tallPage&&safeTop>0;
        int needed=covered?0:immersivePage?-Math.max(0,Math.min(safeTop,base)):Math.max(0,Math.min(safeTop,safeTop-base));
        clipForUnderlap(needed<0);
        positionSurface();
        int lower=lp.bottomMargin;
        if(reservedBottom!=0&&lower!=appliedBottom)reservedBottom=0;
        int free=decor.getHeight()-unshifted-host.getHeight()-reservedBottom;
        int wanted=docked&&!covered?bar.bottomSpace(wi):0;
        int take=Math.max(0,wanted-Math.max(0,free));
        if(needed!=reservedTop||take!=reservedBottom){
            originalTop=old-reservedTop;
            reservedTop=needed;
            appliedTop=originalTop+needed;
            lp.topMargin=appliedTop;
            originalBottom=lower-reservedBottom;reservedBottom=take;
            appliedBottom=originalBottom+take;
            lp.bottomMargin=appliedBottom;
            host.setLayoutParams(lp);
            decor.removeCallbacks(reportBounds);decor.postDelayed(reportBounds,440);
        }
    }
    private void disable(){
        endPreparation();
        feed.release();
        if(!active){loading(false);releaseChrome();return;}
        active=false;resetScroll();
        statusIcons(false);
        moveSurface(0);
        immersivePage=false;
        clipForUnderlap(false);
        decor.removeCallbacks(reportBounds);
        if((reservedTop!=0||reservedBottom!=0)&&edge.holder.getLayoutParams() instanceof ViewGroup.MarginLayoutParams lp){
            if(reservedTop!=0&&lp.topMargin==appliedTop)lp.topMargin=originalTop;
            if(reservedBottom!=0&&lp.bottomMargin==appliedBottom)lp.bottomMargin=originalBottom;
            edge.holder.setLayoutParams(lp);
        }
        reservedTop=reservedBottom=0;
        if(bar!=null){bar.setVisibility(View.GONE);bar.reset();}
        releaseChrome();
        if(fitted){module.fit(activity,edge.control,false);fitted=false;}
        Window w=activity.getWindow();
        if(opts.immersive&&w.getStatusBarColor()==0)w.setStatusBarColor(oldStatus);
        if(w.getNavigationBarColor()==0)w.setNavigationBarColor(oldNavigation);
    }
    private void follow(boolean up){
        if(!opts.collapse||bar.small==up)return;
        bar.compact(up,true);
    }
    private void resetScroll(){
        scroll.watch=scroll.horizontal=documentScroll.watch=false;
    }
    void scrolling(boolean value){
        if(!value||closed||!active||suspended||covered){documentScroll.watch=false;return;}
        if(!documentScroll.watch)documentScroll.down(0,-scrollY/density);
    }
    void scrollBegin(boolean towardTop){
        if(!active||closed||covered||suspended||!opts.collapse)return;
        scrolling(true);
        // Chat threads and other nested scrollers can keep the document at y=0.
        // Edge reports true for a downward finger drag, even on a nested list.
        if(!scroll.horizontal&&!(scroll.watch&&scroll.vertical))follow(!towardTop);
    }
    void scrolled(int y){
        if(!active||closed||covered||suspended)return;
        scrollY=Math.max(0,y);
        if(immersivePage)positionSurface();
        // Android can transfer the gesture to Chromium after ACTION_DOWN.
        // Track that drag independently, without following unrelated relayouts.
        if(!documentScroll.watch||(scroll.watch&&scroll.vertical))return;
        int dir=documentScroll.move(0,-scrollY/density);
        if(dir!=0)follow(dir>0);
    }
    void gesture(MotionEvent event){
        if(!active||closed||covered||suspended)return;
        float x=event.getRawX()/density,y=event.getRawY()/density;
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                // This hook only sees events dispatched to the browser surface.
                // The three controls are siblings and never reach this point.
                documentScroll.watch=false;
                scroll.down(x,y);break;
            case MotionEvent.ACTION_MOVE:
                int dir=scroll.move(x,y);
                if(dir!=0)follow(dir>0);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                scroll.watch=false;break;
        }
    }
    void action(int what){
        if(closed||!active||edge==null)return;
        if(what==EXPAND){bar.compact(false,true);return;}
        if(what==DOCK){
            overrideDock=!docked;
            toast(overrideDock?"底栏已为网页让出空间":"已切换为悬浮底栏");
            wake();return;
        }
        try{
            Object prior=edge.lastTab;
            if(!edge.update()||edge.lastTab!=prior){wake();return;}
            if(what==RESTORE){bypass=prior;disable();toast("已恢复原生工具栏，切换标签或重新进入后恢复凝光");return;}
            nextScan=0;
            if(!edge.act(what,bar.address) && what!=NEXT && what!=PREVIOUS){
                module.note("Action unavailable "+what);toast("此操作暂不可用，长按域名可恢复原生栏");
            }
        }catch(Throwable t){
            module.fault("action "+what,t);toast("此操作暂不可用，长按域名可恢复原生栏");
        }
        wake();
    }
    void surface(String state){module.note(state);}
    void toast(String s){Toast.makeText(activity,s,Toast.LENGTH_SHORT).show();}

    private static final class Clip {
        final ViewGroup parent;
        final boolean children,padding;
        Clip(ViewGroup group){
            parent=group;children=group.getClipChildren();padding=group.getClipToPadding();
            if(children)group.setClipChildren(false);
            if(padding)group.setClipToPadding(false);
        }
        void restore(){
            if(children)parent.setClipChildren(true);
            if(padding)parent.setClipToPadding(true);
        }
    }
    private static final class Mask {
        final View v;final float x,alpha;final int accessibility;final float off;
        Mask(View v){this.v=v;x=v.getTranslationX();alpha=v.getAlpha();accessibility=v.getImportantForAccessibility();off=-2f*Math.max(1,v.getResources().getDisplayMetrics().widthPixels);}
        void apply(){
            if(v.getAlpha()!=0)v.setAlpha(0);
            if(v.getTranslationX()!=off)v.setTranslationX(off);
            if(v.getImportantForAccessibility()!=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS)
                v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        void restore(){
            if(v.getTranslationX()==off)v.setTranslationX(x);
            if(v.getAlpha()==0)v.setAlpha(alpha);
            if(v.getImportantForAccessibility()==View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS)v.setImportantForAccessibility(accessibility);
        }
    }
}

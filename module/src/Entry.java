package dev.edgeglass.module;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import io.github.libxposed.api.XposedModule;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

/** Loaded only by the framework. The launcher never resolves the hook API. */
public final class Entry extends XposedModule {
    private static final String TAG="EdgeGlass";
    private static final String MAIN="org.chromium.chrome.browser.ChromeTabbedActivity";
    private final WeakHashMap<Activity,WeakReference<Session>> sessions=new WeakHashMap<>();
    private final WeakHashMap<View,WeakReference<Session>> gestures=new WeakHashMap<>();
    private final WeakHashMap<Object,Boolean> collapsed=new WeakHashMap<>();
    private final WeakHashMap<View,Boolean> hiddenNav=new WeakHashMap<>();
    private final WeakHashMap<Activity,Boolean> hiddenToolbar=new WeakHashMap<>();
    private boolean browser, installed, checked, supported, measured;
    private ClassLoader loader;

    @Override public void onModuleLoaded(ModuleLoadedParam p){
        browser=Options.EDGE.equals(p.getProcessName());
    }
    @Override public void onPackageReady(PackageReadyParam p){
        if(!browser || installed || !p.isFirstPackage() || !Options.EDGE.equals(p.getPackageName()))return;
        installed=true;
        loader=p.getClassLoader();
        try{
            Class<?> tabbed=Class.forName(MAIN,false,loader);
            hook(tabbed.getDeclaredMethod("onMAMPause")).intercept(chain->{
                try{Session s=session((Activity)chain.getThisObject());if(s!=null)s.suspend();}catch(Throwable error){fault("pause",error);}
                return chain.proceed();
            });
            hook(Edge.method(tabbed,"onMAMDestroy")).intercept(chain->{
                try{remove((Activity)chain.getThisObject());}catch(Throwable error){fault("cleanup",error);}
                return chain.proceed();
            });
            hook(tabbed.getDeclaredMethod("onMAMResume")).intercept(chain->{
                Object result=chain.proceed();
                try{resume((Activity)chain.getThisObject());}catch(Throwable error){fault("resume",error);}
                return result;
            });
            note("Edge Glass 0.1.11 · lifecycle ready");
        }catch(Throwable error){fault("lifecycle",error);}
    }
    void note(String text){try{log(Log.INFO,TAG,text);}catch(Throwable ignored){Log.i(TAG,text);}}
    void fault(String step,Throwable t){
        // Do not include exception messages, URLs, typed text, or page content.
        try{log(Log.WARN,TAG,step+" / "+t.getClass().getSimpleName());}catch(Throwable ignored){}
    }
    private void check(Activity a)throws Exception{
        PackageInfo info=a.getPackageManager().getPackageInfo(Options.EDGE,0);
        checked=true;
        if(info.getLongVersionCode()!=Options.BUILD || !Options.VERSION.equals(info.versionName)){
            note("Unsupported Edge build. Native UI retained.");return;
        }
        supported=true;
        try{
            Class<?> holder=Class.forName("org.chromium.chrome.browser.compositor.CompositorViewHolder",false,loader);
            Method input=holder.getDeclaredMethod("dispatchTouchEvent",MotionEvent.class);
            hook(input).intercept(chain->{
                try{
                    WeakReference<Session> ref=gestures.get((View)chain.getThisObject());
                    Session s=ref==null?null:ref.get();
                    if(s!=null)s.gesture((MotionEvent)chain.getArg(0));
                }catch(Throwable t){fault("page gesture",t);}
                return chain.proceed();
            });
        }catch(Throwable t){fault("scroll observer",t);}
        try{
            Class<?> content=Class.forName("org.chromium.components.embedder_support.view.ContentView",false,loader);
            hook(content.getDeclaredMethod("onScrollChanged",int.class,int.class,int.class,int.class)).intercept(chain->{
                Object result=chain.proceed();
                try{
                    WeakReference<Session> ref=gestures.get((View)chain.getThisObject());
                    Session s=ref==null?null:ref.get();
                    if(s!=null)s.scrolled((int)chain.getArg(1));
                }catch(Throwable ignored){}
                return result;
            });
        }catch(Throwable t){fault("content offset",t);}
        try{
            Class<?> manager=Class.forName("org.chromium.content.browser.GestureListenerManagerImpl",false,loader);
            Field target=manager.getDeclaredField("g");target.setAccessible(true);
            hook(manager.getDeclaredMethod("onScrollBegin",boolean.class)).intercept(chain->{
                try{
                    WeakReference<Session> ref=gestures.get(target.get(chain.getThisObject()));
                    Session current=ref==null?null:ref.get();
                    if(current!=null)current.scrollBegin((boolean)chain.getArg(0));
                }catch(Throwable ignored){}
                return chain.proceed();
            });
        }catch(Throwable t){fault("browser scroll",t);}
        try{
            // Edge 158 also submits the bar's cached texture as an independent Chromium scene layer.
            // mss is shared with other surfaces, so match its exact source View by identity.
            Class<?> scene=Class.forName("mss",false,loader);
            Field source=scene.getDeclaredField("h");source.setAccessible(true);
            Method visible=scene.getDeclaredMethod("m0");
            if(visible.getReturnType()!=boolean.class)throw new NoSuchMethodException();
            hook(visible).intercept(chain->{
                Object result=chain.proceed();
                if(Boolean.TRUE.equals(result)&&!hiddenNav.isEmpty()){
                    try{
                        View v=(View)source.get(chain.getThisObject());
                        Boolean state=hiddenNav.get(v);
                        if(state!=null){
                            if(!state){hiddenNav.put(v,true);note("Edge navigation scene suppressed");}
                            return false;
                        }
                    }catch(Throwable ignored){}
                }
                return result;
            });
        }catch(Throwable t){fault("navigation scene",t);}
        try{
            // Chrome's toolbar texture has a separate overlay from the navigation row.
            Class<?> provider=Class.forName("cez",false,loader);
            Field presenter=provider.getDeclaredField("c");presenter.setAccessible(true);
            Field manager=presenter.getType().getDeclaredField("i");manager.setAccessible(true);
            Field host=manager.getType().getDeclaredField("a");host.setAccessible(true);
            Method visible=provider.getDeclaredMethod("m0");
            if(visible.getReturnType()!=boolean.class)throw new NoSuchMethodException();
            hook(visible).intercept(chain->{
                if(!hiddenToolbar.isEmpty())try{
                    Activity window=(Activity)host.get(manager.get(presenter.get(chain.getThisObject())));
                    Boolean seen=hiddenToolbar.get(window);
                    if(seen!=null){
                        if(!seen){hiddenToolbar.put(window,true);note("Edge address scene suppressed");}
                        return false;
                    }
                }catch(Throwable ignored){}
                return chain.proceed();
            });
        }catch(Throwable t){fault("address scene",t);}
        try{
            // Edge 158 phone toolbar at the bottom, bottom navigation and optional top toolbar.
            height("yxb","getHeight","c","a");
            height("eja","getHeight","a","j0");
            height("x1c","O","n",null);
            measured=true;
        }catch(Throwable t){fault("layout compatibility",t);}
    }
    private void height(String layer,String name,String first,String second)throws Exception{
        Class<?> type=Class.forName(layer,false,loader);
        Method m=type.getDeclaredMethod(name);
        Field f=type.getDeclaredField(first); f.setAccessible(true);
        Field owner=second==null?null:f.getType().getDeclaredField(second);
        if(owner!=null)owner.setAccessible(true);
        if(m.getReturnType()!=int.class)throw new NoSuchMethodException();
        hook(m).intercept(chain->{
            Object result=chain.proceed();
            try{
                if(!collapsed.isEmpty() && result instanceof Integer && (Integer)result>0){
                    Object parent=f.get(chain.getThisObject());
                    Object key=owner==null?parent:owner.get(parent);
                    if(collapsed.containsKey(key))return 0;
                }
            }catch(Throwable ignored){}
            return result;
        });
    }
    private void resume(Activity a)throws Exception{
        if(!Options.EDGE.equals(a.getPackageName()) || a.isFinishing() || a.isDestroyed())return;
        if(!checked)check(a);
        if(!supported)return;
        SharedPreferences prefs=null;
        try{prefs=getRemotePreferences(Options.GROUP);}catch(Throwable t){fault("prefs",t);}
        Options opts=new Options(prefs);
        Session previous=session(a);
        if(previous!=null&&previous.reuse(opts))return;
        remove(a);
        if(!opts.enabled)return;
        Session s=new Session(this,a,opts);
        sessions.put(a,new WeakReference<>(s));
        s.start();
    }
    private Session session(Activity a){
        WeakReference<Session> ref=sessions.get(a);
        return ref==null?null:ref.get();
    }
    private void remove(Activity a){
        WeakReference<Session> ref=sessions.remove(a);
        Session s=ref==null?null:ref.get();
        if(s!=null)s.close();
    }
    void observe(View holder,Session s){
        if(s==null)gestures.remove(holder);else gestures.put(holder,new WeakReference<>(s));
    }
    void navigation(Activity a,View nav,boolean hide){
        if(hide)hiddenToolbar.put(a,false);else hiddenToolbar.remove(a);
        if(nav==null)return;
        if(hide)hiddenNav.put(nav,false);else hiddenNav.remove(nav);
    }
    boolean fit(Activity a,View control,boolean on){
        if(!measured)return false;
        if(on){collapsed.put(a,true);collapsed.put(control,true);}
        else{collapsed.remove(a);collapsed.remove(control);}
        try{
            recompute(a);return true;
        }catch(Throwable t){
            collapsed.remove(a);collapsed.remove(control);
            try{recompute(a);}catch(Throwable ignored){}
            fault("resize",t);return false;
        }
    }
    // Recalculate each stack with its own logic. Keyboard, banners and unrelated layers keep their height.
    private void recompute(Activity a)throws Exception{
        Object root=Edge.get(a,"l0");
        Object lower=Edge.get(root,"e1"),upper=Edge.get(root,"f1");
        if(lower==null||!lower.getClass().getName().equals("ki3"))throw new IllegalStateException();
        if(upper!=null&&!"ycz".equals(upper.getClass().getName()))throw new IllegalStateException();
        Edge.method(lower.getClass(),"f",boolean.class).invoke(lower,false);
        if(upper!=null)Edge.method(upper.getClass(),"m",boolean.class).invoke(upper,false);
    }
}

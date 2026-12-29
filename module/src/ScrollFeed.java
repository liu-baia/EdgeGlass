package dev.edgeglass.module;

import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/** Request root offset updates while an immersive document is visible. */
final class ScrollFeed {
    private static final int ALL_UPDATES=2;
    private final Object token=new Object();
    private Object manager;
    private Map<Object,Integer> requests;
    private Field nativeHandle;
    private Method refresh;
    private View source;
    private boolean failed;

    @SuppressWarnings("unchecked")
    void bind(View view,Entry module){
        if(view==source)return;
        release();
        if(view==null||failed)return;
        try{
            ClassLoader loader=view.getClass().getClassLoader();
            Class<?> type=Class.forName("org.chromium.content.browser.GestureListenerManagerImpl",false,loader);
            Class<?> web=Class.forName("org.chromium.content_public.browser.WebContents",false,loader);
            Object contents=Edge.get(view,"a");
            if(contents==null)return;
            Object target=Edge.method(type,"e",web).invoke(null,contents);
            if(target==null)return;
            nativeHandle=type.getDeclaredField("j");nativeHandle.setAccessible(true);
            if(nativeHandle.getLong(target)==0)return;
            refresh=Edge.method(type,"l");
            // Edge 158 keeps listener callbacks and update-rate requests separately.
            // Only add our own rate request. l() combines rates by maximum, so
            // another feature's existing registration survives add and removal.
            requests=(Map<Object,Integer>)Edge.get(target,"d");
            manager=target;source=view;
            requests.put(token,ALL_UPDATES);
            refresh.invoke(target);
        }catch(Throwable t){
            release();failed=true;module.fault("root scroll updates",t);
        }
    }

    void release(){
        if(manager==null)return;
        try{
            if(requests.remove(token)!=null&&nativeHandle.getLong(manager)!=0)refresh.invoke(manager);
        }catch(Throwable ignored){}
        manager=null;source=null;requests=null;
    }
}

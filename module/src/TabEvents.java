package dev.edgeglass.module;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Observer for the foreground tab only, including its native new-tab page. */
final class TabEvents implements InvocationHandler {
    private final Session owner;
    private final Entry module;
    private Object tab,listener;
    private Method add,remove;
    private boolean unavailable;

    TabEvents(Session owner,Entry module){
        this.owner=owner;this.module=module;
    }
    void bind(Object next){
        if(next==tab||unavailable)return;
        Object old=tab;tab=null;
        if(old!=null)try{remove.invoke(old,listener);}catch(Throwable ignored){}
        if(next==null)return;
        try{
            if(listener==null){
                ClassLoader loader=next.getClass().getClassLoader();
                Class<?> observer=Class.forName("ufx",false,loader);
                Class<?> type=Class.forName("org.chromium.chrome.browser.tab.Tab",false,loader);
                add=type.getMethod("f0",observer);
                remove=type.getMethod("Z",observer);
                listener=Proxy.newProxyInstance(loader,new Class<?>[]{observer},this);
            }
            add.invoke(next,listener);
            tab=next;
        }catch(Throwable t){
            unavailable=true;module.fault("tab observer",t);
        }
    }
    @Override public Object invoke(Object proxy,Method method,Object[] args){
        String name=method.getName();
        if(method.getDeclaringClass()==Object.class){
            if("hashCode".equals(name))return System.identityHashCode(proxy);
            if("equals".equals(name))return proxy==args[0];
            return "EdgeGlassTabObserver";
        }
        if(tab==null)return null;
        try{
            if("onContentViewScrollingStateChanged".equals(name)){
                owner.scrolling((boolean)args[0]);return null;
            }
            if(args==null||args.length==0||args[0]!=tab)return null;
            switch(name){
                case "onLoadUrl", "onDidStartNavigationInPrimaryMainFrame", "onPageLoadStarted" ->
                    owner.navigationStarted(tab,name,args[1]);
                case "onPageLoadFailed", "onLoadStopped", "onPageLoadFinished", "onDestroyed", "onHidden" ->
                    owner.navigationChanged(true);
                case "onContentChanged", "onUrlUpdated", "onShown", "onBackgroundColorChanged",
                     "onDidChangeThemeColor", "onDidFinishNavigationInPrimaryMainFrame" ->
                    owner.navigationChanged(false);
            }
        }catch(Throwable t){module.fault("tab event",t);}
        return null;
    }
}

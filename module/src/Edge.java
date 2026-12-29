package dev.edgeglass.module;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import static dev.edgeglass.module.Logic.*;

/** Bindings are pinned to the package version in Options. */
final class Edge {
    final Activity activity;
    final View holder,control,nav,url;
    private final Method current,action,readUrl,spec,privateMode,nativePage,destroyed;
    private final Method background,content,loadingProgress;
    private Method scrollOffset,scrollRange;
    private final HashMap<String,Integer> ids=new HashMap<>();
    private final View tabKey;
    private final TextView count;
    String host="";
    boolean incognito,http;
    Object lastTab;

    static Method method(Class<?> type,String name,Class<?>...args)throws NoSuchMethodException{
        for(Class<?> cl=type;cl!=null;cl=cl.getSuperclass()){
            try{
                Method m=cl.getDeclaredMethod(name,args);m.setAccessible(true);return m;
            }catch(NoSuchMethodException ignored){}
        }
        throw new NoSuchMethodException(name);
    }
    static Object get(Object src,String name)throws Exception{
        for(Class<?> cl=src.getClass();cl!=null;cl=cl.getSuperclass()){
            try{
                Field f=cl.getDeclaredField(name);f.setAccessible(true);return f.get(src);
            }catch(NoSuchFieldException ignored){}
        }
        throw new NoSuchFieldException(name);
    }
    int id(String name){
        Integer old=ids.get(name);
        if(old!=null)return old;
        int id=activity.getResources().getIdentifier(name,"id",Options.EDGE);
        ids.put(name,id);return id;
    }
    View find(String name){int value=id(name);return value==0?null:activity.findViewById(value);}
    View in(View parent,String name){
        int value=id(name);return parent==null||value==0?null:parent.findViewById(value);
    }
    static View named(View v,String suffix){
        if(v==null)return null;
        if(v.getClass().getName().endsWith(suffix))return v;
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){
                View r=named(group.getChildAt(i),suffix);if(r!=null)return r;
            }
        }
        return null;
    }
    Edge(Activity a,View compositor,View chrome,View bottom,View address)throws Exception{
        activity=a;holder=compositor;control=chrome;nav=bottom;url=address;
        ClassLoader loader=a.getClassLoader();
        current=method(holder.getClass(),"g");
        Class<?> tab=current.getReturnType();
        readUrl=tab.getMethod("getUrl");
        spec=method(readUrl.getReturnType(),"k");
        privateMode=tab.getMethod("isIncognito");
        nativePage=tab.getMethod("isNativePage");
        destroyed=tab.getMethod("isDestroyed");
        background=tab.getMethod("getBackgroundColor");
        content=tab.getMethod("getContentView");
        loadingProgress=tab.getMethod("U");
        action=method(a.getClass(),"p3",int.class,boolean.class,Bundle.class,Class.forName("iql",false,loader));
        View key=in(nav,"tab_center_button");
        if(key==null)key=named(control,".TabStackButton");
        if(key==null)key=in(control,"tab_switcher_button");
        tabKey=key;
        TextView number=null;
        if(key!=null)try{number=(TextView)get(key,"c");}catch(Exception ignored){}
        count=number;
    }
    String tabCount(){
        if(count==null)return "";
        CharSequence s=count.getText();
        return s!=null && s.length()<=3?s.toString():"";
    }
    Object currentTab()throws Exception{
        Object tab=current.invoke(holder);
        return tab==null||(boolean)destroyed.invoke(tab)?null:tab;
    }
    boolean isNative(Object tab)throws Exception{
        return tab==null||(boolean)nativePage.invoke(tab);
    }
    boolean webRequest(String event,Object value)throws Exception{
        if("onLoadUrl".equals(event))return Logic.origin((String)get(value,"a"))!=null;
        if("onDidStartNavigationInPrimaryMainFrame".equals(event))value=get(value,"f");
        return value!=null&&Logic.origin((String)spec.invoke(value))!=null;
    }
    boolean update()throws Exception{
        Object tab=currentTab();
        return !isNative(tab)&&update(tab);
    }
    boolean update(Object tab)throws Exception{
        Object u=readUrl.invoke(tab);
        if(u==null)return false;
        String raw=(String)spec.invoke(u);
        String origin=Logic.origin(raw);
        if(origin==null)return false;
        incognito=(boolean)privateMode.invoke(tab);
        http=raw.startsWith("http:");
        host=origin;lastTab=tab;
        return true;
    }
    int pageColor(){
        try{return (int)background.invoke(lastTab);}catch(Exception ignored){return 0;}
    }
    float loadProgress(){
        try{return (float)loadingProgress.invoke(lastTab);}catch(Exception ignored){return 1f;}
    }
    View contentView(){
        try{return (View)content.invoke(lastTab);}catch(Exception ignored){return null;}
    }
    int offset(View view){
        if(view==null)return 0;
        try{
            if(scrollOffset==null||!scrollOffset.getDeclaringClass().isInstance(view))
                scrollOffset=method(view.getClass(),"computeVerticalScrollOffset");
            return (int)scrollOffset.invoke(view);
        }catch(Exception ignored){return 0;}
    }
    int range(View view){
        try{
            if(scrollRange==null||!scrollRange.getDeclaringClass().isInstance(view))
                scrollRange=method(view.getClass(),"computeVerticalScrollRange");
            return (int)scrollRange.invoke(view);
        }catch(Exception ignored){return 0;}
    }
    private boolean command(String name)throws Exception{
        int value=id(name);
        return value!=0 && Boolean.TRUE.equals(action.invoke(activity,value,true,null,null));
    }
    private boolean click(View v){return v!=null&&v.isEnabled()&&v.hasOnClickListeners()&&v.performClick();}
    boolean act(int what,View anchor)throws Exception{
        switch(what){
            case BACK:
                View back=in(nav,"back_button");
                if(back!=null&&back.hasOnClickListeners()){
                    if(back.isEnabled())return back.performClick();
                    return true;
                }
                return command("back_menu_id");
            case HISTORY: return command("open_history_menu_id");
            case TABS:
                if(click(tabKey)||click(named(control,".TabStackButton"))||click(in(control,"tab_switcher_button")))return true;
                return click(in(nav,"bottom_button_container_4"));
            case NEW_TAB: return command(incognito?"new_incognito_tab_menu_id":"new_tab_menu_id");
            case MENU:
                if(click(in(nav,"overflow_button_bottom"))||click(in(control,"overflow_button_top")))return true;
                method(activity.getClass(),"openOverflowMenu",View.class).invoke(activity,anchor);return true;
            case SITE: return click(in(control,"location_bar_status_icon_view"))||click(in(control,"location_bar_status"))||command("info_menu_id");
            case EDIT: return command("focus_url_bar")||click(in(control,"location_bar"))||url.requestFocus();
            case RELOAD: return command("reload_menu_id");
            case NEXT: return command("select_next_tab");
            case PREVIOUS: return command("select_previous_tab");
            default:return false;
        }
    }
}

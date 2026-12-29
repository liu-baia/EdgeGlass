package dev.edgeglass.module;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

public final class GlassApp extends Application implements XposedServiceHelper.OnServiceListener {
    volatile XposedService service;
    Runnable changed;
    @Override public void onCreate(){
        super.onCreate();
        XposedServiceHelper.registerListener(this);
    }
    private void signal(){
        new Handler(Looper.getMainLooper()).post(()->{if(changed!=null)changed.run();});
    }
    @Override public void onServiceBind(XposedService s){service=s;signal();}
    @Override public void onServiceDied(XposedService s){if(service==s)service=null;signal();}
}

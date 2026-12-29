package dev.edgeglass.module;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.util.ArraySet;
import android.view.*;
import java.util.Set;

/** The same system APIs, types and blur radii as the verified 1.2 sample. */
final class Material {
    private static final String PREFIX="com.oplus.view.material.OplusMaterial";
    private static void background(View v, Object effect)throws Exception{
        if(effect==null)throw new IllegalArgumentException();
        Object result=Class.forName("com.oplus.view.OplusViewBackgroundRenderEffect")
            .getMethod("setBackgroundRenderEffect",RenderEffect.class,View.class).invoke(null,effect,v);
        if(Boolean.FALSE.equals(result))throw new IllegalStateException();
    }
    private static Class<?> util()throws Exception{return Class.forName(PREFIX+"Util");}
    private static void set(View v,String name,Object... args)throws Exception{
        Class<?> type=Class.forName(PREFIX+name+"Params");
        Class<?>[] sig=args.length==2?new Class[]{float.class,float.class}:args.length==4?
            new Class[]{int.class,float.class,float.class,float.class}:new Class[]{int.class,int.class,int.class,float.class,float.class};
        Object result=util().getMethod("set"+name+"Params",View.class,type).invoke(null,v,type.getConstructor(sig).newInstance(args));
        if(Boolean.FALSE.equals(result))throw new IllegalStateException();
    }
    private static String failure(Throwable t){
        return (t.getCause()!=null?t.getCause():t).getClass().getSimpleName();
    }
    static String top(View v,boolean lightIcons){
        int tint=lightIcons?0x6505101b:0x70ffffff;
        v.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{tint,0}));
        try{
            Object gradient=Class.forName("com.oplus.graphics.OplusRenderEffect")
                .getMethod("createGradientBlurEffect",float.class,float.class,boolean.class,float.class)
                .invoke(null,30f,0f,true,3f);
            background(v,gradient);
            return "accepted";
        }catch(Throwable t){return failure(t);}
    }
    static void panes(View[] views,float d){panes(views,d,false,true);}

    // Keep the browser-surface blur visible even if one OEM decoration is unavailable.
    // A second MetaBall registration must not replace a working glass pane with a solid fill.
    static String panes(View[] views,float d,boolean light,boolean geometry){
        Set<View> group=new ArraySet<>();
        String result="accepted";
        String stage="blur";
        for(View v:views){
            boolean middle=v==views[2];
            GradientDrawable coat=new GradientDrawable();
            coat.setCornerRadius(1000*d);
            coat.setColor(light?0x42ffffff:0x48101a24);
            coat.setStroke(Math.max(1,Math.round(.36f*d)),light?0x3a364759:0x50ffffff);
            v.setElevation(2.5f*d);
            v.setOutlineAmbientShadowColor(0x54111b29);
            v.setOutlineSpotShadowColor(0x30111b29);
            v.setBackground(coat);
            try{
                stage="blur";
                RenderEffect blur=RenderEffect.createBlurEffect(25f,25f,Shader.TileMode.MIRROR);
                RenderEffect tint=RenderEffect.createColorFilterEffect(
                    new BlendModeColorFilter(light?0x39fafafa:0x68262626,BlendMode.LUMINOSITY),blur);
                background(v,tint);
                if(!geometry)continue;
                stage="corner";
                set(v,"Corner",v.getHeight()/2f,middle?1f:2f);
                stage="edge";
                set(v,"Edge",1,2.5f*d,.8f,0f);
                stage="shadow";
                set(v,"Shadow",1,1f,light?.10f:.03f,1f);
                stage="fusion";
                set(v,"MetaBall",middle?1:2,0,Math.round(4*d),1.5f,2f);
                group.add(v);
            }catch(Throwable t){
                if(group.isEmpty())result=stage+" "+failure(t);
                if(stage.equals("blur"))coat.setColor(light?0x70ffffff:0x7611202c);
            }
        }
        if(group.size()==views.length)try{
            if(Boolean.FALSE.equals(util().getMethod("setMetaBallChain",Set.class).invoke(null,group)))
                return "chain declined";
        }catch(Throwable t){return "chain "+failure(t);}
        return result;
    }
}

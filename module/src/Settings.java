package dev.edgeglass.module;

import android.app.Activity;
import android.os.Bundle;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import io.github.libxposed.service.XposedService;

public final class Settings extends Activity {
    private static final int MINT=0xff88e3d0,INK=0xffeef7f8,MUTED=0xffa4b4ba,PANEL=0xff172329;
    private LinearLayout page;
    private SharedPreferences prefs;
    private GlassApp app;
    private float density;
    private int dp(float x){return Math.round(x*density);}
    private TextView text(String s,int size,int color){
        TextView v=new TextView(this);v.setText(s);v.setTextColor(color);v.setTextSize(size);
        v.setGravity(Gravity.CENTER_VERTICAL);v.setLineSpacing(dp(2),1);v.setIncludeFontPadding(false);return v;
    }
    private GradientDrawable bg(int color,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;
    }
    private void add(View v,int gap,int height){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height);p.topMargin=dp(gap);page.addView(v,p);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);density=getResources().getDisplayMetrics().density;
        getWindow().setDecorFitsSystemWindows(false);getWindow().setStatusBarColor(0);getWindow().setNavigationBarColor(0);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xff0c151a);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(a.left,a.top,a.right,a.bottom);return i;});
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        int side=Math.max(dp(20),(getResources().getDisplayMetrics().widthPixels-dp(540))/2);
        page.setPadding(side,dp(18),side,dp(36));scroll.addView(page);setContentView(scroll);
        app=(GlassApp)getApplication();
    }
    @Override public void onStart(){super.onStart();app.changed=this::render;render();}
    @Override public void onStop(){app.changed=null;super.onStop();}
    private void render(){
        page.removeAllViews();prefs=null;
        XposedService s=app.service;
        String status="等待 LSPosed 连接";
        if(s!=null)try{
            prefs=s.getRemotePreferences(Options.GROUP);
            status=s.getScope().contains(Options.EDGE)?"已选择 Edge  ·  API "+s.getApiVersion():"请在作用域选择 Edge";
        }catch(Throwable e){status="设置服务连接失败";}
        TextView heading=text("Edge Glass",31,INK);heading.setTypeface(Typeface.DEFAULT_BOLD);
        add(heading,4,-2);add(text(status,14,prefs!=null?MINT:0xfff3c98c),6,-2);
        add(new Preview(),20,dp(128));
        Options o=new Options(prefs);
        if(prefs==null){
            TextView hint=text("请在 LSPosed 中启用 Edge Glass，勾选 Microsoft Edge，再重新打开设置页。",15,INK);
            hint.setBackground(bg(PANEL,20));hint.setPadding(dp(16),dp(16),dp(16),dp(16));add(hint,16,-2);
        }
        add(text("浏览界面",14,MINT),22,-2);
        toggle("enabled","启用悬浮底栏",o.enabled);
        toggle("immersive","顶部渐进模糊",o.immersive);
        toggle("collapse","滚动时收为域名胶囊",o.collapse);
        toggle("resize","扩展网页显示区域",o.resize);
        add(text("模糊效果",14,MINT),22,-2);
        slider("statusExtra","状态栏下方延伸",0,24,o.statusExtra," dp");
        slider("statusBlur","顶部模糊半径",3,22,o.statusBlur," dp");
        slider("barBlur","底栏模糊半径",3,22,o.barBlur," dp");
        add(text("底栏与手感",14,MINT),22,-2);
        slider("bottom","距导航区",4,48,o.bottom," dp");
        slider("bounce","松手回弹",0,100,o.bounce,"%");
        TextView reset=text("恢复默认设置",15,MINT);reset.setBackground(bg(0xff183633,18));reset.setGravity(Gravity.CENTER);
        reset.setEnabled(prefs!=null);reset.setOnClickListener(v->{if(prefs!=null){prefs.edit().clear().apply();render();}});
        add(reset,14,dp(48));
        add(text("设置保存后，退出并重新进入 Edge。如未更新，请彻底关闭 Edge 后重开。",13,MUTED),14,-2);
        add(text("使用手势",14,MINT),22,-2);
        add(text("上滑地址栏打开菜单，下滑切换悬浮或留位，左右滑动切换标签。长按左键查看历史，长按右键新建标签。长按域名可临时切回原生工具栏。",14,INK),10,-2);
        String version="";
        try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){}
        add(text("Edge "+Options.VERSION+"   ·   ColorOS 17   ·   v"+version,12,MUTED),22,-2);
    }
    private void toggle(String key,String name,boolean on){
        Switch v=new Switch(this);v.setText(name);v.setTextColor(INK);v.setTextSize(16);v.setSwitchMinWidth(dp(45));
        v.setBackground(bg(PANEL,17));v.setPadding(dp(16),dp(8),dp(16),dp(8));v.setMinHeight(dp(58));
        v.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{MINT,0xff90a0a9}));
        v.setChecked(on);v.setEnabled(prefs!=null);v.setOnCheckedChangeListener((button,value)->{
            if(prefs!=null)prefs.edit().putBoolean(key,value).apply();});
        add(v,7,-2);
    }
    private void slider(String key,String name,int min,int max,int initial,String unit){
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setBackground(bg(PANEL,17));
        box.setPadding(dp(16),dp(14),dp(16),dp(4));
        LinearLayout header=new LinearLayout(this);box.addView(header);
        header.addView(text(name,16,INK),new LinearLayout.LayoutParams(0,-2,1));
        TextView label=text(initial+unit,15,MINT);header.addView(label);
        SeekBar v=new SeekBar(this);v.setMin(min);v.setMax(max);v.setProgress(initial);v.setContentDescription(name);
        v.setProgressTintList(ColorStateList.valueOf(MINT));v.setThumbTintList(ColorStateList.valueOf(MINT));
        v.setEnabled(prefs!=null);box.addView(v,-1,dp(48));
        v.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            boolean tracking;
            public void onStartTrackingTouch(SeekBar bar){tracking=true;}
            public void onProgressChanged(SeekBar bar,int n,boolean user){
                label.setText(n+unit);if(user&&!tracking)save(n);
            }
            void save(int n){if(prefs!=null)prefs.edit().putInt(key,n).apply();}
            public void onStopTrackingTouch(SeekBar bar){tracking=false;save(bar.getProgress());}
        });add(box,8,-2);
    }
    private final class Preview extends FrameLayout {
        View[] panes=new View[3];
        boolean ready;
        Preview(){
            super(Settings.this);
            GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff14516a,0xff347f91,0xff92ebd0});
            g.setCornerRadius(dp(22));setBackground(g);setClipToOutline(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            for(int i=0;i<3;i++){
                View pane=panes[i]=new View(Settings.this);pane.setBackgroundColor(0);addView(pane);
                pane.setOutlineProvider(new ViewOutlineProvider(){
                    @Override public void getOutline(View v,Outline o){o.setRoundRect(0,0,v.getWidth(),v.getHeight(),v.getHeight()/2f);}
                });
            }
            addView(new Glyph(Settings.this,Logic.BACK));addView(new Glyph(Settings.this,Logic.TABS));
            TextView label=text("edge.example",14,Color.WHITE);label.setGravity(Gravity.CENTER);label.setSingleLine(true);addView(label);
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);Path path=new Path();
            for(int i=0;i<3;i++){
                path.reset();float y=dp(56+i*15),w=getWidth();
                path.moveTo(0,y);path.cubicTo(w*.35f,y+dp(115),w*.65f,y-dp(125),w,y-dp(10));
                path.lineTo(w,getHeight());path.lineTo(0,getHeight());path.close();
                paint.setColor(new int[]{0x80c6ffef,0x99004769,0x9c09283d}[i]);c.drawPath(path,paint);
            }
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            int w=r-l,size=dp(46),y=(b-t-size)/2;
            for(int i=0;i<6;i++){
                int k=i%3,x=k==0?dp(14):k==1?w-size-dp(14):size+dp(24);
                int width=k==2?Math.max(1,w-2*x):size;
                View v=getChildAt(i);v.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(size,MeasureSpec.EXACTLY));
                v.layout(x,y,x+width,y+size);
            }
            if(!ready){ready=true;Material.panes(panes,density);}
        }
    }
}

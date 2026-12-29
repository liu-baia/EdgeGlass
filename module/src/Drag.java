package dev.edgeglass.module;

import android.view.*;
import static dev.edgeglass.module.Logic.*;

final class Drag implements View.OnTouchListener,Choreographer.FrameCallback {
    final Bar bar;
    final int index;
    final float[] pos={0,0,1,1},goal={0,0,1,1},speed=new float[4];
    final int slop;
    float x0,y0,baseX,baseY;
    long last;
    boolean held,dragged,pending,longDone;
    View pressed;
    Drag(Bar b,int i){
        bar=b;index=i;
        slop=ViewConfiguration.get(b.getContext()).getScaledTouchSlop();
    }
    private final Runnable hold=()->{
        if(held&&!dragged&&pressed!=null){
            longDone=true;
            pressed.performLongClick();
        }
    };
    private void target(float x,float y,float sx,float sy){
        goal[0]=x;goal[1]=y;goal[2]=sx;goal[3]=sy;
        if(!pending){last=0;queue();}
    }
    private void queue(){pending=true;Choreographer.getInstance().postFrameCallback(this);}
    public void doFrame(long ns){
        pending=false;
        if(!bar.isAttachedToWindow()||!bar.isShown())return;
        float dt=last==0?.008f:(ns-last)*1e-9f;
        last=ns;
        boolean active=step(pos,goal,speed,dt,held,bar.owner.opts.bounce);
        bar.transform(index);
        if(active)queue();
    }
    void cancel(){
        bar.removeCallbacks(hold);
        if(pending)Choreographer.getInstance().removeFrameCallback(this);
        pending=dragged=held=longDone=false;pressed=null;
        for(int i=0;i<4;i++){pos[i]=goal[i]=i<2?0:1;speed[i]=0;}
        bar.transform(index);
    }
    public boolean onTouch(View v,MotionEvent e){
        float x=e.getRawX(),y=e.getRawY();
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                if(held)cancel();
                held=true;dragged=longDone=false;pressed=v;
                x0=x;y0=y;baseX=pos[0];baseY=pos[1];
                float press=index==2?.965f:.92f;
                target(baseX,baseY,press,press);
                if(v.isLongClickable()&&!bar.small)bar.postDelayed(hold,ViewConfiguration.getLongPressTimeout());
                break;
            case MotionEvent.ACTION_MOVE:
                if(!held || longDone)break;
                float dx=x-x0,dy=y-y0;
                if(Math.hypot(dx,dy)>slop){dragged=true;bar.removeCallbacks(hold);}
                float limit=index==2?bar.dp(18):((index==0?dx:-dx)<0?bar.dp(14):bar.dp(24));
                float tx=rubber(dx,limit),ty=rubber(dy,bar.dp(26));
                float ax=Math.abs(tx)/limit,ay=Math.abs(ty)/bar.dp(26);
                float scale=(index==2?.965f:.92f)+.06f*Math.max(ax,ay);
                target(tx+baseX*(1-ax),ty+baseY*(1-ay),
                    scale+(index==2?.05f:.13f)*ax-.05f*ay,scale+.13f*ay-.05f*ax);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                boolean fire=held&&!longDone&&e.getActionMasked()==MotionEvent.ACTION_UP;
                boolean moved=dragged||Math.hypot(x-x0,y-y0)>slop;
                bar.removeCallbacks(hold);pressed=null;held=false;target(0,0,1,1);
                if(fire){
                    if(!moved)v.performClick();
                    else if(index==2){
                        int action=swipe((x-x0)/bar.d,(y-y0)/bar.d);
                        if(action!=NONE)bar.request(action);
                    }
                }
                break;
        }
        return true;
    }
}

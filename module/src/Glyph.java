package dev.edgeglass.module;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import static dev.edgeglass.module.Logic.*;

final class Glyph extends View {
    final int kind;
    private String count="";
    private boolean unsecured,privateMode,light,loading;
    void style(boolean light,boolean loading){
        if(this.light!=light||this.loading!=loading){this.light=light;this.loading=loading;invalidate();}
    }
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final RectF rect=new RectF();
    Glyph(Context c,int k){super(c);kind=k;p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
    void state(String number,boolean warning,boolean secret){
        if(count.equals(number)&&unsecured==warning&&privateMode==secret)return;
        count=number;unsecured=warning;privateMode=secret;invalidate();
    }
    protected void onDraw(Canvas c){
        float scale=Math.min(getResources().getDisplayMetrics().density,Math.min(getWidth(),getHeight())/28f);
        c.save();c.translate(getWidth()*.5f,getHeight()*.5f);c.scale(scale,scale);
        p.setStrokeWidth(1.85f);p.setStyle(Paint.Style.STROKE);
        p.setColor(privateMode?(light?0xff6537a7:0xffdfceff):(light?0xff1c1d20:0xfffafcff));
        path.reset();
        switch(kind){
            case BACK:
                p.setStrokeWidth(2.4f);path.moveTo(3.3f,-8);path.lineTo(-4.7f,0);path.lineTo(3.3f,8);c.drawPath(path,p);break;
            case TABS:
                if(count.isEmpty()){
                    rect.set(-10,-6,6,10);c.drawRoundRect(rect,4,4,p);
                    path.moveTo(-5,-10);path.lineTo(6,-10);path.quadTo(10,-10,10,-6);path.lineTo(10,5);c.drawPath(path,p);
                }else{
                    rect.set(-10,-10,10,10);c.drawRoundRect(rect,5,5,p);
                    p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);
                    p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(count.length()>2?8:11);
                    c.drawText(count,0,-(p.ascent()+p.descent())/2,p);
                }break;
            case SITE:
                if(unsecured){
                    p.setColor(light?0xffa84e08:0xffffce86);c.drawCircle(0,0,8.4f,p);c.drawLine(0,-4,0,1,p);c.drawPoint(0,4,p);
                }else{
                    c.drawLine(-8,-4,-5,-4,p);c.drawCircle(-2.5f,-4,2.3f,p);c.drawLine(0,-4,8,-4,p);
                    c.drawLine(-8,4,0,4,p);c.drawCircle(2.5f,4,2.3f,p);c.drawLine(5,4,8,4,p);
                }break;
            case RELOAD:
                if(loading){c.drawLine(-6,-6,6,6,p);c.drawLine(6,-6,-6,6,p);break;}
                rect.set(-8,-8,8,8);c.drawArc(rect,-37,314,false,p);
                path.moveTo(6.6f,-10);path.lineTo(6.6f,-4.8f);path.lineTo(1.5f,-4.8f);c.drawPath(path,p);break;
        }
        c.restore();
    }
}

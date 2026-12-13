// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Scalable, offline artwork. Only the sound pulse moves, and only during a transition. */
final class PodsView extends View {
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final boolean dark;
    private int color;
    private boolean active;
    private float phase;
    private ValueAnimator pulse;

    PodsView(Context c, boolean dark, int color) {
        super(c);
        this.dark=dark;
        this.color=color;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void state(int tint,boolean listening) {
        if(color==tint && active==listening) return;
        color=tint;active=listening;
        if(pulse!=null) pulse.cancel();
        if(ValueAnimator.areAnimatorsEnabled()) {
            pulse=ValueAnimator.ofFloat(0f,1f);
            pulse.setDuration(680);
            pulse.addUpdateListener(v->{phase=(float)v.getAnimatedValue();invalidate();});
            pulse.start();
        } else {phase=1;invalidate();}
    }
    @Override protected void onDetachedFromWindow(){
        if(pulse!=null)pulse.cancel();
        super.onDetachedFromWindow();
    }
    private static int alpha(int c,int a){return (c&0xffffff)|(a<<24);}
    private Paint fill(int color) {
        brush.setShader(null);brush.setStyle(Paint.Style.FILL);brush.setColor(color);
        return brush;
    }
    private Paint stroke(int color,float width) {
        fill(color);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(width);
        brush.setStrokeCap(Paint.Cap.ROUND);
        return brush;
    }
    private Paint linear(float x1,float y1,float x2,float y2,int... colors) {
        fill(Color.WHITE);
        brush.setShader(new LinearGradient(x1,y1,x2,y2,colors,null,Shader.TileMode.CLAMP));
        return brush;
    }
    private Paint light(float x,float y,float r,int...colors) {
        fill(Color.WHITE);
        brush.setShader(new RadialGradient(x,y,r,colors,null,Shader.TileMode.CLAMP));
        return brush;
    }
    @Override protected void onDraw(Canvas c) {
        float s=Math.min(getWidth()/344f,getHeight()/184f);
        c.save();c.translate(getWidth()/2f,getHeight()/2f);
        c.scale(s,s);
        float beat=(float)Math.sin(Math.PI*phase);
        c.save();
        c.scale(1.72f,1);
        c.drawCircle(0,0,91,light(0,0,91,alpha(color,dark?71:46),alpha(color,dark?36:25),alpha(color,0)));
        c.restore();
        for(int k=0;k<3;k++) {
            float r=(active?51:47)+k*32+beat*6;
            int a=(dark?68:50)-k*12;
            Paint ring=stroke(color,.85f);
            ring.setShader(new LinearGradient(0,-91,0,91,new int[]{
                    alpha(color,0),alpha(color,a),alpha(color,a),alpha(color,0)},
                    new float[]{0f,.20f,.78f,1f},Shader.TileMode.CLAMP));
            c.drawCircle(0,-4,r,ring);
        }
        for(int i=-2;i<=2;i++) {
            float size=(active?18:12)-Math.abs(i)*(active?6f:4f)+beat*(i%2==0 ? 6:2);
            c.drawLine(i*6,-7-size,i*6,-7+size,stroke(color,3.2f));
        }
        for(int side:new int[]{1,-1}) {
            c.save();c.scale(side,1);
            c.save();
            c.translate(-92,72);c.scale(1,.22f);
            c.drawCircle(0,0,48,light(0,0,48,alpha(0xff172854,dark?110:47),alpha(0xff244684,0)));
            c.restore();
            c.translate(-94,-34);c.rotate(-13);
            ear(c);c.restore();
        }
        c.restore();
    }
    private void ear(Canvas c) {
        // Polished stem, lower contact ring and microphone.
        c.drawRoundRect(-27,-2,-5,94,11,11,linear(-27,0,-5,0,0xffbdc8d9,0xfffdfefe,0xfff6f9ff,0xffdce2ee,0xffa4b0c4));
        c.drawRoundRect(-26.8f,83,-5.2f,94.5f,6,6,linear(-27,0,-5,0,0xff738194,0xffd2d8e1,0xfff9fcff,0xffa5aebe,0xff738194));
        c.drawRoundRect(-27,75,-5,89,6,6,linear(-27,0,-5,0,0xffbfcbdb,0xffffffff,0xfff5f9ff,0xffdce3eb,0xffa9b5c9));
        c.drawRoundRect(-24,91,-15,93,1,1,fill(0xff3b4655));
        c.drawLine(-24,42,-24,81,stroke(0xbaffffff,.8f));
        Path indent=new Path();
        indent.moveTo(-11,37);indent.quadTo(-6,50,-11,63);
        c.drawPath(indent,stroke(0x62556177,1.1f));
        // Silicone tip.
        c.save();c.translate(28,8);c.rotate(18);
        c.drawRoundRect(-12,-15,24,17,12,12,linear(-8,-15,12,17,0xffa9b5cb,0xfff8fbff,0xffb4bfd3));
        c.drawOval(8,-13,26,15,linear(7,-12,27,14,0xffffffff,0xffdbe2ed,0xfffafbff));
        c.drawOval(15,-6,23,9,linear(15,0,23,1,0xff7e8ba2,0xff283143,0xff6d7b92));
        c.drawArc(-10,-14,16,15,108,151,false,stroke(0x88596680,1.2f));
        c.restore();
        // Seamless body with a subtle lower lip.
        Path p=new Path();
        p.moveTo(-27,20);
        p.cubicTo(-34,-12,-22,-31,2,-32);
        p.cubicTo(23,-33,32,-21,34,-7);
        p.cubicTo(38,12,25,26,10,28);
        p.cubicTo(-1,30,-5,29,-5,43);
        p.cubicTo(-16,37,-23,33,-27,20);
        c.drawPath(p,light(-3,-15,54,0xffffffff,0xfff9fcff,0xffebeff8,0xffb5bfd3,0xffe1e7f1));
        c.drawPath(p,stroke(0x2e7688a0,.6f));
        Path sheen=new Path();
        sheen.moveTo(-24,-12);sheen.cubicTo(-14,-34,18,-33,27,-15);
        c.drawPath(sheen,stroke(0xccffffff,2.5f));
        c.drawArc(-21,-26,33,24,-6,85,false,stroke(0x4cffffff,1.4f));
        c.save();c.rotate(-18,-6,-10);
        c.drawRoundRect(-18,-16,5,-6,5,5,fill(0xffb5bfd0));
        c.drawRoundRect(-17.4f,-15.5f,4.4f,-6.5f,4.5f,4.5f,linear(-18,-15,6,-7,0xff414B5C,0xff0d1119,0xff262d3c));
        for(int i=-14;i<=1;i+=2) c.drawLine(i,-13,i,-9,stroke(0x22ebf6ff,.55f));
        c.restore();
        c.drawOval(-22,11,-17,18,fill(0xff3e4858));
        c.drawCircle(-19.6f,14.5f,1.75f,fill(0xff111827));
        c.drawOval(12,9,16.5f,13.5f,fill(0x9f8c96ab));
        c.drawOval(12.4f,9.3f,16,13,fill(0xffedf1f8));
    }
}

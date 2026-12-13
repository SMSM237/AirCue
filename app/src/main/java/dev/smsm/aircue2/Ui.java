// Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
package dev.smsm.aircue2;

import android.app.Activity;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;

final class Ui {
    final Activity c;
    // Use the original blue on a uniform black canvas, even in system light mode.
    final int paper=0xff000000, card=0xff19191c, ink=0xfff7f7f9, dim=0xffb8b9c2,
              accent=0xff88b3ff, mint=0xff68dfbf, tint=0xff162748, line=0xff353539,
              well=0xff09090b, selected=0xff38393f, warning=0xffffc17e, primary=0xff245ef5;
    final int center=Gravity.CENTER;
    final int left=Gravity.START|Gravity.CENTER_VERTICAL;

    Ui(Activity c){this.c=c;}
    int dp(float v){return Math.round(v*c.getResources().getDisplayMetrics().density);}
    GradientDrawable round(int color,float r) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);d.setCornerRadius(dp(r));return d;
    }
    Drawable touch(int color,int r) {
        return new RippleDrawable(ColorStateList.valueOf(0x224e80df),round(color,r),round(0xffffffff,r));
    }
    LinearLayout box(boolean horizontal) {
        LinearLayout v=new LinearLayout(c);
        v.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        v.setGravity(horizontal?left:Gravity.CENTER_HORIZONTAL);
        return v;
    }
    LinearLayout card() {
        LinearLayout v=box(false);v.setBackground(round(card,24));
        v.setClipToOutline(true);return v;
    }
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void add(LinearLayout b,View v,int w,int h,int before,float weight) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w>0?dp(w):w,h>0?dp(h):h,weight);
        if(b.getOrientation()==LinearLayout.VERTICAL) p.topMargin=dp(before); else p.setMarginStart(dp(before));
        b.addView(v,p);
    }
    void row(LinearLayout b,View v,int space){add(b,v,MATCH_PARENT,WRAP_CONTENT,space,0);}
    void flex(LinearLayout b,View v,int space){add(b,v,0,WRAP_CONTENT,space,1);}
    void gap(LinearLayout b,int n){add(b,new Space(c),MATCH_PARENT,n,0,0);}
    void line(LinearLayout b,int inset){
        View v=new View(c);v.setBackgroundColor(line);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(MATCH_PARENT,Math.max(1,dp(.6f)));
        p.setMarginStart(dp(inset));p.setMarginEnd(dp(19));b.addView(v,p);
    }
    TextView text(String s,float size,int weight,int color) {
        TextView v=new TextView(c);
        v.setText(s);v.setTextSize(size);
        v.setTypeface(Typeface.create(Typeface.create("sans-serif",Typeface.NORMAL),weight,false));
        v.setTextColor(color);v.setIncludeFontPadding(false);v.setGravity(left);
        v.setLetterSpacing(weight>500?-.028f:-.018f);v.setLineSpacing(0,1.14f);
        v.setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY);
        v.setLineBreakWordStyle(android.graphics.text.LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE);
        return v;
    }
    TextView center(String s,float size,int weight,int color) {
        TextView v=text(s,size,weight,color);v.setGravity(center);return v;
    }
    TextView button(String s,boolean solid,Runnable action){
        TextView v=center(s,16,700,solid?Color.WHITE:accent);
        v.setBackground(touch(solid?primary:tint,18));v.setMinHeight(dp(56));pad(v,12,13);
        click(v,action);
        return v;
    }
    void click(View v,Runnable action){
        v.setFocusable(true);v.setOnClickListener(view->action.run());
    }
    LinearLayout words(String top,String sub) {
        LinearLayout labels=box(false);
        row(labels,text(top,16,650,ink),0);
        if(!sub.isEmpty()) row(labels,text(sub,13,450,dim),4);
        return labels;
    }
    View mark(String shape,int color) {
        View icon=new View(c){
            final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                float scale=Math.min(getWidth(),getHeight())/24f;
                canvas.save();canvas.translate(getWidth()/2f,getHeight()/2f);
                canvas.scale(scale,scale);canvas.translate(-12,-12);
                pen.setColor(color);pen.setStrokeWidth(1.9f);pen.setStyle(Paint.Style.STROKE);
                pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
                if(shape.equals("logo")||shape.equals("sound")) {
                    pen.setStrokeWidth(shape.equals("logo")?2.9f:2.2f);
                    for(int i=-2;i<=2;i++) {
                        float h=9-3.5f*Math.abs(i);
                        canvas.drawLine(11.5f+i*4.4f,12-h,11.5f+i*4.4f,12+h,pen);
                    }
                    if(shape.equals("logo")){
                        pen.setStrokeWidth(2.2f);canvas.drawArc(9,2,22,15,284,62,false,pen);
                    }
                } else if (shape.equals("settings")) {
                    for(int i=0;i<3;i++){
                        float y=5+i*7,x=i==1?15:8;
                        canvas.drawLine(3,y,x-2.3f,y,pen);canvas.drawLine(x+2.3f,y,21,y,pen);
                        canvas.drawCircle(x,y,2.3f,pen);
                    }
                } else if(shape.equals("next")) {
                    canvas.drawLine(9,6,15,12,pen);canvas.drawLine(15,12,9,18,pen);
                } else if(shape.equals("close")) {
                    canvas.drawLine(6,6,18,18,pen);canvas.drawLine(6,18,18,6,pen);
                } else if(shape.equals("check")) {
                    canvas.drawLine(4,13,9,18,pen);canvas.drawLine(9,18,20,6,pen);
                } else if(shape.equals("phone")) {
                    Path p=new Path();p.moveTo(5,3);p.lineTo(8,3);p.lineTo(10,8);
                    p.lineTo(7.8f,10.7f);p.quadTo(9,14,13.3f,16.4f);
                    p.lineTo(16,14);p.lineTo(21,16);p.lineTo(21,19);
                    p.quadTo(21,22,16,20.6f);p.quadTo(5,17,3,7);
                    p.quadTo(2.2f,3,5,3);canvas.drawPath(p,pen);
                    canvas.drawLine(21,3,14.5f,9.5f,pen);canvas.drawLine(14.5f,4.5f,14.5f,9.5f,pen);
                    canvas.drawLine(14.5f,9.5f,19.5f,9.5f,pen);
                } else if (shape.equals("back")) {
                    canvas.drawArc(4,4,20,20,195,297,false,pen);
                    canvas.drawLine(3.2f,4.5f,3.2f,10,pen);canvas.drawLine(3.2f,10,9,10,pen);
                } else if (shape.equals("bt")) {
                    Path p=new Path();p.moveTo(5,6);p.lineTo(18,16);p.lineTo(11,22);
                    p.lineTo(11,2);p.lineTo(18,8);p.lineTo(5,18);canvas.drawPath(p,pen);
                } else if (shape.equals("time")) {
                    canvas.drawCircle(12,12,9,pen);canvas.drawLine(12,6.7f,12,12,pen);
                    canvas.drawLine(12,12,15.5f,14.2f,pen);
                } else if (shape.equals("lock")) {
                    canvas.drawRoundRect(5,10,19,21,3,3,pen);
                    canvas.drawArc(8,3,16,13,180,180,false,pen);
                    canvas.drawLine(8,8,8,10,pen);canvas.drawLine(16,8,16,10,pen);
                    canvas.drawLine(12,14,12,16,pen);
                }
                canvas.restore();
            }
        };
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return icon;
    }
    FrameLayout badge(String name,int background,int color,int size) {
        FrameLayout v=new FrameLayout(c);v.setBackground(round(background,100));
        v.addView(mark(name,color),new FrameLayout.LayoutParams(dp(size),dp(size),center));
        return v;
    }
    class Toggle extends View {
        boolean on;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Toggle(boolean on) { super(c);this.on=on;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
        void value(boolean b){on=b;invalidate();}
        @Override protected void onDraw(Canvas canvas) {
            float w=getWidth(),h=getHeight();
            p.setColor(on?primary:0xff5c5d66);
            canvas.drawRoundRect(0,0,w,h,h/2,h/2,p);
            p.setColor(Color.WHITE);canvas.drawCircle(on?w-h/2:h/2,h/2,h/2-dp(3),p);
        }
    }
    LinearLayout switchRow(String symbol,String caption,String help,Toggle t,Runnable action) {
        LinearLayout v=box(true);pad(v,18,c.getResources().getConfiguration().screenHeightDp<805?12:15);
        if(symbol!=null) add(v,badge(symbol,tint,accent,20),36,36,0,0);
        flex(v,words(caption,help),symbol==null?0:12);
        add(v,t,48,29,10,0);
        v.setBackground(touch(Color.TRANSPARENT,16));click(v,action);
        v.setContentDescription(caption+"  "+help);
        v.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(host,info);
                info.setClassName("android.widget.Switch");info.setCheckable(true);info.setChecked(t.on);
            }
        });
        return v;
    }
}

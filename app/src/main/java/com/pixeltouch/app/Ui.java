package com.pixeltouch.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

final class Ui {
    static final int BG=0xff0b1019, SURFACE=0xff141e2c, BORDER=0xff2a394d;
    static final int TEXT=0xffeef5ff, MUTED=0xffa2b3c9, CYAN=0xff54dcff, MINT=0xff54f1b3, RED=0xffff8796;
    private Ui(){}
    static int dp(Context c,float n){return Math.round(c.getResources().getDisplayMetrics().density*n);}
    static GradientDrawable card(Context c,int color,int border,float radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));
        if(border!=0)d.setStroke(dp(c,1),border);return d;
    }
    static void button(Button b,int accent,boolean primary){
        Context c=b.getContext();
        b.setAllCaps(false);b.setTextColor(primary?BG:accent);b.setTextSize(11);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);b.setMinHeight(0);b.setMinimumHeight(0);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(c,5),0,dp(c,5),0);
        b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
            card(c,primary?accent:SURFACE,primary?0:BORDER,11),card(c,Color.WHITE,0,11)));
    }
    static TextView label(Context c,String text,int color,float sp,boolean bold){
        TextView t=new TextView(c);t.setText(text);t.setTextColor(color);t.setTextSize(sp);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));return t;
    }
    static boolean motion(){return android.animation.ValueAnimator.areAnimatorsEnabled();}
    static void enter(View v,float scale){
        v.animate().cancel();v.setAlpha(1);v.setScaleX(1);v.setScaleY(1);
        if(!motion())return;
        v.setAlpha(.25f);v.setScaleX(scale);v.setScaleY(scale);
        v.animate().alpha(1).scaleX(1).scaleY(1).setDuration(160)
            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }
}

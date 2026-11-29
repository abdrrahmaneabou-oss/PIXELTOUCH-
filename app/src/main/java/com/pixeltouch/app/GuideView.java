package com.pixeltouch.app;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.List;

/** Draw-only overlay; never consumes or injects a touch. */
final class GuideView extends View {
    private final List<LayoutStore.Circle> circles;
    private final List<MatShape.Point> mat;
    private final Path matPath=new Path();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final DashPathEffect dash;
    private final float density;
    private final int fullW,fullH,offsetX,offsetY;
    GuideView(Context c,List<LayoutStore.Circle> circles,List<MatShape.Point> mat,int fullW,int fullH,int offsetX,int offsetY){
        super(c);this.circles=List.copyOf(circles);this.mat=List.copyOf(mat);this.fullW=fullW;this.fullH=fullH;this.offsetX=offsetX;this.offsetY=offsetY;density=getResources().getDisplayMetrics().density;
        dash=new DashPathEffect(new float[]{5*density,4*density},0);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override protected void onDraw(Canvas c){
        float w=fullW,h=fullH,scale=Math.min(w,h);c.save();c.translate(-offsetX,-offsetY);
        paint.setStrokeWidth(Math.max(1f,density));paint.setStyle(Paint.Style.STROKE);
        MatDrawing.draw(c,paint,matPath,mat,w,h,density,false,-1);
        paint.setStyle(Paint.Style.STROKE);for(var t:circles){
            float x=t.x()*w,y=t.y()*h;
            
            paint.setColor(Ui.MINT);paint.setPathEffect(null);c.drawCircle(x,y,t.inner()*scale,paint);
        }c.restore();
    }
}

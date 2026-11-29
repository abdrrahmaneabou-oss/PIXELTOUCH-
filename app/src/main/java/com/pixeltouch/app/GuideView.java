package com.pixeltouch.app;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.List;

/** Draw-only overlay; never consumes or injects a touch. */
final class GuideView extends View {
    private final List<LayoutStore.Circle> circles;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final DashPathEffect dash;
    private final float density;
    GuideView(Context c,List<LayoutStore.Circle> circles){
        super(c);this.circles=List.copyOf(circles);density=getResources().getDisplayMetrics().density;
        dash=new DashPathEffect(new float[]{5*density,4*density},0);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override protected void onDraw(Canvas c){
        float w=getWidth(),h=getHeight(),scale=Math.min(w,h);
        paint.setStrokeWidth(Math.max(1f,density));paint.setStyle(Paint.Style.STROKE);
        for(var t:circles){
            float x=t.x()*w,y=t.y()*h;
            paint.setColor(Ui.CYAN);paint.setPathEffect(dash);c.drawCircle(x,y,t.outer()*scale,paint);
            paint.setColor(Ui.MINT);paint.setPathEffect(null);c.drawCircle(x,y,t.inner()*scale,paint);
        }
    }
}

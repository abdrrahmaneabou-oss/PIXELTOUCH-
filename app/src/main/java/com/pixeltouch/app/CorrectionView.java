package com.pixeltouch.app;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.List;

/** Only correction zones are touchable, using the public Android 13+ API. */
final class CorrectionView extends View {
    private final List<LayoutStore.Circle> circles;
    private final List<MatShape.Point> mat;
    private final Path matPath=new Path();
    private final boolean visible;
    private final CorrectionSession session;
    private final Runnable failure;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final DashPathEffect dash;
    private final TouchEngine engine=new TouchEngine();
    private Region region=new Region();
    private VendorWorker.Hold hold;
    private int pointer=-1;
    private boolean enabled,failed,armed;
    private long generation;
    CorrectionView(Context c,List<LayoutStore.Circle> circles,List<MatShape.Point> mat,boolean visible,CorrectionSession session,Runnable failure){
        super(c);this.circles=List.copyOf(circles);this.mat=List.copyOf(mat);this.visible=visible;this.session=session;this.failure=failure;
        float d=getResources().getDisplayMetrics().density;dash=new DashPathEffect(new float[]{5*d,4*d},0);paint.setStrokeWidth(Math.max(1,d));setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);release();enabled=false;
        if(w<=0||h<=0)return;
        var targets=LayoutStore.pixels(circles,w,h);engine.publishMat(targets,MatShape.pixels(mat,w,h));
        region=CorrectionRegion.build(targets,mat,w,h);
        long g=++generation;post(()->{if(g==generation&&isAttachedToWindow()&&armed){enabled=true;applyRegion();}});
    }
    void activate(){armed=true;enabled=true;applyRegion();}
    private void applyRegion(){
        if(!isAttachedToWindow()||failed)return;
        if(android.os.Build.VERSION.SDK_INT<33){fail();return;}
        var surface=getRootSurfaceControl();
        if(surface==null){fail();return;}
        try{surface.setTouchableRegion(enabled&&!session.busy()?region:new Region());}catch(RuntimeException ex){fail();}
    }
    private void fail(){if(failed)return;failed=true;enabled=false;release();post(failure);}
    private void release(){
        if(hold!=null){session.up(hold);hold=null;}
        pointer=-1;engine.clear();
    }
    private void restoreWhenIdle(long g){
        if(g!=generation||failed||!isAttachedToWindow())return;
        if(session.faulted()){fail();return;}
        if(session.busy()){postDelayed(()->restoreWhenIdle(g),8);return;}
        applyRegion();
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked(),i=e.getActionIndex();
        if(action==MotionEvent.ACTION_CANCEL){release();restoreWhenIdle(++generation);return true;}
        if(!enabled||failed||e.getPointerCount()==0)return true;
        if(action==MotionEvent.ACTION_DOWN){
            if(hold!=null){release();fail();return true;}
            int id=e.getPointerId(i);var r=engine.down(id,e.getX(i),e.getY(i));
            if(r==null||!r.corrected()){engine.clear();return true;}
            int[] xy=new int[2];getLocationOnScreen(xy);
            hold=session.down(Math.round(r.x())+xy[0],Math.round(r.y())+xy[1]);pointer=hold==null?-1:id;
            if(hold==null){engine.clear();return true;}
            // Keep existing captured gesture, but stop accepting new DOWNs until this slot releases.
            applyRegion();
        }else if((action==MotionEvent.ACTION_POINTER_UP||action==MotionEvent.ACTION_UP)&&pointer==e.getPointerId(i)){
            release();restoreWhenIdle(++generation);
        }else if(action==MotionEvent.ACTION_UP){release();restoreWhenIdle(++generation);}
        return true;
    }
    @Override protected void onDraw(Canvas c){
        if(!visible)return;
        float w=getWidth(),h=getHeight(),scale=Math.min(w,h);paint.setStyle(Paint.Style.STROKE);
        MatDrawing.draw(c,paint,matPath,mat,w,h,getResources().getDisplayMetrics().density,false,-1);
        paint.setStyle(Paint.Style.STROKE);paint.setPathEffect(null);for(var t:circles){float x=t.x()*w,y=t.y()*h;paint.setColor(Ui.MINT);c.drawCircle(x,y,t.inner()*scale,paint);}
    }
    @Override protected void onDetachedFromWindow(){armed=false;enabled=false;generation++;release();super.onDetachedFromWindow();}
}

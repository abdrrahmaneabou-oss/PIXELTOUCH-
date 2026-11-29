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
    private final int frameW,frameH,frameX,frameY;
    private int localX,localY;
    private CorrectionSession session;
    private final java.util.function.BiConsumer<CorrectionView,String> failure;
    private final int[] origin=new int[2];
    private int screenX,screenY;
    private long admitted,busyDrops,unexpected,geometryUs;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final DashPathEffect dash;
    private final TouchEngine engine=new TouchEngine();
    private Region region=new Region();
    private VendorWorker.Hold hold;
    private int pointer=-1;
    private boolean enabled,failed,armed;
    private long generation;
    CorrectionView(Context c,List<LayoutStore.Circle> circles,List<MatShape.Point> mat,boolean visible,int frameW,int frameH,int frameX,int frameY,RuntimeGeometry.Crop crop,java.util.function.BiConsumer<CorrectionView,String> failure){
        super(c);this.circles=List.copyOf(circles);this.mat=List.copyOf(mat);this.visible=visible;this.frameW=frameW;this.frameH=frameH;this.frameX=frameX;this.frameY=frameY;localX=crop.x();localY=crop.y();screenX=frameX+localX;screenY=frameY+localY;this.failure=failure;setBackgroundColor(Color.TRANSPARENT);setWillNotDraw(false);
        float d=getResources().getDisplayMetrics().density;dash=new DashPathEffect(new float[]{5*d,4*d},0);paint.setStrokeWidth(Math.max(1,d));setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);release();enabled=false;
        if(w<=0||h<=0)return;
        rebuild(w,h);
        invalidate();long g=++generation;post(()->{if(g==generation&&isAttachedToWindow()&&armed){enabled=true;syncWindowCoordinates();applyRegion();}});
    }
    private void rebuild(int w,int h){
        var targets=RuntimeGeometry.localTargets(LayoutStore.pixels(circles,frameW,frameH),localX,localY);
        var points=RuntimeGeometry.localMat(mat,frameW,frameH,localX,localY);
        engine.publishMat(targets,points);region=CorrectionRegion.build(targets,points,w,h);
    }
    void syncWindowCoordinates(){getLocationOnScreen(origin);screenX=origin[0];screenY=origin[1];localX=screenX-frameX;localY=screenY-frameY;rebuild(getWidth(),getHeight());invalidate();}
    boolean hasRegion(){return !region.isEmpty();}
    String regionBounds(){return region.getBounds().toShortString();}
    boolean activate(CorrectionSession ready){session=ready;failed=false;armed=true;enabled=true;return applyRegion();}
    void disarm(){armed=false;enabled=false;generation++;release();if(isAttachedToWindow()&&android.os.Build.VERSION.SDK_INT>=33){try{var s=getRootSurfaceControl();if(s!=null)s.setTouchableRegion(new Region());}catch(RuntimeException ignored){}}session=null;}
    private boolean applyRegion(){
        if(!isAttachedToWindow()||failed)return false;
        if(android.os.Build.VERSION.SDK_INT<33){fail();return false;}
        var surface=getRootSurfaceControl();
        if(surface==null){fail();return false;}
        try{surface.setTouchableRegion(enabled&&armed&&session!=null?region:new Region());return true;}catch(RuntimeException ex){fail();return false;}
    }
    private void fail(){fail("Touchable region or vendor unavailable");}
    private void fail(String message){if(failed)return;failed=true;enabled=false;release();post(()->failure.accept(this,message));}
    private void stats(){if(session!=null)EditorService.inputStats="Corrected: "+admitted+" | Busy drops: "+busyDrops+" | Unexpected: "+unexpected+" | Geometry: "+geometryUs+" µs | "+session.timing();}
    private boolean nearRegion(float x,float y){
        if(!Float.isFinite(x)||!Float.isFinite(y))return false;
        int px=(int)Math.floor(x),py=(int)Math.floor(y);if(region.contains(px,py))return true;
        // Allow rasterized boundaries to differ by at most two pixels.
        Region near=new Region(region);return near.op(new Rect(px-2,py-2,px+3,py+3),Region.Op.INTERSECT);
    }
    private void release(){
        if(hold!=null){if(session!=null)session.up(hold);hold=null;}
        pointer=-1;engine.clear();
    }
    private void restoreWhenIdle(long g){
        if(g!=generation||failed||!armed||session==null||!isAttachedToWindow())return;
        if(session.faulted()){fail();return;}
        // Region is static during normal touches; no per-touch window/input updates.
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked(),i=e.getActionIndex();
        if(action==MotionEvent.ACTION_CANCEL){release();restoreWhenIdle(++generation);return true;}
        if(!enabled||!armed||failed||session==null||e.getPointerCount()==0||i>=e.getPointerCount())return true;
        if(action==MotionEvent.ACTION_DOWN){
            if(hold!=null){release();fail();return true;}
            float x=e.getX(i),y=e.getY(i);long start=System.nanoTime();
            if(!nearRegion(x,y)){unexpected++;stats();fail("Unexpected touch outside mat region — interception disabled");return true;}
            int id=e.getPointerId(i);var r=engine.down(id,x,y);
            geometryUs=(System.nanoTime()-start)/1000;
            if(r==null||!r.corrected()){engine.clear();return true;}
            hold=session.down(Math.round(r.x())+screenX,Math.round(r.y())+screenY);pointer=hold==null?-1:id;
            if(hold==null){busyDrops++;stats();engine.clear();restoreWhenIdle(++generation);return true;}
            admitted++;
            // Stable touchable region. All injected centers are excluded from it.
        }else if((action==MotionEvent.ACTION_POINTER_UP||action==MotionEvent.ACTION_UP)&&pointer==e.getPointerId(i)){
            release();stats();restoreWhenIdle(++generation);
        }else if(action==MotionEvent.ACTION_UP){release();stats();restoreWhenIdle(++generation);}
        return true;
    }
    @Override protected void onDraw(Canvas c){
        // Clear only this view's pixels, never change the window alpha, touch region or flags.
        if(!visible){c.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);return;}
        float w=frameW,h=frameH,scale=Math.min(w,h);paint.setStyle(Paint.Style.STROKE);c.save();c.translate(-localX,-localY);
        MatDrawing.draw(c,paint,matPath,mat,w,h,getResources().getDisplayMetrics().density,false,-1);
        paint.setStyle(Paint.Style.STROKE);paint.setPathEffect(null);for(var t:circles){float x=t.x()*w,y=t.y()*h;paint.setColor(Ui.MINT);c.drawCircle(x,y,t.inner()*scale,paint);}c.restore();
    }
    @Override protected void onDetachedFromWindow(){disarm();super.onDetachedFromWindow();}
}

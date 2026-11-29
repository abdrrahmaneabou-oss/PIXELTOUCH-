package com.pixeltouch.app;
import android.app.*;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Point;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.IBinder;
import android.view.*;
import android.widget.Button;
import android.provider.Settings;

public final class EditorService extends Service {
    static volatile boolean running;
    private WindowManager wm;
    private EditorView view,draft;
    private GuideView guides;
    private CorrectionView correction;
    private CorrectionSession session;
    private boolean sessionReady,paused,passiveTest;
    static final String GUIDES_ONLY="com.pixeltouch.app.GUIDES_ONLY";
    static volatile String inputStats="No corrected touches yet";
    static volatile String correctionStatus="Stopped";
    private WindowManager.LayoutParams correctionParams;
    private final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    private long sessionGeneration;
    private Button bubble;
    private WindowManager.LayoutParams bubbleParams;
    private boolean stopping;
    private int anchorX,anchorY;
    private boolean anchorInitialized;
    private static final String STOP="com.pixeltouch.app.STOP_EDITOR";
    private int dp(int n){return Ui.dp(this,n);}
    public int onStartCommand(Intent intent,int flags,int id){
        if(stopping)return START_NOT_STICKY;
        if(intent!=null&&STOP.equals(intent.getAction())){stopping=true;stopSelf();return START_NOT_STICKY;}
        if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("editor","PixelTouch editor",NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop=PendingIntent.getService(this,0,new Intent(this,EditorService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(this,"editor").setSmallIcon(R.drawable.ic_pt_status).setContentTitle("PixelTouch editor").setContentText("Tap the floating circle to edit — Stop to close").setOngoing(true).addAction(android.R.drawable.ic_menu_close_clear_cancel,"Stop",stop).build();
        startForeground(41,n);
        wm=getSystemService(WindowManager.class);
        if(view==null){
            passiveTest=intent!=null&&GUIDES_ONLY.equals(intent.getAction());paused=false;
            if(bubble!=null){safeRemove(bubble);bubble=null;bubbleParams=null;}
            showRuntime();showBubble();
        }
        return START_NOT_STICKY;
    }
    private Rect bounds(){
        if(android.os.Build.VERSION.SDK_INT>=30){
            WindowMetrics m=wm.getCurrentWindowMetrics();
            Rect r=new Rect(m.getBounds());
            android.graphics.Insets i=m.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            return new Rect(r.left+i.left,r.top+i.top,r.right-i.right,r.bottom-i.bottom);
        }
        Point p=new Point();wm.getDefaultDisplay().getSize(p);return new Rect(0,0,p.x,p.y);
    }
    private void clampBubble(){
        Rect b=bounds();int size=dp(46);
        if(!anchorInitialized){anchorX=b.right-size-dp(8);anchorY=b.top+dp(8);anchorInitialized=true;}
        anchorX=Math.max(b.left,Math.min(Math.max(b.left,b.right-size),anchorX));
        anchorY=Math.max(b.top,Math.min(Math.max(b.top,b.bottom-size),anchorY));
        if(bubbleParams!=null){bubbleParams.x=anchorX;bubbleParams.y=anchorY;}
    }
    private void openEditor(){
        if(stopping||view!=null)return;
        if(!Settings.canDrawOverlays(this)){stopping=true;stopSelf();return;}
        if(bubble!=null){int[] xy=new int[2];bubble.getLocationOnScreen(xy);anchorX=xy[0];anchorY=xy[1];safeRemove(bubble);bubble=null;bubbleParams=null;}
        removeRuntime();setStatus("Editing — correction paused");removeGuides();view=draft!=null?draft:new EditorView(this,true,this::collapse);draft=null;view.prepareToEdit(paused);
        view.setPanelAnchor(anchorX,anchorY);
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;configureFrame(p);
        try{wm.addView(view,p);view.animatePanelEntry();}catch(RuntimeException e){safeRemove(view);view=null;stopSelf();}
    }
    private void collapse(){
        if(stopping||view==null||bubble!=null)return;
        if(!Settings.canDrawOverlays(this)){stopping=true;stopSelf();return;}
        anchorX=view.panelScreenX();anchorY=view.panelScreenY();
        if(!view.savedForRun()){notice("Layout not saved; please save before minimizing");return;}
        paused=view.pausedForRun();passiveTest=false;draft=view;view=null;safeRemove(draft);if(paused){stopCorrection();removeGuides();setStatus("Paused");}else showRuntime();showBubble();
    }
    private void setStatus(String state){
        correctionStatus=state;
        android.util.Log.i("PixelTouch",state);
        if(bubble!=null){bubble.setContentDescription("PixelTouch: "+state+"; drag or tap to edit");
            bubble.setTextColor(state.startsWith("Active")?Ui.MINT:state.startsWith("Error")?Ui.RED:Ui.CYAN);}
    }
    private void removeRuntime(){
        if(correction!=null){correction.disarm();safeRemove(correction);correction=null;}correctionParams=null;
    }
    private void stopCorrection(){
        sessionGeneration++;removeRuntime();sessionReady=false;
        if(session!=null){session.close();session=null;}
    }
    private void configureFrame(WindowManager.LayoutParams p){
        if(android.os.Build.VERSION.SDK_INT>=30){p.setFitInsetsTypes(0);p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;}
    }
    private Rect frame(){return new Rect(wm.getCurrentWindowMetrics().getBounds());}
    private void showRuntime(){
        if(stopping||view!=null)return;
        removeRuntime();removeGuides();if(paused){setStatus("Paused");return;}
        if(passiveTest){stopCorrection();showGuides();setStatus("Test: guides only — no interception or injection");return;}
        inputStats="No corrected touches yet";
        var saved=LayoutStore.loadSnapshot(this);
        if(saved.circles().isEmpty()){setStatus("Add green targets");return;}
        if(android.os.Build.VERSION.SDK_INT<33){showGuides();setStatus("Error: Android 13+ required");return;}
        // Keep drawing on the same surface before, during and after backend initialization.
        Rect screen=frame();RuntimeGeometry.Crop crop=RuntimeGeometry.crop(saved.mat(),screen.width(),screen.height(),dp(2));
        CorrectionView c=new CorrectionView(this,saved.circles(),saved.mat(),LayoutStore.guidesVisible(this),screen.width(),screen.height(),screen.left,screen.top,crop,(source,message)->{if(source==correction)runtimeFailure(message);});
        correction=c;
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(crop.width(),crop.height(),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_SPLIT_TOUCH|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;p.x=crop.x();p.y=crop.y();configureFrame(p);// Keep the input window's opacity identical in both modes; only its drawn pixels change.
        p.alpha=.55f;
        correctionParams=p;
        try{wm.addView(c,p);}catch(RuntimeException ex){removeRuntime();showGuides();setStatus("Error: overlay attach "+ex.getClass().getSimpleName());notice(correctionStatus);return;}
        if(sessionReady&&session!=null){setStatus("Preparing touch region");enableWhenReady(c,0);}
        else {setStatus("Connecting Nubia…");if(session==null)startCorrection();}
    }
    private void startCorrection(){
        long g=++sessionGeneration;
        session=new CorrectionSession(this,new CorrectionSession.Listener(){
            public void ready(){
                if(stopping||g!=sessionGeneration||session==null)return;
                sessionReady=true;
                if(correction!=null&&view==null){setStatus("Preparing touch region");enableWhenReady(correction,0);}
            }
            public void failed(String m){
                if(g!=sessionGeneration||stopping)return;
                sessionReady=false;
                CorrectionSession old=session;session=null;
                if(old!=null)old.close();
                runtimeFailure(m);
            }
        });session.start();
    }
    private void enableWhenReady(CorrectionView c,int attempt){
        if(stopping||c!=correction||view!=null||!sessionReady||session==null)return;
        if(!c.isAttachedToWindow()||c.getWidth()<=0||c.getHeight()<=0||c.getRootSurfaceControl()==null||session.busy()){
            if(attempt>=120){runtimeFailure("Surface or vendor slot not ready");return;}
            main.postDelayed(()->enableWhenReady(c,attempt+1),16);return;
        }
        c.syncWindowCoordinates();if(!c.hasRegion()){runtimeFailure("Correction region empty: expand mat beyond green circles");return;}
        try{
            // Same successful 0.10 window flags and region API. Never change visibility to enable capture.
            c.getRootSurfaceControl().setTouchableRegion(new android.graphics.Region());
            WindowManager.LayoutParams p=correctionParams;p.flags&=~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            wm.updateViewLayout(c,p);
            c.postOnAnimation(()->{
                if(c!=correction||view!=null||stopping||session==null||!sessionReady)return;
                c.syncWindowCoordinates();if(c.getWidth()>p.width+2||c.getHeight()>p.height+2){runtimeFailure("Window exceeds saved mat bounds");return;}
                if(c.activate(session))setStatus("Active • "+(LayoutStore.guidesVisible(this)?"visible":"hidden")+" • "+c.regionBounds());
            });
        }catch(RuntimeException e){runtimeFailure("Cannot enable correction: "+e.getClass().getSimpleName());}
    }
    private void runtimeFailure(String message){
        if(stopping)return;
        if(correction!=null){
            correction.disarm();
            if(correctionParams!=null){
                correctionParams.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                try{wm.updateViewLayout(correction,correctionParams);}catch(RuntimeException e){removeRuntime();showGuides();}
            }
        }
        setStatus("Error: "+message);notice(correctionStatus);
    }
    private void notice(String message){android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();}
    private void removeGuides(){if(guides!=null){safeRemove(guides);guides=null;}}
    private void showGuides(){
        removeGuides();
        if(stopping||!Settings.canDrawOverlays(this)||!LayoutStore.guidesVisible(this))return;
        var snapshot=LayoutStore.loadSnapshot(this);if(snapshot.circles().isEmpty())return;
        if(android.os.Build.VERSION.SDK_INT<30)return;
        Rect screen=frame();var crop=RuntimeGeometry.crop(snapshot.mat(),screen.width(),screen.height(),dp(2));
        guides=new GuideView(this,snapshot.circles(),snapshot.mat(),screen.width(),screen.height(),crop.x(),crop.y());
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(crop.width(),crop.height(),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;p.x=crop.x();p.y=crop.y();configureFrame(p);
        // Window opacity matters for Android 12+ touch pass-through, not just paint alpha.
        p.alpha=.55f;
        if(android.os.Build.VERSION.SDK_INT>=31){
            android.hardware.input.InputManager im=getSystemService(android.hardware.input.InputManager.class);
            if(im!=null)p.alpha=Math.min(.55f,Math.max(0f,im.getMaximumObscuringOpacityForTouch()-.05f));
        }
        try{wm.addView(guides,p);}catch(RuntimeException e){safeRemove(guides);guides=null;android.util.Log.e("PixelTouch","Cannot draw passive guides",e);}
    }
    private void showBubble(){
        if(stopping||view!=null||bubble!=null)return;
        bubble=new Button(this);bubble.setText("◉");Ui.button(bubble,Ui.CYAN,false);bubble.setTextSize(24);
        GradientDrawable face=new GradientDrawable();face.setShape(GradientDrawable.OVAL);face.setColor(Ui.SURFACE);face.setStroke(dp(1),Ui.CYAN);
        GradientDrawable mask=new GradientDrawable();mask.setShape(GradientDrawable.OVAL);mask.setColor(0xffffffff);
        bubble.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44ffffff),face,mask));
        bubble.setContentDescription("PixelTouch: "+correctionStatus+"; drag to move");bubble.setTextColor(correctionStatus.startsWith("Active")?Ui.MINT:correctionStatus.startsWith("Error")?Ui.RED:Ui.CYAN);bubble.setOnClickListener(v->openEditor());
        bubbleParams=new WindowManager.LayoutParams(dp(46),dp(46),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        bubbleParams.gravity=Gravity.TOP|Gravity.LEFT;clampBubble();
        bubble.setOnTouchListener(new View.OnTouchListener(){
            float downX,downY;int startX,startY;int pointer=-1;boolean dragged,cancelled;
            final int slop=ViewConfiguration.get(EditorService.this).getScaledTouchSlop();
            public boolean onTouch(View v,MotionEvent e){
                if(v!=bubble||stopping)return true;
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        v.animate().cancel();v.setAlpha(1);v.setScaleX(1);v.setScaleY(1);
                        downX=e.getRawX();downY=e.getRawY();startX=anchorX;startY=anchorY;pointer=e.getPointerId(0);dragged=false;cancelled=false;return true;
                    case MotionEvent.ACTION_MOVE:
                        if(cancelled||pointer!=e.getPointerId(0)||e.getPointerCount()!=1)return true;
                        float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
                        if(!dragged&&dx*dx+dy*dy>slop*slop)dragged=true;
                        if(dragged){anchorX=startX+Math.round(dx);anchorY=startY+Math.round(dy);updateBubblePosition();}
                        return true;
                    case MotionEvent.ACTION_UP:
                        boolean click=!dragged&&!cancelled&&pointer==e.getPointerId(0);pointer=-1;
                        if(click)v.performClick();return true;
                    case MotionEvent.ACTION_POINTER_DOWN:case MotionEvent.ACTION_POINTER_UP:case MotionEvent.ACTION_CANCEL:
                        cancelled=true;pointer=-1;return true;
                    default:return true;
                }
            }
        });
        try{wm.addView(bubble,bubbleParams);running=true;Ui.enter(bubble,.85f);}catch(RuntimeException e){safeRemove(bubble);bubble=null;bubbleParams=null;stopSelf();}
    }
    private void updateBubblePosition(){
        if(bubble==null||bubbleParams==null||stopping)return;
        clampBubble();try{wm.updateViewLayout(bubble,bubbleParams);}catch(RuntimeException e){stopSelf();}
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(bubble!=null)bubble.post(()->{if(!stopping&&view==null&&!paused){if(bubble!=null){safeRemove(bubble);bubble=null;bubbleParams=null;}showRuntime();showBubble();}updateBubblePosition();});}
    private void safeRemove(View v){if(wm!=null&&v!=null)try{v.animate().cancel();wm.removeViewImmediate(v);}catch(IllegalArgumentException|IllegalStateException ignored){}}
    public void onDestroy(){running=false;stopping=true;main.removeCallbacksAndMessages(null);setStatus("Stopped");inputStats="No corrected touches yet";stopCorrection();removeGuides();if(view!=null){safeRemove(view);view=null;}draft=null;if(bubble!=null){safeRemove(bubble);bubble=null;}bubbleParams=null;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
    public IBinder onBind(Intent i){return null;}
}

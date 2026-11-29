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
    private boolean correctionRequested;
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
        if(view==null&&bubble==null){showGuides();showBubble();}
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
        stopCorrection();removeGuides();view=draft!=null?draft:new EditorView(this,true,this::collapse);draft=null;view.prepareToEdit();
        view.setPanelAnchor(anchorX,anchorY);
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;
        try{wm.addView(view,p);view.animatePanelEntry();}catch(RuntimeException e){safeRemove(view);view=null;stopSelf();}
    }
    private void collapse(){
        if(stopping||view==null||bubble!=null)return;
        if(!Settings.canDrawOverlays(this)){stopping=true;stopSelf();return;}
        anchorX=view.panelScreenX();anchorY=view.panelScreenY();
        correctionRequested=draft==null&&view.savedForRun();
        draft=view;view=null;safeRemove(draft);showGuides();showBubble();if(correctionRequested)startCorrection();
    }
    private void stopCorrection(){
        sessionGeneration++;if(correction!=null){safeRemove(correction);correction=null;}
        if(session!=null){session.close();session=null;}
    }
    private void startCorrection(){
        if(android.os.Build.VERSION.SDK_INT<33){notice("Correction requires Android 13+");return;}
        var saved=LayoutStore.loadSnapshot(this);if(saved.circles().isEmpty()){notice("Add at least one circle");return;}
        long g=++sessionGeneration;
        session=new CorrectionSession(this,new CorrectionSession.Listener(){
            public void ready(){
                if(stopping||g!=sessionGeneration||view!=null||session==null)return;
                removeGuides();
                correction=new CorrectionView(EditorService.this,saved.circles(),saved.mat(),LayoutStore.guidesVisible(EditorService.this),session,()->correctionFailed(g,"Touchable region unavailable"));
                WindowManager.LayoutParams p=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_SPLIT_TOUCH|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT);
                p.gravity=Gravity.TOP|Gravity.LEFT;p.alpha=.55f;
                try{
                    wm.addView(correction,p);
                    CorrectionView c=correction;
                    c.post(()->{
                        if(g!=sessionGeneration||c!=correction)return;
                        if(c.getRootSurfaceControl()==null){correctionFailed(g,"Surface unavailable");return;}
                        try{c.getRootSurfaceControl().setTouchableRegion(new android.graphics.Region());p.flags&=~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;wm.updateViewLayout(c,p);c.post(c::activate);notice("Experimental correction active — single corrected finger");}
                        catch(RuntimeException e){correctionFailed(g,"Cannot enable correction");}
                    });
                    // Restore bubble above the touch overlay.
                    if(bubble!=null){Button old=bubble;safeRemove(old);bubble=null;bubbleParams=null;showBubble();}
                }catch(RuntimeException e){correctionFailed(g,"Cannot attach correction overlay");}
            }
            public void failed(String m){correctionFailed(g,m);}
        });session.start();
    }
    private void correctionFailed(long g,String message){if(g!=sessionGeneration)return;stopCorrection();if(!stopping&&view==null){showGuides();notice(message);}}
    private void notice(String message){android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();}
    private void removeGuides(){if(guides!=null){safeRemove(guides);guides=null;}}
    private void showGuides(){
        removeGuides();
        if(stopping||!Settings.canDrawOverlays(this)||!LayoutStore.guidesVisible(this))return;
        var snapshot=LayoutStore.loadSnapshot(this);if(snapshot.circles().isEmpty())return;
        guides=new GuideView(this,snapshot.circles(),snapshot.mat());
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;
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
        bubble.setContentDescription("Open PixelTouch editor; drag to move");bubble.setOnClickListener(v->openEditor());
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
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(bubble!=null)bubble.post(this::updateBubblePosition);}
    private void safeRemove(View v){if(wm!=null&&v!=null)try{v.animate().cancel();wm.removeViewImmediate(v);}catch(IllegalArgumentException|IllegalStateException ignored){}}
    public void onDestroy(){running=false;stopping=true;stopCorrection();removeGuides();if(view!=null){safeRemove(view);view=null;}draft=null;if(bubble!=null){safeRemove(bubble);bubble=null;}bubbleParams=null;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
    public IBinder onBind(Intent i){return null;}
}

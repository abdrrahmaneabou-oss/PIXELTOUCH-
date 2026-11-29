package com.pixeltouch.app;
import android.app.*;
import android.content.Intent;
import android.os.IBinder;
import android.graphics.PixelFormat;
import android.view.*;
import android.widget.Button;
import android.provider.Settings;
public final class EditorService extends Service {
    static volatile boolean running;
    private WindowManager wm;private EditorView view;private Button bubble;private boolean stopping;
    private static final String STOP="com.pixeltouch.app.STOP_EDITOR";
    public int onStartCommand(Intent intent,int flags,int id){
        if(stopping)return START_NOT_STICKY;
        if(intent!=null&&STOP.equals(intent.getAction())){stopping=true;stopSelf();return START_NOT_STICKY;}
        if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("editor","PixelTouch editor",NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop=PendingIntent.getService(this,0,new Intent(this,EditorService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(this,"editor").setSmallIcon(R.drawable.ic_pt_status).setContentTitle("PixelTouch editor").setContentText("Local editing only — tap Stop to close").setOngoing(true).addAction(android.R.drawable.ic_menu_close_clear_cancel,"Stop",stop).build();
        startForeground(41,n);
        wm=getSystemService(WindowManager.class);
        if(view==null&&bubble==null)showBubble();
        return START_NOT_STICKY;
    }
    private void openEditor(){
        if(stopping||view!=null)return;
        if(!Settings.canDrawOverlays(this)){stopping=true;stopSelf();return;}
        if(bubble!=null){safeRemove(bubble);bubble=null;}
        view=new EditorView(this,true,this::collapse);
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;
        try{wm.addView(view,p);view.animatePanelEntry();}catch(RuntimeException e){safeRemove(view);view=null;stopSelf();}
    }
    private void collapse(){
        if(stopping||view==null||bubble!=null)return;
        if(!Settings.canDrawOverlays(this)){stopping=true;stopSelf();return;}
        if(view!=null){safeRemove(view);view=null;}
        showBubble();
    }
    private void showBubble(){
        if(stopping||view!=null||bubble!=null)return;
        bubble=new Button(this);bubble.setText("◉  PT");Ui.button(bubble,Ui.CYAN,false);bubble.setContentDescription("Open PixelTouch editor");bubble.setOnClickListener(v->openEditor());
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(Ui.dp(this,74),Ui.dp(this,42),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.RIGHT;p.x=Ui.dp(this,12);p.y=Ui.dp(this,12);
        try{wm.addView(bubble,p);running=true;Ui.enter(bubble,.85f);}catch(RuntimeException e){safeRemove(bubble);bubble=null;stopSelf();}
    }
    private void safeRemove(View v){if(wm!=null&&v!=null)try{v.animate().cancel();wm.removeViewImmediate(v);}catch(IllegalArgumentException|IllegalStateException ignored){}}
    public void onDestroy(){running=false;stopping=true;if(view!=null){safeRemove(view);view=null;}if(bubble!=null){safeRemove(bubble);bubble=null;}stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
    public IBinder onBind(Intent i){return null;}
}

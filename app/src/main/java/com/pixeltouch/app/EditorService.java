package com.pixeltouch.app;
import android.app.*;
import android.content.Intent;
import android.os.IBinder;
import android.graphics.PixelFormat;
import android.view.*;
import android.widget.Button;
import android.provider.Settings;
public final class EditorService extends Service {
    private WindowManager wm;private EditorView view;private Button bubble;private boolean stopping;
    private static final String STOP="com.pixeltouch.app.STOP_EDITOR";
    public int onStartCommand(Intent intent,int flags,int id){
        if(stopping)return START_NOT_STICKY;
        if(intent!=null&&STOP.equals(intent.getAction())){stopping=true;stopSelf();return START_NOT_STICKY;}
        if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("editor","PixelTouch editor",NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop=PendingIntent.getService(this,0,new Intent(this,EditorService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(this,"editor").setSmallIcon(android.R.drawable.ic_menu_edit).setContentTitle("PixelTouch editor").setContentText("Local editing only — tap Stop to close").setOngoing(true).addAction(android.R.drawable.ic_menu_close_clear_cancel,"Stop",stop).build();
        startForeground(41,n);
        wm=getSystemService(WindowManager.class);
        if(view==null&&bubble==null)openEditor();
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
        try{wm.addView(view,p);}catch(RuntimeException e){view=null;stopSelf();}
    }
    private void collapse(){
        if(stopping||view==null||bubble!=null)return;
        if(!Settings.canDrawOverlays(this)){stopping=true;stopSelf();return;}
        if(view!=null){safeRemove(view);view=null;}
        bubble=new Button(this);bubble.setText("PT • Edit");bubble.setAllCaps(false);bubble.setOnClickListener(v->openEditor());
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.RIGHT;
        try{wm.addView(bubble,p);}catch(RuntimeException e){bubble=null;stopSelf();}
    }
    private void safeRemove(View v){if(wm!=null&&v!=null)try{wm.removeViewImmediate(v);}catch(IllegalArgumentException|IllegalStateException ignored){}}
    public void onDestroy(){stopping=true;if(view!=null){safeRemove(view);view=null;}if(bubble!=null){safeRemove(bubble);bubble=null;}stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
    public IBinder onBind(Intent i){return null;}
}

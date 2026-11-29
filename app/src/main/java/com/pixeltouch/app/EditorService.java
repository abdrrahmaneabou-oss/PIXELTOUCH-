package com.pixeltouch.app;
import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.graphics.PixelFormat;
import android.view.*;
import android.provider.Settings;
public final class EditorService extends Service {
    private WindowManager wm;private EditorView view;
    public int onStartCommand(Intent intent,int flags,int id){
        if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
        if(view==null){
            wm=getSystemService(WindowManager.class);
            view=new EditorView(this,true,()->stopSelf());
            WindowManager.LayoutParams p=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
            p.gravity=Gravity.TOP|Gravity.LEFT;
            try{wm.addView(view,p);}catch(RuntimeException e){view=null;stopSelf();}
        }return START_NOT_STICKY;
    }
    public void onDestroy(){if(view!=null){wm.removeViewImmediate(view);view=null;}super.onDestroy();}
    public IBinder onBind(Intent i){return null;}
}

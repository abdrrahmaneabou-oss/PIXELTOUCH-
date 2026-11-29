package com.pixeltouch.app;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import rikka.shizuku.Shizuku;
public final class MainActivity extends Activity {
    private TextView status;
    private EditorView editor;
    private final Shizuku.OnRequestPermissionResultListener listener=(request,result)->runOnUiThread(this::update);
    private final Shizuku.OnBinderReceivedListener received=()->runOnUiThread(this::update);
    private final Shizuku.OnBinderDeadListener dead=()->runOnUiThread(this::update);
    @Override public void onCreate(Bundle b){
        super.onCreate(b);getWindow().getDecorView().setSystemUiVisibility(5894);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top=new LinearLayout(this);
        Button sh=new Button(this);sh.setText("Shizuku");sh.setOnClickListener(v->{try{if(Shizuku.pingBinder()&&Shizuku.checkSelfPermission()!=0)Shizuku.requestPermission(10);else update();}catch(RuntimeException e){update();}});top.addView(sh);
        Button overlay=new Button(this);overlay.setText("Floating editor");overlay.setOnClickListener(v->{
            if(!Settings.canDrawOverlays(this))startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));
            else if(editor.prepareForOverlay()){try{startForegroundService(new Intent(this,EditorService.class));moveTaskToBack(true);}catch(RuntimeException ex){status.setText("Cannot start overlay: "+ex.getClass().getSimpleName());}}
        });top.addView(overlay);
        status=new TextView(this);top.addView(status,new LinearLayout.LayoutParams(0,-1,1));root.addView(top);
        editor=new EditorView(this,false,()->{});root.addView(editor,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        Shizuku.addRequestPermissionResultListener(listener);Shizuku.addBinderReceivedListenerSticky(received);Shizuku.addBinderDeadListener(dead);update();
    }
    private void update(){if(status==null)return;try{status.setText(Shizuku.pingBinder()?(Shizuku.checkSelfPermission()==0?"Shizuku ready — live interception disabled":"Permission required"):"Shizuku disconnected");}catch(Exception e){status.setText("Shizuku unavailable");}}
    @Override protected void onResume(){super.onResume();if(editor!=null)editor.reloadLatest();}
    @Override protected void onPause(){if(editor!=null)editor.resetTouches();super.onPause();}
    protected void onDestroy(){Shizuku.removeRequestPermissionResultListener(listener);Shizuku.removeBinderReceivedListener(received);Shizuku.removeBinderDeadListener(dead);super.onDestroy();}
}

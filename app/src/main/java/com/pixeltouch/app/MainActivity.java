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
    private TextView status,overlayStatus;
    private EditorView editor;
    private final Shizuku.OnRequestPermissionResultListener listener=(request,result)->runOnUiThread(this::update);
    private final Shizuku.OnBinderReceivedListener received=()->runOnUiThread(this::update);
    private final Shizuku.OnBinderDeadListener dead=()->runOnUiThread(this::update);
    private int dp(int n){return Ui.dp(this,n);}
    private LinearLayout card(){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(Ui.card(this,Ui.SURFACE,Ui.BORDER,13));c.setPadding(dp(12),dp(6),dp(12),dp(6));return c;
    }
    private void addCard(LinearLayout row,LinearLayout card,float weight){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,weight);p.setMargins(dp(3),0,dp(3),0);row.addView(card,p);
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);getWindow().getDecorView().setSystemUiVisibility(5894);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Ui.BG);
        LinearLayout top=new LinearLayout(this);top.setPadding(dp(6),dp(6),dp(6),dp(4));
        LinearLayout brand=card();LinearLayout identity=new LinearLayout(this);identity.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_pixeltouch);
        identity.addView(logo,new LinearLayout.LayoutParams(dp(42),dp(42)));
        LinearLayout names=new LinearLayout(this);names.setOrientation(LinearLayout.VERTICAL);names.setPadding(dp(8),0,0,0);
        names.addView(Ui.label(this,"PIXELTOUCH",Ui.TEXT,16,true));names.addView(Ui.label(this,"0.5  /  LOCAL PREVIEW",Ui.MUTED,10,false));
        identity.addView(names);brand.addView(identity);addCard(top,brand,1.15f);
        LinearLayout connection=card();connection.addView(Ui.label(this,"SHIZUKU",Ui.MUTED,10,true));
        status=Ui.label(this,"Checking…",Ui.MUTED,12,true);status.setSingleLine(true);connection.addView(status);
        Button sh=new Button(this);sh.setText("Connect / refresh");Ui.button(sh,Ui.CYAN,false);
        sh.setOnClickListener(v->{try{if(Shizuku.pingBinder()&&Shizuku.checkSelfPermission()!=0)Shizuku.requestPermission(10);else update();}catch(RuntimeException e){update();}});
        connection.addView(sh,new LinearLayout.LayoutParams(-1,dp(30)));addCard(top,connection,1f);
        LinearLayout floating=card();floating.addView(Ui.label(this,"FLOATING EDITOR",Ui.MUTED,10,true));
        overlayStatus=Ui.label(this,"Checking permission…",Ui.MUTED,12,true);overlayStatus.setSingleLine(true);floating.addView(overlayStatus);
        Button launch=new Button(this);launch.setText("Open editor");Ui.button(launch,Ui.MINT,true);
        launch.setOnClickListener(v->{
            if(!Settings.canDrawOverlays(this)){try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(RuntimeException ex){overlayStatus.setText("Permission settings unavailable");}}
            else if(editor.prepareForOverlay()){try{startForegroundService(new Intent(this,EditorService.class));moveTaskToBack(true);}catch(RuntimeException ex){overlayStatus.setText("Cannot start overlay");}}
        });
        floating.addView(launch,new LinearLayout.LayoutParams(-1,dp(30)));addCard(top,floating,1f);
        root.addView(top,new LinearLayout.LayoutParams(-1,dp(88)));
        editor=new EditorView(this,false,()->{});root.addView(editor,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        Shizuku.addRequestPermissionResultListener(listener);Shizuku.addBinderReceivedListenerSticky(received);Shizuku.addBinderDeadListener(dead);update();
    }
    private void update(){
        if(status==null||isDestroyed())return;
        try{
            boolean connected=Shizuku.pingBinder(),granted=connected&&Shizuku.checkSelfPermission()==0;
            status.setText(granted?"● Connected":connected?"● Permission required":"● Disconnected");
            status.setTextColor(granted?Ui.MINT:connected?Ui.CYAN:Ui.RED);
        }catch(Exception e){status.setText("● Unavailable");status.setTextColor(Ui.RED);}
        if(overlayStatus!=null){boolean ok=Settings.canDrawOverlays(this);overlayStatus.setText(ok?"● Permission granted":"● Permission required");overlayStatus.setTextColor(ok?Ui.MINT:Ui.CYAN);}
    }
    @Override protected void onResume(){super.onResume();if(editor!=null)editor.reloadLatest();update();}
    @Override protected void onPause(){if(editor!=null)editor.resetTouches();super.onPause();}
    @Override protected void onDestroy(){Shizuku.removeRequestPermissionResultListener(listener);Shizuku.removeBinderReceivedListener(received);Shizuku.removeBinderDeadListener(dead);super.onDestroy();}
}

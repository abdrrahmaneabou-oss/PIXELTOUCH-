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
    private TextView status,overlayStatus,windowStatus,touchStats;
    private final Shizuku.OnRequestPermissionResultListener listener=(request,result)->runOnUiThread(this::update);
    private final Shizuku.OnBinderReceivedListener received=()->runOnUiThread(this::update);
    private final Shizuku.OnBinderDeadListener dead=()->runOnUiThread(this::update);
    private int dp(int n){return Ui.dp(this,n);}
    private LinearLayout card(LinearLayout root){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.card(this,Ui.SURFACE,Ui.BORDER,16));c.setPadding(dp(16),dp(14),dp(16),dp(14));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);root.addView(c,p);return c;
    }
    private void button(LinearLayout card,String name,int accent,boolean primary,Runnable action){
        Button b=new Button(this);b.setText(name);Ui.button(b,accent,primary);b.setTextSize(14);b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(48));p.topMargin=dp(8);card.addView(b,p);
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(Ui.BG);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(16),dp(16),dp(16),dp(16));scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        LinearLayout brand=card(root);LinearLayout identity=new LinearLayout(this);identity.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_pixeltouch);identity.addView(logo,new LinearLayout.LayoutParams(dp(56),dp(56)));
        LinearLayout names=new LinearLayout(this);names.setOrientation(LinearLayout.VERTICAL);names.setPadding(dp(12),0,0,0);
        names.addView(Ui.label(this,"PIXELTOUCH",Ui.TEXT,22,true));names.addView(Ui.label(this,"0.14  /  LOW LATENCY",Ui.MUTED,12,false));identity.addView(names);brand.addView(identity);
        LinearLayout connection=card(root);connection.addView(Ui.label(this,"SHIZUKU",Ui.MUTED,12,true));
        status=Ui.label(this,"Checking…",Ui.MUTED,16,true);connection.addView(status);
        button(connection,"Connect / refresh",Ui.CYAN,false,()->{try{if(Shizuku.pingBinder()&&Shizuku.checkSelfPermission()!=0)Shizuku.requestPermission(10);else update();}catch(RuntimeException e){update();}});
        LinearLayout floating=card(root);floating.addView(Ui.label(this,"FLOATING WINDOW",Ui.TEXT,16,true));
        overlayStatus=Ui.label(this,"Checking permission…",Ui.MUTED,13,false);floating.addView(overlayStatus);
        windowStatus=Ui.label(this,"● Stopped",Ui.MUTED,13,true);floating.addView(windowStatus);
        button(floating,"START FLOATING WINDOW",Ui.MINT,true,()->{
            if(!Settings.canDrawOverlays(this)){try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(RuntimeException e){overlayStatus.setText("Permission settings unavailable");}return;}
            try{startForegroundService(new Intent(this,EditorService.class));windowStatus.setText("Starting…");moveTaskToBack(true);}
            catch(RuntimeException e){windowStatus.setText("Cannot start floating window");}
        });
        button(floating,"TEST GUIDES ONLY",Ui.CYAN,false,()->{
            if(!Settings.canDrawOverlays(this)){overlayStatus.setText("Overlay permission required");return;}
            try{startForegroundService(new Intent(this,EditorService.class).setAction(EditorService.GUIDES_ONLY));moveTaskToBack(true);}catch(RuntimeException e){windowStatus.setText("Cannot start test");}
        });
        touchStats=Ui.label(this,"No corrected touches yet",Ui.MUTED,11,false);floating.addView(touchStats);
        floating.addView(Ui.label(this,"Compare camera swipes in normal mode, Guides Only (no touch interception), and Stop All. Reopen this screen to read input timing.",Ui.MUTED,12,false));
        button(floating,"STOP ALL",Ui.RED,false,()->{stopService(new Intent(this,EditorService.class));finishAndRemoveTask();});
        TextView hint=Ui.label(this,"Open your game, then tap the floating PT button to add green targets and drag the blue mat edges to reshape it. Drag the title to move the panel; red − minimizes it to a draggable circle.",Ui.MUTED,13,false);hint.setPadding(0,dp(10),0,0);floating.addView(hint);
        TextView limit=Ui.label(this,"Save updates the cropped mat and minimizes. Show/Hide controls guides only. Stop pauses correction; Start restores the saved layout. Stop All closes the service and app. Experimental correction on Android 13+: Save starts the Nubia engine. One corrected finger at a time; other touches should pass through.",Ui.MUTED,12,false);limit.setPadding(0,dp(8),0,0);floating.addView(limit);
        LinearLayout diagnostics=card(root);diagnostics.addView(Ui.label(this,"NUBIA INPUT DIAGNOSTIC",Ui.TEXT,14,true));
        diagnostics.addView(Ui.label(this,"Tests real vendor DOWN/UP on a target inside PixelTouch, not in a game.",Ui.MUTED,12,false));
        button(diagnostics,"TEST NUBIA",Ui.CYAN,false,()->{stopService(new Intent(this,EditorService.class));startActivity(new Intent(this,NubiaProbeActivity.class));});
        setContentView(scroll);Shizuku.addRequestPermissionResultListener(listener);Shizuku.addBinderReceivedListenerSticky(received);Shizuku.addBinderDeadListener(dead);update();
    }
    private void update(){
        if(status==null||isDestroyed())return;
        try{
            boolean connected=Shizuku.pingBinder(),granted=connected&&Shizuku.checkSelfPermission()==0;
            status.setText(granted?"● Connected":connected?"● Permission required":"● Disconnected");status.setTextColor(granted?Ui.MINT:connected?Ui.CYAN:Ui.RED);
        }catch(Exception e){status.setText("● Unavailable");status.setTextColor(Ui.RED);}
        boolean ok=Settings.canDrawOverlays(this);overlayStatus.setText(ok?"● Overlay permission granted":"● Overlay permission required");overlayStatus.setTextColor(ok?Ui.MINT:Ui.CYAN);
        if(touchStats!=null)touchStats.setText(EditorService.inputStats);
        boolean running=EditorService.running;windowStatus.setText(running?"● "+EditorService.correctionStatus:"● Stopped");windowStatus.setTextColor(running?(EditorService.correctionStatus.startsWith("Error")?Ui.RED:EditorService.correctionStatus.startsWith("Active")?Ui.MINT:Ui.CYAN):Ui.MUTED);
    }
    @Override protected void onResume(){super.onResume();update();}
    @Override protected void onDestroy(){Shizuku.removeRequestPermissionResultListener(listener);Shizuku.removeBinderReceivedListener(received);Shizuku.removeBinderDeadListener(dead);super.onDestroy();}
}

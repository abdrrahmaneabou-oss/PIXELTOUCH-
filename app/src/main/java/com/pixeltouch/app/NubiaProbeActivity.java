package com.pixeltouch.app;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Explicit opt-in test of vendor event delivery within our own Activity. */
public final class NubiaProbeActivity extends Activity {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService setup=Executors.newSingleThreadExecutor();
    private TextView status,target;
    private Button start;
    private VendorWorker worker;
    private boolean active,seenDown,seenUp;
    private long generation;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(24,24,24,24);root.setBackgroundColor(Ui.BG);
        status=Ui.label(this,"Tap RUN TEST. Do not touch the target during the test.",Ui.TEXT,15,false);root.addView(status);
        start=new Button(this);start.setText("RUN TEST");Ui.button(start,Ui.CYAN,true);root.addView(start,new LinearLayout.LayoutParams(-1,Ui.dp(this,48)));
        FrameLayout field=new FrameLayout(this);root.addView(field,new LinearLayout.LayoutParams(-1,0,1));
        target=Ui.label(this,"TARGET",Ui.MINT,18,true);target.setGravity(Gravity.CENTER);target.setBackground(Ui.card(this,Ui.SURFACE,Ui.MINT,24));
        FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(Ui.dp(this,120),Ui.dp(this,120),Gravity.CENTER);field.addView(target,tp);
        target.setOnTouchListener((v,e)->{
            if(!active)return true;
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){seenDown=true;target.setText("DOWN");}
            else if(e.getActionMasked()==MotionEvent.ACTION_UP){seenUp=seenDown;target.setText("UP");}
            else if(e.getActionMasked()==MotionEvent.ACTION_CANCEL){target.setText("CANCEL");}
            return true;
        });
        start.setOnClickListener(v->begin());setContentView(root);
    }
    private void begin(){
        if(active||worker!=null||target.getWidth()==0)return;
        final long run=++generation;active=true;seenDown=false;seenUp=false;start.setEnabled(false);target.setText("TARGET");
        status.setText("Connecting to Nubia…");
        setup.execute(()->{
            try{
                NubiaInjector injector=new NubiaInjector();
                VendorWorker w=new VendorWorker(new VendorWorker.Backend(){
                    public void down(int x,int y)throws Exception{injector.down(x,y);}
                    public void up()throws Exception{injector.up();}
                },message->main.post(()->{if(run==generation&&active){status.setText(message);finishProbe(false);}}),1000);
                main.post(()->{
                    if(run!=generation||!active||isFinishing()||isDestroyed()){w.close();return;}
                    worker=w;
                    if(!hasWindowFocus()){status.setText("Test cancelled: app not focused");finishProbe(false);return;}
                    int[] xy=new int[2];target.getLocationOnScreen(xy);
                    var hold=w.down(xy[0]+target.getWidth()/2,xy[1]+target.getHeight()/2);
                    if(hold==null){status.setText("Vendor DOWN rejected");finishProbe(false);return;}
                    status.setText("Sending DOWN / UP…");
                    main.postDelayed(()->{if(run==generation&&active)w.up(hold);},250);
                    main.postDelayed(()->{if(run==generation&&active){
                        boolean ok=seenDown&&seenUp&&!w.faulted()&&!w.releaseUnconfirmed();
                        status.setText(ok?"PASS: target received DOWN and UP":"FAIL: DOWN="+seenDown+" / UP="+seenUp+" / release pending="+w.releaseUnconfirmed());
                        finishProbe(ok);
                    }},1800);
                });
            }catch(Exception ex){main.post(()->{if(run==generation&&active){status.setText("Nubia unavailable: "+ex.getClass().getSimpleName()+": "+ex.getMessage());finishProbe(false);}});}
        });
    }
    private void finishProbe(boolean ok){active=false;generation++;main.removeCallbacksAndMessages(null);if(worker!=null)worker.close();
        // One probe per Activity instance: do not create another worker if release is uncertain.
        start.setText(ok?"TEST PASSED":"TEST FINISHED");start.setEnabled(false);}
    @Override protected void onPause(){if(active){status.setText("Test cancelled");finishProbe(false);}super.onPause();}
    @Override protected void onDestroy(){active=false;generation++;main.removeCallbacksAndMessages(null);if(worker!=null)worker.close();setup.shutdownNow();super.onDestroy();}
}

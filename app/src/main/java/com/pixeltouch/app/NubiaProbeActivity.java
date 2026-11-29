package com.pixeltouch.app;

import android.app.Activity;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import rikka.shizuku.Shizuku;
import java.util.concurrent.*;

public final class NubiaProbeActivity extends Activity {
    private final Handler main=new Handler(Looper.getMainLooper());
    private TextView status,target;
    private Button start;
    private VendorWorker worker;
    private Shizuku.UserServiceArgs args;
    private boolean active,seenDown,seenUp,bound,closing;
    private long generation;
    private final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName name,IBinder binder){if(active&&!closing)connected(binder);}
        public void onServiceDisconnected(ComponentName name){if(active){status.setText("Shizuku UserService disconnected");finishProbe(false);}}
    };
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(24,24,24,24);root.setBackgroundColor(Ui.BG);
        status=Ui.label(this,"Tests real shell UserService input in PixelTouch only.",Ui.TEXT,15,false);root.addView(status);
        start=new Button(this);start.setText("RUN TEST");Ui.button(start,Ui.CYAN,true);root.addView(start,new LinearLayout.LayoutParams(-1,Ui.dp(this,48)));
        FrameLayout field=new FrameLayout(this);root.addView(field,new LinearLayout.LayoutParams(-1,0,1));
        target=Ui.label(this,"TARGET",Ui.MINT,18,true);target.setGravity(Gravity.CENTER);target.setBackground(Ui.card(this,Ui.SURFACE,Ui.MINT,24));
        field.addView(target,new FrameLayout.LayoutParams(Ui.dp(this,120),Ui.dp(this,120),Gravity.CENTER));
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
        if(active||closing||bound)return;
        try{
            if(!Shizuku.pingBinder()||Shizuku.checkSelfPermission()!=0||Shizuku.getUid()!=2000){status.setText("Shizuku ADB mode / permission required");return;}
            active=true;seenDown=false;seenUp=false;start.setEnabled(false);long run=++generation;
            args=new Shizuku.UserServiceArgs(new ComponentName(getPackageName(),NubiaUserService.class.getName()))
                .processNameSuffix("pixeltouch_input").daemon(false).tag("pixeltouch-nubia-probe-v1").version(1);
            status.setText("Binding shell UserService…");
            bound=true;Shizuku.bindUserService(args,connection);
            main.postDelayed(()->{if(active&&generation==run&&worker==null){status.setText("UserService bind timeout");finishProbe(false);}},8000);
        }catch(Exception e){status.setText("Bind failed: "+e);finishProbe(false);}
    }
    private static String call(IBinder binder,int code,int x,int y)throws Exception{
        Parcel p=Parcel.obtain(),r=Parcel.obtain();
        try{
            p.writeInterfaceToken(NubiaUserService.DESCRIPTOR);
            if(code==NubiaUserService.DOWN){p.writeInt(x);p.writeInt(y);}
            if(!binder.transact(code,p,r,0))throw new IllegalStateException("UserService rejected "+code);
            r.readException();return code==NubiaUserService.INFO?r.readString():"";
        }finally{r.recycle();p.recycle();}
    }
    private void connected(IBinder binder){
        if(worker!=null)return;
        if(!hasWindowFocus()||target.getWidth()==0){status.setText("Test cancelled: app not focused");finishProbe(false);return;}
        long run=generation;
        final String[] detail={""};
        VendorWorker w=new VendorWorker(new VendorWorker.Backend(){
            public void down(int x,int y)throws Exception{
                detail[0]=call(binder,NubiaUserService.INFO,0,0);
                main.post(()->{if(active&&run==generation)status.setText(detail[0]+" / DOWN-UP test");});
                call(binder,NubiaUserService.DOWN,x,y);
            }
            public void up()throws Exception{call(binder,NubiaUserService.UP,0,0);}
        },message->main.post(()->{if(active&&run==generation){status.setText(detail[0]+" / "+message);finishProbe(false);}}),1500);
        worker=w;
        int[] xy=new int[2];target.getLocationOnScreen(xy);
        var hold=w.down(xy[0]+target.getWidth()/2,xy[1]+target.getHeight()/2);
        if(hold==null){status.setText("Vendor DOWN rejected");finishProbe(false);return;}
        main.postDelayed(()->{if(run==generation&&active)w.up(hold);},250);
        main.postDelayed(()->{if(run==generation&&active){
            boolean ok=seenDown&&seenUp&&!w.faulted()&&!w.releaseUnconfirmed();
            status.setText(detail[0]+" / "+(ok?"PASS: DOWN and UP received":"FAIL: DOWN="+seenDown+" UP="+seenUp));
            finishProbe(ok);
        }},2400);
    }
    private void unbind(){
        if(bound){bound=false;try{Shizuku.unbindUserService(args,connection,true);}catch(RuntimeException ignored){}}
    }
    private void finishProbe(boolean ok){
        if(closing)return;closing=true;active=false;generation++;main.removeCallbacksAndMessages(null);
        start.setText(ok?"TEST PASSED":"TEST FINISHED");start.setEnabled(false);
        VendorWorker w=worker;
        if(w==null){unbind();return;}
        w.close();
        Thread t=new Thread(()->{
            try{if(w.awaitTermination(5,TimeUnit.SECONDS)&&!w.releaseUnconfirmed())main.post(this::unbind);}
            catch(InterruptedException e){Thread.currentThread().interrupt();}
        },"probe-cleanup");t.setDaemon(true);t.start();
    }
    @Override protected void onPause(){if(active){status.setText("Test cancelled");finishProbe(false);}super.onPause();}
    @Override protected void onDestroy(){if(!closing)finishProbe(false);super.onDestroy();}
}

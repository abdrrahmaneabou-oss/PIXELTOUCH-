package com.pixeltouch.app;
import android.content.*;
import android.os.*;
import java.util.concurrent.*;
import rikka.shizuku.Shizuku;

/** One user-enabled session; never queue obsolete touches or reconnect during a pending release. */
final class CorrectionSession {
    interface Listener{void ready();void failed(String message);}
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Context context;
    private final Listener listener;
    private Shizuku.UserServiceArgs args;
    private boolean bound,closed;
    private VendorWorker worker;
    private static boolean retiring;
    private final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName n,IBinder b){main.post(()->connected(b));}
        public void onServiceDisconnected(ComponentName n){main.post(()->fail("Shizuku disconnected"));}
    };
    CorrectionSession(Context c,Listener l){context=c;listener=l;}
    void start(){start(0);}
    private void start(int attempt){
        if(closed)return;
        if(retiring){if(attempt>=100){fail("Previous vendor release pending");return;}main.postDelayed(()->start(attempt+1),50);return;}
        try{
            if(!Shizuku.pingBinder()||Shizuku.checkSelfPermission()!=0||Shizuku.getUid()!=2000)throw new IllegalStateException("Shizuku ADB mode and permission required");
            args=new Shizuku.UserServiceArgs(new ComponentName(context.getPackageName(),NubiaUserService.class.getName())).processNameSuffix("pixeltouch_input").daemon(false).tag("pixeltouch-correction-v1").version(1);
            bound=true;Shizuku.bindUserService(args,connection);
            main.postDelayed(()->{if(!closed&&worker==null)fail("UserService connection timeout");},8000);
        }catch(Exception e){fail(e.getMessage());}
    }
    private static void call(IBinder b,int code,int x,int y)throws Exception{
        Parcel p=Parcel.obtain(),r=Parcel.obtain();
        try{p.writeInterfaceToken(NubiaUserService.DESCRIPTOR);if(code==NubiaUserService.DOWN){p.writeInt(x);p.writeInt(y);}
            if(!b.transact(code,p,r,0))throw new IllegalStateException("UserService rejected "+code);
            r.readException();if(code==NubiaUserService.INFO)r.readString();
        }finally{r.recycle();p.recycle();}
    }
    private void connected(IBinder b){
        if(closed||worker!=null)return;
        // Verify backend construction before making the overlay touchable. Keep Binder off main.
        Thread t=new Thread(()->{
            try{call(b,NubiaUserService.INFO,0,0);main.post(()->{
                if(closed||worker!=null)return;
                worker=new VendorWorker(new VendorWorker.Backend(){
                    public void down(int x,int y)throws Exception{call(b,NubiaUserService.DOWN,x,y);}
                    public void up()throws Exception{call(b,NubiaUserService.UP,0,0);}
                },m->main.post(()->fail(m)),1000);
                listener.ready();
            });}catch(Exception e){main.post(()->fail("Nubia initialization: "+e.getMessage()));}
        },"pt-connect");t.setDaemon(true);t.start();
    }
    VendorWorker.Hold down(int x,int y){return !closed&&worker!=null?worker.down(x,y):null;}
    boolean up(VendorWorker.Hold hold){return worker!=null&&worker.up(hold);}
    boolean busy(){return worker!=null&&worker.busy();}
    String timing(){return worker==null?"Vendor idle":"Queue: "+worker.lastQueueUs()+" µs | Call: "+worker.lastBinderUs()+" µs";}
    boolean faulted(){return closed||worker==null||worker.faulted();}
    private void fail(String m){if(closed)return;listener.failed(m==null?"Vendor unavailable":m);close();}
    private void unbind(){if(bound){bound=false;try{Shizuku.unbindUserService(args,connection,true);}catch(RuntimeException ignored){}}}
    void close(){
        if(closed)return;closed=true;main.removeCallbacksAndMessages(null);
        VendorWorker w=worker;if(w==null){unbind();return;}
        retiring=true;w.close();
        Thread t=new Thread(()->{
            try{if(w.awaitTermination(5,TimeUnit.SECONDS)&&!w.releaseUnconfirmed())main.post(()->{unbind();retiring=false;});}
            catch(InterruptedException e){Thread.currentThread().interrupt();}
        },"pt-release");t.setDaemon(true);t.start();
    }
}

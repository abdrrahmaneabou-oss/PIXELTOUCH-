package com.pixeltouch.app;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Isolates experimental synchronous Binder calls from UI/input dispatch.
 * Bounded admission; a deadline reports a stall, but cannot cancel a remote transaction.
 * No automatic replay. Not connected to the live input path.
 */
final class VendorWorker implements AutoCloseable {
    interface Backend { void down(int x,int y) throws Exception; void up() throws Exception; }
    interface Failure { void onFailure(String message); }
    private final Backend backend;
    private final Failure failure;
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(32));
    private final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
    private final AtomicBoolean fault=new AtomicBoolean();
    private boolean closed, admittedHeld;
    VendorWorker(Backend backend,Failure failure){this.backend=backend;this.failure=failure;}
    synchronized boolean down(int x,int y){
        // Reserve room for the matching release. Reject extra DOWN rather than overwrite a held slot.
        if(closed||fault.get()||admittedHeld||worker.getQueue().remainingCapacity()<2)return false;
        admittedHeld=true;
        worker.execute(()->run(()->backend.down(x,y)));
        return true;
    }
    synchronized boolean up(){
        if(closed||!admittedHeld)return false;
        admittedHeld=false;
        worker.execute(()->run(backend::up));
        return true;
    }
    private void signal(String message){if(fault.compareAndSet(false,true))try{failure.onFailure(message);}catch(RuntimeException ignored){}}
    private interface Command{void execute()throws Exception;}
    private void run(Command command){
        if(fault.get())return;
        AtomicBoolean finished=new AtomicBoolean();
        ScheduledFuture<?> deadline=timer.schedule(()->{if(!finished.get())signal("Vendor call stalled; routing disabled");},100,TimeUnit.MILLISECONDS);
        try{command.execute();}
        catch(Exception e){signal("Vendor call failed: "+e.getClass().getSimpleName());}
        finally{
            finished.set(true);deadline.cancel(false);
            // A late DOWN may have succeeded. Attempt release on the same serial worker.
            if(fault.get())try{backend.up();}catch(Exception e){/* physical state remains unknown */}
        }
    }
    boolean faulted(){return fault.get();}
    @Override public synchronized void close(){
        if(closed)return;
        closed=true;admittedHeld=false;worker.getQueue().clear();
        // Cleanup remains ordered behind an in-flight Binder call.
        worker.execute(()->{try{backend.up();}catch(Exception e){signal("Release unconfirmed");}finally{timer.shutdown();}});
        worker.shutdown();
    }
}

package com.pixeltouch.app;

import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Experimental single-slot backend. Tokens are opaque and cannot release another hold.
 * No backlog of stale taps: one admitted DOWN/UP pair, plus one cleanup.
 * A deadline detects a stalled call; it cannot interrupt remote Binder execution.
 */
final class VendorWorker implements AutoCloseable {
    interface Backend { void down(int x,int y) throws Exception; void up() throws Exception; }
    interface Failure { void onFailure(String message); }
    static final class Hold { private Hold(){} }
    private final Backend backend;
    private final Failure failure;
    private static Thread daemon(Runnable r,String n){Thread t=new Thread(r,n);t.setDaemon(true);return t;}
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(3),r->daemon(r,"pt-vendor"));
    private final ScheduledThreadPoolExecutor timer=new ScheduledThreadPoolExecutor(1,r->daemon(r,"pt-deadline"));
    private final long deadlineMs;
    private boolean closed,fault,cleanupQueued,releaseQueued;
    private Hold current;
    // Accessed by worker only; releaseUnconfirmed is published for diagnostics.
    private boolean mayBeHeld;
    private volatile boolean releaseUnconfirmed;
    private volatile long lastQueueUs,lastBinderUs;
    VendorWorker(Backend backend,Failure failure){this(backend,failure,100);}
    VendorWorker(Backend backend,Failure failure,long deadlineMs){
        this.backend=Objects.requireNonNull(backend);this.failure=Objects.requireNonNull(failure);
        if(deadlineMs<=0)throw new IllegalArgumentException("deadline");this.deadlineMs=deadlineMs;
        timer.setRemoveOnCancelPolicy(true);
        timer.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        // Thread creation must not be on the first corrected press's critical path.
        worker.prestartCoreThread();timer.prestartCoreThread();
    }
    synchronized Hold down(int x,int y){
        if(closed||fault||current!=null)return null;
        Hold h=new Hold();current=h;releaseQueued=false;
        long queued=System.nanoTime();worker.execute(()->execute(h,false,x,y,queued));return h;
    }
    synchronized boolean up(Hold h){
        if(h==null||h!=current||releaseQueued||closed||fault)return false;
        releaseQueued=true;releaseUnconfirmed=true;long queued=System.nanoTime();worker.execute(()->execute(h,true,0,0,queued));return true;
    }
    private synchronized boolean allowed(Hold h){return !closed&&!fault&&current==h;}
    private void notifyFailure(String message){try{failure.onFailure(message);}catch(RuntimeException ignored){}}
    private void signal(String message){
        boolean notify;
        synchronized(this){notify=!fault;fault=true;if(current!=null)releaseUnconfirmed=true;scheduleCleanupLocked();}
        if(notify)notifyFailure(message);
    }
    private void execute(Hold h,boolean up,int x,int y,long queued){
        if(!allowed(h))return;
        long began=System.nanoTime();lastQueueUs=(began-queued)/1000;
        // 0 pending; 1 completed; 2 timed out. CAS avoids stale watchdog faults.
        AtomicInteger state=new AtomicInteger();
        ScheduledFuture<?> watchdog=timer.schedule(()->{if(state.compareAndSet(0,2))signal("Vendor call stalled; release pending");},deadlineMs,TimeUnit.MILLISECONDS);
        try{
            if(!allowed(h))return;
            if(up){if(mayBeHeld){backend.up();mayBeHeld=false;releaseUnconfirmed=false;}}
            else {mayBeHeld=true;backend.down(x,y);}
        }catch(Exception e){signal("Vendor call failed: "+e.getClass().getSimpleName());}
        finally{
            lastBinderUs=(System.nanoTime()-began)/1000;
            boolean completed=state.compareAndSet(0,1);
            watchdog.cancel(false);
            // The timer can win the CAS just before completion; do not admit a new hold.
            if(!completed)signal("Vendor call exceeded deadline; release pending");
            if(up&&completed){synchronized(this){if(!fault&&!closed&&current==h){current=null;releaseQueued=false;}}}
        }
    }
    // Called under monitor, at most once. An in-flight call precedes cleanup.
    private void scheduleCleanupLocked(){
        if(cleanupQueued)return;
        cleanupQueued=true;worker.getQueue().clear();
        worker.execute(()->{
            try{if(mayBeHeld){backend.up();mayBeHeld=false;}releaseUnconfirmed=false;}
            catch(Exception e){releaseUnconfirmed=true;notifyFailure("Release unconfirmed: "+e.getClass().getSimpleName());}
            finally{timer.shutdownNow();synchronized(this){current=null;releaseQueued=false;}}
        });
        worker.shutdown();
    }
    long lastQueueUs(){return lastQueueUs;}
    long lastBinderUs(){return lastBinderUs;}
    synchronized boolean faulted(){return fault;}
    synchronized boolean busy(){return current!=null;}
    boolean releaseUnconfirmed(){return releaseUnconfirmed;}
    @Override public synchronized void close(){if(closed)return;closed=true;if(current!=null)releaseUnconfirmed=true;scheduleCleanupLocked();}
    boolean awaitTermination(long time,TimeUnit unit)throws InterruptedException{return worker.awaitTermination(time,unit);}
}

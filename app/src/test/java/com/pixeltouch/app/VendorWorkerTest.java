package com.pixeltouch.app;
import org.junit.Test;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.Assert.*;
public class VendorWorkerTest {
    static class Backend implements VendorWorker.Backend{
        final AtomicInteger downs=new AtomicInteger(),ups=new AtomicInteger();
        final AtomicBoolean held=new AtomicBoolean();
        public void down(int x,int y){if(!held.compareAndSet(false,true))throw new IllegalStateException("double DOWN");downs.incrementAndGet();}
        public void up(){if(!held.compareAndSet(true,false))throw new IllegalStateException("unexpected UP");ups.incrementAndGet();}
    }
    static void idle(VendorWorker w)throws Exception{
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
        while(w.busy()&&System.nanoTime()<end)Thread.sleep(1);
        assertFalse(w.busy());
    }
    @Test public void staleReleaseCannotReleaseNewHold()throws Exception{
        var b=new Backend();var w=new VendorWorker(b,s->{},1000);
        try{var a=w.down(1,2);assertNotNull(a);assertNull(w.down(3,4));assertTrue(w.up(a));assertFalse(w.up(a));idle(w);
            var c=w.down(3,4);assertNotNull(c);assertFalse(w.up(a));assertTrue(w.up(c));idle(w);assertEquals(2,b.downs.get());assertEquals(2,b.ups.get());assertFalse(w.faulted());
        }finally{w.close();assertTrue(w.awaitTermination(3,TimeUnit.SECONDS));}
    }
    @Test public void lateDownIsReleasedAndNeverReplayed()throws Exception{
        CountDownLatch entered=new CountDownLatch(1),unblock=new CountDownLatch(1),fault=new CountDownLatch(1);
        var b=new Backend();
        var w=new VendorWorker(new VendorWorker.Backend(){
            public void down(int x,int y)throws Exception{entered.countDown();unblock.await();b.down(x,y);}
            public void up(){b.up();}
        },s->fault.countDown(),30);
        try{var h=w.down(1,2);assertTrue(entered.await(2,TimeUnit.SECONDS));assertTrue(w.up(h));assertTrue(fault.await(2,TimeUnit.SECONDS));assertNull(w.down(3,4));}
        finally{unblock.countDown();w.close();assertTrue(w.awaitTermination(3,TimeUnit.SECONDS));}
        assertEquals(1,b.downs.get());assertEquals(1,b.ups.get());assertFalse(b.held.get());assertFalse(w.releaseUnconfirmed());
    }
    @Test public void closeWhileDownInFlight()throws Exception{
        CountDownLatch entered=new CountDownLatch(1),unblock=new CountDownLatch(1);
        var b=new Backend();var w=new VendorWorker(new VendorWorker.Backend(){
            public void down(int x,int y)throws Exception{entered.countDown();unblock.await();b.down(x,y);}
            public void up(){b.up();}
        },s->{},2000);
        try{assertNotNull(w.down(1,2));assertTrue(entered.await(2,TimeUnit.SECONDS));w.close();w.close();assertNull(w.down(2,3));}
        finally{unblock.countDown();w.close();assertTrue(w.awaitTermination(3,TimeUnit.SECONDS));}
        assertEquals(1,b.ups.get());assertFalse(b.held.get());
    }
    @Test public void admissionStormIsBounded()throws Exception{
        var b=new Backend();var w=new VendorWorker(b,s->{},2000);var pool=Executors.newFixedThreadPool(8);
        try{var tasks=new java.util.ArrayList<Future<?>>();for(int i=0;i<8;i++)tasks.add(pool.submit(()->{for(int j=0;j<10000;j++){var h=w.down(1,2);if(h!=null)assertTrue(w.up(h));}}));
            for(var task:tasks)task.get(10,TimeUnit.SECONDS);idle(w);assertFalse(w.faulted());assertEquals(b.downs.get(),b.ups.get());
        }finally{pool.shutdownNow();w.close();assertTrue(w.awaitTermination(3,TimeUnit.SECONDS));}
    }
}

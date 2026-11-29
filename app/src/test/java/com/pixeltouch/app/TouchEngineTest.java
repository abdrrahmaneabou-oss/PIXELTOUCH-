package com.pixeltouch.app;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;
public class TouchEngineTest {
    @Test public void nearestNotDepth(){
        var a=new TouchEngine.Target(1,116,110,19,99);
        var b=new TouchEngine.Target(2,246,110,19,46);
        var r=TouchEngine.choose(List.of(a,b),204,110);
        assertEquals(2,r.targetId());assertTrue(r.corrected());assertEquals(246,r.x(),0);
    }
    @Test public void exactBoundaryAndOutside(){
        var a=new TouchEngine.Target(1,0,0,10,40);
        assertTrue(TouchEngine.choose(List.of(a),40,0).corrected());
        assertEquals(-1,TouchEngine.choose(List.of(a),41,0).targetId());
        assertFalse(TouchEngine.choose(List.of(a),10,0).corrected());
    }
    @Test public void lockUntilUpAndSeparatePointers(){
        var e=new TouchEngine();e.publish(List.of(new TouchEngine.Target(1,0,0,10,40),new TouchEngine.Target(2,100,0,10,40)));
        e.down(7,20,0);e.down(8,80,0);assertEquals(1,e.move(7,99,0).targetId());assertEquals(2,e.up(8,0,0).targetId());
        assertEquals(1,e.up(7,100,0).targetId());assertNull(e.move(7,0,0));
    }
    @Test public void tiesDeterministicAndCancel(){
        var a=new TouchEngine.Target(1,0,0,5,40);var b=new TouchEngine.Target(2,20,0,5,40);
        var e=new TouchEngine();e.publish(List.of(b,a));assertEquals(1,e.down(1,10,0).targetId());assertEquals(1,e.cancelAll().size());assertNull(e.move(1,10,0));
    }
    @Test public void strictlyOuterEligibility(){
        var a=new TouchEngine.Target(1,0,0,100,20);
        var b=new TouchEngine.Target(2,80,0,5,100);
        assertEquals(2,TouchEngine.choose(List.of(a,b),25,0).targetId());
        assertEquals(-1,TouchEngine.choose(List.of(a),25,0).targetId());
    }
    @Test public void releaseUsesLastUncorrectedLocation(){
        var e=new TouchEngine();e.down(4,10,20);e.move(4,20,30);
        assertEquals(20,e.cancelAll().get(4).x(),0);assertEquals(0,e.activeCount());
    }
    @Test public void layoutChangesDoNotChangeHeldTarget(){
        var e=new TouchEngine();e.publish(List.of(new TouchEngine.Target(1,0,0,5,40)));
        e.down(1,20,0);e.publish(List.of(new TouchEngine.Target(2,20,0,5,40)));
        assertEquals(1,e.move(1,20,0).targetId());assertEquals(2,e.down(2,20,0).targetId());
    }
    @Test public void rapid100kSequences(){
        var e=new TouchEngine();e.publish(List.of(new TouchEngine.Target(1,100,100,5,50)));
        for(int i=0;i<100000;i++){
            int p=i%32;
            assertTrue(e.down(p,120,100).corrected());
            assertEquals(100,e.move(p,500,500).x(),0);
            assertNotNull(e.up(p,500,500));
        }
        assertEquals(0,e.activeCount());
    }
    @Test public void denseMultitouchAndCancellation(){
        var e=new TouchEngine();e.publish(List.of(new TouchEngine.Target(1,100,100,5,50)));
        for(int cycle=0;cycle<2000;cycle++){
            for(int p=0;p<10;p++)assertNotNull(e.down(p,120,100));
            for(int p=9;p>=0;p--)assertNotNull(e.move(p,1000,1000));
            if(cycle%2==0)assertEquals(10,e.cancelAll().size());
            else for(int p=9;p>=0;p--)assertNotNull(e.up(p,1000,1000));
            assertEquals(0,e.activeCount());
        }
    }
    @Test public void malformedAndDuplicateEvents(){
        var e=new TouchEngine();assertNull(e.down(-1,0,0));assertNull(e.down(32,0,0));assertNull(e.down(1,Float.NaN,0));
        var route=e.down(1,4,5);assertSame(route,e.down(1,99,99));assertSame(route,e.move(1,4,5));
        assertSame(route,e.move(1,Float.NaN,5));assertNotNull(e.up(1,4,5));assertNull(e.up(1,4,5));
    }
}

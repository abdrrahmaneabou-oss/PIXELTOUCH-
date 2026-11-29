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
}

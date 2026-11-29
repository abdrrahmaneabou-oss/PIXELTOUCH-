package com.pixeltouch.app;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.List;
public class RuntimeGeometryTest {
    @Test public void cropPreservesScreenCoordinates(){
        var mat=MatShape.rectangle(.5f,.2f,.9f,.8f);
        var c=RuntimeGeometry.crop(mat,2400,1080,2);
        assertEquals(1198,c.x());assertEquals(214,c.y());
        assertTrue(c.width()<1000);assertTrue(c.height()<700);
        var t=List.of(new TouchEngine.Target(1,1800,540,60,120));
        var local=RuntimeGeometry.localTargets(t,c.x(),c.y());
        var points=RuntimeGeometry.localMat(mat,2400,1080,c.x(),c.y());
        var hit=TouchEngine.chooseMat(local,points,1600-c.x(),540-c.y());
        assertTrue(hit.corrected());assertEquals(1800,hit.x()+c.x(),.001);assertEquals(540,hit.y()+c.y(),.001);
        assertFalse(TouchEngine.chooseMat(local,points,100-c.x(),540-c.y()).corrected());
    }
    @Test public void radiusIndependentOfCrop(){
        var t=List.of(new TouchEngine.Target(9,500,400,35,55));
        var a=RuntimeGeometry.localTargets(t,200,100).get(0);
        assertEquals(35,a.inner(),0);assertEquals(300,a.x(),0);
    }
}

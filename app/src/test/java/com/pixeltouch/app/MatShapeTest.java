package com.pixeltouch.app;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class MatShapeTest {
    @Test public void concaveMatAndBoundary(){
        var p=List.of(new MatShape.Point(0,0),new MatShape.Point(1,0),new MatShape.Point(1,1),new MatShape.Point(.5f,.4f),new MatShape.Point(0,1));
        assertTrue(MatShape.valid(p));assertTrue(MatShape.contains(p,.5,.2));assertFalse(MatShape.contains(p,.5,.8));assertTrue(MatShape.contains(p,0,.5));
    }
    @Test public void rejectCrossingsAndAcceptSubdivision(){
        var p=new ArrayList<>(MatShape.rectangle(.1f,.1f,.9f,.9f));
        p.add(1,new MatShape.Point(.5f,.1f));assertTrue(MatShape.valid(p));assertTrue(MatShape.validMove(p,1));
        p.set(1,new MatShape.Point(.5f,1));assertFalse(MatShape.validMove(p,1));assertFalse(MatShape.valid(p));
    }
    @Test public void edgeProjectionUsesActualAspectRatio(){
        var p=MatShape.rectangle(.1f,.1f,.9f,.9f);
        var h=MatShape.edge(p,100,15,200,100);assertEquals(0,h.index());assertEquals(.5f,h.x(),.0001f);assertEquals(.1f,h.y(),.0001f);
    }
    @Test public void sharedMatIgnoresOuterRadiusAndPreservesDirectHits(){
        var mat=MatShape.pixels(MatShape.rectangle(.1f,.1f,.9f,.9f),100,100);
        var targets=List.of(new TouchEngine.Target(1,20,50,5,6),new TouchEngine.Target(2,80,50,18,19));
        assertEquals(1,TouchEngine.chooseMat(targets,mat,42,50).targetId());
        assertTrue(TouchEngine.chooseMat(targets,mat,42,50).corrected());
        assertFalse(TouchEngine.chooseMat(targets,mat,65,50).corrected());
        assertFalse(TouchEngine.chooseMat(targets,mat,5,50).corrected());
        assertEquals(1,TouchEngine.chooseMat(targets,mat,50,50).targetId());
        var e=new TouchEngine();e.publishMat(targets,mat);assertEquals(1,e.down(0,42,50).targetId());assertEquals(1,e.move(0,85,50).targetId());e.up(0,85,50);assertEquals(0,e.activeCount());
    }
    @Test public void manyVertices(){
        var p=new ArrayList<MatShape.Point>();
        for(int i=0;i<256;i++){double a=i*Math.PI*2/256;p.add(new MatShape.Point((float)(.5+.45*Math.cos(a)),(float)(.5+.45*Math.sin(a))));}
        assertTrue(MatShape.valid(p));assertTrue(MatShape.contains(p,.5,.5));assertTrue(MatShape.validMove(p,120));
    }
}

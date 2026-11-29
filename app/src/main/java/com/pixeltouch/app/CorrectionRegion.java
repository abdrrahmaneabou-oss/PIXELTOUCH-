package com.pixeltouch.app;
import android.graphics.*;
import java.util.List;

/** The shared mat minus all native green button disks. No per-target outer ranges. */
final class CorrectionRegion {
    static Region build(List<TouchEngine.Target> targets,List<MatShape.Point> mat,int w,int h){
        Region out=new Region();if(targets.isEmpty()||mat.size()<3||w<=0||h<=0)return out;
        Region clip=new Region(0,0,w,h);Path path=new Path();var first=mat.get(0);path.moveTo(first.x(),first.y());for(int i=1;i<mat.size();i++){var v=mat.get(i);path.lineTo(v.x(),v.y());}path.close();out.setPath(path,clip);
        for(var t:targets){
            path.rewind();path.addCircle(t.x(),t.y(),t.inner(),Path.Direction.CW);
            Region nativeDisk=new Region();nativeDisk.setPath(path,clip);out.op(nativeDisk,Region.Op.DIFFERENCE);
            int x=Math.round(t.x()),y=Math.round(t.y());out.op(new Rect(x-1,y-1,x+2,y+2),Region.Op.DIFFERENCE);
        }
        return out;
    }
}

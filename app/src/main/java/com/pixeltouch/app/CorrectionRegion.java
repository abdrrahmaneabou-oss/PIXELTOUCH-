package com.pixeltouch.app;
import android.graphics.*;
import java.util.List;

/** Pixel-space region: eligible outer disk minus direct-hit disk, minus closer eligible competitors. */
final class CorrectionRegion {
    private static Region disk(float x,float y,float radius,Region clip){
        Path p=new Path();p.addCircle(x,y,radius,Path.Direction.CW);
        Region result=new Region();result.setPath(p,clip);return result;
    }
    private static Region closer(TouchEngine.Target a,TouchEngine.Target b,int w,int h,Region clip){
        double nx=2.0*(b.x()-a.x()),ny=2.0*(b.y()-a.y());
        double limit=(double)b.x()*b.x()+(double)b.y()*b.y()-(double)a.x()*a.x()-(double)a.y()*a.y();
        if(nx==0&&ny==0)return b.id()<a.id()?new Region(clip):new Region();
        // Clip the display rectangle against the half-plane where b is closer.
        double[] xs={0,w,w,0},ys={0,0,h,h};
        Path p=new Path();boolean first=true;
        for(int i=0;i<4;i++){
            int j=(i+1)%4;
            double u=nx*xs[i]+ny*ys[i]-limit,v=nx*xs[j]+ny*ys[j]-limit;
            if(u>=0){if(first){p.moveTo((float)xs[i],(float)ys[i]);first=false;}else p.lineTo((float)xs[i],(float)ys[i]);}
            if((u>=0)!=(v>=0)){
                double t=u/(u-v);float x=(float)(xs[i]+t*(xs[j]-xs[i])),y=(float)(ys[i]+t*(ys[j]-ys[i]));
                if(first){p.moveTo(x,y);first=false;}else p.lineTo(x,y);
            }
        }
        Region result=new Region();if(!first){p.close();result.setPath(p,clip);}return result;
    }
    static Region build(List<TouchEngine.Target> targets,int w,int h){
        Region clip=new Region(0,0,w,h),out=new Region();
        Region[] outer=new Region[targets.size()];
        for(int i=0;i<targets.size();i++){var t=targets.get(i);outer[i]=disk(t.x(),t.y(),t.outer(),clip);}
        for(int i=0;i<targets.size();i++){
            var a=targets.get(i);Region r=new Region(outer[i]);r.op(disk(a.x(),a.y(),a.inner(),clip),Region.Op.DIFFERENCE);
            for(int j=0;j<targets.size()&&!r.isEmpty();j++)if(i!=j){
                var b=targets.get(j);
                double dx=(double)a.x()-b.x(),dy=(double)a.y()-b.y(),sum=(double)a.outer()+b.outer();
                if(dx*dx+dy*dy>sum*sum)continue;
                Region overlap=new Region(outer[j]);overlap.op(r,Region.Op.INTERSECT);
                if(overlap.isEmpty())continue;
                overlap.op(closer(a,b,w,h,clip),Region.Op.INTERSECT);r.op(overlap,Region.Op.DIFFERENCE);
            }
            out.op(r,Region.Op.UNION);
        }
        // Never intercept the rounded injection destinations (including very small target radii).
        for(var t:targets){int x=Math.round(t.x()),y=Math.round(t.y());out.op(new Rect(x-1,y-1,x+2,y+2),Region.Op.DIFFERENCE);}
        return out;
    }
}

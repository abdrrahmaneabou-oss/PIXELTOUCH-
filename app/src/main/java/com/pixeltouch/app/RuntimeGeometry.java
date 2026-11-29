package com.pixeltouch.app;
import java.util.*;

/** One full-display coordinate frame, with a small physical window around the mat. */
final class RuntimeGeometry {
    record Crop(int x,int y,int width,int height){}
    static Crop crop(List<MatShape.Point> mat,int w,int h,int padding){
        if(w<=0||h<=0||mat.size()<3)throw new IllegalArgumentException("Invalid frame");
        float l=1,t=1,r=0,b=0;
        for(var p:mat){l=Math.min(l,p.x());t=Math.min(t,p.y());r=Math.max(r,p.x());b=Math.max(b,p.y());}
        int x=Math.max(0,(int)Math.floor(l*w)-padding),y=Math.max(0,(int)Math.floor(t*h)-padding);
        int right=Math.min(w,(int)Math.ceil(r*w)+padding),bottom=Math.min(h,(int)Math.ceil(b*h)+padding);
        return new Crop(x,y,Math.max(1,right-x),Math.max(1,bottom-y));
    }
    static List<MatShape.Point> localMat(List<MatShape.Point> mat,int w,int h,int x,int y){
        ArrayList<MatShape.Point> result=new ArrayList<>(mat.size());
        for(var p:mat)result.add(new MatShape.Point(p.x()*w-x,p.y()*h-y));
        return result;
    }
    static List<TouchEngine.Target> localTargets(List<TouchEngine.Target> targets,int x,int y){
        ArrayList<TouchEngine.Target> result=new ArrayList<>(targets.size());
        for(var t:targets)result.add(new TouchEngine.Target(t.id(),t.x()-x,t.y()-y,t.inner(),t.outer()));
        return result;
    }
}

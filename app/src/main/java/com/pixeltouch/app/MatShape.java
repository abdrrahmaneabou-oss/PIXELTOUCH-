package com.pixeltouch.app;
import java.util.*;

/** Pure geometry. Vertices are ordered, normalized in storage and pixels at runtime. */
final class MatShape {
    static final int MAX_VERTICES=256;
    record Point(float x,float y){}
    record Hit(int index,float x,float y,double distance2){}
    static List<Point> rectangle(float l,float t,float r,float b){
        return List.of(new Point(l,t),new Point(r,t),new Point(r,b),new Point(l,b));
    }
    static List<Point> pixels(List<Point> points,int w,int h){
        ArrayList<Point> result=new ArrayList<>(points.size());
        for(Point p:points)result.add(new Point(p.x()*w,p.y()*h));
        return result;
    }
    static boolean contains(List<Point> p,double x,double y){
        if(!Double.isFinite(x)||!Double.isFinite(y)||p.size()<3)return false;
        boolean inside=false;
        for(int i=0,j=p.size()-1;i<p.size();j=i++){
            Point a=p.get(j),b=p.get(i);
            double dx=b.x()-a.x(),dy=b.y()-a.y(),cross=dx*(y-a.y())-dy*(x-a.x());
            if(Math.abs(cross)<=1e-7&&x>=Math.min(a.x(),b.x())&&x<=Math.max(a.x(),b.x())&&y>=Math.min(a.y(),b.y())&&y<=Math.max(a.y(),b.y()))return true;
            if((a.y()>y)!=(b.y()>y)&&x<(double)(b.x()-a.x())*(y-a.y())/(b.y()-a.y())+a.x())inside=!inside;
        }
        return inside;
    }
    static Hit edge(List<Point> p,float x,float y,int w,int h){
        Hit best=null;
        for(int i=0;i<p.size();i++){
            Point a=p.get(i),b=p.get((i+1)%p.size());
            double ax=a.x()*w,ay=a.y()*h,dx=b.x()*w-ax,dy=b.y()*h-ay,len=dx*dx+dy*dy;
            if(len==0)continue;
            double t=Math.max(0,Math.min(1,((x-ax)*dx+(y-ay)*dy)/len));
            double px=ax+t*dx,py=ay+t*dy,d=(px-x)*(px-x)+(py-y)*(py-y);
            if(best==null||d<best.distance2())best=new Hit(i,(float)(px/w),(float)(py/h),d);
        }return best;
    }
    private static double cross(Point a,Point b,Point c){return ((double)b.x()-a.x())*((double)c.y()-a.y())-((double)b.y()-a.y())*((double)c.x()-a.x());}
    private static boolean on(Point a,Point b,Point c){return c.x()>=Math.min(a.x(),b.x())&&c.x()<=Math.max(a.x(),b.x())&&c.y()>=Math.min(a.y(),b.y())&&c.y()<=Math.max(a.y(),b.y());}
    private static boolean intersects(Point a,Point b,Point c,Point d){
        if(Math.max(a.x(),b.x())<Math.min(c.x(),d.x())||Math.max(c.x(),d.x())<Math.min(a.x(),b.x())||Math.max(a.y(),b.y())<Math.min(c.y(),d.y())||Math.max(c.y(),d.y())<Math.min(a.y(),b.y()))return false;
        double u=cross(a,b,c),v=cross(a,b,d),s=cross(c,d,a),t=cross(c,d,b);
        return (u==0&&on(a,b,c))||(v==0&&on(a,b,d))||(s==0&&on(c,d,a))||(t==0&&on(c,d,b))||((u>0)!=(v>0)&&(s>0)!=(t>0));
    }
    private static boolean adjacent(int i,int j,int n){return i==j||(i+1)%n==j||(j+1)%n==i;}
    private static boolean pointOK(Point p){return p!=null&&Float.isFinite(p.x())&&Float.isFinite(p.y())&&p.x()>=0&&p.x()<=1&&p.y()>=0&&p.y()<=1;}
    private static boolean basic(List<Point> p){
        int n=p.size();if(n<3||n>MAX_VERTICES)return false;double area=0;
        for(int i=0;i<n;i++)if(!pointOK(p.get(i)))return false;
        for(int i=0;i<n;i++){
            Point a=p.get(i),b=p.get((i+1)%n),c=p.get((i+2)%n);
            if(a.equals(b))return false;
            // Reject a collinear fold back over the previous edge, but allow straight-edge subdivision.
            if(cross(a,b,c)==0&&((double)a.x()-b.x())*(c.x()-b.x())+((double)a.y()-b.y())*(c.y()-b.y())>0)return false;
            area+=(double)a.x()*b.y()-(double)b.x()*a.y();
        }
        return Math.abs(area)>1e-6;
    }
    static boolean valid(List<Point> p){
        if(!basic(p))return false;int n=p.size();
        for(int i=0;i<n;i++)for(int j=i+1;j<n;j++)if(!adjacent(i,j,n)&&intersects(p.get(i),p.get((i+1)%n),p.get(j),p.get((j+1)%n)))return false;
        return true;
    }
    /** When a previously valid polygon changes a single vertex, only its two edges can intersect. */
    static boolean validMove(List<Point> p,int vertex){
        if(!basic(p))return false;int n=p.size();int prev=(vertex+n-1)%n;
        for(int i=0;i<n;i++){
            if(!adjacent(prev,i,n)&&intersects(p.get(prev),p.get(vertex),p.get(i),p.get((i+1)%n)))return false;
            if(!adjacent(vertex,i,n)&&intersects(p.get(vertex),p.get((vertex+1)%n),p.get(i),p.get((i+1)%n)))return false;
        }return true;
    }
}

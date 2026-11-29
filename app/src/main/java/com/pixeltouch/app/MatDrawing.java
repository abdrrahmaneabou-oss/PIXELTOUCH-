package com.pixeltouch.app;
import android.graphics.*;
import java.util.List;

final class MatDrawing {
    static void path(Path path,List<MatShape.Point> points,float w,float h){
        path.rewind();if(points.size()<3)return;
        var first=points.get(0);path.moveTo(first.x()*w,first.y()*h);
        for(int i=1;i<points.size();i++){var p=points.get(i);path.lineTo(p.x()*w,p.y()*h);}path.close();
    }
    static void draw(Canvas c,Paint p,Path path,List<MatShape.Point> mat,float w,float h,float density,boolean handles,int selected){
        path(path,mat,w,h);p.setPathEffect(null);p.setStyle(Paint.Style.FILL);p.setColor(0x1854dcff);c.drawPath(path,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,density));p.setColor(Ui.CYAN);c.drawPath(path,p);
        if(handles){p.setStyle(Paint.Style.FILL);for(int i=0;i<mat.size();i++){var v=mat.get(i);p.setColor(i==selected?Ui.TEXT:Ui.CYAN);c.drawCircle(v.x()*w,v.y()*h,density*(i==selected?5:3),p);}}
    }
}

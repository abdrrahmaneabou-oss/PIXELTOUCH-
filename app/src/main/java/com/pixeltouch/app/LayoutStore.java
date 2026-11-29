package com.pixeltouch.app;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

final class LayoutStore {
    static final int MAX_CIRCLES=256;
    record Circle(long id,float x,float y,float inner,float outer){}
    record Snapshot(long revision,List<Circle> circles){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("layout",0);}
    static boolean guidesVisible(Context c){return prefs(c).getBoolean("guides_visible",true);}
    static void setGuidesVisible(Context c,boolean visible){prefs(c).edit().putBoolean("guides_visible",visible).apply();}
    static synchronized Snapshot loadSnapshot(Context c){
        ArrayList<Circle> out=new ArrayList<>();HashSet<Long> ids=new HashSet<>();
        SharedPreferences p=prefs(c);
        try{
            JSONArray a=new JSONArray(p.getString("circles","[]"));
            for(int i=0;i<a.length()&&out.size()<MAX_CIRCLES;i++){
                try{
                    JSONObject j=a.getJSONObject(i);
                    Circle t=new Circle(j.getLong("id"),(float)j.getDouble("x"),(float)j.getDouble("y"),(float)j.getDouble("inner"),(float)j.getDouble("outer"));
                    if(valid(t)&&ids.add(t.id()))out.add(t);
                }catch(JSONException ignored){}
            }
        }catch(JSONException|ClassCastException ignored){}
        long revision;try{revision=p.getLong("revision",0);}catch(ClassCastException ignored){revision=0;}
        return new Snapshot(revision,List.copyOf(out));
    }
    private static boolean valid(Circle t){return t.id()!=-1&&Float.isFinite(t.x())&&Float.isFinite(t.y())&&Float.isFinite(t.inner())&&Float.isFinite(t.outer())&&t.x()>=0&&t.x()<=1&&t.y()>=0&&t.y()<=1&&t.inner()>0&&t.inner()<=.5f&&t.outer()>0&&t.outer()<=.5f;}
    // Compare-and-save prevents a stale editor from overwriting another editor.
    static synchronized long save(Context c,List<Circle> circles,long expected){
        SharedPreferences p=prefs(c);long current=loadSnapshot(c).revision();
        if(current!=expected||circles.size()>MAX_CIRCLES)return -1;
        JSONArray a=new JSONArray();HashSet<Long> ids=new HashSet<>();
        try{
            for(Circle t:circles){
                if(!valid(t)||!ids.add(t.id()))return -1;
                a.put(new JSONObject().put("id",t.id()).put("x",t.x()).put("y",t.y()).put("inner",t.inner()).put("outer",t.outer()));
            }
        }catch(JSONException e){return -1;}
        long next=current+1;
        p.edit().putString("circles",a.toString()).putLong("revision",next).apply();
        return next;
    }
    static List<TouchEngine.Target> pixels(List<Circle> circles,int w,int h){
        float scale=Math.min(w,h);ArrayList<TouchEngine.Target> out=new ArrayList<>(circles.size());
        if(scale<=0)return out;
        for(Circle t:circles)if(valid(t))out.add(new TouchEngine.Target(t.id(),t.x()*w,t.y()*h,t.inner()*scale,t.outer()*scale));
        return out;
    }
}

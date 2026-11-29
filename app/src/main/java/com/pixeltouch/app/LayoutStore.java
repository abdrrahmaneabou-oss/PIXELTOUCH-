package com.pixeltouch.app;
import android.content.Context;
import org.json.*;
import java.util.*;

final class LayoutStore {
    record Circle(long id, float x, float y, float inner, float outer) {}
    static List<Circle> load(Context c) {
        ArrayList<Circle> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(c.getSharedPreferences("layout",0).getString("circles","[]"));
            for(int i=0;i<a.length();i++){
                JSONObject j=a.getJSONObject(i);
                out.add(new Circle(j.getLong("id"),(float)j.getDouble("x"),(float)j.getDouble("y"),
                    (float)j.getDouble("inner"),(float)j.getDouble("outer")));
            }
        } catch(JSONException ignored) {}
        return out;
    }
    static void save(Context c,List<Circle> circles) {
        JSONArray a=new JSONArray();
        try {
            for(Circle t:circles) a.put(new JSONObject().put("id",t.id()).put("x",t.x()).put("y",t.y()).put("inner",t.inner()).put("outer",t.outer()));
        } catch(JSONException e){throw new IllegalStateException(e);}
        c.getSharedPreferences("layout",0).edit().putString("circles",a.toString()).apply();
    }
    static List<TouchEngine.Target> pixels(List<Circle> c,int w,int h){
        float scale=Math.min(w,h);
        ArrayList<TouchEngine.Target> out=new ArrayList<>();
        if(scale<=0)return out;
        for(Circle t:c)out.add(new TouchEngine.Target(t.id(),t.x()*w,t.y()*h,t.inner()*scale,t.outer()*scale));
        return out;
    }
}

package com.pixeltouch.app;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/** Geometry in display pixels; a layout is published atomically, never partially edited. */
public final class TouchEngine {
    public record Target(long id, float x, float y, float inner, float outer) {
        public Target {
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(inner) ||
                !Float.isFinite(outer) || inner <= 0 || outer <= 0) throw new IllegalArgumentException("Invalid circle");
        }
    }
    public record Route(long targetId, float x, float y, boolean corrected) {}
    private record Layout(List<Target> targets,List<MatShape.Point> mat){}
    private final AtomicReference<Layout> layout = new AtomicReference<>(new Layout(List.of(),null));
    // Fixed Android pointer-ID domain. All active-state operations use the same monitor.
    private final Route[] active = new Route[32];
    private int count;
    private static boolean validId(int p){return p>=0&&p<32;}
    public void publish(List<Target> targets) { layout.set(new Layout(List.copyOf(targets),null)); }
    void publishMat(List<Target> targets,List<MatShape.Point> mat){layout.set(new Layout(List.copyOf(targets),List.copyOf(mat)));}
    static Route chooseMat(List<Target> targets,List<MatShape.Point> mat,float x,float y){
        if(!MatShape.contains(mat,x,y))return new Route(-1,x,y,false);
        Target best=null;double distance=Double.POSITIVE_INFINITY;
        for(Target t:targets){double dx=(double)x-t.x(),dy=(double)y-t.y(),d=dx*dx+dy*dy;
            // A direct hit on any green target remains a native touch, including overlaps.
            if(d<=(double)t.inner()*t.inner())return new Route(t.id(),x,y,false);
            if(best==null||d<distance||(d==distance&&t.id()<best.id())){best=t;distance=d;}
        }
        return best==null?new Route(-1,x,y,false):new Route(best.id(),best.x(),best.y(),true);
    }
    public static Route choose(List<Target> targets, float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y)) return new Route(-1, x, y, false);
        Target best = null;
        double distance = Double.POSITIVE_INFINITY;
        // Inner circles are direct-hit regions, but do not rank candidates by penetration.
        for (Target t : targets) {
            double dx = (double)x - t.x(), dy = (double)y - t.y(), d = dx*dx + dy*dy;
            if (d > (double)t.outer()*t.outer()) continue;
            if (best == null || d < distance || (d == distance && t.id() < best.id())) {
                best = t; distance = d;
            }
        }
        if (best == null) return new Route(-1, x, y, false);
        if (distance <= (double)best.inner()*best.inner()) return new Route(best.id(), x, y, false);
        return new Route(best.id(), best.x(), best.y(), true);
    }
    public synchronized Route down(int pointer, float x, float y) {
        if (!validId(pointer) || !Float.isFinite(x) || !Float.isFinite(y)) return null;
        Route old = active[pointer];
        if (old != null) return old;
        Layout snapshot=layout.get();
        Route route=snapshot.mat()==null?choose(snapshot.targets(),x,y):chooseMat(snapshot.targets(),snapshot.mat(),x,y);
        active[pointer]=route;count++;
        return route;
    }
    public synchronized Route move(int pointer, float x, float y) {
        if(!validId(pointer))return null;
        Route route = active[pointer];
        if (route == null) return null;
        if (route.corrected() || !Float.isFinite(x) || !Float.isFinite(y) || (route.x()==x && route.y()==y)) return route;
        Route updated = new Route(route.targetId(), x, y, false);
        active[pointer]=updated;
        return updated;
    }
    public synchronized Route up(int pointer, float x, float y) {
        Route route = move(pointer, x, y);
        if(route!=null){active[pointer]=null;count--;}
        return route;
    }
    public synchronized int activeCount() { return count; }
    public synchronized void clear(){Arrays.fill(active,null);count=0;}
    /** Drop missing IDs, never synthesize DOWN for an unknown pointer. */
    public synchronized void reconcile(int presentMask){for(int p=0;p<32;p++){if(active[p]!=null&&(presentMask&(1<<p))==0){active[p]=null;count--;}}}
    public synchronized Map<Integer, Route> cancelAll() {
        Map<Integer, Route> cancelled = new HashMap<>();
        for(int p=0;p<32;p++){if(active[p]!=null){cancelled.put(p,active[p]);active[p]=null;}}
        count=0;return Collections.unmodifiableMap(cancelled);
    }
}

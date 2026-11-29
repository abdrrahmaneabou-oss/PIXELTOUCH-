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
    private final AtomicReference<List<Target>> layout = new AtomicReference<>(List.of());
    // Pointer state is owned by a single event thread, not the editor.
    private final Map<Integer, Route> active = new HashMap<>();
    public void publish(List<Target> targets) { layout.set(List.copyOf(targets)); }
    public static Route choose(List<Target> targets, float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y)) return new Route(-1, x, y, false);
        Target best = null;
        double distance = Double.POSITIVE_INFINITY;
        // Inner circles are direct-hit regions, but do not rank candidates by penetration.
        for (Target t : targets) {
            double dx = x - t.x(), dy = y - t.y(), d = dx*dx + dy*dy;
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
        if (pointer < 0 || pointer > 31 || !Float.isFinite(x) || !Float.isFinite(y)) return null;
        Route old = active.get(pointer);
        if (old != null) return old;
        Route route = choose(layout.get(), x, y);
        active.put(pointer, route);
        return route;
    }
    public synchronized Route move(int pointer, float x, float y) {
        Route route = active.get(pointer);
        if (route == null) return null;
        if (route.corrected() || !Float.isFinite(x) || !Float.isFinite(y) || (route.x()==x && route.y()==y)) return route;
        Route updated = new Route(route.targetId(), x, y, false);
        active.put(pointer, updated);
        return updated;
    }
    public synchronized Route up(int pointer, float x, float y) {
        Route route = move(pointer, x, y);
        active.remove(pointer);
        return route;
    }
    public synchronized int activeCount() { return active.size(); }
    public synchronized Map<Integer, Route> cancelAll() {
        Map<Integer, Route> cancelled = Map.copyOf(active);
        active.clear();
        return cancelled;
    }
}

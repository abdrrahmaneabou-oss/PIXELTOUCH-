package com.pixeltouch.app;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class EditorView extends android.widget.FrameLayout {
    private final ArrayList<LayoutStore.Circle> circles;
    private final CanvasView canvas;
    private final TouchEngine engine=new TouchEngine();
    private final TextView status;
    private final SeekBar inner,outer;
    private final TextView innerValue,outerValue;
    private final LinearLayout panel;
    private long samples,totalNs,maxNs;
    private boolean dirty;
    private long revision,lastStatsMs,discardDeadline;
    private long gestureTime=-1;
    private boolean publishPending;
    private final Runnable publishTask=()->{publishPending=false;publish();};
    private int selected=-1;
    private boolean editing=true, visible=true, syncing=false;
    private final boolean overlay;
    EditorView(Context c,boolean overlay,Runnable close){
        super(c);this.overlay=overlay;var snapshot=LayoutStore.loadSnapshot(c);revision=snapshot.revision();circles=new ArrayList<>(snapshot.circles());
        status=new TextView(c);status.setTextColor(Color.WHITE);
        canvas=new CanvasView(c);addView(canvas,new LayoutParams(-1,-1));
        panel=new LinearLayout(c);panel.setOrientation(LinearLayout.VERTICAL);panel.setBackgroundColor(0xdd20252d);
        LinearLayout row=new LinearLayout(c);
        addButton(row,"+",()->{if(!editing||!canAdd())return; cancelDrag();circles.add(new LayoutStore.Circle(System.nanoTime(),.5f,.5f,.04f,.12f));selected=circles.size()-1;dirty=true;discardDeadline=0;refresh();});
        addButton(row,"Delete",()->{if(editing&&validSelection()){cancelDrag();circles.remove(selected);selected=-1;dirty=true;refresh();}});
        addButton(row,"Save",()->{if(save())status.setText("Saved");});
        addButton(row,"Show / hide",()->{visible=!visible;canvas.invalidate();});
        addButton(row,overlay?"Minimize":"Edit / test",()->{if(overlay){if(save())close.run();return;}editing=!editing;resetTouches();refresh();});
        panel.addView(row);
        LinearLayout tools=new LinearLayout(c);
        addButton(tools,"Copy",()->{if(editing&&validSelection()&&canAdd()){cancelDrag();var t=circles.get(selected);circles.add(new LayoutStore.Circle(System.nanoTime(),Math.min(.98f,t.x()+.035f),Math.min(.98f,t.y()+.035f),t.inner(),t.outer()));selected=circles.size()-1;dirty=true;refresh();}});
        addButton(tools,"◀",()->nudge(-1,0));addButton(tools,"▶",()->nudge(1,0));
        addButton(tools,"▲",()->nudge(0,-1));addButton(tools,"▼",()->nudge(0,1));
        addButton(tools,"Reload",()->{if(!dirty){reloadLatest();return;}long now=android.os.SystemClock.uptimeMillis();if(now>discardDeadline){discardDeadline=now+3000;status.setText("Tap Reload again within 3 seconds to discard unsaved edits");return;}dirty=false;discardDeadline=0;replaceFromStore();});
        addButton(tools,"Panel",()->{LayoutParams lp=(LayoutParams)panel.getLayoutParams();lp.gravity=lp.gravity==Gravity.BOTTOM?Gravity.TOP:Gravity.BOTTOM;panel.setLayoutParams(lp);});
        panel.addView(tools);
        panel.addView(status);
        innerValue=new TextView(c);outerValue=new TextView(c);innerValue.setTextColor(Color.WHITE);outerValue.setTextColor(Color.WHITE);
        inner=bar(c,panel,"Button radius",true);outer=bar(c,panel,"Correction radius",false);
        LayoutParams p=new LayoutParams(-1,-2,Gravity.BOTTOM);addView(panel,p);
        refresh();
    }
    private void addButton(LinearLayout row,String text,Runnable action){
        Button b=new Button(getContext());b.setText(text);b.setAllCaps(false);b.setOnClickListener(v->action.run());row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
    }
    private SeekBar bar(Context c,LinearLayout panel,String name,boolean isInner){
        LinearLayout r=new LinearLayout(c);TextView label=new TextView(c);label.setText(name);label.setTextColor(Color.WHITE);r.addView(label,new LinearLayout.LayoutParams(dp(140),-2));
        SeekBar s=new SeekBar(c);s.setMax(499);r.addView(s,new LinearLayout.LayoutParams(0,-2,1));r.addView(isInner?innerValue:outerValue,new LinearLayout.LayoutParams(dp(65),-2));panel.addView(r);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            private Long trackingId;
            public void onStartTrackingTouch(SeekBar b){trackingId=validSelection()?circles.get(selected).id():null;}
            public void onStopTrackingTouch(SeekBar b){trackingId=null;}
            public void onProgressChanged(SeekBar b,int progress,boolean fromUser){
                if(syncing||!fromUser||!validSelection()||!editing)return;
                LayoutStore.Circle t=circles.get(selected);if(trackingId!=null&&trackingId!=t.id())return;float value=(progress+1)/1000f;discardDeadline=0;
                circles.set(selected,new LayoutStore.Circle(t.id(),t.x(),t.y(),isInner?value:t.inner(),isInner?t.outer():value));dirty=true;schedulePublish();updateValues();canvas.postInvalidateOnAnimation();
            }
        });return s;
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void updateValues(){if(!validSelection()){innerValue.setText("—");outerValue.setText("—");return;} var t=circles.get(selected);int s=Math.min(canvas.getWidth(),canvas.getHeight());innerValue.setText(Math.round(t.inner()*s)+" px");outerValue.setText(Math.round(t.outer()*s)+" px");}
    private boolean validSelection(){return selected>=0&&selected<circles.size();}
    private boolean canAdd(){if(circles.size()<LayoutStore.MAX_CIRCLES)return true;status.setText("Maximum 256 circles");return false;}
    private void cancelDrag(){canvas.drag=-1;canvas.dragPointer=-1;}
    private boolean save(){if(!dirty)return true;long next=LayoutStore.save(getContext(),circles,revision);if(next<0){status.setText("Layout changed elsewhere — Reload before saving");return false;}revision=next;dirty=false;return true;}
    void reloadLatest(){if(!dirty)replaceFromStore();}
    private void replaceFromStore(){var s=LayoutStore.loadSnapshot(getContext());resetTouches();circles.clear();circles.addAll(s.circles());revision=s.revision();selected=-1;refresh();}
    boolean prepareForOverlay(){return save();}
    private void schedulePublish(){if(!publishPending){publishPending=true;postOnAnimation(publishTask);}}
    void resetTouches(){engine.clear();canvas.marks.clear();gestureTime=-1;cancelDrag();canvas.invalidate();}
    private void nudge(int dx,int dy){if(!editing||!validSelection()||canvas.getWidth()==0||canvas.getHeight()==0)return;var t=circles.get(selected);circles.set(selected,new LayoutStore.Circle(t.id(),Math.max(0,Math.min(1,t.x()+dx/(float)canvas.getWidth())),Math.max(0,Math.min(1,t.y()+dy/(float)canvas.getHeight())),t.inner(),t.outer()));dirty=true;publish();canvas.invalidate();}
    protected void onDetachedFromWindow(){removeCallbacks(publishTask);publishPending=false;resetTouches();if(dirty)save();super.onDetachedFromWindow();}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(!overlay&&!focused)resetTouches();}
    private void publish(){engine.publish(LayoutStore.pixels(circles,canvas.getWidth(),canvas.getHeight()));}
    private void refresh(){
        syncing=true;boolean yes=editing&&validSelection();inner.setEnabled(yes);outer.setEnabled(yes);
        if(yes){LayoutStore.Circle t=circles.get(selected);inner.setProgress(Math.round(t.inner()*1000)-1);outer.setProgress(Math.round(t.outer()*1000)-1);}
        syncing=false;publish();updateValues();canvas.invalidate();status.setText(editing?"EDIT — drag a center; both radii independent":"LOCAL TEST — no system-wide interception");
    }
    private class CanvasView extends View {
        final Paint p=new Paint(3);final DashPathEffect dash=new DashPathEffect(new float[]{10,8},0);final Map<Integer,TouchEngine.Route> marks=new HashMap<>();int drag=-1,dragPointer=-1;float offsetX,offsetY;
        CanvasView(Context c){super(c);setBackgroundColor(overlay?Color.TRANSPARENT:0xff10151b);}
        protected void onSizeChanged(int w,int h,int ow,int oh){resetTouches();publish();if(innerValue!=null&&outerValue!=null)updateValues();}
        protected void onDraw(Canvas c){
            super.onDraw(c);
            if(visible){
                for(int i=0;i<circles.size();i++){
                    LayoutStore.Circle t=circles.get(i);float x=t.x()*getWidth(),y=t.y()*getHeight(),s=Math.min(getWidth(),getHeight());
                    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(i==selected?4:2);p.setColor(0xff5aa6ff);p.setPathEffect(dash);c.drawCircle(x,y,t.outer()*s,p);
                    p.setPathEffect(null);p.setColor(0xff43e090);c.drawCircle(x,y,t.inner()*s,p);
                    p.setStyle(Paint.Style.FILL);c.drawCircle(x,y,4,p);p.setTextSize(dp(15));c.drawText(""+(i+1),x+8,y-8,p);
                }
            }
            if(!editing)for(TouchEngine.Route r:marks.values()){p.setColor(r.corrected()?0xff43e090:0xfff0ae45);p.setStyle(Paint.Style.FILL);c.drawCircle(r.x(),r.y(),dp(10),p);}
        }
        public boolean onTouchEvent(android.view.MotionEvent e){
            int a=e.getActionMasked(),i=e.getActionIndex();
            if(a==MotionEvent.ACTION_CANCEL){resetTouches();return true;}
            if(e.getPointerCount()==0||i>=e.getPointerCount()){resetTouches();return true;}
            if(a==MotionEvent.ACTION_DOWN){resetTouches();gestureTime=e.getDownTime();}
            else if(gestureTime<0||gestureTime!=e.getDownTime())return true;
            if(editing){
                if(a==MotionEvent.ACTION_DOWN){
                    float best=Float.MAX_VALUE;drag=-1;
                    for(int k=0;k<circles.size();k++){LayoutStore.Circle t=circles.get(k);float dx=e.getX()-t.x()*getWidth(),dy=e.getY()-t.y()*getHeight(),d=dx*dx+dy*dy;
                        float hit=Math.max(dp(28),t.inner()*Math.min(getWidth(),getHeight()));if(d<=hit*hit&&d<best){best=d;drag=k;}}
                    if(drag>=0){selected=drag;dragPointer=e.getPointerId(0);var t=circles.get(drag);offsetX=t.x()*getWidth()-e.getX();offsetY=t.y()*getHeight()-e.getY();refresh();}return true;
                }
                if(a==MotionEvent.ACTION_MOVE&&drag>=0&&drag<circles.size()&&getWidth()>0&&getHeight()>0){int k=e.findPointerIndex(dragPointer);if(k>=0&&Float.isFinite(e.getX(k))&&Float.isFinite(e.getY(k))){LayoutStore.Circle t=circles.get(drag);circles.set(drag,new LayoutStore.Circle(t.id(),clamp((e.getX(k)+offsetX)/getWidth()),clamp((e.getY(k)+offsetY)/getHeight()),t.inner(),t.outer()));dirty=true;schedulePublish();postInvalidateOnAnimation();}}
                if(a==MotionEvent.ACTION_UP){resetTouches();}else if(a==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(i)==dragPointer){cancelDrag();}
            } else {
                if(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_POINTER_DOWN){long start=System.nanoTime();int id=e.getPointerId(i);TouchEngine.Route r=engine.down(id,e.getX(i),e.getY(i));if(r==null)return true;marks.put(id,r);long elapsed=System.nanoTime()-start;samples++;totalNs+=elapsed;maxNs=Math.max(maxNs,elapsed);long now=android.os.SystemClock.uptimeMillis();if(now-lastStatsMs>=150){lastStatsMs=now;status.setText("LOCAL "+(r.corrected()?"corrected":"original")+" | avg "+(totalNs/samples/1000)+" µs | max "+(maxNs/1000)+" µs | n="+samples);}}
                else if(a==MotionEvent.ACTION_MOVE){int present=0;for(int k=0;k<e.getPointerCount();k++){int p=e.getPointerId(k);if(p>=0&&p<32)present|=1<<p;}engine.reconcile(present);final int mask=present;marks.keySet().removeIf(p->p<0||p>=32||(mask&(1<<p))==0);for(int k=0;k<e.getPointerCount();k++){int id=e.getPointerId(k);TouchEngine.Route r=engine.move(id,e.getX(k),e.getY(k));if(r!=null)marks.put(id,r);}}
                else if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_POINTER_UP){int id=e.getPointerId(i);engine.up(id,e.getX(i),e.getY(i));marks.remove(id);if(a==MotionEvent.ACTION_UP)resetTouches();}
                
                postInvalidateOnAnimation();
            }return true;
        }
        private float clamp(float x){return Math.max(0,Math.min(1,x));}
    }
}

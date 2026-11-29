package com.pixeltouch.app;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class EditorView extends android.widget.FrameLayout {
    private final ArrayList<LayoutStore.Circle> circles;
    private final ArrayList<MatShape.Point> mat;
    private boolean preferMat;
    private final CanvasView canvas;
    private final TouchEngine engine=new TouchEngine();
    private final TextView status;
    private final SeekBar inner;
    private final TextView innerValue;
    private final LinearLayout panel;
    private int anchorX,anchorY;
    private boolean anchorReady;
    private long samples,totalNs,maxNs;
    private boolean dirty,runOnClose,paused;
    private final Button runToggle;
    private long revision,lastStatsMs,discardDeadline;
    private long gestureTime=-1;
    private boolean publishPending;
    private final Runnable publishTask=()->{publishPending=false;publish();};
    private int selected=-1;
    private boolean editing=true, visible=true, syncing=false;
    private final boolean overlay;
    EditorView(Context c,boolean overlay,Runnable close){
        super(c);this.overlay=overlay;visible=LayoutStore.guidesVisible(c);var snapshot=LayoutStore.loadSnapshot(c);revision=snapshot.revision();circles=new ArrayList<>(snapshot.circles());mat=new ArrayList<>(snapshot.mat());
        status=Ui.label(c,"",Ui.MUTED,10,false);status.setSingleLine(true);status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        canvas=new CanvasView(c);addView(canvas,new LayoutParams(-1,-1));
        panel=new LinearLayout(c);panel.setOrientation(LinearLayout.VERTICAL);panel.setBackground(Ui.card(c,0xf2141e2c,Ui.BORDER,15));panel.setPadding(dp(5),dp(3),dp(5),dp(4));
        LinearLayout header=new LinearLayout(c);header.setGravity(Gravity.CENTER_VERTICAL);
        Button minimize=new Button(c);minimize.setText("−");Ui.button(minimize,Ui.RED,false);minimize.setTextSize(21);
        minimize.setContentDescription("Minimize floating editor");minimize.setOnClickListener(q->{if(save()){runOnClose=true;close.run();}});
        header.addView(minimize,new LinearLayout.LayoutParams(dp(32),dp(32)));
        TextView heading=Ui.label(c,"  PIXELTOUCH   ⋮⋮",Ui.TEXT,11,true);heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setContentDescription("Drag to move editor");
        header.addView(heading,new LinearLayout.LayoutParams(0,dp(32),1));
        runToggle=new Button(c);runToggle.setText("Stop");Ui.button(runToggle,Ui.RED,false);header.addView(runToggle,new LinearLayout.LayoutParams(dp(62),dp(32)));
        runToggle.setOnClickListener(q->{if(save()){paused=!paused;runOnClose=true;close.run();}});panel.addView(header);
        attachPanelDrag(heading);
        LinearLayout row=new LinearLayout(c);
        addButton(row,"+ Add",()->{if(!editing||!canAdd())return; cancelDrag();circles.add(new LayoutStore.Circle(System.nanoTime(),.5f,.5f,.04f,.12f));selected=circles.size()-1;dirty=true;discardDeadline=0;refresh();});
        addButton(row,"Delete",()->{if(editing&&validSelection()){cancelDrag();circles.remove(selected);selected=-1;dirty=true;refresh();}});
        addButton(row,"Save",()->{if(save()){publish();resetTouches();runOnClose=true;close.run();}});
        addButton(row,visible?"Visible":"Hidden",()->{});Button visibility=(Button)row.getChildAt(row.getChildCount()-1);
        visibility.setOnClickListener(q->{visible=!visible;LayoutStore.setGuidesVisible(c,visible);visibility.setText(visible?"Visible":"Hidden");canvas.stopRadiusAnimation();canvas.invalidate();status.setText(visible?"Runtime guides visible":"Runtime guides transparent — correction stays enabled");});
        addToolbar(panel,row);
        LinearLayout tools=new LinearLayout(c);
        addButton(tools,"Mat first",()->{});Button priority=(Button)tools.getChildAt(tools.getChildCount()-1);
        priority.setOnClickListener(q->{preferMat=!preferMat;cancelDrag();priority.setText(preferMat?"Mat first":"Button first");status.setText(preferMat?"Drag mat edges or vertices":"Drag buttons or mat edges");});priority.setText("Button first");
        addButton(tools,"Edit/test",()->{if(paused)return;editing=!editing;resetTouches();refresh();});
        addButton(tools,"Copy",()->{if(editing&&validSelection()&&canAdd()){cancelDrag();var t=circles.get(selected);circles.add(new LayoutStore.Circle(System.nanoTime(),Math.min(.98f,t.x()+.035f),Math.min(.98f,t.y()+.035f),t.inner(),t.outer()));selected=circles.size()-1;dirty=true;refresh();}});
        addButton(tools,"◀",()->nudge(-1,0));addButton(tools,"▶",()->nudge(1,0));
        addButton(tools,"▲",()->nudge(0,-1));addButton(tools,"▼",()->nudge(0,1));
        addButton(tools,"Reload",()->{if(!dirty){reloadLatest();return;}long now=android.os.SystemClock.uptimeMillis();if(now>discardDeadline){discardDeadline=now+3000;status.setText("Tap Reload again within 3 seconds to discard unsaved edits");return;}dirty=false;discardDeadline=0;replaceFromStore();});
        addToolbar(panel,tools);
        panel.addView(status);
        innerValue=Ui.label(c,"—",Ui.MINT,11,true);
        inner=bar(c,panel,"Button radius",true);
        LayoutParams p=new LayoutParams(dp(288),-2,Gravity.TOP|Gravity.LEFT);addView(panel,p);
        panel.addOnLayoutChangeListener((q,l,t,r,b,ol,ot,or,ob)->clampPanel());
        refresh();
    }
    void setPanelAnchor(int screenX,int screenY){anchorX=screenX;anchorY=screenY;anchorReady=true;clampPanel();}
    int panelScreenX(){int[] p=new int[2];panel.getLocationOnScreen(p);return p[0];}
    int panelScreenY(){int[] p=new int[2];panel.getLocationOnScreen(p);return p[1];}
    private void clampPanel(){
        if(panel==null||getWidth()<=0||getHeight()<=0)return;
        int width=Math.min(dp(288),getWidth());
        if(panel.getLayoutParams().width!=width){panel.getLayoutParams().width=width;panel.requestLayout();}
        if(panel.getWidth()==0||panel.getHeight()==0)return;
        int[] origin=new int[2];getLocationOnScreen(origin);
        int x=anchorReady?anchorX-origin[0]:dp(8),y=anchorReady?anchorY-origin[1]:dp(8);
        x=Math.max(0,Math.min(Math.max(0,getWidth()-width),x));
        y=Math.max(0,Math.min(Math.max(0,getHeight()-panel.getHeight()),y));
        panel.setTranslationX(x);panel.setTranslationY(y);anchorX=x+origin[0];anchorY=y+origin[1];anchorReady=true;
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);clampPanel();}
    private void attachPanelDrag(View handle){
        handle.setOnTouchListener(new View.OnTouchListener(){
            private float downX,downY;private int startX,startY,pointer=-1;
            public boolean onTouch(View q,MotionEvent event){
                switch(event.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        panel.animate().cancel();panel.setAlpha(1);panel.setScaleX(1);panel.setScaleY(1);
                        pointer=event.getPointerId(0);downX=event.getRawX();downY=event.getRawY();startX=panelScreenX();startY=panelScreenY();return true;
                    case MotionEvent.ACTION_MOVE:
                        if(pointer==event.getPointerId(0)&&event.getPointerCount()==1)setPanelAnchor(startX+Math.round(event.getRawX()-downX),startY+Math.round(event.getRawY()-downY));return true;
                    case MotionEvent.ACTION_POINTER_DOWN:case MotionEvent.ACTION_POINTER_UP:case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_UP:pointer=-1;return true;
                    default:return true;
                }
            }
        });
    }
    private void addToolbar(LinearLayout parent,LinearLayout row){HorizontalScrollView scroll=new HorizontalScrollView(getContext());scroll.setFillViewport(true);scroll.setHorizontalScrollBarEnabled(true);scroll.addView(row,new HorizontalScrollView.LayoutParams(-2,-2));parent.addView(scroll,new LinearLayout.LayoutParams(-1,-2));}
    private void addButton(LinearLayout row,String text,Runnable action){
        Button b=new Button(getContext());b.setText(text);Ui.button(b,text.equals("Delete")?Ui.RED:text.equals("Save")?Ui.MINT:Ui.TEXT,text.equals("Save"));b.setOnClickListener(v->action.run());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(text.length()>7?76:50),dp(30),1);lp.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(b,lp);
    }
    private SeekBar bar(Context c,LinearLayout panel,String name,boolean isInner){
        LinearLayout r=new LinearLayout(c);r.setGravity(Gravity.CENTER_VERTICAL);TextView label=Ui.label(c,name,isInner?Ui.MINT:Ui.CYAN,11,true);r.addView(label,new LinearLayout.LayoutParams(dp(85),-2));
        SeekBar s=new SeekBar(c);s.setMax(499);android.content.res.ColorStateList tint=android.content.res.ColorStateList.valueOf(isInner?Ui.MINT:Ui.CYAN);s.setProgressTintList(tint);s.setThumbTintList(tint);s.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Ui.BORDER));r.addView(s,new LinearLayout.LayoutParams(0,dp(25),1));r.addView(innerValue,new LinearLayout.LayoutParams(dp(46),-2));panel.addView(r);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            private Long trackingId;
            public void onStartTrackingTouch(SeekBar b){trackingId=validSelection()?circles.get(selected).id():null;}
            public void onStopTrackingTouch(SeekBar b){trackingId=null;}
            public void onProgressChanged(SeekBar b,int progress,boolean fromUser){
                if(syncing||!fromUser||!validSelection()||!editing)return;
                LayoutStore.Circle t=circles.get(selected);if(trackingId!=null&&trackingId!=t.id())return;float value=(progress+1)/1000f;discardDeadline=0;
                circles.set(selected,new LayoutStore.Circle(t.id(),t.x(),t.y(),value,t.outer()));dirty=true;schedulePublish();updateValues();canvas.animateRadius(t, circles.get(selected));
            }
        });return s;
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void updateValues(){if(!validSelection()){innerValue.setText("—");return;} var t=circles.get(selected);int s=Math.min(canvas.getWidth(),canvas.getHeight());innerValue.setText(Math.round(t.inner()*s)+" px");}
    private boolean validSelection(){return selected>=0&&selected<circles.size();}
    private boolean canAdd(){if(circles.size()<LayoutStore.MAX_CIRCLES)return true;status.setText("Maximum 256 circles");return false;}
    private void cancelDrag(){canvas.drag=-1;canvas.dragPointer=-1;canvas.cancelMatDrag();}
    private boolean save(){if(!MatShape.valid(mat)){status.setText("Invalid mat shape");return false;}
        long next=LayoutStore.save(getContext(),circles,mat,revision);if(next<0){status.setText("Layout changed elsewhere — Reload before saving");return false;}revision=next;dirty=false;return true;}
    void reloadLatest(){if(!dirty)replaceFromStore();}
    private void replaceFromStore(){var s=LayoutStore.loadSnapshot(getContext());resetTouches();circles.clear();circles.addAll(s.circles());mat.clear();mat.addAll(s.mat());revision=s.revision();selected=-1;refresh();}
    boolean prepareForOverlay(){return save();}
    boolean savedForRun(){return runOnClose;}
    boolean pausedForRun(){return paused;}
    void prepareToEdit(boolean paused){this.paused=paused;runOnClose=false;editing=!paused;runToggle.setText(paused?"Start":"Stop");Ui.button(runToggle,paused?Ui.MINT:Ui.RED,false);resetTouches();refresh();if(paused)status.setText("Paused — tap Start to restore layout");}
    private void schedulePublish(){if(!publishPending){publishPending=true;postOnAnimation(publishTask);}}
    void resetTouches(){engine.clear();canvas.marks.clear();gestureTime=-1;cancelDrag();canvas.invalidate();}
    private void nudge(int dx,int dy){if(!editing||!validSelection()||canvas.getWidth()==0||canvas.getHeight()==0)return;var t=circles.get(selected);circles.set(selected,new LayoutStore.Circle(t.id(),Math.max(0,Math.min(1,t.x()+dx/(float)canvas.getWidth())),Math.max(0,Math.min(1,t.y()+dy/(float)canvas.getHeight())),t.inner(),t.outer()));dirty=true;publish();canvas.invalidate();}
    protected void onDetachedFromWindow(){panel.animate().cancel();canvas.stopRadiusAnimation();removeCallbacks(publishTask);publishPending=false;resetTouches();if(dirty)save();super.onDetachedFromWindow();}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(!overlay&&!focused)resetTouches();}
    private void publish(){engine.publishMat(LayoutStore.pixels(circles,canvas.getWidth(),canvas.getHeight()),MatShape.pixels(mat,canvas.getWidth(),canvas.getHeight()));}
    private void refresh(){
        syncing=true;boolean yes=editing&&validSelection();inner.setEnabled(yes);
        if(yes){LayoutStore.Circle t=circles.get(selected);inner.setProgress(Math.round(t.inner()*1000)-1);}
        syncing=false;canvas.stopRadiusAnimation();publish();updateValues();canvas.invalidate();status.setText(paused?"Paused — tap Start to restore layout":editing?"EDIT — drag mat edges / hold a corner to delete":"LOCAL TEST — no system-wide interception");
    }
    void animatePanelEntry(){Ui.enter(panel,.97f);}
    private class CanvasView extends View {
        final Paint p=new Paint(3);final DashPathEffect dash=new DashPathEffect(new float[]{dp(5),dp(4)},0);
        private long animId=Long.MIN_VALUE,animStart;private float fromInner,fromOuter,toInner,toOuter;
        private static final long RADIUS_MS=140;
        private float fraction(long now){float t=Math.max(0,Math.min(1,(now-animStart)/(float)RADIUS_MS));return 1-(1-t)*(1-t)*(1-t);}
        private float lerp(float a,float b,float t){return a+(b-a)*t;}
        void stopRadiusAnimation(){animId=Long.MIN_VALUE;}
        void animateRadius(LayoutStore.Circle old,LayoutStore.Circle next){
            if((!visible&&!editing)||!Ui.motion()){stopRadiusAnimation();invalidate();return;}
            long now=android.os.SystemClock.uptimeMillis();float t=fraction(now);
            float startI=animId==old.id()?lerp(fromInner,toInner,t):old.inner();
            float startO=animId==old.id()?lerp(fromOuter,toOuter,t):old.outer();
            animId=next.id();animStart=now;fromInner=startI;fromOuter=startO;toInner=next.inner();toOuter=next.outer();postInvalidateOnAnimation();
        }final Map<Integer,TouchEngine.Route> marks=new HashMap<>();int drag=-1,dragPointer=-1;float offsetX,offsetY;
        CanvasView(Context c){super(c);setBackgroundColor(overlay?Color.TRANSPARENT:Ui.BG);}
        protected void onSizeChanged(int w,int h,int ow,int oh){stopRadiusAnimation();resetTouches();publish();if(innerValue!=null)updateValues();}
        protected void onDraw(Canvas c){
            super.onDraw(c);
            if(!overlay){
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(0xff192536);
                int step=Math.max(1,dp(32));for(int x=step;x<getWidth();x+=step)c.drawLine(x,0,x,getHeight(),p);
                for(int y=step;y<getHeight();y+=step)c.drawLine(0,y,getWidth(),y,p);
            }
            long now=android.os.SystemClock.uptimeMillis();float progress=fraction(now);
            boolean animating=false;
            if(!paused&&(visible||editing)){
                MatDrawing.draw(c,p,matPath,mat,getWidth(),getHeight(),getResources().getDisplayMetrics().density,editing,matDrag);
                for(int i=0;i<circles.size();i++){
                    LayoutStore.Circle t=circles.get(i);float x=t.x()*getWidth(),y=t.y()*getHeight(),s=Math.min(getWidth(),getHeight());
                    boolean sel=i==selected;
                    float ir=t.inner()*s;
                    if(t.id()==animId&&progress<1){ir=lerp(fromInner,toInner,progress)*s;animating=true;}
                    
                    p.setPathEffect(null);p.setStyle(Paint.Style.FILL);p.setColor(sel?0x4454f1b3:0x2254f1b3);c.drawCircle(x,y,ir,p);
                    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(sel?2:1));p.setColor(sel?Ui.MINT:0xc054f1b3);c.drawCircle(x,y,ir,p);
                    if(sel){float arm=dp(7);p.setStrokeWidth(dp(1));p.setColor(Ui.TEXT);c.drawLine(x-arm,y,x+arm,y,p);c.drawLine(x,y-arm,x,y+arm,p);
                        p.setStyle(Paint.Style.FILL);p.setColor(Ui.MINT);c.drawCircle(x,y-ir,dp(3),p);
                    }
                    p.setStyle(Paint.Style.FILL);p.setColor(Ui.MINT);c.drawCircle(x,y,dp(2),p);
                    p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp(10));
                    float tagY=y+Math.max(ir,dp(12))+dp(12);p.setColor(Ui.BG);c.drawRoundRect(x-dp(13),tagY-dp(9),x+dp(13),tagY+dp(5),dp(5),dp(5),p);
                    p.setColor(Ui.TEXT);c.drawText(Integer.toString(i+1),x,tagY+dp(2),p);
                }
            }
            if(animating&&(visible||editing))postInvalidateOnAnimation();else stopRadiusAnimation();
            if(!paused&&!editing)for(TouchEngine.Route r:marks.values()){p.setColor(r.corrected()?Ui.MINT:0xfff0ae45);p.setStyle(Paint.Style.FILL);c.drawCircle(r.x(),r.y(),dp(7),p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));c.drawCircle(r.x(),r.y(),dp(12),p);}
        }
        private final Path matPath=new Path();
        private int matDrag=-1,matPointer=-1,edgeIndex=-1;
        private float matDownX,matDownY,matOffsetX,matOffsetY;
        private boolean matMoved;
        private final Runnable deleteCorner=()->{
            if(matDrag<0||matDrag>=mat.size()||matMoved||mat.size()<=3||matPointer<0)return;
            var removed=mat.remove(matDrag);
            if(!MatShape.valid(mat)){mat.add(matDrag,removed);status.setText("Cannot remove this corner");return;}
            matDrag=-1;edgeIndex=-1;matMoved=true;dirty=true;discardDeadline=0;schedulePublish();invalidate();
            status.setText("Corner removed • "+mat.size()+" vertices");
        };
        void cancelMatDrag(){removeCallbacks(deleteCorner);matDrag=-1;matPointer=-1;edgeIndex=-1;matMoved=false;}
        private boolean beginMat(MotionEvent e){
            if(getWidth()<=0||getHeight()<=0)return false;
            float x=e.getX(),y=e.getY();double best=(double)dp(16)*dp(16);int vertex=-1;
            for(int i=0;i<mat.size();i++){var p=mat.get(i);double dx=x-p.x()*getWidth(),dy=y-p.y()*getHeight(),d=dx*dx+dy*dy;if(d<=best){best=d;vertex=i;}}
            MatShape.Hit edge=vertex<0?MatShape.edge(mat,x,y,getWidth(),getHeight()):null;
            if(vertex<0&&(edge==null||edge.distance2()>(double)dp(15)*dp(15)))return false;
            matPointer=e.getPointerId(0);matDownX=x;matDownY=y;matMoved=false;selected=-1;refresh();
            if(vertex>=0){matDrag=vertex;var p=mat.get(vertex);matOffsetX=p.x()*getWidth()-x;matOffsetY=p.y()*getHeight()-y;postDelayed(deleteCorner,ViewConfiguration.getLongPressTimeout());}
            else if(mat.size()<MatShape.MAX_VERTICES){edgeIndex=edge.index();matOffsetX=edge.x()*getWidth()-x;matOffsetY=edge.y()*getHeight()-y;}
            else{status.setText("Maximum 256 corners");}
            invalidate();return true;
        }
        private void moveMat(MotionEvent e){
            int k=e.findPointerIndex(matPointer);if(k<0){cancelMatDrag();return;}
            float x=e.getX(k),y=e.getY(k);if(!Float.isFinite(x)||!Float.isFinite(y))return;
            if(!matMoved){float dx=x-matDownX,dy=y-matDownY;int slop=ViewConfiguration.get(getContext()).getScaledTouchSlop();if(dx*dx+dy*dy<slop*slop)return;matMoved=true;removeCallbacks(deleteCorner);}
            var next=new MatShape.Point(clamp((x+matOffsetX)/getWidth()),clamp((y+matOffsetY)/getHeight()));
            if(edgeIndex>=0){
                int at=edgeIndex+1;mat.add(at,next);
                if(!MatShape.validMove(mat,at)){mat.remove(at);return;}
                matDrag=at;edgeIndex=-1;
            }else if(matDrag>=0&&matDrag<mat.size()){
                var previous=mat.set(matDrag,next);
                if(!MatShape.validMove(mat,matDrag)){mat.set(matDrag,previous);return;}
            }else return;
            dirty=true;discardDeadline=0;schedulePublish();postInvalidateOnAnimation();status.setText("Mat • "+mat.size()+" vertices");
        }
        public boolean onTouchEvent(android.view.MotionEvent e){
            if(paused)return true;
            int a=e.getActionMasked(),i=e.getActionIndex();
            if(a==MotionEvent.ACTION_CANCEL){resetTouches();return true;}
            if(e.getPointerCount()==0||i>=e.getPointerCount()){resetTouches();return true;}
            if(a==MotionEvent.ACTION_DOWN){resetTouches();gestureTime=e.getDownTime();}
            else if(gestureTime<0||gestureTime!=e.getDownTime())return true;
            if(editing){
                if(a==MotionEvent.ACTION_DOWN){
                    if(preferMat&&beginMat(e))return true;
                    float best=Float.MAX_VALUE;drag=-1;
                    for(int k=0;k<circles.size();k++){LayoutStore.Circle t=circles.get(k);float dx=e.getX()-t.x()*getWidth(),dy=e.getY()-t.y()*getHeight(),d=dx*dx+dy*dy;
                        float hit=Math.max(dp(28),t.inner()*Math.min(getWidth(),getHeight()));if(d<=hit*hit&&d<best){best=d;drag=k;}}
                    if(drag>=0){selected=drag;dragPointer=e.getPointerId(0);var t=circles.get(drag);offsetX=t.x()*getWidth()-e.getX();offsetY=t.y()*getHeight()-e.getY();refresh();}else if(!preferMat)beginMat(e);return true;
                }
                if(matPointer>=0){if(a==MotionEvent.ACTION_MOVE)moveMat(e);else if(a==MotionEvent.ACTION_UP||(a==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(i)==matPointer)){cancelMatDrag();resetTouches();}else if(a==MotionEvent.ACTION_POINTER_DOWN)cancelMatDrag();return true;}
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

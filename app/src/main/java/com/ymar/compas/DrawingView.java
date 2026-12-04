package com.ymar.compas;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Stack;

public class DrawingView extends View {
    public static class Line { public PointF a,b; public Line(PointF a,PointF b){this.a=a;this.b=b;} }
    public static class Circle { public PointF c; public float r; public Circle(PointF c,float r){this.c=c;this.r=r;} }
    public static class Arc { public PointF c; public float r; public float startDeg; public float sweepDeg; public Arc(PointF c,float r,float s,float sw){this.c=c;this.r=r;this.startDeg=s;this.sweepDeg=sw;} }
    public interface OnActionListener {
        void onLineDone(float len,float ang);
        void onRectDone(float w,float h);
        void onCircleDone(float d);
        void onCirclePreview(float d);
        void onAuxLineSelected(Line line);
        void onStampPlaced();
    }
    public interface OnParallelListener { void onParallelDistChanged(float mm, int side); }
    public static final int AUX_V=0, AUX_H=1, AUX_PARALLEL=2, AUX_PERP=3, AUX_ANGLE=4;

    private Paint paint, auxPaint, selectedPaint, pointPaint, interPaint, plusPaint, previewPaint, stampPaint;
    private ArrayList<Line> lines = new ArrayList<>();
    private ArrayList<Line> auxLines = new ArrayList<>();
    private ArrayList<Circle> circles = new ArrayList<>();
    private ArrayList<Arc> arcs = new ArrayList<>();
    private ArrayList<Line> parallelPreview;
    private OnActionListener listener;
    private OnParallelListener parallelListener;
    private int tool = 0;
    private int auxMode = AUX_V;
    private float auxDist = 30, auxAngle = 45;
    private boolean handMode=false, straight=false, continueMode=false;
    private boolean magnetEnabled=true; private int magnetRadius=30;
    private float scale = 3f;
    private PointF start=null, current=null, lastEnd=null;
    private PointF offset = new PointF(0,0);
    private PointF lastTouch = new PointF();
    private Line pendingAuxBase = null;
    private boolean inParallelDrag = false;
    private Line parallelBase = null;
    private Line selectedBase = null;
    private PointF crossPoint = null;
    private boolean plusSnapX = false;
    private boolean plusSnapY = false;
    private Circle previewCircle = null;
    private boolean circleDiameterLocked = false;
    private float pendingCircleDiameter = 0;
    private boolean circleTapDown = false;
    private PointF circleTapPoint = null;
    private ArrayList<Line> chamferSelected = new ArrayList<>();
    private float chamferSize = 10;
    private boolean chamferRounded = true;

    // --- UNDO / REDO ---
    private static class Snapshot {
        ArrayList<Line> lines = new ArrayList<>();
        ArrayList<Line> auxLines = new ArrayList<>();
        ArrayList<Circle> circles = new ArrayList<>();
        ArrayList<Arc> arcs = new ArrayList<>();
        ArrayList<StampInstance> stamps = new ArrayList<>();
        PointF insertionPoint = null;
    }
    private Stack<Snapshot> undoStack = new Stack<>();
    private Stack<Snapshot> redoStack = new Stack<>();

    // --- УДАЛИТЬ ПО ПЕРЕСЕЧЕНИЮ (tool == 6) ---
    private int trimSnapRadius = 15;
    private int trimTouchOffsetY = 0;
    private PointF trimCrossPoint = null;
    private int trimTargetType = 0; // 0=none, 1=line, 2=circle, 3=arc
    private Line trimTargetLine = null;
    private PointF trimSegA = null, trimSegB = null;
    private boolean trimHasSplit = false;
    private Line trimRemainder1 = null, trimRemainder2 = null;

    private Circle trimTargetCircle = null;
    private Arc trimTargetArc = null;
    private float trimHighlightStartDeg = 0f, trimHighlightSweepDeg = 0f;
    private boolean trimHighlightFullCircle = false;
    private ArrayList<Arc> trimCircleRemainders = new ArrayList<>();

    // --- ШТАМП ---
    public static class StampTemplate {
        public ArrayList<Line> lines = new ArrayList<>();
        public ArrayList<Circle> circles = new ArrayList<>();
        public ArrayList<Arc> arcs = new ArrayList<>();
        public PointF insertion = new PointF(0,0);
        public boolean isEmpty(){ return lines.isEmpty() && circles.isEmpty() && arcs.isEmpty(); }
    }
    private static class StampInstance {
        PointF pos;
        ArrayList<Line> lines = new ArrayList<>();
        ArrayList<Circle> circles = new ArrayList<>();
        ArrayList<Arc> arcs = new ArrayList<>();
    }
    private static StampTemplate sessionDraftTemplate = null;
    private static PointF sessionInsertionPoint = null;
    private StampTemplate stampTemplate = null;
    private ArrayList<StampInstance> placedStamps = new ArrayList<>();
    private boolean stampMode = false;
    private PointF stampGhostPos = null;
    private boolean stampInsertionMode = false;
    private PointF stampInsertionPoint = null;
    private boolean stampModeForEditor = false;

    public DrawingView(Context c, AttributeSet a){ super(c,a); init(); }
    private void init(){
        paint=new Paint(); paint.setColor(Color.BLACK); paint.setStrokeWidth(3); paint.setStyle(Paint.Style.STROKE);
        auxPaint=new Paint(); auxPaint.setColor(Color.GRAY); auxPaint.setStrokeWidth(2); auxPaint.setStyle(Paint.Style.STROKE); auxPaint.setPathEffect(new DashPathEffect(new float[]{10,10},0));
        selectedPaint=new Paint(); selectedPaint.setColor(Color.BLUE); selectedPaint.setStrokeWidth(4); selectedPaint.setStyle(Paint.Style.STROKE);
        pointPaint=new Paint(); pointPaint.setColor(Color.RED); pointPaint.setStyle(Paint.Style.FILL);
        interPaint=new Paint(); interPaint.setColor(Color.BLUE); interPaint.setStyle(Paint.Style.FILL);
        plusPaint=new Paint(); plusPaint.setColor(Color.BLUE); plusPaint.setStrokeWidth(2); plusPaint.setStyle(Paint.Style.STROKE);
        previewPaint=new Paint(); previewPaint.setColor(Color.parseColor("#00B0FF")); previewPaint.setStrokeWidth(3); previewPaint.setStyle(Paint.Style.STROKE); previewPaint.setPathEffect(new DashPathEffect(new float[]{12,8},0));
        stampPaint=new Paint(); stampPaint.setColor(Color.parseColor("#2962FF")); stampPaint.setStrokeWidth(3); stampPaint.setStyle(Paint.Style.STROKE); stampPaint.setAlpha(140);
    }

    // --- UNDO / REDO МЕТОДЫ ---
    private Snapshot takeSnapshot(){
        Snapshot s = new Snapshot();
        for(Line l : lines) s.lines.add(new Line(new PointF(l.a.x, l.a.y), new PointF(l.b.x, l.b.y)));
        for(Line l : auxLines) s.auxLines.add(new Line(new PointF(l.a.x, l.a.y), new PointF(l.b.x, l.b.y)));
        for(Circle c : circles) s.circles.add(new Circle(new PointF(c.c.x, c.c.y), c.r));
        for(Arc a : arcs) s.arcs.add(new Arc(new PointF(a.c.x, a.c.y), a.r, a.startDeg, a.sweepDeg));
        for(StampInstance inst : placedStamps){
            StampInstance copy = new StampInstance();
            copy.pos = new PointF(inst.pos.x, inst.pos.y);
            for(Line l : inst.lines){
                int idx = lines.indexOf(l);
                if(idx != -1) copy.lines.add(s.lines.get(idx));
            }
            for(Circle c : inst.circles){
                int idx = circles.indexOf(c);
                if(idx != -1) copy.circles.add(s.circles.get(idx));
            }
            for(Arc a : inst.arcs){
                int idx = arcs.indexOf(a);
                if(idx != -1) copy.arcs.add(s.arcs.get(idx));
            }
            s.stamps.add(copy);
        }
        if(stampInsertionPoint != null) s.insertionPoint = new PointF(stampInsertionPoint.x, stampInsertionPoint.y);
        return s;
    }

    private void restoreSnapshot(Snapshot s){
        lines.clear(); auxLines.clear(); circles.clear(); arcs.clear(); placedStamps.clear();
        for(Line l : s.lines) lines.add(new Line(new PointF(l.a.x, l.a.y), new PointF(l.b.x, l.b.y)));
        for(Line l : s.auxLines) auxLines.add(new Line(new PointF(l.a.x, l.a.y), new PointF(l.b.x, l.b.y)));
        for(Circle c : s.circles) circles.add(new Circle(new PointF(c.c.x, c.c.y), c.r));
        for(Arc a : s.arcs) arcs.add(new Arc(new PointF(a.c.x, a.c.y), a.r, a.startDeg, a.sweepDeg));
        for(StampInstance inst : s.stamps){
            StampInstance copy = new StampInstance();
            copy.pos = new PointF(inst.pos.x, inst.pos.y);
            for(Line l : inst.lines){
                int idx = s.lines.indexOf(l);
                if(idx != -1) copy.lines.add(lines.get(idx));
            }
            for(Circle c : inst.circles){
                int idx = s.circles.indexOf(c);
                if(idx != -1) copy.circles.add(circles.get(idx));
            }
            for(Arc a : inst.arcs){
                int idx = s.arcs.indexOf(a);
                if(idx != -1) copy.arcs.add(arcs.get(idx));
            }
            placedStamps.add(copy);
        }
        stampInsertionPoint = s.insertionPoint != null ? new PointF(s.insertionPoint.x, s.insertionPoint.y) : null;
        if(stampModeForEditor){
            sessionInsertionPoint = stampInsertionPoint != null ? new PointF(stampInsertionPoint.x, stampInsertionPoint.y) : null;
        }
        clearTrimHighlight();
        chamferSelected.clear();
        previewCircle = null;
        start = null;
        current = null;
        lastEnd = lines.isEmpty() ? null : new PointF(lines.get(lines.size()-1).b.x, lines.get(lines.size()-1).b.y);
        invalidate();
    }

    public void pushUndoState(){
        undoStack.push(takeSnapshot());
        redoStack.clear();
    }

    public boolean undo(){
        if(undoStack.isEmpty()) return false;
        redoStack.push(takeSnapshot());
        restoreSnapshot(undoStack.pop());
        return true;
    }

    public boolean redo(){
        if(redoStack.isEmpty()) return false;
        undoStack.push(takeSnapshot());
        restoreSnapshot(redoStack.pop());
        return true;
    }

    public void setOnActionListener(OnActionListener l){ listener=l; }
    public void setOnParallelListener(OnParallelListener l){ parallelListener=l; }
    public void setTool(int t){
        tool=t; start=null; current=null; pendingAuxBase=null; crossPoint=null; plusSnapX=false; plusSnapY=false;
        if(t!=5) chamferSelected.clear();
        if(t!=6){ clearTrimHighlight(); trimCrossPoint=null; }
        invalidate();
    }
    public void setHandMode(boolean h){ handMode=h; }
    public boolean isHandMode(){ return handMode; }
    public void setStraight(boolean b){ straight=b; }
    public void setContinueMode(boolean b){ continueMode=b; }
    public void setAuxMode(int m){ auxMode=m; pendingAuxBase=null; }
    public void setAuxDist(float d){ auxDist=d; }
    public void setAuxAngle(float a){ auxAngle=a; }
    public void setMagnetEnabled(boolean e){ magnetEnabled=e; }
    public void setMagnetRadius(int r){ magnetRadius=r; }
    public float getScale(){ return scale; }
    public void setParallelPreview(ArrayList<Line> l){ parallelPreview=l; }
    public void addFinalLine(Line l){ pushUndoState(); lines.add(l); }
    public void addAuxLine(Line l){ pushUndoState(); auxLines.add(l); }

    public void setTrimSnapRadius(int r){
        trimSnapRadius = Math.max(1, Math.min(100, r));
        if(tool == 6 && trimCrossPoint != null) updateTrimTarget(trimCrossPoint);
        invalidate();
    }
    public void setTrimTouchOffsetY(int off){
        trimTouchOffsetY = Math.max(-50, Math.min(50, off));
        if(tool == 6 && trimCrossPoint != null) updateTrimTarget(trimCrossPoint);
        invalidate();
    }
    private void clearTrimHighlight(){
        trimTargetType = 0;
        trimTargetLine = null; trimSegA = null; trimSegB = null;
        trimHasSplit = false; trimRemainder1 = null; trimRemainder2 = null;
        trimTargetCircle = null; trimTargetArc = null;
        trimHighlightFullCircle = false;
        trimCircleRemainders.clear();
    }

    public void clearAll(){
        pushUndoState();
        lines.clear(); auxLines.clear(); circles.clear(); arcs.clear();
        placedStamps.clear();
        parallelPreview=null; previewCircle=null; lastEnd=null; start=null;
        crossPoint=null; trimCrossPoint=null; clearTrimHighlight();
        plusSnapX=false; plusSnapY=false; chamferSelected.clear();
        clearParallelBase(); clearSelectedBase();
        if(stampModeForEditor){
            stampInsertionPoint=null;
            sessionDraftTemplate=null;
            sessionInsertionPoint=null;
        }
        invalidate();
    }
    public void setParallelBase(Line base){ parallelBase=base; inParallelDrag=(base!=null); }
    public void clearParallelBase(){ parallelBase=null; inParallelDrag=false; }
    public void setSelectedBase(Line b){ selectedBase=b; invalidate(); }
    public void clearSelectedBase(){ selectedBase=null; invalidate(); }
    public void setCircleDiameterLocked(boolean locked){ circleDiameterLocked = locked; }
    public boolean isCircleDiameterLocked(){ return circleDiameterLocked; }
    public void setPendingCircleDiameter(float d){ pendingCircleDiameter = d; }
    public boolean hasPreviewCircle(){ return previewCircle != null; }
    public float getPreviewCircleDiameter(){ if(previewCircle==null) return 0; return previewCircle.r * 2 / scale; }
    public void setPreviewCircleDiameter(float diamMm){ if(previewCircle==null) return; previewCircle.r = (diamMm / 2f) * scale; invalidate(); if(listener!=null) listener.onCirclePreview(diamMm); }
    public void commitPreviewCircle(){
        if(previewCircle==null) return;
        pushUndoState();
        circles.add(new Circle(new PointF(previewCircle.c.x, previewCircle.c.y), previewCircle.r));
        float d = previewCircle.r * 2 / scale;
        previewCircle = null; start = null; current = null; invalidate();
        if(listener!=null) listener.onCircleDone(d);
    }
    public void cancelPreviewCircle(){ previewCircle = null; start = null; current = null; invalidate(); }
    public void placeFixedCircleAt(PointF w){
        if(pendingCircleDiameter<=0) return;
        pushUndoState();
        circles.add(new Circle(new PointF(w.x, w.y), (pendingCircleDiameter/2f)*scale));
        invalidate();
        if(listener!=null) listener.onCircleDone(pendingCircleDiameter);
    }
    public void setChamferSize(float mm){ chamferSize = Math.max(1, Math.min(100, mm)); invalidate(); }
    public void setChamferRounded(boolean r){ chamferRounded = r; invalidate(); }
    public int getChamferSelectedCount(){ return chamferSelected.size(); }
    public void clearChamferSelection(){ chamferSelected.clear(); invalidate(); }

    // --- ШТАМП API ---
    public void setStampModeForEditor(boolean b){ stampModeForEditor = b; }
    public void setStampInsertionMode(boolean b){ stampInsertionMode = b; invalidate(); }
    public boolean isStampInsertionMode(){ return stampInsertionMode; }
    public PointF getStampInsertionPoint(){ return stampInsertionPoint; }
    public void setStampInsertionPoint(PointF p){
        stampInsertionPoint = p;
        if(p != null) sessionInsertionPoint = new PointF(p.x, p.y);
        invalidate();
    }
    public void loadSessionIntoEditor(){
        lines.clear(); auxLines.clear(); circles.clear(); arcs.clear();
        undoStack.clear(); redoStack.clear();
        if(sessionInsertionPoint != null) stampInsertionPoint = new PointF(sessionInsertionPoint.x, sessionInsertionPoint.y);
        if(sessionDraftTemplate != null && !sessionDraftTemplate.isEmpty()){
            PointF ins = stampInsertionPoint != null ? stampInsertionPoint : new PointF(0,0);
            for(Line l: sessionDraftTemplate.lines) lines.add(new Line(new PointF(l.a.x+ins.x, l.a.y+ins.y), new PointF(l.b.x+ins.x, l.b.y+ins.y)));
            for(Circle c: sessionDraftTemplate.circles) circles.add(new Circle(new PointF(c.c.x+ins.x, c.c.y+ins.y), c.r));
            for(Arc a: sessionDraftTemplate.arcs) arcs.add(new Arc(new PointF(a.c.x+ins.x, a.c.y+ins.y), a.r, a.startDeg, a.sweepDeg));
        }
        invalidate();
    }
    public StampTemplate buildStampTemplate(){
        StampTemplate t = new StampTemplate();
        PointF ins = stampInsertionPoint != null ? stampInsertionPoint : new PointF(0,0);
        t.insertion = new PointF(0,0);
        for(Line l: lines) t.lines.add(new Line(new PointF(l.a.x-ins.x, l.a.y-ins.y), new PointF(l.b.x-ins.x, l.b.y-ins.y)));
        for(Circle c: circles) t.circles.add(new Circle(new PointF(c.c.x-ins.x, c.c.y-ins.y), c.r));
        for(Arc a: arcs) t.arcs.add(new Arc(new PointF(a.c.x-ins.x, a.c.y-ins.y), a.r, a.startDeg, a.sweepDeg));
        sessionDraftTemplate = copyTemplate(t);
        sessionInsertionPoint = new PointF(ins.x, ins.y);
        return t;
    }
    private StampTemplate copyTemplate(StampTemplate src){
        StampTemplate dst = new StampTemplate();
        if(src == null) return dst;
        dst.insertion = new PointF(src.insertion.x, src.insertion.y);
        for(Line l: src.lines) dst.lines.add(new Line(new PointF(l.a.x, l.a.y), new PointF(l.b.x, l.b.y)));
        for(Circle c: src.circles) dst.circles.add(new Circle(new PointF(c.c.x, c.c.y), c.r));
        for(Arc a: src.arcs) dst.arcs.add(new Arc(new PointF(a.c.x, a.c.y), a.r, a.startDeg, a.sweepDeg));
        return dst;
    }
    public void setStampTemplate(StampTemplate t){ stampTemplate = t; }
    public void enterStampMode(StampTemplate t){ stampTemplate = t; stampMode = true; stampGhostPos = null; setTool(0); invalidate(); }
    public void exitStampMode(){ stampMode = false; stampGhostPos = null; invalidate(); }
    public boolean isStampMode(){ return stampMode; }
    public void placeStampAt(PointF at){
        if(stampTemplate==null || at==null) return;
        pushUndoState();
        StampInstance inst = new StampInstance();
        inst.pos = new PointF(at.x, at.y);
        for(Line l: stampTemplate.lines){
            Line nl = new Line(new PointF(at.x+l.a.x, at.y+l.a.y), new PointF(at.x+l.b.x, at.y+l.b.y));
            lines.add(nl); inst.lines.add(nl);
        }
        for(Circle c: stampTemplate.circles){
            Circle nc = new Circle(new PointF(at.x+c.c.x, at.y+c.c.y), c.r);
            circles.add(nc); inst.circles.add(nc);
        }
        for(Arc a: stampTemplate.arcs){
            Arc na = new Arc(new PointF(at.x+a.c.x, at.y+a.c.y), a.r, a.startDeg, a.sweepDeg);
            arcs.add(na); inst.arcs.add(na);
        }
        placedStamps.add(inst);
        invalidate();
        if(listener!=null) listener.onStampPlaced();
    }
    public void replaceAllStamps(StampTemplate newTemplate){
        if(newTemplate == null || placedStamps.isEmpty()) return;
        pushUndoState();
        for(StampInstance inst : placedStamps){
            lines.removeAll(inst.lines); circles.removeAll(inst.circles); arcs.removeAll(inst.arcs);
            inst.lines.clear(); inst.circles.clear(); inst.arcs.clear();
            PointF at = inst.pos;
            for(Line l: newTemplate.lines){
                Line nl = new Line(new PointF(at.x+l.a.x, at.y+l.a.y), new PointF(at.x+l.b.x, at.y+l.b.y));
                lines.add(nl); inst.lines.add(nl);
            }
            for(Circle c: newTemplate.circles){
                Circle nc = new Circle(new PointF(at.x+c.c.x, at.y+c.c.y), c.r);
                circles.add(nc); inst.circles.add(nc);
            }
            for(Arc a: newTemplate.arcs){
                Arc na = new Arc(new PointF(at.x+a.c.x, at.y+a.c.y), a.r, a.startDeg, a.sweepDeg);
                arcs.add(na); inst.arcs.add(na);
            }
        }
        invalidate();
    }
    public static String stampToString(StampTemplate t){
        StringBuilder sb = new StringBuilder();
        for(Line l: t.lines) sb.append("L,").append(l.a.x).append(",").append(l.a.y).append(",").append(l.b.x).append(",").append(l.b.y).append(";");
        for(Circle c: t.circles) sb.append("C,").append(c.c.x).append(",").append(c.c.y).append(",").append(c.r).append(";");
        for(Arc a: t.arcs) sb.append("A,").append(a.c.x).append(",").append(a.c.y).append(",").append(a.r).append(",").append(a.startDeg).append(",").append(a.sweepDeg).append(";");
        return sb.toString();
    }
    public static StampTemplate stampFromString(String s){
        StampTemplate t = new StampTemplate();
        if(s==null || s.isEmpty()) return t;
        String[] parts = s.split(";");
        for(String p: parts){
            if(p.isEmpty()) continue;
            String[] v = p.split(",");
            try{
                if(v[0].equals("L")) t.lines.add(new Line(new PointF(Float.parseFloat(v[1]), Float.parseFloat(v[2])), new PointF(Float.parseFloat(v[3]), Float.parseFloat(v[4]))));
                if(v[0].equals("C")) t.circles.add(new Circle(new PointF(Float.parseFloat(v[1]), Float.parseFloat(v[2])), Float.parseFloat(v[3])));
                if(v[0].equals("A")) t.arcs.add(new Arc(new PointF(Float.parseFloat(v[1]), Float.parseFloat(v[2])), Float.parseFloat(v[3]), Float.parseFloat(v[4]), Float.parseFloat(v[5])));
            }catch(Exception ignored){}
        }
        return t;
    }

    private static class ChamferGeom { PointF p; PointF t1, t2; PointF center; float radiusPx; float distPx; boolean ok; }
    private ChamferGeom calcChamferGeom(){
        ChamferGeom g = new ChamferGeom();
        if(chamferSelected.size() < 2) return g;
        Line l1 = chamferSelected.get(0); Line l2 = chamferSelected.get(1);
        PointF p = intersectLines(l1, l2, true, true); if(p == null) return g; g.p = p;
        PointF v1 = dirToMid(p, l1); PointF v2 = dirToMid(p, l2); if(v1 == null || v2 == null) return g;
        float dot = v1.x*v2.x + v1.y*v2.y; dot = Math.max(-0.999f, Math.min(0.999f, dot));
        float theta = (float)Math.acos(dot); if(theta < 0.15f || theta > Math.PI - 0.15f) return g;
        if(chamferRounded){
            float rPx = chamferSize * scale; float tanHalf = (float)Math.tan(theta/2f); if(Math.abs(tanHalf) < 0.01f) return g;
            float dist = rPx / tanHalf; if(dist > lineLen(l1)*0.9f || dist > lineLen(l2)*0.9f) return g;
            g.distPx = dist; g.radiusPx = rPx;
            g.t1 = new PointF(p.x + v1.x*dist, p.y + v1.y*dist); g.t2 = new PointF(p.x + v2.x*dist, p.y + v2.y*dist);
            float bx = v1.x + v2.x, by = v1.y + v2.y; float bl = (float)Math.hypot(bx, by); if(bl < 0.01f) return g; bx/=bl; by/=bl;
            float sinHalf = (float)Math.sin(theta/2f); float centerDist = rPx / sinHalf; g.center = new PointF(p.x + bx*centerDist, p.y + by*centerDist);
        } else {
            float dPx = chamferSize * scale; if(dPx > lineLen(l1)*0.9f || dPx > lineLen(l2)*0.9f) return g;
            g.distPx = dPx; g.t1 = new PointF(p.x + v1.x*dPx, p.y + v1.y*dPx); g.t2 = new PointF(p.x + v2.x*dPx, p.y + v2.y*dPx);
        }
        g.ok = true; return g;
    }
    private float lineLen(Line l){ return (float)Math.hypot(l.b.x-l.a.x, l.b.y-l.a.y); }
    private PointF dirToMid(PointF p, Line l){ float mx = (l.a.x + l.b.x)/2f, my = (l.a.y + l.b.y)/2f; float dx = mx - p.x, dy = my - p.y; float len = (float)Math.hypot(dx, dy); if(len < 0.01f) return null; return new PointF(dx/len, dy/len); }
    public boolean applyChamfer(){
        if(chamferSelected.size() < 2) return false; ChamferGeom g = calcChamferGeom(); if(!g.ok) return false;
        pushUndoState();
        Line l1 = chamferSelected.get(0); Line l2 = chamferSelected.get(1);
        trimLineTo(l1, g.p, g.t1); trimLineTo(l2, g.p, g.t2);
        if(chamferRounded){
            float a1 = (float)Math.toDegrees(Math.atan2(-(g.t1.y - g.center.y), g.t1.x - g.center.x));
            float a2 = (float)Math.toDegrees(Math.atan2(-(g.t2.y - g.center.y), g.t2.x - g.center.x));
            float sweep = a2 - a1; while(sweep > 180) sweep -= 360; while(sweep < -180) sweep += 360;
            float midAngle = a1 + sweep/2f; double mr = Math.toRadians(midAngle);
            float mx = g.center.x + (float)(Math.cos(mr)*g.radiusPx); float my = g.center.y - (float)(Math.sin(mr)*g.radiusPx);
            float distToP = (float)Math.hypot(mx - g.p.x, my - g.p.y); if(distToP > g.radiusPx * 1.5f){ if(sweep > 0) sweep = sweep - 360; else sweep = sweep + 360; }
            arcs.add(new Arc(new PointF(g.center.x, g.center.y), g.radiusPx, a1, sweep));
        } else { lines.add(new Line(new PointF(g.t1.x, g.t1.y), new PointF(g.t2.x, g.t2.y))); }
        chamferSelected.clear(); invalidate(); return true;
    }
    private void trimLineTo(Line l, PointF p, PointF t){ float da = (float)Math.hypot(l.a.x-p.x, l.a.y-p.y); float db = (float)Math.hypot(l.b.x-p.x, l.b.y-p.y); if(da < db) l.a.set(t.x, t.y); else l.b.set(t.x, t.y); }

    // --- ГЕОМЕТРИЯ ДЛЯ УДАЛЕНИЯ ПО ПЕРЕСЕЧЕНИЮ (ЛИНИИ + КРУГИ + ДУГИ) ---
    private PointF projectOnLine(PointF p, Line l){
        float dx = l.b.x - l.a.x, dy = l.b.y - l.a.y;
        float len2 = dx*dx + dy*dy;
        if(len2 == 0) return new PointF(l.a.x, l.a.y);
        float t = ((p.x - l.a.x)*dx + (p.y - l.a.y)*dy) / len2;
        t = Math.max(0f, Math.min(1f, t));
        return new PointF(l.a.x + t*dx, l.a.y + t*dy);
    }
    private float paramOnLine(PointF pt, Line l){
        float dx = l.b.x - l.a.x, dy = l.b.y - l.a.y;
        float len2 = dx*dx + dy*dy;
        if(len2 == 0) return 0f;
        return ((pt.x - l.a.x)*dx + (pt.y - l.a.y)*dy) / len2;
    }
    private PointF pointAtParam(Line l, float t){
        return new PointF(l.a.x + t*(l.b.x - l.a.x), l.a.y + t*(l.b.y - l.a.y));
    }
    private float normDeg(float deg){
        deg %= 360f;
        if(deg < 0) deg += 360f;
        return deg;
    }
    private float mathAngleDeg(PointF center, PointF pt){
        return normDeg((float)Math.toDegrees(Math.atan2(-(pt.y - center.y), pt.x - center.x)));
    }
    private boolean isAngleOnArc(float deg, Arc arc){
        float s = normDeg(arc.startDeg);
        float sw = arc.sweepDeg;
        if(sw >= 0){
            float diff = normDeg(deg - s);
            return diff <= sw + 0.5f;
        } else {
            float diff = normDeg(s - deg);
            return diff <= (-sw) + 0.5f;
        }
    }

    private ArrayList<PointF> intersectLineCircle(Line l, Circle cir, boolean infLine){
        ArrayList<PointF> out = new ArrayList<>();
        float dx = l.b.x - l.a.x, dy = l.b.y - l.a.y;
        float fx = l.a.x - cir.c.x, fy = l.a.y - cir.c.y;
        float a = dx*dx + dy*dy;
        if(a < 0.0001f) return out;
        float b = 2f * (fx*dx + fy*dy);
        float c = (fx*fx + fy*fy) - cir.r*cir.r;
        float disc = b*b - 4f*a*c;
        if(disc < -0.01f) return out;
        if(disc < 0f) disc = 0f;
        float sq = (float)Math.sqrt(disc);
        float t1 = (-b - sq) / (2f*a);
        float t2 = (-b + sq) / (2f*a);
        if(infLine || (t1 >= -0.001f && t1 <= 1.001f)){
            out.add(new PointF(l.a.x + t1*dx, l.a.y + t1*dy));
        }
        if(sq > 0.001f && (infLine || (t2 >= -0.001f && t2 <= 1.001f))){
            out.add(new PointF(l.a.x + t2*dx, l.a.y + t2*dy));
        }
        return out;
    }

    private ArrayList<PointF> intersectCircles(Circle c1, Circle c2){
        ArrayList<PointF> out = new ArrayList<>();
        float dx = c2.c.x - c1.c.x, dy = c2.c.y - c1.c.y;
        float d = (float)Math.hypot(dx, dy);
        if(d < 0.001f || d > c1.r + c2.r + 0.5f || d < Math.abs(c1.r - c2.r) - 0.5f) return out;
        float a = (c1.r*c1.r - c2.r*c2.r + d*d) / (2f*d);
        float h2 = c1.r*c1.r - a*a;
        if(h2 < 0f) h2 = 0f;
        float h = (float)Math.sqrt(h2);
        float x2 = c1.c.x + a * dx / d;
        float y2 = c1.c.y + a * dy / d;
        float rx = -dy * (h / d);
        float ry = dx * (h / d);
        out.add(new PointF(x2 + rx, y2 + ry));
        if(h > 0.01f) out.add(new PointF(x2 - rx, y2 - ry));
        return out;
    }

    private void updateTrimTarget(PointF rawWorld){
        int prevType = trimTargetType;
        Line prevLine = trimTargetLine;
        Circle prevCircle = trimTargetCircle;
        Arc prevArc = trimTargetArc;
        PointF prevA = trimSegA;
        PointF prevB = trimSegB;
        float prevStartDeg = trimHighlightStartDeg;
        float prevSweepDeg = trimHighlightSweepDeg;

        clearTrimHighlight();

        PointF shifted = new PointF(rawWorld.x, rawWorld.y + trimTouchOffsetY);

        Line bestLine = null;
        float bestLineDist = trimSnapRadius;
        for(Line l : lines){
            float d = distToLine(shifted, l);
            if(d < bestLineDist){
                bestLineDist = d;
                bestLine = l;
            }
        }

        Circle bestCircle = null;
        float bestCircleDist = trimSnapRadius;
        for(Circle cir : circles){
            float d = Math.abs((float)Math.hypot(shifted.x - cir.c.x, shifted.y - cir.c.y) - cir.r);
            if(d < bestCircleDist){
                bestCircleDist = d;
                bestCircle = cir;
            }
        }

        Arc bestArc = null;
        float bestArcDist = trimSnapRadius;
        for(Arc arc : arcs){
            float ang = mathAngleDeg(arc.c, shifted);
            if(isAngleOnArc(ang, arc)){
                float d = Math.abs((float)Math.hypot(shifted.x - arc.c.x, shifted.y - arc.c.y) - arc.r);
                if(d < bestArcDist){
                    bestArcDist = d;
                    bestArc = arc;
                }
            }
        }

        int chosenType = 0;
        float minDist = trimSnapRadius;
        if(bestLine != null && bestLineDist < minDist){ minDist = bestLineDist; chosenType = 1; }
        if(bestCircle != null && bestCircleDist < minDist){ minDist = bestCircleDist; chosenType = 2; }
        if(bestArc != null && bestArcDist < minDist){ minDist = bestArcDist; chosenType = 3; }

        if(chosenType == 0){
            trimCrossPoint = shifted;
            return;
        }

        if(chosenType == 1){
            PointF proj = projectOnLine(shifted, bestLine);
            trimCrossPoint = proj;
            float clickT = paramOnLine(proj, bestLine);

            ArrayList<Float> cuts = new ArrayList<>();
            cuts.add(0f);
            cuts.add(1f);

            for(Line other : lines){
                if(other == bestLine) continue;
                PointF ip = intersectLines(bestLine, other, false, false);
                if(ip != null){
                    float t = paramOnLine(ip, bestLine);
                    if(t > 0.001f && t < 0.999f) cuts.add(t);
                }
            }
            for(Line aux : auxLines){
                PointF ip = intersectLines(bestLine, aux, false, true);
                if(ip != null){
                    float t = paramOnLine(ip, bestLine);
                    if(t > 0.001f && t < 0.999f) cuts.add(t);
                }
            }
            for(Circle cir : circles){
                for(PointF ip : intersectLineCircle(bestLine, cir, false)){
                    float t = paramOnLine(ip, bestLine);
                    if(t > 0.001f && t < 0.999f) cuts.add(t);
                }
            }
            for(Arc arc : arcs){
                Circle temp = new Circle(arc.c, arc.r);
                for(PointF ip : intersectLineCircle(bestLine, temp, false)){
                    if(isAngleOnArc(mathAngleDeg(arc.c, ip), arc)){
                        float t = paramOnLine(ip, bestLine);
                        if(t > 0.001f && t < 0.999f) cuts.add(t);
                    }
                }
            }
            Collections.sort(cuts);

            float tStart = 0f, tEnd = 1f;
            for(int i = 0; i < cuts.size() - 1; i++){
                float a = cuts.get(i), b = cuts.get(i+1);
                if(clickT >= a - 0.001f && clickT <= b + 0.001f){
                    tStart = a; tEnd = b;
                    break;
                }
            }

            trimTargetType = 1;
            trimTargetLine = bestLine;
            trimSegA = pointAtParam(bestLine, tStart);
            trimSegB = pointAtParam(bestLine, tEnd);

            boolean hasLeft = tStart > 0.002f;
            boolean hasRight = tEnd < 0.998f;
            if(hasLeft && hasRight){
                trimHasSplit = true;
                trimRemainder1 = new Line(new PointF(bestLine.a.x, bestLine.a.y), new PointF(trimSegA.x, trimSegA.y));
                trimRemainder2 = new Line(new PointF(trimSegB.x, trimSegB.y), new PointF(bestLine.b.x, bestLine.b.y));
            } else if(hasLeft){
                trimHasSplit = false;
                trimRemainder1 = new Line(new PointF(bestLine.a.x, bestLine.a.y), new PointF(trimSegA.x, trimSegA.y));
            } else if(hasRight){
                trimHasSplit = false;
                trimRemainder1 = new Line(new PointF(trimSegB.x, trimSegB.y), new PointF(bestLine.b.x, bestLine.b.y));
            } else {
                trimHasSplit = false;
                trimRemainder1 = null;
            }
        } else if(chosenType == 2){
            float ang = mathAngleDeg(bestCircle.c, shifted);
            double rad = Math.toRadians(ang);
            trimCrossPoint = new PointF(bestCircle.c.x + (float)(Math.cos(rad)*bestCircle.r), bestCircle.c.y - (float)(Math.sin(rad)*bestCircle.r));

            ArrayList<Float> cutAngles = new ArrayList<>();
            for(Line l : lines){
                for(PointF ip : intersectLineCircle(l, bestCircle, false)) addUniqueAngle(cutAngles, mathAngleDeg(bestCircle.c, ip));
            }
            for(Line aux : auxLines){
                for(PointF ip : intersectLineCircle(aux, bestCircle, true)) addUniqueAngle(cutAngles, mathAngleDeg(bestCircle.c, ip));
            }
            for(Circle other : circles){
                if(other == bestCircle) continue;
                for(PointF ip : intersectCircles(bestCircle, other)) addUniqueAngle(cutAngles, mathAngleDeg(bestCircle.c, ip));
            }
            for(Arc arc : arcs){
                Circle temp = new Circle(arc.c, arc.r);
                for(PointF ip : intersectCircles(bestCircle, temp)){
                    if(isAngleOnArc(mathAngleDeg(arc.c, ip), arc)) addUniqueAngle(cutAngles, mathAngleDeg(bestCircle.c, ip));
                }
            }

            trimTargetType = 2;
            trimTargetCircle = bestCircle;
            if(cutAngles.size() < 2){
                trimHighlightFullCircle = true;
                trimHighlightStartDeg = 0f;
                trimHighlightSweepDeg = 360f;
            } else {
                Collections.sort(cutAngles);
                int n = cutAngles.size();
                int hitIdx = 0;
                for(int i = 0; i < n; i++){
                    float a1 = cutAngles.get(i);
                    float a2 = (i == n - 1) ? cutAngles.get(0) + 360f : cutAngles.get(i + 1);
                    float testAng = (ang < cutAngles.get(0)) ? ang + 360f : ang;
                    if(testAng >= a1 - 0.1f && testAng <= a2 + 0.1f){
                        hitIdx = i;
                        break;
                    }
                }
                float delStart = cutAngles.get(hitIdx);
                float delEnd = (hitIdx == n - 1) ? cutAngles.get(0) + 360f : cutAngles.get(hitIdx + 1);
                trimHighlightFullCircle = false;
                trimHighlightStartDeg = delStart;
                trimHighlightSweepDeg = delEnd - delStart;

                float remStart = normDeg(delEnd);
                float remSweep = 360f - trimHighlightSweepDeg;
                if(remSweep > 0.5f){
                    trimCircleRemainders.add(new Arc(new PointF(bestCircle.c.x, bestCircle.c.y), bestCircle.r, remStart, remSweep));
                }
            }
        } else if(chosenType == 3){
            float ang = mathAngleDeg(bestArc.c, shifted);
            double rad = Math.toRadians(ang);
            trimCrossPoint = new PointF(bestArc.c.x + (float)(Math.cos(rad)*bestArc.r), bestArc.c.y - (float)(Math.sin(rad)*bestArc.r));

            float sNorm = normDeg(bestArc.startDeg);
            float sw = bestArc.sweepDeg;
            float baseStart = sw >= 0 ? sNorm : normDeg(sNorm + sw);
            float absSweep = Math.abs(sw);

            ArrayList<Float> offsets = new ArrayList<>();
            offsets.add(0f);
            offsets.add(absSweep);

            Circle tempSelf = new Circle(bestArc.c, bestArc.r);
            for(Line l : lines){
                for(PointF ip : intersectLineCircle(l, tempSelf, false)){
                    float off = normDeg(mathAngleDeg(bestArc.c, ip) - baseStart);
                    if(off > 0.2f && off < absSweep - 0.2f) offsets.add(off);
                }
            }
            for(Line aux : auxLines){
                for(PointF ip : intersectLineCircle(aux, tempSelf, true)){
                    float off = normDeg(mathAngleDeg(bestArc.c, ip) - baseStart);
                    if(off > 0.2f && off < absSweep - 0.2f) offsets.add(off);
                }
            }
            for(Circle cir : circles){
                for(PointF ip : intersectCircles(tempSelf, cir)){
                    float off = normDeg(mathAngleDeg(bestArc.c, ip) - baseStart);
                    if(off > 0.2f && off < absSweep - 0.2f) offsets.add(off);
                }
            }
            Collections.sort(offsets);

            float clickOff = normDeg(ang - baseStart);
            float o1 = 0f, o2 = absSweep;
            for(int i = 0; i < offsets.size() - 1; i++){
                if(clickOff >= offsets.get(i) - 0.2f && clickOff <= offsets.get(i+1) + 0.2f){
                    o1 = offsets.get(i);
                    o2 = offsets.get(i+1);
                    break;
                }
            }

            trimTargetType = 3;
            trimTargetArc = bestArc;
            trimHighlightStartDeg = normDeg(baseStart + o1);
            trimHighlightSweepDeg = o2 - o1;

            if(o1 > 0.5f){
                trimCircleRemainders.add(new Arc(new PointF(bestArc.c.x, bestArc.c.y), bestArc.r, baseStart, o1));
            }
            if(absSweep - o2 > 0.5f){
                trimCircleRemainders.add(new Arc(new PointF(bestArc.c.x, bestArc.c.y), bestArc.r, normDeg(baseStart + o2), absSweep - o2));
            }
        }

        boolean changed = (chosenType != prevType)
                || (chosenType == 1 && (bestLine != prevLine || prevA == null || Math.hypot(prevA.x - trimSegA.x, prevA.y - trimSegA.y) > 2 || Math.hypot(prevB.x - trimSegB.x, prevB.y - trimSegB.y) > 2))
                || (chosenType == 2 && (bestCircle != prevCircle || Math.abs(prevStartDeg - trimHighlightStartDeg) > 1f || Math.abs(prevSweepDeg - trimHighlightSweepDeg) > 1f))
                || (chosenType == 3 && (bestArc != prevArc || Math.abs(prevStartDeg - trimHighlightStartDeg) > 1f || Math.abs(prevSweepDeg - trimHighlightSweepDeg) > 1f));
        if(changed){
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    private void addUniqueAngle(ArrayList<Float> list, float ang){
        ang = normDeg(ang);
        for(float a : list){
            float d = Math.abs(a - ang);
            if(d < 0.5f || Math.abs(d - 360f) < 0.5f) return;
        }
        list.add(ang);
    }

    private void commitTrimTarget(){
        if(trimTargetType == 0) return;
        pushUndoState();
        if(trimTargetType == 1 && trimTargetLine != null){
            int idx = lines.indexOf(trimTargetLine);
            if(idx != -1){
                lines.remove(idx);
                int ins = idx;
                if(trimRemainder1 != null && lineLen(trimRemainder1) > 1f) lines.add(ins++, trimRemainder1);
                if(trimHasSplit && trimRemainder2 != null && lineLen(trimRemainder2) > 1f) lines.add(ins, trimRemainder2);
            }
        } else if(trimTargetType == 2 && trimTargetCircle != null){
            circles.remove(trimTargetCircle);
            if(!trimHighlightFullCircle){
                arcs.addAll(trimCircleRemainders);
            }
        } else if(trimTargetType == 3 && trimTargetArc != null){
            arcs.remove(trimTargetArc);
            arcs.addAll(trimCircleRemainders);
        }
        clearTrimHighlight();
        invalidate();
    }

    public void updateLastLine(float lenMm, float angDeg){ if(lines.isEmpty()) return; Line last = lines.get(lines.size()-1); PointF s = last.a; double rad = Math.toRadians(angDeg); float lenPx = lenMm * scale; float ex = s.x + (float)(Math.cos(rad) * lenPx); float ey = s.y - (float)(Math.sin(rad) * lenPx); last.b.set(ex, ey); lastEnd = new PointF(ex, ey); invalidate(); }
    public void updateLastRect(float wMm, float hMm){ if(lines.size() < 4) return; PointF s = lines.get(lines.size()-4).a; float wPx = wMm * scale, hPx = hMm * scale; lines.get(lines.size()-4).a.set(s.x, s.y); lines.get(lines.size()-4).b.set(s.x+wPx, s.y); lines.get(lines.size()-3).a.set(s.x+wPx, s.y); lines.get(lines.size()-3).b.set(s.x+wPx, s.y+hPx); lines.get(lines.size()-2).a.set(s.x+wPx, s.y+hPx); lines.get(lines.size()-2).b.set(s.x, s.y+hPx); lines.get(lines.size()-1).a.set(s.x, s.y+hPx); lines.get(lines.size()-1).b.set(s.x, s.y); invalidate(); }
    public void updateLastCircle(float diamMm){ if(circles.isEmpty()) return; circles.get(circles.size()-1).r = (diamMm / 2f) * scale; invalidate(); }
    private PointF toWorld(float x,float y){ return new PointF(x-offset.x, y-offset.y); }
    private ArrayList<PointF> getAllSnapPoints(){ ArrayList<PointF> pts = new ArrayList<>(); for(Line l: lines){ pts.add(l.a); pts.add(l.b); } for(Circle cir: circles){ pts.add(cir.c); } if(lastEnd!=null) pts.add(lastEnd); pts.addAll(getIntersections()); return pts; }
    private void updatePlus(PointF raw){ float px = raw.x, py = raw.y; plusSnapX = false; plusSnapY = false; if(magnetEnabled){ float bestDx = magnetRadius, bestDy = magnetRadius; float snapX = raw.x, snapY = raw.y; for(PointF q: getAllSnapPoints()){ float dx = Math.abs(q.x - raw.x); if(dx < bestDx){ bestDx = dx; snapX = q.x; plusSnapX = true; } float dy = Math.abs(q.y - raw.y); if(dy < bestDy){ bestDy = dy; snapY = q.y; plusSnapY = true; } } px = snapX; py = snapY; } crossPoint = new PointF(px, py); }
    public ArrayList<PointF> getIntersections(){
        ArrayList<PointF> out = new ArrayList<>();
        ArrayList<Line> allAux = new ArrayList<>();
        allAux.addAll(auxLines);
        if(parallelPreview!=null) allAux.addAll(parallelPreview);
        for(Line aux : allAux){
            for(Line main : lines){ PointF p = intersectLines(aux, main, true, false); if(p!=null) addUnique(out, p); }
            for(Circle cir : circles){ for(PointF p : intersectLineCircle(aux, cir, true)) addUnique(out, p); }
        }
        for(Line main : lines){
            for(Circle cir : circles){ for(PointF p : intersectLineCircle(main, cir, false)) addUnique(out, p); }
        }
        for(int i=0;i<allAux.size();i++){
            for(int j=i+1;j<allAux.size();j++){ PointF p = intersectLines(allAux.get(i), allAux.get(j), true, true); if(p!=null) addUnique(out, p); }
        }
        return out;
    }
    private void addUnique(ArrayList<PointF> list, PointF p){ for(PointF q: list) if(Math.hypot(q.x-p.x, q.y-p.y) < 5) return; list.add(p); }
    private PointF intersectLines(Line l1, Line l2, boolean inf1, boolean inf2){ float x1=l1.a.x, y1=l1.a.y, x2=l1.b.x, y2=l1.b.y; float x3=l2.a.x, y3=l2.a.y, x4=l2.b.x, y4=l2.b.y; float den=(x1-x2)*(y3-y4)-(y1-y2)*(x3-x4); if(Math.abs(den)<0.0001f) return null; float px=((x1*y2-y1*x2)*(x3-x4)-(x1-x2)*(x3*y4-y3*x4))/den; float py=((x1*y2-y1*x2)*(y3-y4)-(y1-y2)*(x3*y4-y3*x4))/den; if(!inf1 && !onSegment(px,py,l1)) return null; if(!inf2 && !onSegment(px,py,l2)) return null; if(Math.abs(px)>20000 || Math.abs(py)>20000) return null; return new PointF(px,py); }
    private boolean onSegment(float px,float py,Line l){ float minX=Math.min(l.a.x,l.b.x)-1, maxX=Math.max(l.a.x,l.b.x)+1; float minY=Math.min(l.a.y,l.b.y)-1, maxY=Math.max(l.a.y,l.b.y)+1; return px>=minX && px<=maxX && py>=minY && py<=maxY; }
    private PointF snap(PointF p){ if(!magnetEnabled) return p; PointF best=null; float bestD=magnetRadius; for(PointF q: getAllSnapPoints()){ float d=(float)Math.hypot(q.x-p.x, q.y-p.y); if(d < bestD){ bestD=d; best=q; } } return best!=null ? best : p; }

    @Override public boolean onTouchEvent(MotionEvent e){
        float x=e.getX(), y=e.getY();
        if(stampModeForEditor && stampInsertionMode){
            if(e.getAction()==MotionEvent.ACTION_DOWN){
                pushUndoState();
                PointF w = snap(toWorld(x,y));
                setStampInsertionPoint(new PointF(w.x, w.y));
                setStampInsertionMode(false);
                invalidate();
                return true;
            }
            return true;
        }
        if(stampMode && stampTemplate!=null){
            PointF raw = toWorld(x,y);
            PointF w = snap(raw);
            if(e.getAction()==MotionEvent.ACTION_DOWN || e.getAction()==MotionEvent.ACTION_MOVE){ stampGhostPos = new PointF(w.x, w.y); invalidate(); return true; }
            if(e.getAction()==MotionEvent.ACTION_UP){ stampGhostPos = new PointF(w.x, w.y); placeStampAt(w); return true; }
            return true;
        }
        if(inParallelDrag && parallelBase!=null){ PointF w = toWorld(x,y); if(e.getAction()==MotionEvent.ACTION_DOWN || e.getAction()==MotionEvent.ACTION_MOVE){ PointF a=parallelBase.a, b=parallelBase.b; float dx=b.x-a.x, dy=b.y-a.y; float len=(float)Math.hypot(dx,dy); if(len==0) return true; float nx=-dy/len, ny=dx/len; float signed=(w.x-a.x)*nx + (w.y-a.y)*ny; float mm=Math.abs(signed)/scale; if(mm<1) mm=1; if(mm>500) mm=500; int side = signed>=0 ? -1 : 1; if(parallelListener!=null) parallelListener.onParallelDistChanged(mm, side); return true; } return true; }
        if(handMode){ if(e.getAction()==MotionEvent.ACTION_DOWN){ lastTouch.set(x,y); return true; } if(e.getAction()==MotionEvent.ACTION_MOVE){ offset.x+=x-lastTouch.x; offset.y+=y-lastTouch.y; lastTouch.set(x,y); invalidate(); return true; } return true; }

        if(tool == 6){
            PointF raw = toWorld(x, y);
            if(e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE){
                updateTrimTarget(raw);
                invalidate();
                return true;
            }
            if(e.getAction() == MotionEvent.ACTION_UP){
                updateTrimTarget(raw);
                commitTrimTarget();
                trimCrossPoint = null;
                invalidate();
                return true;
            }
            return true;
        }

        PointF raw = toWorld(x,y); PointF w = snap(raw);
        if(e.getAction()==MotionEvent.ACTION_DOWN){
            if(tool==4){ handleAuxDown(w); return true; }
            if(tool==5){
                Line found = findNearLine(w, false);
                if(found == null){ chamferSelected.clear(); invalidate(); return true; }
                if(chamferSelected.contains(found)){ chamferSelected.remove(found); invalidate(); return true; }
                if(chamferSelected.size() >= 2) chamferSelected.clear();
                chamferSelected.add(found); invalidate(); return true;
            }
            if(tool==1||tool==2||tool==3){
                if(tool==3 && circleDiameterLocked && pendingCircleDiameter>0){ circleTapDown = true; circleTapPoint = new PointF(w.x, w.y); previewCircle = new Circle(new PointF(w.x, w.y), (pendingCircleDiameter/2f)*scale); invalidate(); return true; }
                if(tool==3 && previewCircle!=null) previewCircle = null;
                start=(continueMode && lastEnd!=null && tool==1)?lastEnd:w; current=w;
                if(tool==1){ updatePlus(raw); current = new PointF(crossPoint.x, crossPoint.y); if(plusSnapX && plusSnapY && start==null) start = current; }
                if(tool==3){ if(circleDiameterLocked && pendingCircleDiameter>0){ previewCircle = new Circle(new PointF(w.x, w.y), (pendingCircleDiameter/2f)*scale); start = new PointF(w.x, w.y); current = new PointF(w.x, w.y); if(listener!=null) listener.onCirclePreview(pendingCircleDiameter); invalidate(); return true; } previewCircle = new Circle(new PointF(w.x, w.y), 0); }
                return true;
            }
            return true;
        }
        if(e.getAction()==MotionEvent.ACTION_MOVE){
            if(tool==1){ updatePlus(raw); current = new PointF(crossPoint.x, crossPoint.y); }
            else if(tool==3){ if(circleDiameterLocked && previewCircle!=null){ if(circleTapPoint!=null && Math.hypot(w.x-circleTapPoint.x, w.y-circleTapPoint.y) > 15) circleTapDown = false; previewCircle.c.set(w.x, w.y); previewCircle.r = (pendingCircleDiameter/2f)*scale; } else if(previewCircle!=null && start!=null){ previewCircle.c.set(start.x, start.y); previewCircle.r = (float)Math.hypot(w.x-start.x, w.y-start.y); if(listener!=null) listener.onCirclePreview(previewCircle.r*2/scale); } else current=w; }
            else current=w; invalidate(); return true;
        }
        if(e.getAction()==MotionEvent.ACTION_UP){
            if(tool==1){ crossPoint=null; plusSnapX=false; plusSnapY=false; }
            if(tool==1 && start!=null && current!=null){
                PointF end=current;
                if(straight){ float dx=Math.abs(end.x-start.x), dy=Math.abs(end.y-start.y); if(dx>dy) end=new PointF(end.x,start.y); else end=new PointF(start.x,end.y); }
                pushUndoState();
                lines.add(new Line(new PointF(start.x, start.y), new PointF(end.x, end.y)));
                lastEnd = end;
                if(listener!=null) listener.onLineDone((float)Math.hypot(end.x-start.x,end.y-start.y)/scale, (float)Math.toDegrees(Math.atan2(-(end.y-start.y),end.x-start.x)));
                start=null; current=null; invalidate(); return true;
            }
            if(tool==2 && start!=null && current!=null){
                float x1=Math.min(start.x,current.x), y1=Math.min(start.y,current.y);
                float x2=Math.max(start.x,current.x), y2=Math.max(start.y,current.y);
                pushUndoState();
                lines.add(new Line(new PointF(x1,y1), new PointF(x2,y1)));
                lines.add(new Line(new PointF(x2,y1), new PointF(x2,y2)));
                lines.add(new Line(new PointF(x2,y2), new PointF(x1,y2)));
                lines.add(new Line(new PointF(x1,y2), new PointF(x1,y1)));
                if(listener!=null) listener.onRectDone((x2-x1)/scale,(y2-y1)/scale);
                start=null; current=null; invalidate(); return true;
            }
            if(tool==3 && previewCircle!=null){
                if(circleDiameterLocked && circleTapDown){
                    PointF p = circleTapPoint != null ? circleTapPoint : new PointF(w.x, w.y);
                    previewCircle = null; circleTapDown = false; circleTapPoint = null; start=null; current=null;
                    placeFixedCircleAt(p); invalidate(); return true;
                }
                circleTapDown = false; circleTapPoint = null;
                pushUndoState();
                circles.add(new Circle(new PointF(previewCircle.c.x, previewCircle.c.y), previewCircle.r));
                float d = previewCircle.r*2/scale;
                previewCircle = null;
                if(listener!=null) listener.onCircleDone(d);
                start=null; current=null; invalidate(); return true;
            }
            circleTapDown = false; circleTapPoint = null; return true;
        }
        return true;
    }

    private void handleAuxDown(PointF w){
        if(auxMode==AUX_V){ pushUndoState(); auxLines.add(new Line(new PointF(w.x,-5000), new PointF(w.x,5000))); invalidate(); return; }
        if(auxMode==AUX_H){ pushUndoState(); auxLines.add(new Line(new PointF(-5000,w.y), new PointF(5000,w.y))); invalidate(); return; }
        if(auxMode==AUX_ANGLE){ pushUndoState(); double rad=Math.toRadians(auxAngle); float dx=(float)Math.cos(rad)*5000, dy=-(float)Math.sin(rad)*5000; auxLines.add(new Line(new PointF(w.x-dx,w.y-dy), new PointF(w.x+dx,w.y+dy))); invalidate(); return; }
        if(auxMode==AUX_PARALLEL){
            Line found = findNearLine(w, true);
            if(found!=null && listener!=null) listener.onAuxLineSelected(found);
            return;
        }
        if(auxMode==AUX_PERP){
            if(pendingAuxBase==null){
                Line found = findNearLine(w, true);
                if(found!=null){ pendingAuxBase=found; setSelectedBase(found); }
                return;
            } else {
                PointF a=pendingAuxBase.a, b=pendingAuxBase.b;
                float dx=b.x-a.x, dy=b.y-a.y;
                float len=(float)Math.hypot(dx,dy);
                if(len==0) return;
                pushUndoState();
                float nx=-dy/len, ny=dx/len;
                auxLines.add(new Line(new PointF(w.x-nx*5000,w.y-ny*5000), new PointF(w.x+nx*5000,w.y+ny*5000)));
                pendingAuxBase=null; clearSelectedBase(); invalidate(); return;
            }
        }
    }

    private Line findNearLine(PointF w, boolean includeAux){
        Line best=null; float bestD=45;
        for(Line l:lines){ float d=distToLine(w,l); if(d<bestD){ bestD=d; best=l; } }
        if(includeAux){
            for(Line l:auxLines){ float d=distToLine(w,l); if(d<bestD){ bestD=d; best=l; } }
        }
        return best;
    }

    private float distToLine(PointF p,Line l){ float dx=l.b.x-l.a.x, dy=l.b.y-l.a.y; float len2=dx*dx+dy*dy; if(len2==0) return (float)Math.hypot(p.x-l.a.x,p.y-l.a.y); float t=((p.x-l.a.x)*dx+(p.y-l.a.y)*dy)/len2; t=Math.max(0,Math.min(1,t)); float px=l.a.x+t*dx, py=l.a.y+t*dy; return (float)Math.hypot(p.x-px,p.y-py); }

    private void drawStampGhost(Canvas c, PointF at, Paint p){
        if(stampTemplate==null) return;
        for(Line l: stampTemplate.lines) c.drawLine(at.x+l.a.x, at.y+l.a.y, at.x+l.b.x, at.y+l.b.y, p);
        for(Circle cir: stampTemplate.circles) c.drawCircle(at.x+cir.c.x, at.y+cir.c.y, cir.r, p);
        for(Arc arc: stampTemplate.arcs){ RectF oval = new RectF(at.x+arc.c.x-arc.r, at.y+arc.c.y-arc.r, at.x+arc.c.x+arc.r, at.y+arc.c.y+arc.r); c.drawArc(oval, -arc.startDeg, -arc.sweepDeg, false, p); }
        c.drawLine(at.x-15, at.y, at.x+15, at.y, p); c.drawLine(at.x, at.y-15, at.x, at.y+15, p);
    }

    @Override protected void onDraw(Canvas c){
        super.onDraw(c); c.save(); c.translate(offset.x,offset.y);
        for(Line l:lines){
            if(trimTargetType == 1 && l == trimTargetLine && trimSegA != null && trimSegB != null){
                if(trimRemainder1 != null) c.drawLine(trimRemainder1.a.x, trimRemainder1.a.y, trimRemainder1.b.x, trimRemainder1.b.y, paint);
                if(trimHasSplit && trimRemainder2 != null) c.drawLine(trimRemainder2.a.x, trimRemainder2.a.y, trimRemainder2.b.x, trimRemainder2.b.y, paint);
                c.drawLine(trimSegA.x, trimSegA.y, trimSegB.x, trimSegB.y, selectedPaint);
            } else if(l==selectedBase) c.drawLine(l.a.x,l.a.y,l.b.x,l.b.y,selectedPaint);
            else if(chamferSelected.contains(l)) c.drawLine(l.a.x,l.a.y,l.b.x,l.b.y,selectedPaint);
            else c.drawLine(l.a.x,l.a.y,l.b.x,l.b.y,paint);
        }
        for(Line l:auxLines){
            if(l==selectedBase) c.drawLine(l.a.x,l.a.y,l.b.x,l.b.y,selectedPaint);
            else c.drawLine(l.a.x,l.a.y,l.b.x,l.b.y,auxPaint);
        }
        for(Circle cir:circles){
            if(trimTargetType == 2 && cir == trimTargetCircle){
                if(trimHighlightFullCircle){
                    c.drawCircle(cir.c.x, cir.c.y, cir.r, selectedPaint);
                } else {
                    for(Arc rem : trimCircleRemainders){
                        RectF oval = new RectF(rem.c.x-rem.r, rem.c.y-rem.r, rem.c.x+rem.r, rem.c.y+rem.r);
                        c.drawArc(oval, -rem.startDeg, -rem.sweepDeg, false, paint);
                    }
                    RectF oval = new RectF(cir.c.x-cir.r, cir.c.y-cir.r, cir.c.x+cir.r, cir.c.y+cir.r);
                    c.drawArc(oval, -trimHighlightStartDeg, -trimHighlightSweepDeg, false, selectedPaint);
                }
            } else {
                c.drawCircle(cir.c.x,cir.c.y,cir.r,paint);
            }
        }
        for(Arc arc: arcs){
            if(trimTargetType == 3 && arc == trimTargetArc){
                for(Arc rem : trimCircleRemainders){
                    RectF oval = new RectF(rem.c.x-rem.r, rem.c.y-rem.r, rem.c.x+rem.r, rem.c.y+rem.r);
                    c.drawArc(oval, -rem.startDeg, -rem.sweepDeg, false, paint);
                }
                RectF oval = new RectF(arc.c.x-arc.r, arc.c.y-arc.r, arc.c.x+arc.r, arc.c.y+arc.r);
                c.drawArc(oval, -trimHighlightStartDeg, -trimHighlightSweepDeg, false, selectedPaint);
            } else {
                RectF oval = new RectF(arc.c.x-arc.r, arc.c.y-arc.r, arc.c.x+arc.r, arc.c.y+arc.r);
                c.drawArc(oval, -arc.startDeg, -arc.sweepDeg, false, paint);
            }
        }
        if(previewCircle!=null) c.drawCircle(previewCircle.c.x, previewCircle.c.y, previewCircle.r, previewPaint);
        if(tool==5 && chamferSelected.size()==2){ ChamferGeom g = calcChamferGeom(); if(g.ok){ for(int i=0;i<2;i++){ Line l = chamferSelected.get(i); PointF t = (i==0 ? g.t1 : g.t2); float da = (float)Math.hypot(l.a.x-g.p.x, l.a.y-g.p.y); float db = (float)Math.hypot(l.b.x-g.p.x, l.b.y-g.p.y); PointF far = (da < db ? l.b : l.a); c.drawLine(far.x, far.y, t.x, t.y, previewPaint); } if(chamferRounded){ RectF oval = new RectF(g.center.x-g.radiusPx, g.center.y-g.radiusPx, g.center.x+g.radiusPx, g.center.y+g.radiusPx); float a1 = (float)Math.toDegrees(Math.atan2(-(g.t1.y - g.center.y), g.t1.x - g.center.x)); float a2 = (float)Math.toDegrees(Math.atan2(-(g.t2.y - g.center.y), g.t2.x - g.center.x)); float sweep = a2 - a1; while(sweep > 180) sweep -= 360; while(sweep < -180) sweep += 360; float midAngle = a1 + sweep/2f; double mr = Math.toRadians(midAngle); float mx = g.center.x + (float)(Math.cos(mr)*g.radiusPx); float my = g.center.y - (float)(Math.sin(mr)*g.radiusPx); if((float)Math.hypot(mx - g.p.x, my - g.p.y) > g.radiusPx * 1.5f){ if(sweep > 0) sweep = sweep - 360; else sweep = sweep + 360; } c.drawArc(oval, -a1, -sweep, false, previewPaint); } else c.drawLine(g.t1.x, g.t1.y, g.t2.x, g.t2.y, previewPaint); } }
        if(parallelPreview!=null) for(Line l:parallelPreview) c.drawLine(l.a.x,l.a.y,l.b.x,l.b.y,auxPaint);
        if(start!=null && current!=null){ if(tool==1) c.drawLine(start.x,start.y,current.x,current.y,auxPaint); if(tool==2) c.drawRect(Math.min(start.x,current.x),Math.min(start.y,current.y),Math.max(start.x,current.x),Math.max(start.y,current.y),auxPaint); if(tool==3 && previewCircle==null) c.drawCircle(start.x,start.y,(float)Math.hypot(current.x-start.x,current.y-start.y),auxPaint); }
        if(stampInsertionPoint!=null){ Paint cp = new Paint(); cp.setColor(Color.RED); cp.setStrokeWidth(3); float px=stampInsertionPoint.x, py=stampInsertionPoint.y; c.drawLine(px-20,py,px+20,py,cp); c.drawLine(px,py-20,px,py+20,cp); c.drawCircle(px,py,10,cp); }
        if(stampMode && stampTemplate!=null && stampGhostPos!=null) drawStampGhost(c, stampGhostPos, stampPaint);
        for(Line l:lines){ c.drawCircle(l.a.x,l.a.y,5,pointPaint); c.drawCircle(l.b.x,l.b.y,5,pointPaint); }
        for(PointF p: getIntersections()){ c.drawCircle(p.x,p.y,8,interPaint); c.drawCircle(p.x,p.y,4,pointPaint); }
        if(tool==1 && crossPoint!=null){ float left = -offset.x; float right = -offset.x + getWidth(); float top = -offset.y; float bottom = -offset.y + getHeight(); plusPaint.setColor(plusSnapY ? Color.parseColor("#00E676") : Color.BLUE); c.drawLine(left, crossPoint.y, right, crossPoint.y, plusPaint); plusPaint.setColor(plusSnapX ? Color.parseColor("#00E676") : Color.BLUE); c.drawLine(crossPoint.x, top, crossPoint.x, bottom, plusPaint); }
        if(tool==6 && trimCrossPoint!=null){ float left = -offset.x; float right = -offset.x + getWidth(); float top = -offset.y; float bottom = -offset.y + getHeight(); plusPaint.setColor(Color.BLUE); c.drawLine(left, trimCrossPoint.y, right, trimCrossPoint.y, plusPaint); c.drawLine(trimCrossPoint.x, top, trimCrossPoint.x, bottom, plusPaint); }
        c.restore();
    }
    public String toDXF(){ StringBuilder sb=new StringBuilder(); sb.append("0\nSECTION\n2\nENTITIES\n"); for(Line l:lines) sb.append("0\nLINE\n8\n0\n10\n").append(l.a.x/scale).append("\n20\n").append(-l.a.y/scale).append("\n11\n").append(l.b.x/scale).append("\n21\n").append(-l.b.y/scale).append("\n"); for(Circle cir:circles) sb.append("0\nCIRCLE\n8\n0\n10\n").append(cir.c.x/scale).append("\n20\n").append(-cir.c.y/scale).append("\n40\n").append(cir.r/scale).append("\n"); for(Arc arc: arcs){ float end = arc.startDeg + arc.sweepDeg; sb.append("0\nARC\n8\n0\n10\n").append(arc.c.x/scale).append("\n20\n").append(-arc.c.y/scale).append("\n40\n").append(arc.r/scale).append("\n50\n").append(arc.startDeg).append("\n51\n").append(end).append("\n"); } sb.append("0\nENDSEC\n0\nEOF\n"); return sb.toString(); }
}

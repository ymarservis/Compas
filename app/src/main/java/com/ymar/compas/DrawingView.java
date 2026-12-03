package com.ymar.compas;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.PointF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;

public class DrawingView extends View {
    public static class Line { public PointF a,b; public Line(PointF a,PointF b){this.a=a;this.b=b;} }
    public static class Circle { public PointF c; public float r; public Circle(PointF c,float r){this.c=c;this.r=r;} }
    public interface OnActionListener {
        void onLineDone(float len,float ang);
        void onRectDone(float w,float h);
        void onCircleDone(float d);
        void onAuxLineSelected(Line line);
    }
    public interface OnParallelListener { void onParallelDistChanged(float mm, int side); }
    public static final int AUX_V=0, AUX_H=1, AUX_PARALLEL=2, AUX_PERP=3, AUX_ANGLE=4;

    private Paint paint, auxPaint, selectedPaint, pointPaint, interPaint, plusPaint;
    private ArrayList<Line> lines = new ArrayList<>();
    private ArrayList<Line> auxLines = new ArrayList<>();
    private ArrayList<Circle> circles = new ArrayList<>();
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

    public DrawingView(Context c, AttributeSet a){ super(c,a); init(); }
    private void init(){
        paint=new Paint(); paint.setColor(Color.BLACK); paint.setStrokeWidth(3); paint.setStyle(Paint.Style.STROKE);
        auxPaint=new Paint(); auxPaint.setColor(Color.GRAY); auxPaint.setStrokeWidth(2); auxPaint.setStyle(Paint.Style.STROKE); auxPaint.setPathEffect(new DashPathEffect(new float[]{10,10},0));
        selectedPaint=new Paint(); selectedPaint.setColor(Color.BLUE); selectedPaint.setStrokeWidth(4); selectedPaint.setStyle(Paint.Style.STROKE);
        pointPaint=new Paint(); pointPaint.setColor(Color.RED); pointPaint.setStyle(Paint.Style.FILL);
        interPaint=new Paint(); interPaint.setColor(Color.BLUE); interPaint.setStyle(Paint.Style.FILL);
        plusPaint=new Paint(); plusPaint.setColor(Color.BLUE); plusPaint.setStrokeWidth(2); plusPaint.setStyle(Paint.Style.STROKE);
    }
    public void setOnActionListener(OnActionListener l){ listener=l; }
    public void setOnParallelListener(OnParallelListener l){ parallelListener=l; }
    public void setTool(int t){ tool=t; start=null; current=null; pendingAuxBase=null; crossPoint=null; plusSnapX=false; plusSnapY=false; invalidate(); }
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
    public void addFinalLine(Line l){ lines.add(l); }
    public void addAuxLine(Line l){ auxLines.add(l); }
    public void clearAll(){ lines.clear(); auxLines.clear(); circles.clear(); parallelPreview=null; lastEnd=null; start=null; crossPoint=null; plusSnapX=false; plusSnapY=false; clearParallelBase(); clearSelectedBase(); invalidate(); }
    public void setParallelBase(Line base){ parallelBase=base; inParallelDrag=(base!=null); }
    public void clearParallelBase(){ parallelBase=null; inParallelDrag=false; }
    public void setSelectedBase(Line b){ selectedBase=b; invalidate(); }
    public void clearSelectedBase(){ selectedBase=null; invalidate(); }

    private PointF toWorld(float x,float y){ return new PointF(x-offset.x, y-offset.y); }

    // Все точки: концы линий, углы прямоугольника, центры кругов, все пересечения
    private ArrayList<PointF> getAllSnapPoints(){
        ArrayList<PointF> pts = new ArrayList<>();
        for(Line l: lines){ pts.add(l.a); pts.add(l.b); }
        for(Circle cir: circles){ pts.add(cir.c); }
        if(lastEnd!=null) pts.add(lastEnd);
        pts.addAll(getIntersections());
        return pts;
    }

    // Плюс по осям отдельно: X от ближайшей точки по |dx|, Y от ближайшей точки по |dy|
    private void updatePlus(PointF raw){
        float px = raw.x, py = raw.y;
        plusSnapX = false; plusSnapY = false;
        if(magnetEnabled){
            float bestDx = magnetRadius, bestDy = magnetRadius;
            float snapX = raw.x, snapY = raw.y;
            for(PointF q: getAllSnapPoints()){
                float dx = Math.abs(q.x - raw.x);
                if(dx < bestDx){ bestDx = dx; snapX = q.x; plusSnapX = true; }
                float dy = Math.abs(q.y - raw.y);
                if(dy < bestDy){ bestDy = dy; snapY = q.y; plusSnapY = true; }
            }
            px = snapX; py = snapY;
        }
        crossPoint = new PointF(px, py);
    }

    public ArrayList<PointF> getIntersections(){
        ArrayList<PointF> out = new ArrayList<>();
        ArrayList<Line> allAux = new ArrayList<>();
        allAux.addAll(auxLines);
        if(parallelPreview!=null) allAux.addAll(parallelPreview);
        for(Line aux : allAux){
            for(Line main : lines){
                PointF p = intersectLines(aux, main, true, false);
                if(p!=null) addUnique(out, p);
            }
        }
        for(int i=0;i<allAux.size();i++){
            for(int j=i+1;j<allAux.size();j++){
                PointF p = intersectLines(allAux.get(i), allAux.get(j), true, true);
                if(p!=null) addUnique(out, p);
            }
        }
        return out;
    }
    private void addUnique(ArrayList<PointF> list, PointF p){
        for(PointF q: list) if(Math.hypot(q.x-p.x, q.y-p.y) < 5) return;
        list.add(p);
    }
    private PointF intersectLines(Line l1, Line l2, boolean inf1, boolean inf2){
        float x1=l1.a.x, y1=l1.a.y, x2=l1.b.x, y2=l1.b.y;
        float x3=l2.a.x, y3=l2.a.y, x4=l2.b.x, y4=l2.b.y;
        float den=(x1-x2)*(y3-y4)-(y1-y2)*(x3-x4);
        if(Math.abs(den)<0.0001f) return null;
        float px=((x1*y2-y1*x2)*(x3-x4)-(x1-x2)*(x3*y4-y3*x4))/den;
        float py=((x1*y2-y1*x2)*(y3-y4)-(y1-y2)*(x3*y4-y3*x4))/den;
        if(!inf1 && !onSegment(px,py,l1)) return null;
        if(!inf2 && !onSegment(px,py,l2)) return null;
        if(Math.abs(px)>20000 || Math.abs(py)>20000) return null;
        return new PointF(px,py);
    }
    private boolean onSegment(float px,float py,Line l){
        float minX=Math.min(l.a.x,l.b.x)-1, maxX=Math.max(l.a.x,l.b.x)+1;
        float minY=Math.min(l.a.y,l.b.y)-1, maxY=Math.max(l.a.y,l.b.y)+1;
        return px>=minX && px<=maxX && py>=minY && py<=maxY;
    }
    private PointF snap(PointF p){
        if(!magnetEnabled) return p;
        PointF best=null; float bestD=magnetRadius;
        for(PointF q: getAllSnapPoints()){
            float d=(float)Math.hypot(q.x-p.x, q.y-p.y);
            if(d < bestD){ bestD=d; best=q; }
        }
        return best!=null ? best : p;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        float x=e.getX(), y=e.getY();
        if(inParallelDrag && parallelBase!=null){
            PointF w = toWorld(x,y);
            if(e.getAction()==MotionEvent.ACTION_DOWN || e.getAction()==MotionEvent.ACTION_MOVE){
                PointF a=parallelBase.a, b=parallelBase.b;
                float dx=b.x-a.x, dy=b.y-a.y; float len=(float)Math.hypot(dx,dy);
                if(len==0) return true;
                float nx=-dy/len, ny=dx/len;
                float signed=(w.x-a.x)*nx + (w.y-a.y)*ny;
                float mm=Math.abs(signed)/scale;
                if(mm<1) mm=1; if(mm>500) mm=500;
                int side = signed>=0 ? -1 : 1;
                if(parallelListener!=null) parallelListener.onParallelDistChanged(mm, side);
                return true;
            }
            return true;
        }
        if(handMode){
            if(e.getAction()==MotionEvent.ACTION_DOWN){ lastTouch.set(x,y); return true; }
            if(e.getAction()==MotionEvent.ACTION_MOVE){ offset.x+=x-lastTouch.x; offset.y+=y-lastTouch.y; lastTouch.set(x,y); invalidate(); return true; }
            return true;
        }
        PointF raw = toWorld(x,y);
        PointF w = snap(raw);
        if(e.getAction()==MotionEvent.ACTION_DOWN){
            if(tool==4){ handleAuxDown(w); return true; }
            if(tool==1||tool==2||tool==3){
                start=(continueMode && lastEnd!=null && tool==1)?lastEnd:w;
                current=w;
                if(tool==1){
                    updatePlus(raw);
                    current = new PointF(crossPoint.x, crossPoint.y);
                    if(plusSnapX && plusSnapY && start==null) start = current;
                }
                return true;
            }
            return true;
        }
        if(e.getAction()==MotionEvent.ACTION_MOVE){
            if(tool==1){
                updatePlus(raw);
                current = new PointF(crossPoint.x, crossPoint.y);
            } else {
                current=w;
            }
            invalidate(); return true;
        }
        if(e.getAction()==MotionEvent.ACTION_UP){
            if(tool==1){ crossPoint=null; plusSnapX=false; plusSnapY=false; }
            if(tool==1 && start!=null && current!=null){
                PointF end=current;
                if(straight){ float dx=Math.abs(end.x-start.x), dy=Math.abs(end.y-start.y); if(dx>dy) end=new PointF(end.x,start.y); else end=new PointF(start.x,end.y); }
                lines.add(new Line(new PointF(start.x, start.y), new PointF(end.x, end.y)));
                lastEnd = end;
                if(listener!=null) listener.onLineDone((float)Math.hypot(end.x-start.x,end.y-start.y)/scale, (float)Math.toDegrees(Math.atan2(-(end.y-start.y),end.x-start.x)));
                start=null; current=null; invalidate(); return true;
            }
            if(tool==2 && start!=null && current!=null){
                float x1=Math.min(start.x,current.x), y1=Math.min(start.y,current.y);
                float x2=Math.max(start.x,current.x), y2=Math.max(start.y,current.y);
                lines.add(new Line(new PointF(x1,y1), new PointF(x2,y1)));
                lines.add(new Line(new PointF(x2,y1), new PointF(x2,y2)));
                lines.add(new Line(new PointF(x2,y2), new PointF(x1,y2)));
                lines.add(new Line(new PointF(x1,y2), new PointF(x1,y1)));
                if(listener!=null) listener.onRectDone((x2-x1)/scale,(y2-y1)/scale);
                start=null; current=null; invalidate(); return true;
            }
            if(tool==3 && start!=null && current!=null){
                float r=(float)Math.hypot(current.x-start.x,current.y-start.y);
                circles.add(new Circle(start,r));
                if(listener!=null) listener.onCircleDone(r*2/scale);
                start=null; current=null; invalidate(); return true;
            }
            return true;
        }
        return true;
    }
    private void handleAuxDown(PointF w){
        if(auxMode==AUX_V){ auxLines.add(new Line(new PointF(w.x,-5000), new PointF(w.x,5000))); invalidate(); return; }
        if(auxMode==AUX_H){ auxLines.add(new Line(new PointF(-5000,w.y), new PointF(5000,w.y))); invalidate(); return; }
        if(auxMode==AUX_ANGLE){
            double rad=Math.toRadians(auxAngle);
            float dx=(float)Math.cos(rad)*5000, dy=-(float)Math.sin(rad)*5000;
            auxLines.add(new Line(new PointF(w.x-dx,w.y-dy), new PointF(w.x+dx,w.y+dy))); invalidate(); return;
        }
        if(auxMode==AUX_PARALLEL || auxMode==AUX_PERP){
            if(pendingAuxBase==null){
                Line found=findNearLine(w);
                if(found!=null){ pendingAuxBase=found; if(auxMode==AUX_PARALLEL && listener!=null) listener.onAuxLineSelected(found); return; }
                return;
            } else {
                if(auxMode==AUX_PERP){
                    PointF a=pendingAuxBase.a, b=pendingAuxBase.b;
                    float dx=b.x-a.x, dy=b.y-a.y; float len=(float)Math.hypot(dx,dy); if(len==0) return;
                    float nx=-dy/len, ny=dx/len;
                    auxLines.add(new Line(new PointF(w.x-nx*5000,w.y-ny*5000), new PointF(w.x+nx*5000,w.y+ny*5000)));
                    pendingAuxBase=null; invalidate(); return;
                }
                if(auxMode==AUX_PARALLEL){
                    PointF a=pendingAuxBase.a, b=pendingAuxBase.b;
                    float dx=b.x-a.x, dy=b.y-a.y; float len=(float)Math.hypot(dx,dy); if(len==0) return;
                    float nx=-dy/len, ny=dx/len;
                    float off=(w.x-a.x)*nx+(w.y-a.y)*ny;
                    auxLines.add(new Line(new PointF(a.x+nx*off,a.y+ny*off), new PointF(b.x+nx*off,b.y+ny*off)));
                    pendingAuxBase=null; invalidate(); return;
                }
            }
        }
    }
    private Line findNearLine(PointF w){
        Line best=null; float bestD=40;
        for(Line l:lines){ float d=distToLine(w,l); if(d<bestD){ bestD=d; best=l; } }
        for(Line l:auxLines){ float d=distToLine(w,l); if(d<bestD){ bestD=d; best=l; } }
        return best;
    }
    private float distToLine(PointF p,Line l){
        float dx=l.b.x-l.a.x, dy=l.b.y-l.a.y; float len2=dx*dx+dy*dy; if(len2==0) return (float)Math.hypot(p.x-l.a.x,p.y-l.a.y);
        float t=((p.x-l.a.x)*dx+(p.y-l.a.y)*dy)/len2; t=Math.max(0,Math.min(1,t));
        float px=l.a.x+t*dx, py=l.a.y+t*dy; return (float)Math.hypot(p.x-px,p.y-py);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        c.save(); c.translate(offset.x,offset.y);
        for(Line l:lines){ if(l==selectedBase) c.drawLine(l.a.x,l.a.y,l.b.x,l.b.y,selectedPaint); else c.drawLine(l.a.x,l.a.y,l.b.x,l.b.y,paint); }
        for(Line l:auxLines) c.drawLine(l.a.x,l.a.y,l.b.x,l.b.y,auxPaint);
        for(Circle cir:circles) c.drawCircle(cir.c.x,cir.c.y,cir.r,paint);
        if(parallelPreview!=null) for(Line l:parallelPreview) c.drawLine(l.a.x,l.a.y,l.b.x,l.b.y,auxPaint);
        if(start!=null && current!=null){
            if(tool==1) c.drawLine(start.x,start.y,current.x,current.y,auxPaint);
            if(tool==2) c.drawRect(Math.min(start.x,current.x),Math.min(start.y,current.y),Math.max(start.x,current.x),Math.max(start.y,current.y),auxPaint);
            if(tool==3) c.drawCircle(start.x,start.y,(float)Math.hypot(current.x-start.x,current.y-start.y),auxPaint);
        }
        for(Line l:lines){ c.drawCircle(l.a.x,l.a.y,5,pointPaint); c.drawCircle(l.b.x,l.b.y,5,pointPaint); }
        for(PointF p: getIntersections()){ c.drawCircle(p.x,p.y,8,interPaint); c.drawCircle(p.x,p.y,4,pointPaint); }
        // Плюс по осям отдельно
        if(tool==1 && crossPoint!=null){
            float left = -offset.x;
            float right = -offset.x + getWidth();
            float top = -offset.y;
            float bottom = -offset.y + getHeight();
            // Горизонтальная линия плюса - зеленая если Y прилип
            plusPaint.setColor(plusSnapY ? Color.parseColor("#00E676") : Color.BLUE);
            c.drawLine(left, crossPoint.y, right, crossPoint.y, plusPaint);
            // Вертикальная линия плюса - зеленая если X прилип
            plusPaint.setColor(plusSnapX ? Color.parseColor("#00E676") : Color.BLUE);
            c.drawLine(crossPoint.x, top, crossPoint.x, bottom, plusPaint);
        }
        c.restore();
    }
    public String toDXF(){
        StringBuilder sb=new StringBuilder();
        sb.append("0\nSECTION\n2\nENTITIES\n");
        for(Line l:lines) sb.append("0\nLINE\n8\n0\n10\n").append(l.a.x/scale).append("\n20\n").append(-l.a.y/scale).append("\n11\n").append(l.b.x/scale).append("\n21\n").append(-l.b.y/scale).append("\n");
        for(Circle cir:circles) sb.append("0\nCIRCLE\n8\n0\n10\n").append(cir.c.x/scale).append("\n20\n").append(-cir.c.y/scale).append("\n40\n").append(cir.r/scale).append("\n");
        sb.append("0\nENDSEC\n0\nEOF\n");
        return sb.toString();
    }
}
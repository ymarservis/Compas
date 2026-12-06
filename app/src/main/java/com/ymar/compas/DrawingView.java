package com.ymar.compas;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import com.ymar.compas.tools.AuxiliaryTool;
import com.ymar.compas.tools.ChamferTool;
import com.ymar.compas.tools.CircleTool;
import com.ymar.compas.tools.EraseByIntersectionTool;
import com.ymar.compas.tools.LineTool;
import com.ymar.compas.tools.RectangleTool;
import java.util.ArrayList;
import java.util.List;

public class DrawingView extends View {
    public static class Line { public PointF a, b; public Line(PointF a, PointF b) { this.a = a; this.b = b; } }
    public static class Circle { public PointF c; public float r; public Circle(PointF c, float r) { this.c = c; this.r = r; } }
    public static class Arc { public PointF c; public float r; public float startDeg; public float sweepDeg; public Arc(PointF c, float r, float s, float sw) { this.c = c; this.r = r; this.startDeg = s; this.sweepDeg = sw; } }

    public interface OnActionListener {
        void onLineDone(float len, float ang);
        void onRectDone(float w, float h);
        void onCircleDone(float d);
        void onCirclePreview(float d);
        void onAuxLineSelected(Line line);
        void onStampPlaced();
    }

    public interface OnParallelListener {
        void onParallelDistChanged(float mm, int side);
    }

    public static final int AUX_V = 0, AUX_H = 1, AUX_PARALLEL = 2, AUX_PERP = 3, AUX_ANGLE = 4;

    private Paint paint, auxPaint, selectedPaint, pointPaint, interPaint, plusPaint, previewPaint, stampPaint;
    private final ArrayList<Line> lines = new ArrayList<>();
    private final ArrayList<Line> auxLines = new ArrayList<>();
    private final ArrayList<Circle> circles = new ArrayList<>();
    private final ArrayList<Arc> arcs = new ArrayList<>();
    private ArrayList<Line> parallelPreview;

    private OnActionListener listener;
    private OnParallelListener parallelListener;

    private int tool = 0;
    private int auxMode = AUX_V;
    private float auxDist = 30, auxAngle = 45;
    private boolean handMode = false;
    private boolean magnetEnabled = true;
    private int magnetRadius = 30;
    private float scale = 3f;

    private PointF lastEnd = null;
    private PointF offset = new PointF(0, 0);
    private PointF lastTouch = new PointF();
    private boolean inParallelDrag = false;
    private Line parallelBase = null;
    private Line selectedBase = null;
    private boolean circleDiameterLocked = false;
    private float pendingCircleDiameter = 0;

    private final GeometryHelper geometryHelper = new GeometryHelper(new GeometryHelper.Host() {
        @Override public boolean isMagnetEnabled() { return magnetEnabled; }
        @Override public int getMagnetRadius() { return magnetRadius; }
        @Override public float getScale() { return scale; }
        @Override public PointF getOffset() { return offset; }
        @Override public PointF getLastEnd() { return lastEnd; }
        @Override public List<Line> getLines() { return lines; }
        @Override public List<Line> getAuxLines() { return auxLines; }
        @Override public List<Line> getParallelPreview() { return parallelPreview; }
        @Override public List<Circle> getCircles() { return circles; }
        @Override public List<Arc> getArcs() { return arcs; }
    });

    private final StampController stampController = new StampController(new StampController.Host() {
        @Override public List<Line> getLines() { return lines; }
        @Override public List<Circle> getCircles() { return circles; }
        @Override public List<Arc> getArcs() { return arcs; }
        @Override public void clearAllGeometryAndHistory() {
            lines.clear(); auxLines.clear(); circles.clear(); arcs.clear();
            historyManager.clear();
        }
        @Override public void pushUndo() { pushUndoState(); }
        @Override public void resetToolToDefault() { setTool(0); }
        @Override public void notifyStampPlaced() {
            if (listener != null) listener.onStampPlaced();
        }
        @Override public void requestRedraw() { invalidate(); }
    });

    private final HistoryManager historyManager = new HistoryManager(new HistoryManager.Host() {
        @Override public List<Line> getLines() { return lines; }
        @Override public List<Line> getAuxLines() { return auxLines; }
        @Override public List<Circle> getCircles() { return circles; }
        @Override public List<Arc> getArcs() { return arcs; }
        @Override public List<StampController.StampInstance> getPlacedStamps() { return stampController.getPlacedStamps(); }
        @Override public PointF getStampInsertionPoint() { return stampController.getInsertionPoint(); }
        @Override public void applyRestoredState(PointF insertionPoint) {
            stampController.setInsertionPointFromHistory(insertionPoint);
            resetAllTools();
            lastEnd = lines.isEmpty() ? null : new PointF(lines.get(lines.size() - 1).b.x, lines.get(lines.size() - 1).b.y);
            invalidate();
        }
    });

    private final LineTool lineTool = new LineTool(new LineTool.Host() {
        @Override public boolean isMagnetEnabled() { return magnetEnabled; }
        @Override public int getMagnetRadius() { return magnetRadius; }
        @Override public float getScale() { return scale; }
        @Override public PointF getOffset() { return offset; }
        @Override public int getViewWidth() { return getWidth(); }
        @Override public int getViewHeight() { return getHeight(); }
        @Override public Paint getAuxPaint() { return auxPaint; }
        @Override public Paint getPlusPaint() { return plusPaint; }
        @Override public PointF getLastEnd() { return lastEnd; }
        @Override public void setLastEnd(PointF end) { lastEnd = end; }
        @Override public PointF snapPoint(PointF raw) { return geometryHelper.snap(raw); }
        @Override public PointF findBestSnapX(float rawX, float maxDist) { return geometryHelper.findBestSnapX(rawX, maxDist); }
        @Override public PointF findBestSnapY(float rawY, float maxDist) { return geometryHelper.findBestSnapY(rawY, maxDist); }
        @Override public void pushUndo() { pushUndoState(); }
        @Override public void addLine(Line line) { lines.add(line); }
        @Override public void notifyLineDone(float lenMm, float angleDeg) {
            if (listener != null) listener.onLineDone(lenMm, angleDeg);
        }
        @Override public void requestRedraw() { invalidate(); }
    });

    private final RectangleTool rectangleTool = new RectangleTool(new RectangleTool.Host() {
        @Override public float getScale() { return scale; }
        @Override public Paint getAuxPaint() { return auxPaint; }
        @Override public void pushUndo() { pushUndoState(); }
        @Override public void addLine(Line line) { lines.add(line); }
        @Override public void notifyRectDone(float widthMm, float heightMm) {
            if (listener != null) listener.onRectDone(widthMm, heightMm);
        }
        @Override public void requestRedraw() { invalidate(); }
    });

    private final CircleTool circleTool = new CircleTool(new CircleTool.Host() {
        @Override public float getScale() { return scale; }
        @Override public Paint getAuxPaint() { return auxPaint; }
        @Override public Paint getPreviewPaint() { return previewPaint; }
        @Override public boolean isDiameterLocked() { return circleDiameterLocked; }
        @Override public void setDiameterLocked(boolean locked) { circleDiameterLocked = locked; }
        @Override public float getPendingDiameter() { return pendingCircleDiameter; }
        @Override public void setPendingDiameter(float d) { pendingCircleDiameter = d; }
        @Override public void pushUndo() { pushUndoState(); }
        @Override public void addCircle(Circle circle) { circles.add(circle); }
        @Override public void notifyCircleDone(float diamMm) {
            if (listener != null) listener.onCircleDone(diamMm);
        }
        @Override public void notifyCirclePreview(float diamMm) {
            if (listener != null) listener.onCirclePreview(diamMm);
        }
        @Override public void requestRedraw() { invalidate(); }
    });

    private final AuxiliaryTool auxiliaryTool = new AuxiliaryTool(new AuxiliaryTool.Host() {
        @Override public int getAuxMode() { return auxMode; }
        @Override public float getAuxAngle() { return auxAngle; }
        @Override public Line findNearLine(PointF worldPoint, boolean includeAux) { return geometryHelper.findNearLine(worldPoint, includeAux); }
        @Override public void setSelectedBase(Line line) { DrawingView.this.setSelectedBase(line); }
        @Override public void clearSelectedBase() { DrawingView.this.clearSelectedBase(); }
        @Override public void pushUndo() { pushUndoState(); }
        @Override public void addAuxLine(Line line) { auxLines.add(line); }
        @Override public void notifyAuxLineSelected(Line line) {
            if (listener != null) listener.onAuxLineSelected(line);
        }
        @Override public void requestRedraw() { invalidate(); }
    });

    private final ChamferTool chamferTool = new ChamferTool(new ChamferTool.Host() {
        @Override public float getScale() { return scale; }
        @Override public Paint getPreviewPaint() { return previewPaint; }
        @Override public Line findNearLine(PointF worldPoint, boolean includeAux) { return geometryHelper.findNearLine(worldPoint, includeAux); }
        @Override public PointF intersectLines(Line l1, Line l2, boolean inf1, boolean inf2) { return geometryHelper.intersectLines(l1, l2, inf1, inf2); }
        @Override public void pushUndo() { pushUndoState(); }
        @Override public void addLine(Line line) { lines.add(line); }
        @Override public void addArc(Arc arc) { arcs.add(arc); }
        @Override public void requestRedraw() { invalidate(); }
    });

    private final EraseByIntersectionTool eraseByIntersectionTool = new EraseByIntersectionTool(new EraseByIntersectionTool.Host() {
        @Override public PointF getOffset() { return offset; }
        @Override public int getViewWidth() { return getWidth(); }
        @Override public int getViewHeight() { return getHeight(); }
        @Override public Paint getPaint() { return paint; }
        @Override public Paint getSelectedPaint() { return selectedPaint; }
        @Override public Paint getPlusPaint() { return plusPaint; }
        @Override public List<Line> getLines() { return lines; }
        @Override public List<Line> getAuxLines() { return auxLines; }
        @Override public List<Circle> getCircles() { return circles; }
        @Override public List<Arc> getArcs() { return arcs; }
        @Override public float distToLine(PointF p, Line l) { return geometryHelper.distToLine(p, l); }
        @Override public PointF intersectLines(Line l1, Line l2, boolean inf1, boolean inf2) { return geometryHelper.intersectLines(l1, l2, inf1, inf2); }
        @Override public void pushUndo() { pushUndoState(); }
        @Override public void performHaptic(int feedbackConstant) { performHapticFeedback(feedbackConstant); }
        @Override public void requestRedraw() { invalidate(); }
    });

    public DrawingView(Context c, AttributeSet a) {
        super(c, a);
        init();
    }

    private void init() {
        paint = new Paint(); paint.setColor(Color.BLACK); paint.setStrokeWidth(3); paint.setStyle(Paint.Style.STROKE);
        auxPaint = new Paint(); auxPaint.setColor(Color.GRAY); auxPaint.setStrokeWidth(2); auxPaint.setStyle(Paint.Style.STROKE); auxPaint.setPathEffect(new DashPathEffect(new float[]{10, 10}, 0));
        selectedPaint = new Paint(); selectedPaint.setColor(Color.BLUE); selectedPaint.setStrokeWidth(4); selectedPaint.setStyle(Paint.Style.STROKE);
        pointPaint = new Paint(); pointPaint.setColor(Color.RED); pointPaint.setStyle(Paint.Style.FILL);
        interPaint = new Paint(); interPaint.setColor(Color.BLUE); interPaint.setStyle(Paint.Style.FILL);
        plusPaint = new Paint(); plusPaint.setColor(Color.BLUE); plusPaint.setStrokeWidth(2); plusPaint.setStyle(Paint.Style.STROKE);
        previewPaint = new Paint(); previewPaint.setColor(Color.parseColor("#00B0FF")); previewPaint.setStrokeWidth(3); previewPaint.setStyle(Paint.Style.STROKE); previewPaint.setPathEffect(new DashPathEffect(new float[]{12, 8}, 0));
        stampPaint = new Paint(); stampPaint.setColor(Color.parseColor("#2962FF")); stampPaint.setStrokeWidth(3); stampPaint.setStyle(Paint.Style.STROKE); stampPaint.setAlpha(140);
    }

    private void resetAllTools() {
        lineTool.reset();
        rectangleTool.reset();
        circleTool.reset();
        auxiliaryTool.reset();
        chamferTool.reset();
        eraseByIntersectionTool.reset();
    }

    public void pushUndoState() { historyManager.pushUndoState(); }
    public boolean undo() { return historyManager.undo(); }
    public boolean redo() { return historyManager.redo(); }

    public void setOnActionListener(OnActionListener l) { listener = l; }
    public void setOnParallelListener(OnParallelListener l) { parallelListener = l; }

    public void setTool(int t) {
        tool = t;
        lineTool.reset();
        rectangleTool.reset();
        circleTool.reset();
        auxiliaryTool.reset();
        if (t != 5) chamferTool.reset();
        if (t != 6) eraseByIntersectionTool.reset();
        invalidate();
    }

    public void setHandMode(boolean h) { handMode = h; }
    public boolean isHandMode() { return handMode; }
    public void setStraight(boolean b) { lineTool.setStraight(b); }
    public void setContinueMode(boolean b) { lineTool.setContinueMode(b); }
    public void setAuxMode(int m) { auxMode = m; auxiliaryTool.onModeChanged(); }
    public void setAuxDist(float d) { auxDist = d; }
    public void setAuxAngle(float a) { auxAngle = a; }
    public void setMagnetEnabled(boolean e) { magnetEnabled = e; }
    public void setMagnetRadius(int r) { magnetRadius = r; }
    public float getScale() { return scale; }
    public void setParallelPreview(ArrayList<Line> l) { parallelPreview = l; }
    public void addFinalLine(Line l) { pushUndoState(); lines.add(l); }
    public void addAuxLine(Line l) { pushUndoState(); auxLines.add(l); }

    public void setTrimSnapRadius(int r) { eraseByIntersectionTool.setSnapRadius(r); }
    public void setTrimTouchOffsetY(int off) { eraseByIntersectionTool.setTouchOffsetY(off); }

    public void clearAll() {
        pushUndoState();
        lines.clear(); auxLines.clear(); circles.clear(); arcs.clear();
        stampController.getPlacedStamps().clear();
        parallelPreview = null; lastEnd = null;
        resetAllTools();
        clearParallelBase(); clearSelectedBase();
        stampController.clearSessionData();
        invalidate();
    }

    public void setParallelBase(Line base) { parallelBase = base; inParallelDrag = (base != null); }
    public void clearParallelBase() { parallelBase = null; inParallelDrag = false; }
    public void setSelectedBase(Line b) { selectedBase = b; invalidate(); }
    public void clearSelectedBase() { selectedBase = null; invalidate(); }
    public void setCircleDiameterLocked(boolean locked) { circleDiameterLocked = locked; }
    public boolean isCircleDiameterLocked() { return circleDiameterLocked; }
    public void setPendingCircleDiameter(float d) { pendingCircleDiameter = d; }
    public boolean hasPreviewCircle() { return circleTool.hasPreview(); }
    public float getPreviewCircleDiameter() { return circleTool.getPreviewDiameter(); }
    public void setPreviewCircleDiameter(float diamMm) { circleTool.setPreviewDiameter(diamMm); }
    public void commitPreviewCircle() { circleTool.commitPreview(); }
    public void cancelPreviewCircle() { circleTool.cancelPreview(); }
    public void placeFixedCircleAt(PointF w) { circleTool.placeFixedAt(w); }
    public void setChamferSize(float mm) { chamferTool.setSize(mm); }
    public void setChamferRounded(boolean r) { chamferTool.setRounded(r); }
    public int getChamferSelectedCount() { return chamferTool.getSelectedCount(); }
    public void clearChamferSelection() { chamferTool.clearSelection(); }
    public boolean applyChamfer() { return chamferTool.apply(); }

    public void setStampModeForEditor(boolean b) { stampController.setModeForEditor(b); }
    public void setStampInsertionMode(boolean b) { stampController.setInsertionMode(b); }
    public boolean isStampInsertionMode() { return stampController.isInsertionMode(); }
    public PointF getStampInsertionPoint() { return stampController.getInsertionPoint(); }
    public void setStampInsertionPoint(PointF p) { stampController.setInsertionPoint(p); }
    public void loadSessionIntoEditor() { stampController.loadSessionIntoEditor(); }
    public StampController.StampTemplate buildStampTemplate() { return stampController.buildTemplate(); }
    public void setStampTemplate(StampController.StampTemplate t) { stampController.setTemplate(t); }
    public void enterStampMode(StampController.StampTemplate t) { stampController.enterStampMode(t); }
    public void exitStampMode() { stampController.exitStampMode(); }
    public boolean isStampMode() { return stampController.isStampMode(); }
    public void placeStampAt(PointF at) { stampController.placeStampAt(at); }
    public void replaceAllStamps(StampController.StampTemplate newTemplate) { stampController.replaceAllStamps(newTemplate); }
    public static String stampToString(StampController.StampTemplate t) { return StampController.stampToString(t); }
    public static StampController.StampTemplate stampFromString(String s) { return StampController.stampFromString(s); }

    public void updateLastLine(float lenMm, float angDeg) {
        if (lines.isEmpty()) return;
        Line last = lines.get(lines.size() - 1);
        PointF s = last.a;
        double rad = Math.toRadians(angDeg);
        float lenPx = lenMm * scale;
        float ex = s.x + (float) (Math.cos(rad) * lenPx);
        float ey = s.y - (float) (Math.sin(rad) * lenPx);
        last.b.set(ex, ey);
        lastEnd = new PointF(ex, ey);
        invalidate();
    }

    public void updateLastRect(float wMm, float hMm) {
        if (lines.size() < 4) return;
        PointF s = lines.get(lines.size() - 4).a;
        float wPx = wMm * scale, hPx = hMm * scale;
        lines.get(lines.size() - 4).a.set(s.x, s.y); lines.get(lines.size() - 4).b.set(s.x + wPx, s.y);
        lines.get(lines.size() - 3).a.set(s.x + wPx, s.y); lines.get(lines.size() - 3).b.set(s.x + wPx, s.y + hPx);
        lines.get(lines.size() - 2).a.set(s.x + wPx, s.y + hPx); lines.get(lines.size() - 2).b.set(s.x, s.y + hPx);
        lines.get(lines.size() - 1).a.set(s.x, s.y + hPx); lines.get(lines.size() - 1).b.set(s.x, s.y);
        invalidate();
    }

    public void updateLastCircle(float diamMm) {
        if (circles.isEmpty()) return;
        circles.get(circles.size() - 1).r = (diamMm / 2f) * scale;
        invalidate();
    }

    public ArrayList<PointF> getIntersections() { return geometryHelper.getIntersections(); }
    public String toDXF() { return geometryHelper.toDXF(); }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        if (stampController.isModeForEditor() && stampController.isInsertionMode()) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                pushUndoState();
                PointF w = geometryHelper.snap(geometryHelper.toWorld(x, y));
                stampController.setInsertionPoint(new PointF(w.x, w.y));
                stampController.setInsertionMode(false);
                invalidate();
            }
            return true;
        }
        if (stampController.hasActiveTemplate()) {
            PointF w = geometryHelper.snap(geometryHelper.toWorld(x, y));
            if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE) {
                stampController.updateGhostPos(w);
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_UP) {
                stampController.updateGhostPos(w);
                stampController.placeStampAt(w);
                return true;
            }
            return true;
        }
        if (inParallelDrag && parallelBase != null) {
            PointF w = geometryHelper.toWorld(x, y);
            if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE) {
                PointF a = parallelBase.a, b = parallelBase.b;
                float dx = b.x - a.x, dy = b.y - a.y;
                float len = (float) Math.hypot(dx, dy);
                if (len == 0) return true;
                float nx = -dy / len, ny = dx / len;
                float signed = (w.x - a.x) * nx + (w.y - a.y) * ny;
                float mm = Math.abs(signed) / scale;
                if (mm < 1) mm = 1;
                if (mm > 500) mm = 500;
                int side = signed >= 0 ? -1 : 1;
                if (parallelListener != null) parallelListener.onParallelDistChanged(mm, side);
            }
            return true;
        }
        if (handMode) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                lastTouch.set(x, y);
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_MOVE) {
                offset.x += x - lastTouch.x;
                offset.y += y - lastTouch.y;
                lastTouch.set(x, y);
                invalidate();
                return true;
            }
            return true;
        }

        PointF raw = geometryHelper.toWorld(x, y);
        PointF w = geometryHelper.snap(raw);
        if (tool == lineTool.getId()) return lineTool.onTouch(e, raw, w);
        if (tool == rectangleTool.getId()) return rectangleTool.onTouch(e, raw, w);
        if (tool == circleTool.getId()) return circleTool.onTouch(e, raw, w);
        if (tool == auxiliaryTool.getId()) return auxiliaryTool.onTouch(e, raw, w);
        if (tool == chamferTool.getId()) return chamferTool.onTouch(e, raw, w);
        if (tool == eraseByIntersectionTool.getId()) return eraseByIntersectionTool.onTouch(e, raw, w);
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        c.save();
        c.translate(offset.x, offset.y);

        for (Line l : lines) {
            boolean extraSelected = (l == selectedBase) || chamferTool.isSelected(l);
            if (!eraseByIntersectionTool.drawLine(c, l, paint, selectedPaint, extraSelected)) {
                c.drawLine(l.a.x, l.a.y, l.b.x, l.b.y, paint);
            }
        }
        for (Line l : auxLines) {
            if (l == selectedBase) c.drawLine(l.a.x, l.a.y, l.b.x, l.b.y, selectedPaint);
            else c.drawLine(l.a.x, l.a.y, l.b.x, l.b.y, auxPaint);
        }
        for (Circle cir : circles) {
            if (!eraseByIntersectionTool.drawCircle(c, cir, paint, selectedPaint)) {
                c.drawCircle(cir.c.x, cir.c.y, cir.r, paint);
            }
        }
        for (Arc arc : arcs) {
            if (!eraseByIntersectionTool.drawArc(c, arc, paint, selectedPaint)) {
                RectF oval = new RectF(arc.c.x - arc.r, arc.c.y - arc.r, arc.c.x + arc.r, arc.c.y + arc.r);
                c.drawArc(oval, -arc.startDeg, -arc.sweepDeg, false, paint);
            }
        }
        if (parallelPreview != null) {
            for (Line l : parallelPreview) c.drawLine(l.a.x, l.a.y, l.b.x, l.b.y, auxPaint);
        }

        if (tool == lineTool.getId()) lineTool.onDraw(c);
        if (tool == rectangleTool.getId()) rectangleTool.onDraw(c);
        if (tool == circleTool.getId()) circleTool.onDraw(c);
        if (tool == auxiliaryTool.getId()) auxiliaryTool.onDraw(c);
        if (tool == chamferTool.getId()) chamferTool.onDraw(c);

        stampController.drawOverlay(c, stampPaint);

        for (Line l : lines) {
            c.drawCircle(l.a.x, l.a.y, 5, pointPaint);
            c.drawCircle(l.b.x, l.b.y, 5, pointPaint);
        }
        for (PointF p : getIntersections()) {
            c.drawCircle(p.x, p.y, 8, interPaint);
            c.drawCircle(p.x, p.y, 4, pointPaint);
        }

        if (tool == eraseByIntersectionTool.getId()) eraseByIntersectionTool.onDraw(c);
        c.restore();
    }
}

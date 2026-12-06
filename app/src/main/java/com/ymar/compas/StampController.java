package com.ymar.compas;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.RectF;
import java.util.ArrayList;
import java.util.List;

public class StampController {

    public static class StampTemplate {
        public ArrayList<DrawingView.Line> lines = new ArrayList<>();
        public ArrayList<DrawingView.Circle> circles = new ArrayList<>();
        public ArrayList<DrawingView.Arc> arcs = new ArrayList<>();
        public PointF insertion = new PointF(0f, 0f);

        public boolean isEmpty() {
            return lines.isEmpty() && circles.isEmpty() && arcs.isEmpty();
        }
    }

    public static class StampInstance {
        public PointF pos;
        public ArrayList<DrawingView.Line> lines = new ArrayList<>();
        public ArrayList<DrawingView.Circle> circles = new ArrayList<>();
        public ArrayList<DrawingView.Arc> arcs = new ArrayList<>();
    }

    public interface Host {
        List<DrawingView.Line> getLines();
        List<DrawingView.Circle> getCircles();
        List<DrawingView.Arc> getArcs();
        void clearAllGeometryAndHistory();
        void pushUndo();
        void resetToolToDefault();
        void notifyStampPlaced();
        void requestRedraw();
    }

    private static StampTemplate sessionDraftTemplate = null;
    private static PointF sessionInsertionPoint = null;

    private final Host host;
    private final ArrayList<StampInstance> placedStamps = new ArrayList<>();
    private StampTemplate stampTemplate = null;
    private boolean stampMode = false;
    private PointF stampGhostPos = null;
    private boolean insertionMode = false;
    private PointF insertionPoint = null;
    private boolean modeForEditor = false;

    public StampController(Host host) {
        this.host = host;
    }

    public ArrayList<StampInstance> getPlacedStamps() {
        return placedStamps;
    }

    public void setModeForEditor(boolean b) {
        modeForEditor = b;
    }

    public boolean isModeForEditor() {
        return modeForEditor;
    }

    public void setInsertionMode(boolean b) {
        insertionMode = b;
        host.requestRedraw();
    }

    public boolean isInsertionMode() {
        return insertionMode;
    }

    public PointF getInsertionPoint() {
        return insertionPoint;
    }

    public void setInsertionPoint(PointF p) {
        insertionPoint = p;
        if (p != null) {
            sessionInsertionPoint = new PointF(p.x, p.y);
        }
        host.requestRedraw();
    }

    public void setInsertionPointFromHistory(PointF p) {
        insertionPoint = p;
        if (modeForEditor) {
            sessionInsertionPoint = p != null ? new PointF(p.x, p.y) : null;
        }
    }

    public void clearSessionData() {
        if (modeForEditor) {
            insertionPoint = null;
            sessionDraftTemplate = null;
            sessionInsertionPoint = null;
        }
    }

    public void loadSessionIntoEditor() {
        host.clearAllGeometryAndHistory();
        placedStamps.clear();
        if (sessionInsertionPoint != null) {
            insertionPoint = new PointF(sessionInsertionPoint.x, sessionInsertionPoint.y);
        }
        if (sessionDraftTemplate != null && !sessionDraftTemplate.isEmpty()) {
            PointF ins = insertionPoint != null ? insertionPoint : new PointF(0f, 0f);
            List<DrawingView.Line> lines = host.getLines();
            List<DrawingView.Circle> circles = host.getCircles();
            List<DrawingView.Arc> arcs = host.getArcs();
            for (DrawingView.Line l : sessionDraftTemplate.lines) {
                lines.add(new DrawingView.Line(new PointF(l.a.x + ins.x, l.a.y + ins.y), new PointF(l.b.x + ins.x, l.b.y + ins.y)));
            }
            for (DrawingView.Circle c : sessionDraftTemplate.circles) {
                circles.add(new DrawingView.Circle(new PointF(c.c.x + ins.x, c.c.y + ins.y), c.r));
            }
            for (DrawingView.Arc a : sessionDraftTemplate.arcs) {
                arcs.add(new DrawingView.Arc(new PointF(a.c.x + ins.x, a.c.y + ins.y), a.r, a.startDeg, a.sweepDeg));
            }
        }
        host.requestRedraw();
    }

    public StampTemplate buildTemplate() {
        StampTemplate t = new StampTemplate();
        PointF ins = insertionPoint != null ? insertionPoint : new PointF(0f, 0f);
        t.insertion = new PointF(0f, 0f);
        for (DrawingView.Line l : host.getLines()) {
            t.lines.add(new DrawingView.Line(new PointF(l.a.x - ins.x, l.a.y - ins.y), new PointF(l.b.x - ins.x, l.b.y - ins.y)));
        }
        for (DrawingView.Circle c : host.getCircles()) {
            t.circles.add(new DrawingView.Circle(new PointF(c.c.x - ins.x, c.c.y - ins.y), c.r));
        }
        for (DrawingView.Arc a : host.getArcs()) {
            t.arcs.add(new DrawingView.Arc(new PointF(a.c.x - ins.x, a.c.y - ins.y), a.r, a.startDeg, a.sweepDeg));
        }
        sessionDraftTemplate = copyTemplate(t);
        sessionInsertionPoint = new PointF(ins.x, ins.y);
        return t;
    }

    private StampTemplate copyTemplate(StampTemplate src) {
        StampTemplate dst = new StampTemplate();
        if (src == null) return dst;
        dst.insertion = new PointF(src.insertion.x, src.insertion.y);
        for (DrawingView.Line l : src.lines) {
            dst.lines.add(new DrawingView.Line(new PointF(l.a.x, l.a.y), new PointF(l.b.x, l.b.y)));
        }
        for (DrawingView.Circle c : src.circles) {
            dst.circles.add(new DrawingView.Circle(new PointF(c.c.x, c.c.y), c.r));
        }
        for (DrawingView.Arc a : src.arcs) {
            dst.arcs.add(new DrawingView.Arc(new PointF(a.c.x, a.c.y), a.r, a.startDeg, a.sweepDeg));
        }
        return dst;
    }

    public void setTemplate(StampTemplate t) {
        stampTemplate = t;
    }

    public void enterStampMode(StampTemplate t) {
        stampTemplate = t;
        stampMode = true;
        stampGhostPos = null;
        host.resetToolToDefault();
        host.requestRedraw();
    }

    public void exitStampMode() {
        stampMode = false;
        stampGhostPos = null;
        host.requestRedraw();
    }

    public boolean isStampMode() {
        return stampMode;
    }

    public boolean hasActiveTemplate() {
        return stampMode && stampTemplate != null;
    }

    public void updateGhostPos(PointF worldPos) {
        stampGhostPos = worldPos != null ? new PointF(worldPos.x, worldPos.y) : null;
        host.requestRedraw();
    }

    public void placeStampAt(PointF at) {
        if (stampTemplate == null || at == null) return;
        host.pushUndo();
        StampInstance inst = new StampInstance();
        inst.pos = new PointF(at.x, at.y);
        List<DrawingView.Line> lines = host.getLines();
        List<DrawingView.Circle> circles = host.getCircles();
        List<DrawingView.Arc> arcs = host.getArcs();

        for (DrawingView.Line l : stampTemplate.lines) {
            DrawingView.Line nl = new DrawingView.Line(new PointF(at.x + l.a.x, at.y + l.a.y), new PointF(at.x + l.b.x, at.y + l.b.y));
            lines.add(nl);
            inst.lines.add(nl);
        }
        for (DrawingView.Circle c : stampTemplate.circles) {
            DrawingView.Circle nc = new DrawingView.Circle(new PointF(at.x + c.c.x, at.y + c.c.y), c.r);
            circles.add(nc);
            inst.circles.add(nc);
        }
        for (DrawingView.Arc a : stampTemplate.arcs) {
            DrawingView.Arc na = new DrawingView.Arc(new PointF(at.x + a.c.x, at.y + a.c.y), a.r, a.startDeg, a.sweepDeg);
            arcs.add(na);
            inst.arcs.add(na);
        }
        placedStamps.add(inst);
        host.requestRedraw();
        host.notifyStampPlaced();
    }

    public void replaceAllStamps(StampTemplate newTemplate) {
        if (newTemplate == null || placedStamps.isEmpty()) return;
        host.pushUndo();
        List<DrawingView.Line> lines = host.getLines();
        List<DrawingView.Circle> circles = host.getCircles();
        List<DrawingView.Arc> arcs = host.getArcs();

        for (StampInstance inst : placedStamps) {
            lines.removeAll(inst.lines);
            circles.removeAll(inst.circles);
            arcs.removeAll(inst.arcs);
            inst.lines.clear();
            inst.circles.clear();
            inst.arcs.clear();

            PointF at = inst.pos;
            for (DrawingView.Line l : newTemplate.lines) {
                DrawingView.Line nl = new DrawingView.Line(new PointF(at.x + l.a.x, at.y + l.a.y), new PointF(at.x + l.b.x, at.y + l.b.y));
                lines.add(nl);
                inst.lines.add(nl);
            }
            for (DrawingView.Circle c : newTemplate.circles) {
                DrawingView.Circle nc = new DrawingView.Circle(new PointF(at.x + c.c.x, at.y + c.c.y), c.r);
                circles.add(nc);
                inst.circles.add(nc);
            }
            for (DrawingView.Arc a : newTemplate.arcs) {
                DrawingView.Arc na = new DrawingView.Arc(new PointF(at.x + a.c.x, at.y + a.c.y), a.r, a.startDeg, a.sweepDeg);
                arcs.add(na);
                inst.arcs.add(na);
            }
        }
        host.requestRedraw();
    }

    public static String stampToString(StampTemplate t) {
        StringBuilder sb = new StringBuilder();
        for (DrawingView.Line l : t.lines) {
            sb.append("L,").append(l.a.x).append(",").append(l.a.y).append(",").append(l.b.x).append(",").append(l.b.y).append(";");
        }
        for (DrawingView.Circle c : t.circles) {
            sb.append("C,").append(c.c.x).append(",").append(c.c.y).append(",").append(c.r).append(";");
        }
        for (DrawingView.Arc a : t.arcs) {
            sb.append("A,").append(a.c.x).append(",").append(a.c.y).append(",").append(a.r).append(",").append(a.startDeg).append(",").append(a.sweepDeg).append(";");
        }
        return sb.toString();
    }

    public static StampTemplate stampFromString(String s) {
        StampTemplate t = new StampTemplate();
        if (s == null || s.isEmpty()) return t;
        String[] parts = s.split(";");
        for (String p : parts) {
            if (p.isEmpty()) continue;
            String[] v = p.split(",");
            try {
                if (v[0].equals("L")) {
                    t.lines.add(new DrawingView.Line(
                            new PointF(Float.parseFloat(v[1]), Float.parseFloat(v[2])),
                            new PointF(Float.parseFloat(v[3]), Float.parseFloat(v[4]))
                    ));
                }
                if (v[0].equals("C")) {
                    t.circles.add(new DrawingView.Circle(
                            new PointF(Float.parseFloat(v[1]), Float.parseFloat(v[2])),
                            Float.parseFloat(v[3])
                    ));
                }
                if (v[0].equals("A")) {
                    t.arcs.add(new DrawingView.Arc(
                            new PointF(Float.parseFloat(v[1]), Float.parseFloat(v[2])),
                            Float.parseFloat(v[3]),
                            Float.parseFloat(v[4]),
                            Float.parseFloat(v[5])
                    ));
                }
            } catch (Exception ignored) {
            }
        }
        return t;
    }

    public void drawOverlay(Canvas c, Paint stampPaint) {
        if (insertionPoint != null) {
            Paint cp = new Paint();
            cp.setColor(Color.RED);
            cp.setStrokeWidth(3);
            float px = insertionPoint.x;
            float py = insertionPoint.y;
            c.drawLine(px - 20, py, px + 20, py, cp);
            c.drawLine(px, py - 20, px, py + 20, cp);
            c.drawCircle(px, py, 10, cp);
        }
        if (stampMode && stampTemplate != null && stampGhostPos != null) {
            drawStampGhost(c, stampGhostPos, stampPaint);
        }
    }

    private void drawStampGhost(Canvas c, PointF at, Paint p) {
        if (stampTemplate == null) return;
        for (DrawingView.Line l : stampTemplate.lines) {
            c.drawLine(at.x + l.a.x, at.y + l.a.y, at.x + l.b.x, at.y + l.b.y, p);
        }
        for (DrawingView.Circle cir : stampTemplate.circles) {
            c.drawCircle(at.x + cir.c.x, at.y + cir.c.y, cir.r, p);
        }
        for (DrawingView.Arc arc : stampTemplate.arcs) {
            RectF oval = new RectF(at.x + arc.c.x - arc.r, at.y + arc.c.y - arc.r, at.x + arc.c.x + arc.r, at.y + arc.c.y + arc.r);
            c.drawArc(oval, -arc.startDeg, -arc.sweepDeg, false, p);
        }
        c.drawLine(at.x - 15, at.y, at.x + 15, at.y, p);
        c.drawLine(at.x, at.y - 15, at.x, at.y + 15, p);
    }
}

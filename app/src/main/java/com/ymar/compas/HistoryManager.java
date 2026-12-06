package com.ymar.compas;

import android.graphics.PointF;
import java.util.ArrayList;
import java.util.List;
import java.util.Stack;

public class HistoryManager {

    public interface Host {
        List<DrawingView.Line> getLines();
        List<DrawingView.Line> getAuxLines();
        List<DrawingView.Circle> getCircles();
        List<DrawingView.Arc> getArcs();
        List<StampController.StampInstance> getPlacedStamps();
        PointF getStampInsertionPoint();
        void applyRestoredState(PointF insertionPoint);
    }

    private static class Snapshot {
        final ArrayList<DrawingView.Line> lines = new ArrayList<>();
        final ArrayList<DrawingView.Line> auxLines = new ArrayList<>();
        final ArrayList<DrawingView.Circle> circles = new ArrayList<>();
        final ArrayList<DrawingView.Arc> arcs = new ArrayList<>();
        final ArrayList<StampController.StampInstance> stamps = new ArrayList<>();
        PointF insertionPoint = null;
    }

    private final Host host;
    private final Stack<Snapshot> undoStack = new Stack<>();
    private final Stack<Snapshot> redoStack = new Stack<>();

    public HistoryManager(Host host) {
        this.host = host;
    }

    public void clear() {
        undoStack.clear();
        redoStack.clear();
    }

    private Snapshot takeSnapshot() {
        Snapshot s = new Snapshot();
        List<DrawingView.Line> lines = host.getLines();
        List<DrawingView.Line> auxLines = host.getAuxLines();
        List<DrawingView.Circle> circles = host.getCircles();
        List<DrawingView.Arc> arcs = host.getArcs();
        List<StampController.StampInstance> placedStamps = host.getPlacedStamps();

        for (DrawingView.Line l : lines) {
            s.lines.add(new DrawingView.Line(new PointF(l.a.x, l.a.y), new PointF(l.b.x, l.b.y)));
        }
        for (DrawingView.Line l : auxLines) {
            s.auxLines.add(new DrawingView.Line(new PointF(l.a.x, l.a.y), new PointF(l.b.x, l.b.y)));
        }
        for (DrawingView.Circle c : circles) {
            s.circles.add(new DrawingView.Circle(new PointF(c.c.x, c.c.y), c.r));
        }
        for (DrawingView.Arc a : arcs) {
            s.arcs.add(new DrawingView.Arc(new PointF(a.c.x, a.c.y), a.r, a.startDeg, a.sweepDeg));
        }
        for (StampController.StampInstance inst : placedStamps) {
            StampController.StampInstance copy = new StampController.StampInstance();
            copy.pos = new PointF(inst.pos.x, inst.pos.y);
            for (DrawingView.Line l : inst.lines) {
                int idx = lines.indexOf(l);
                if (idx != -1) copy.lines.add(s.lines.get(idx));
            }
            for (DrawingView.Circle c : inst.circles) {
                int idx = circles.indexOf(c);
                if (idx != -1) copy.circles.add(s.circles.get(idx));
            }
            for (DrawingView.Arc a : inst.arcs) {
                int idx = arcs.indexOf(a);
                if (idx != -1) copy.arcs.add(s.arcs.get(idx));
            }
            s.stamps.add(copy);
        }

        PointF ins = host.getStampInsertionPoint();
        if (ins != null) {
            s.insertionPoint = new PointF(ins.x, ins.y);
        }
        return s;
    }

    private void restoreSnapshot(Snapshot s) {
        List<DrawingView.Line> lines = host.getLines();
        List<DrawingView.Line> auxLines = host.getAuxLines();
        List<DrawingView.Circle> circles = host.getCircles();
        List<DrawingView.Arc> arcs = host.getArcs();
        List<StampController.StampInstance> placedStamps = host.getPlacedStamps();

        lines.clear();
        auxLines.clear();
        circles.clear();
        arcs.clear();
        placedStamps.clear();

        for (DrawingView.Line l : s.lines) {
            lines.add(new DrawingView.Line(new PointF(l.a.x, l.a.y), new PointF(l.b.x, l.b.y)));
        }
        for (DrawingView.Line l : s.auxLines) {
            auxLines.add(new DrawingView.Line(new PointF(l.a.x, l.a.y), new PointF(l.b.x, l.b.y)));
        }
        for (DrawingView.Circle c : s.circles) {
            circles.add(new DrawingView.Circle(new PointF(c.c.x, c.c.y), c.r));
        }
        for (DrawingView.Arc a : s.arcs) {
            arcs.add(new DrawingView.Arc(new PointF(a.c.x, a.c.y), a.r, a.startDeg, a.sweepDeg));
        }
        for (StampController.StampInstance inst : s.stamps) {
            StampController.StampInstance copy = new StampController.StampInstance();
            copy.pos = new PointF(inst.pos.x, inst.pos.y);
            for (DrawingView.Line l : inst.lines) {
                int idx = s.lines.indexOf(l);
                if (idx != -1) copy.lines.add(lines.get(idx));
            }
            for (DrawingView.Circle c : inst.circles) {
                int idx = s.circles.indexOf(c);
                if (idx != -1) copy.circles.add(circles.get(idx));
            }
            for (DrawingView.Arc a : inst.arcs) {
                int idx = s.arcs.indexOf(a);
                if (idx != -1) copy.arcs.add(arcs.get(idx));
            }
            placedStamps.add(copy);
        }

        PointF restoredIns = s.insertionPoint != null ? new PointF(s.insertionPoint.x, s.insertionPoint.y) : null;
        host.applyRestoredState(restoredIns);
    }

    public void pushUndoState() {
        undoStack.push(takeSnapshot());
        redoStack.clear();
    }

    public boolean undo() {
        if (undoStack.isEmpty()) return false;
        redoStack.push(takeSnapshot());
        restoreSnapshot(undoStack.pop());
        return true;
    }

    public boolean redo() {
        if (redoStack.isEmpty()) return false;
        undoStack.push(takeSnapshot());
        restoreSnapshot(redoStack.pop());
        return true;
    }
}

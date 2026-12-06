package com.ymar.compas;

import android.graphics.PointF;
import java.util.ArrayList;
import java.util.List;

public class GeometryHelper {

    public interface Host {
        boolean isMagnetEnabled();
        int getMagnetRadius();
        float getScale();
        PointF getOffset();
        PointF getLastEnd();
        List<DrawingView.Line> getLines();
        List<DrawingView.Line> getAuxLines();
        List<DrawingView.Line> getParallelPreview();
        List<DrawingView.Circle> getCircles();
        List<DrawingView.Arc> getArcs();
    }

    private final Host host;

    public GeometryHelper(Host host) {
        this.host = host;
    }

    public PointF toWorld(float x, float y) {
        PointF offset = host.getOffset();
        return new PointF(x - offset.x, y - offset.y);
    }

    public ArrayList<PointF> getAllSnapPoints() {
        ArrayList<PointF> pts = new ArrayList<>();
        for (DrawingView.Line l : host.getLines()) {
            pts.add(l.a);
            pts.add(l.b);
        }
        for (DrawingView.Circle cir : host.getCircles()) {
            pts.add(cir.c);
        }
        PointF lastEnd = host.getLastEnd();
        if (lastEnd != null) {
            pts.add(lastEnd);
        }
        pts.addAll(getIntersections());
        return pts;
    }

    public ArrayList<PointF> getIntersections() {
        ArrayList<PointF> out = new ArrayList<>();
        ArrayList<DrawingView.Line> allAux = new ArrayList<>(host.getAuxLines());
        List<DrawingView.Line> parallelPreview = host.getParallelPreview();
        if (parallelPreview != null) {
            allAux.addAll(parallelPreview);
        }
        List<DrawingView.Line> lines = host.getLines();
        List<DrawingView.Circle> circles = host.getCircles();

        for (DrawingView.Line aux : allAux) {
            for (DrawingView.Line main : lines) {
                PointF p = intersectLines(aux, main, true, false);
                if (p != null) addUnique(out, p);
            }
            for (DrawingView.Circle cir : circles) {
                for (PointF p : intersectLineCircle(aux, cir, true)) {
                    addUnique(out, p);
                }
            }
        }
        for (DrawingView.Line main : lines) {
            for (DrawingView.Circle cir : circles) {
                for (PointF p : intersectLineCircle(main, cir, false)) {
                    addUnique(out, p);
                }
            }
        }
        for (int i = 0; i < allAux.size(); i++) {
            for (int j = i + 1; j < allAux.size(); j++) {
                PointF p = intersectLines(allAux.get(i), allAux.get(j), true, true);
                if (p != null) addUnique(out, p);
            }
        }
        return out;
    }

    public ArrayList<PointF> intersectLineCircle(DrawingView.Line l, DrawingView.Circle cir, boolean infLine) {
        ArrayList<PointF> out = new ArrayList<>();
        float dx = l.b.x - l.a.x;
        float dy = l.b.y - l.a.y;
        float fx = l.a.x - cir.c.x;
        float fy = l.a.y - cir.c.y;
        float a = dx * dx + dy * dy;
        if (a < 0.0001f) return out;
        float b = 2f * (fx * dx + fy * dy);
        float c = (fx * fx + fy * fy) - cir.r * cir.r;
        float disc = b * b - 4f * a * c;
        if (disc < -0.01f) return out;
        if (disc < 0f) disc = 0f;
        float sq = (float) Math.sqrt(disc);
        float t1 = (-b - sq) / (2f * a);
        float t2 = (-b + sq) / (2f * a);
        if (infLine || (t1 >= -0.001f && t1 <= 1.001f)) {
            out.add(new PointF(l.a.x + t1 * dx, l.a.y + t1 * dy));
        }
        if (sq > 0.001f && (infLine || (t2 >= -0.001f && t2 <= 1.001f))) {
            out.add(new PointF(l.a.x + t2 * dx, l.a.y + t2 * dy));
        }
        return out;
    }

    private void addUnique(ArrayList<PointF> list, PointF p) {
        for (PointF q : list) {
            if (Math.hypot(q.x - p.x, q.y - p.y) < 5) return;
        }
        list.add(p);
    }

    public PointF intersectLines(DrawingView.Line l1, DrawingView.Line l2, boolean inf1, boolean inf2) {
        float x1 = l1.a.x, y1 = l1.a.y, x2 = l1.b.x, y2 = l1.b.y;
        float x3 = l2.a.x, y3 = l2.a.y, x4 = l2.b.x, y4 = l2.b.y;
        float den = (x1 - x2) * (y3 - y4) - (y1 - y2) * (x3 - x4);
        if (Math.abs(den) < 0.0001f) return null;
        float px = ((x1 * y2 - y1 * x2) * (x3 - x4) - (x1 - x2) * (x3 * y4 - y3 * x4)) / den;
        float py = ((x1 * y2 - y1 * x2) * (y3 - y4) - (y1 - y2) * (x3 * y4 - y3 * x4)) / den;
        if (!inf1 && !onSegment(px, py, l1)) return null;
        if (!inf2 && !onSegment(px, py, l2)) return null;
        if (Math.abs(px) > 20000 || Math.abs(py) > 20000) return null;
        return new PointF(px, py);
    }

    private boolean onSegment(float px, float py, DrawingView.Line l) {
        float minX = Math.min(l.a.x, l.b.x) - 1;
        float maxX = Math.max(l.a.x, l.b.x) + 1;
        float minY = Math.min(l.a.y, l.b.y) - 1;
        float maxY = Math.max(l.a.y, l.b.y) + 1;
        return px >= minX && px <= maxX && py >= minY && py <= maxY;
    }

    public PointF snap(PointF p) {
        if (!host.isMagnetEnabled()) return p;
        PointF best = null;
        float bestD = host.getMagnetRadius();
        for (PointF q : getAllSnapPoints()) {
            float d = (float) Math.hypot(q.x - p.x, q.y - p.y);
            if (d < bestD) {
                bestD = d;
                best = q;
            }
        }
        return best != null ? best : p;
    }

    public PointF findBestSnapX(float rawX, float maxDist) {
        float bestDx = maxDist;
        PointF best = null;
        for (PointF q : getAllSnapPoints()) {
            float dx = Math.abs(q.x - rawX);
            if (dx < bestDx) {
                bestDx = dx;
                best = q;
            }
        }
        return best;
    }

    public PointF findBestSnapY(float rawY, float maxDist) {
        float bestDy = maxDist;
        PointF best = null;
        for (PointF q : getAllSnapPoints()) {
            float dy = Math.abs(q.y - rawY);
            if (dy < bestDy) {
                bestDy = dy;
                best = q;
            }
        }
        return best;
    }

    public DrawingView.Line findNearLine(PointF w, boolean includeAux) {
        DrawingView.Line best = null;
        float bestD = 45;
        for (DrawingView.Line l : host.getLines()) {
            float d = distToLine(w, l);
            if (d < bestD) {
                bestD = d;
                best = l;
            }
        }
        if (includeAux) {
            for (DrawingView.Line l : host.getAuxLines()) {
                float d = distToLine(w, l);
                if (d < bestD) {
                    bestD = d;
                    best = l;
                }
            }
        }
        return best;
    }

    public float distToLine(PointF p, DrawingView.Line l) {
        float dx = l.b.x - l.a.x;
        float dy = l.b.y - l.a.y;
        float len2 = dx * dx + dy * dy;
        if (len2 == 0) return (float) Math.hypot(p.x - l.a.x, p.y - l.a.y);
        float t = ((p.x - l.a.x) * dx + (p.y - l.a.y) * dy) / len2;
        t = Math.max(0, Math.min(1, t));
        float px = l.a.x + t * dx;
        float py = l.a.y + t * dy;
        return (float) Math.hypot(p.x - px, p.y - py);
    }

    public String toDXF() {
        float scale = host.getScale();
        StringBuilder sb = new StringBuilder();
        sb.append("0\nSECTION\n2\nENTITIES\n");
        for (DrawingView.Line l : host.getLines()) {
            sb.append("0\nLINE\n8\n0\n10\n").append(l.a.x / scale)
                    .append("\n20\n").append(-l.a.y / scale)
                    .append("\n11\n").append(l.b.x / scale)
                    .append("\n21\n").append(-l.b.y / scale).append("\n");
        }
        for (DrawingView.Circle cir : host.getCircles()) {
            sb.append("0\nCIRCLE\n8\n0\n10\n").append(cir.c.x / scale)
                    .append("\n20\n").append(-cir.c.y / scale)
                    .append("\n40\n").append(cir.r / scale).append("\n");
        }
        for (DrawingView.Arc arc : host.getArcs()) {
            float end = arc.startDeg + arc.sweepDeg;
            sb.append("0\nARC\n8\n0\n10\n").append(arc.c.x / scale)
                    .append("\n20\n").append(-arc.c.y / scale)
                    .append("\n40\n").append(arc.r / scale)
                    .append("\n50\n").append(arc.startDeg)
                    .append("\n51\n").append(end).append("\n");
        }
        sb.append("0\nENDSEC\n0\nEOF\n");
        return sb.toString();
    }
}

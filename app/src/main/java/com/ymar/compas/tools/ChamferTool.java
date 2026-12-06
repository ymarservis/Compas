package com.ymar.compas.tools;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.RectF;
import android.view.MotionEvent;
import com.ymar.compas.DrawingView;
import java.util.ArrayList;

public class ChamferTool implements Tool {

    public interface Host {
        float getScale();
        Paint getPreviewPaint();
        DrawingView.Line findNearLine(PointF worldPoint, boolean includeAux);
        PointF intersectLines(DrawingView.Line l1, DrawingView.Line l2, boolean inf1, boolean inf2);
        void pushUndo();
        void addLine(DrawingView.Line line);
        void addArc(DrawingView.Arc arc);
        void requestRedraw();
    }

    private static class ChamferGeom {
        PointF p;
        PointF t1;
        PointF t2;
        PointF center;
        float radiusPx;
        float distPx;
        boolean ok;
    }

    private final Host host;
    private final ArrayList<DrawingView.Line> selected = new ArrayList<>();
    private float sizeMm = 10f;
    private boolean rounded = true;

    public ChamferTool(Host host) {
        this.host = host;
    }

    @Override
    public int getId() {
        return 5;
    }

    @Override
    public void reset() {
        selected.clear();
    }

    public void setSize(float mm) {
        sizeMm = Math.max(1f, Math.min(100f, mm));
        host.requestRedraw();
    }

    public void setRounded(boolean rounded) {
        this.rounded = rounded;
        host.requestRedraw();
    }

    public int getSelectedCount() {
        return selected.size();
    }

    public boolean isSelected(DrawingView.Line line) {
        return selected.contains(line);
    }

    public void clearSelection() {
        selected.clear();
        host.requestRedraw();
    }

    private float lineLen(DrawingView.Line l) {
        return (float) Math.hypot(l.b.x - l.a.x, l.b.y - l.a.y);
    }

    private PointF dirToMid(PointF p, DrawingView.Line l) {
        float mx = (l.a.x + l.b.x) / 2f;
        float my = (l.a.y + l.b.y) / 2f;
        float dx = mx - p.x;
        float dy = my - p.y;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.01f) return null;
        return new PointF(dx / len, dy / len);
    }

    private ChamferGeom calcGeom() {
        ChamferGeom g = new ChamferGeom();
        if (selected.size() < 2) return g;
        DrawingView.Line l1 = selected.get(0);
        DrawingView.Line l2 = selected.get(1);
        PointF p = host.intersectLines(l1, l2, true, true);
        if (p == null) return g;
        g.p = p;

        PointF v1 = dirToMid(p, l1);
        PointF v2 = dirToMid(p, l2);
        if (v1 == null || v2 == null) return g;

        float dot = v1.x * v2.x + v1.y * v2.y;
        dot = Math.max(-0.999f, Math.min(0.999f, dot));
        float theta = (float) Math.acos(dot);
        if (theta < 0.15f || theta > Math.PI - 0.15f) return g;

        float scale = host.getScale();
        if (rounded) {
            float rPx = sizeMm * scale;
            float tanHalf = (float) Math.tan(theta / 2f);
            if (Math.abs(tanHalf) < 0.01f) return g;
            float dist = rPx / tanHalf;
            if (dist > lineLen(l1) * 0.9f || dist > lineLen(l2) * 0.9f) return g;
            g.distPx = dist;
            g.radiusPx = rPx;
            g.t1 = new PointF(p.x + v1.x * dist, p.y + v1.y * dist);
            g.t2 = new PointF(p.x + v2.x * dist, p.y + v2.y * dist);
            float bx = v1.x + v2.x;
            float by = v1.y + v2.y;
            float bl = (float) Math.hypot(bx, by);
            if (bl < 0.01f) return g;
            bx /= bl;
            by /= bl;
            float sinHalf = (float) Math.sin(theta / 2f);
            float centerDist = rPx / sinHalf;
            g.center = new PointF(p.x + bx * centerDist, p.y + by * centerDist);
        } else {
            float dPx = sizeMm * scale;
            if (dPx > lineLen(l1) * 0.9f || dPx > lineLen(l2) * 0.9f) return g;
            g.distPx = dPx;
            g.t1 = new PointF(p.x + v1.x * dPx, p.y + v1.y * dPx);
            g.t2 = new PointF(p.x + v2.x * dPx, p.y + v2.y * dPx);
        }
        g.ok = true;
        return g;
    }

    private void trimLineTo(DrawingView.Line l, PointF p, PointF t) {
        float da = (float) Math.hypot(l.a.x - p.x, l.a.y - p.y);
        float db = (float) Math.hypot(l.b.x - p.x, l.b.y - p.y);
        if (da < db) {
            l.a.set(t.x, t.y);
        } else {
            l.b.set(t.x, t.y);
        }
    }

    public boolean apply() {
        if (selected.size() < 2) return false;
        ChamferGeom g = calcGeom();
        if (!g.ok) return false;

        host.pushUndo();
        DrawingView.Line l1 = selected.get(0);
        DrawingView.Line l2 = selected.get(1);
        trimLineTo(l1, g.p, g.t1);
        trimLineTo(l2, g.p, g.t2);

        if (rounded) {
            float a1 = (float) Math.toDegrees(Math.atan2(-(g.t1.y - g.center.y), g.t1.x - g.center.x));
            float a2 = (float) Math.toDegrees(Math.atan2(-(g.t2.y - g.center.y), g.t2.x - g.center.x));
            float sweep = a2 - a1;
            while (sweep > 180f) sweep -= 360f;
            while (sweep < -180f) sweep += 360f;
            float midAngle = a1 + sweep / 2f;
            double mr = Math.toRadians(midAngle);
            float mx = g.center.x + (float) (Math.cos(mr) * g.radiusPx);
            float my = g.center.y - (float) (Math.sin(mr) * g.radiusPx);
            float distToP = (float) Math.hypot(mx - g.p.x, my - g.p.y);
            if (distToP > g.radiusPx * 1.5f) {
                if (sweep > 0f) sweep = sweep - 360f;
                else sweep = sweep + 360f;
            }
            host.addArc(new DrawingView.Arc(new PointF(g.center.x, g.center.y), g.radiusPx, a1, sweep));
        } else {
            host.addLine(new DrawingView.Line(new PointF(g.t1.x, g.t1.y), new PointF(g.t2.x, g.t2.y)));
        }

        selected.clear();
        host.requestRedraw();
        return true;
    }

    @Override
    public boolean onTouch(MotionEvent event, PointF rawWorld, PointF snappedWorld) {
        if (event.getAction() != MotionEvent.ACTION_DOWN) {
            return true;
        }
        DrawingView.Line found = host.findNearLine(snappedWorld, false);
        if (found == null) {
            selected.clear();
            host.requestRedraw();
            return true;
        }
        if (selected.contains(found)) {
            selected.remove(found);
            host.requestRedraw();
            return true;
        }
        if (selected.size() >= 2) {
            selected.clear();
        }
        selected.add(found);
        host.requestRedraw();
        return true;
    }

    @Override
    public void onDraw(Canvas canvas) {
        if (selected.size() != 2) return;
        ChamferGeom g = calcGeom();
        if (!g.ok) return;

        Paint previewPaint = host.getPreviewPaint();
        for (int i = 0; i < 2; i++) {
            DrawingView.Line l = selected.get(i);
            PointF t = (i == 0 ? g.t1 : g.t2);
            float da = (float) Math.hypot(l.a.x - g.p.x, l.a.y - g.p.y);
            float db = (float) Math.hypot(l.b.x - g.p.x, l.b.y - g.p.y);
            PointF far = (da < db ? l.b : l.a);
            canvas.drawLine(far.x, far.y, t.x, t.y, previewPaint);
        }

        if (rounded) {
            RectF oval = new RectF(
                    g.center.x - g.radiusPx,
                    g.center.y - g.radiusPx,
                    g.center.x + g.radiusPx,
                    g.center.y + g.radiusPx
            );
            float a1 = (float) Math.toDegrees(Math.atan2(-(g.t1.y - g.center.y), g.t1.x - g.center.x));
            float a2 = (float) Math.toDegrees(Math.atan2(-(g.t2.y - g.center.y), g.t2.x - g.center.x));
            float sweep = a2 - a1;
            while (sweep > 180f) sweep -= 360f;
            while (sweep < -180f) sweep += 360f;
            float midAngle = a1 + sweep / 2f;
            double mr = Math.toRadians(midAngle);
            float mx = g.center.x + (float) (Math.cos(mr) * g.radiusPx);
            float my = g.center.y - (float) (Math.sin(mr) * g.radiusPx);
            if ((float) Math.hypot(mx - g.p.x, my - g.p.y) > g.radiusPx * 1.5f) {
                if (sweep > 0f) sweep = sweep - 360f;
                else sweep = sweep + 360f;
            }
            canvas.drawArc(oval, -a1, -sweep, false, previewPaint);
        } else {
            canvas.drawLine(g.t1.x, g.t1.y, g.t2.x, g.t2.y, previewPaint);
        }
    }
}

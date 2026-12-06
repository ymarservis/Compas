package com.ymar.compas.tools;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import com.ymar.compas.DrawingView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class EraseByIntersectionTool implements Tool {

    public interface Host {
        PointF getOffset();
        int getViewWidth();
        int getViewHeight();
        Paint getPaint();
        Paint getSelectedPaint();
        Paint getPlusPaint();
        List<DrawingView.Line> getLines();
        List<DrawingView.Line> getAuxLines();
        List<DrawingView.Circle> getCircles();
        List<DrawingView.Arc> getArcs();
        float distToLine(PointF p, DrawingView.Line l);
        PointF intersectLines(DrawingView.Line l1, DrawingView.Line l2, boolean inf1, boolean inf2);
        void pushUndo();
        void performHaptic(int feedbackConstant);
        void requestRedraw();
    }

    private final Host host;
    private int snapRadius = 15;
    private int touchOffsetY = 0;
    private PointF crossPoint = null;

    private int targetType = 0; // 0=none, 1=line, 2=circle, 3=arc
    private DrawingView.Line targetLine = null;
    private PointF segA = null;
    private PointF segB = null;
    private boolean hasSplit = false;
    private DrawingView.Line remainder1 = null;
    private DrawingView.Line remainder2 = null;

    private DrawingView.Circle targetCircle = null;
    private DrawingView.Arc targetArc = null;
    private float highlightStartDeg = 0f;
    private float highlightSweepDeg = 0f;
    private boolean highlightFullCircle = false;
    private final ArrayList<DrawingView.Arc> circleRemainders = new ArrayList<>();

    public EraseByIntersectionTool(Host host) {
        this.host = host;
    }

    @Override
    public int getId() {
        return 6;
    }

    @Override
    public void reset() {
        clearHighlight();
        crossPoint = null;
    }

    public void setSnapRadius(int r) {
        snapRadius = Math.max(1, Math.min(100, r));
        if (crossPoint != null) {
            updateTarget(new PointF(crossPoint.x, crossPoint.y - touchOffsetY));
        }
        host.requestRedraw();
    }

    public void setTouchOffsetY(int off) {
        touchOffsetY = Math.max(-50, Math.min(50, off));
        if (crossPoint != null) {
            updateTarget(new PointF(crossPoint.x, crossPoint.y - touchOffsetY));
        }
        host.requestRedraw();
    }

    private void clearHighlight() {
        targetType = 0;
        targetLine = null;
        segA = null;
        segB = null;
        hasSplit = false;
        remainder1 = null;
        remainder2 = null;
        targetCircle = null;
        targetArc = null;
        highlightFullCircle = false;
        circleRemainders.clear();
    }

    private float lineLen(DrawingView.Line l) {
        return (float) Math.hypot(l.b.x - l.a.x, l.b.y - l.a.y);
    }

    private PointF projectOnLine(PointF p, DrawingView.Line l) {
        float dx = l.b.x - l.a.x;
        float dy = l.b.y - l.a.y;
        float len2 = dx * dx + dy * dy;
        if (len2 == 0f) return new PointF(l.a.x, l.a.y);
        float t = ((p.x - l.a.x) * dx + (p.y - l.a.y) * dy) / len2;
        t = Math.max(0f, Math.min(1f, t));
        return new PointF(l.a.x + t * dx, l.a.y + t * dy);
    }

    private float paramOnLine(PointF pt, DrawingView.Line l) {
        float dx = l.b.x - l.a.x;
        float dy = l.b.y - l.a.y;
        float len2 = dx * dx + dy * dy;
        if (len2 == 0f) return 0f;
        return ((pt.x - l.a.x) * dx + (pt.y - l.a.y) * dy) / len2;
    }

    private PointF pointAtParam(DrawingView.Line l, float t) {
        return new PointF(l.a.x + t * (l.b.x - l.a.x), l.a.y + t * (l.b.y - l.a.y));
    }

    private float normDeg(float deg) {
        deg %= 360f;
        if (deg < 0f) deg += 360f;
        return deg;
    }

    private float mathAngleDeg(PointF center, PointF pt) {
        return normDeg((float) Math.toDegrees(Math.atan2(-(pt.y - center.y), pt.x - center.x)));
    }

    private boolean isAngleOnArc(float deg, DrawingView.Arc arc) {
        float s = normDeg(arc.startDeg);
        float sw = arc.sweepDeg;
        if (sw >= 0f) {
            float diff = normDeg(deg - s);
            return diff <= sw + 0.5f;
        } else {
            float diff = normDeg(s - deg);
            return diff <= (-sw) + 0.5f;
        }
    }

    private ArrayList<PointF> intersectLineCircle(DrawingView.Line l, DrawingView.Circle cir, boolean infLine) {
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

    private ArrayList<PointF> intersectCircles(DrawingView.Circle c1, DrawingView.Circle c2) {
        ArrayList<PointF> out = new ArrayList<>();
        float dx = c2.c.x - c1.c.x;
        float dy = c2.c.y - c1.c.y;
        float d = (float) Math.hypot(dx, dy);
        if (d < 0.001f || d > c1.r + c2.r + 0.5f || d < Math.abs(c1.r - c2.r) - 0.5f) return out;
        float a = (c1.r * c1.r - c2.r * c2.r + d * d) / (2f * d);
        float h2 = c1.r * c1.r - a * a;
        if (h2 < 0f) h2 = 0f;
        float h = (float) Math.sqrt(h2);
        float x2 = c1.c.x + a * dx / d;
        float y2 = c1.c.y + a * dy / d;
        float rx = -dy * (h / d);
        float ry = dx * (h / d);
        out.add(new PointF(x2 + rx, y2 + ry));
        if (h > 0.01f) out.add(new PointF(x2 - rx, y2 - ry));
        return out;
    }

    private void addUniqueAngle(ArrayList<Float> list, float ang) {
        ang = normDeg(ang);
        for (float a : list) {
            float d = Math.abs(a - ang);
            if (d < 0.5f || Math.abs(d - 360f) < 0.5f) return;
        }
        list.add(ang);
    }

    public void updateTarget(PointF rawWorld) {
        int prevType = targetType;
        DrawingView.Line prevLine = targetLine;
        DrawingView.Circle prevCircle = targetCircle;
        DrawingView.Arc prevArc = targetArc;
        PointF prevA = segA;
        PointF prevB = segB;
        float prevStartDeg = highlightStartDeg;
        float prevSweepDeg = highlightSweepDeg;

        clearHighlight();

        PointF shifted = new PointF(rawWorld.x, rawWorld.y + touchOffsetY);
        List<DrawingView.Line> lines = host.getLines();
        List<DrawingView.Line> auxLines = host.getAuxLines();
        List<DrawingView.Circle> circles = host.getCircles();
        List<DrawingView.Arc> arcs = host.getArcs();

        DrawingView.Line bestLine = null;
        float bestLineDist = snapRadius;
        for (DrawingView.Line l : lines) {
            float d = host.distToLine(shifted, l);
            if (d < bestLineDist) {
                bestLineDist = d;
                bestLine = l;
            }
        }

        DrawingView.Circle bestCircle = null;
        float bestCircleDist = snapRadius;
        for (DrawingView.Circle cir : circles) {
            float d = Math.abs((float) Math.hypot(shifted.x - cir.c.x, shifted.y - cir.c.y) - cir.r);
            if (d < bestCircleDist) {
                bestCircleDist = d;
                bestCircle = cir;
            }
        }

        DrawingView.Arc bestArc = null;
        float bestArcDist = snapRadius;
        for (DrawingView.Arc arc : arcs) {
            float ang = mathAngleDeg(arc.c, shifted);
            if (isAngleOnArc(ang, arc)) {
                float d = Math.abs((float) Math.hypot(shifted.x - arc.c.x, shifted.y - arc.c.y) - arc.r);
                if (d < bestArcDist) {
                    bestArcDist = d;
                    bestArc = arc;
                }
            }
        }

        int chosenType = 0;
        float minDist = snapRadius;
        if (bestLine != null && bestLineDist < minDist) {
            minDist = bestLineDist;
            chosenType = 1;
        }
        if (bestCircle != null && bestCircleDist < minDist) {
            minDist = bestCircleDist;
            chosenType = 2;
        }
        if (bestArc != null && bestArcDist < minDist) {
            minDist = bestArcDist;
            chosenType = 3;
        }

        if (chosenType == 0) {
            crossPoint = shifted;
            return;
        }

        if (chosenType == 1) {
            PointF proj = projectOnLine(shifted, bestLine);
            crossPoint = proj;
            float clickT = paramOnLine(proj, bestLine);

            ArrayList<Float> cuts = new ArrayList<>();
            cuts.add(0f);
            cuts.add(1f);

            for (DrawingView.Line other : lines) {
                if (other == bestLine) continue;
                PointF ip = host.intersectLines(bestLine, other, false, false);
                if (ip != null) {
                    float t = paramOnLine(ip, bestLine);
                    if (t > 0.001f && t < 0.999f) cuts.add(t);
                }
            }
            for (DrawingView.Line aux : auxLines) {
                PointF ip = host.intersectLines(bestLine, aux, false, true);
                if (ip != null) {
                    float t = paramOnLine(ip, bestLine);
                    if (t > 0.001f && t < 0.999f) cuts.add(t);
                }
            }
            for (DrawingView.Circle cir : circles) {
                for (PointF ip : intersectLineCircle(bestLine, cir, false)) {
                    float t = paramOnLine(ip, bestLine);
                    if (t > 0.001f && t < 0.999f) cuts.add(t);
                }
            }
            for (DrawingView.Arc arc : arcs) {
                DrawingView.Circle temp = new DrawingView.Circle(arc.c, arc.r);
                for (PointF ip : intersectLineCircle(bestLine, temp, false)) {
                    if (isAngleOnArc(mathAngleDeg(arc.c, ip), arc)) {
                        float t = paramOnLine(ip, bestLine);
                        if (t > 0.001f && t < 0.999f) cuts.add(t);
                    }
                }
            }
            Collections.sort(cuts);

            float tStart = 0f;
            float tEnd = 1f;
            for (int i = 0; i < cuts.size() - 1; i++) {
                float a = cuts.get(i);
                float b = cuts.get(i + 1);
                if (clickT >= a - 0.001f && clickT <= b + 0.001f) {
                    tStart = a;
                    tEnd = b;
                    break;
                }
            }

            targetType = 1;
            targetLine = bestLine;
            segA = pointAtParam(bestLine, tStart);
            segB = pointAtParam(bestLine, tEnd);

            boolean hasLeft = tStart > 0.002f;
            boolean hasRight = tEnd < 0.998f;
            if (hasLeft && hasRight) {
                hasSplit = true;
                remainder1 = new DrawingView.Line(new PointF(bestLine.a.x, bestLine.a.y), new PointF(segA.x, segA.y));
                remainder2 = new DrawingView.Line(new PointF(segB.x, segB.y), new PointF(bestLine.b.x, bestLine.b.y));
            } else if (hasLeft) {
                hasSplit = false;
                remainder1 = new DrawingView.Line(new PointF(bestLine.a.x, bestLine.a.y), new PointF(segA.x, segA.y));
            } else if (hasRight) {
                hasSplit = false;
                remainder1 = new DrawingView.Line(new PointF(segB.x, segB.y), new PointF(bestLine.b.x, bestLine.b.y));
            } else {
                hasSplit = false;
                remainder1 = null;
            }
        } else if (chosenType == 2) {
            float ang = mathAngleDeg(bestCircle.c, shifted);
            double rad = Math.toRadians(ang);
            crossPoint = new PointF(
                    bestCircle.c.x + (float) (Math.cos(rad) * bestCircle.r),
                    bestCircle.c.y - (float) (Math.sin(rad) * bestCircle.r)
            );

            ArrayList<Float> cutAngles = new ArrayList<>();
            for (DrawingView.Line l : lines) {
                for (PointF ip : intersectLineCircle(l, bestCircle, false)) {
                    addUniqueAngle(cutAngles, mathAngleDeg(bestCircle.c, ip));
                }
            }
            for (DrawingView.Line aux : auxLines) {
                for (PointF ip : intersectLineCircle(aux, bestCircle, true)) {
                    addUniqueAngle(cutAngles, mathAngleDeg(bestCircle.c, ip));
                }
            }
            for (DrawingView.Circle other : circles) {
                if (other == bestCircle) continue;
                for (PointF ip : intersectCircles(bestCircle, other)) {
                    addUniqueAngle(cutAngles, mathAngleDeg(bestCircle.c, ip));
                }
            }
            for (DrawingView.Arc arc : arcs) {
                DrawingView.Circle temp = new DrawingView.Circle(arc.c, arc.r);
                for (PointF ip : intersectCircles(bestCircle, temp)) {
                    if (isAngleOnArc(mathAngleDeg(arc.c, ip), arc)) {
                        addUniqueAngle(cutAngles, mathAngleDeg(bestCircle.c, ip));
                    }
                }
            }

            targetType = 2;
            targetCircle = bestCircle;
            if (cutAngles.size() < 2) {
                highlightFullCircle = true;
                highlightStartDeg = 0f;
                highlightSweepDeg = 360f;
            } else {
                Collections.sort(cutAngles);
                int n = cutAngles.size();
                int hitIdx = 0;
                for (int i = 0; i < n; i++) {
                    float a1 = cutAngles.get(i);
                    float a2 = (i == n - 1) ? cutAngles.get(0) + 360f : cutAngles.get(i + 1);
                    float testAng = (ang < cutAngles.get(0)) ? ang + 360f : ang;
                    if (testAng >= a1 - 0.1f && testAng <= a2 + 0.1f) {
                        hitIdx = i;
                        break;
                    }
                }
                float delStart = cutAngles.get(hitIdx);
                float delEnd = (hitIdx == n - 1) ? cutAngles.get(0) + 360f : cutAngles.get(hitIdx + 1);
                highlightFullCircle = false;
                highlightStartDeg = delStart;
                highlightSweepDeg = delEnd - delStart;

                float remStart = normDeg(delEnd);
                float remSweep = 360f - highlightSweepDeg;
                if (remSweep > 0.5f) {
                    circleRemainders.add(new DrawingView.Arc(
                            new PointF(bestCircle.c.x, bestCircle.c.y),
                            bestCircle.r,
                            remStart,
                            remSweep
                    ));
                }
            }
        } else if (chosenType == 3) {
            float ang = mathAngleDeg(bestArc.c, shifted);
            double rad = Math.toRadians(ang);
            crossPoint = new PointF(
                    bestArc.c.x + (float) (Math.cos(rad) * bestArc.r),
                    bestArc.c.y - (float) (Math.sin(rad) * bestArc.r)
            );

            float sNorm = normDeg(bestArc.startDeg);
            float sw = bestArc.sweepDeg;
            float baseStart = sw >= 0f ? sNorm : normDeg(sNorm + sw);
            float absSweep = Math.abs(sw);

            ArrayList<Float> offsets = new ArrayList<>();
            offsets.add(0f);
            offsets.add(absSweep);

            DrawingView.Circle tempSelf = new DrawingView.Circle(bestArc.c, bestArc.r);
            for (DrawingView.Line l : lines) {
                for (PointF ip : intersectLineCircle(l, tempSelf, false)) {
                    float off = normDeg(mathAngleDeg(bestArc.c, ip) - baseStart);
                    if (off > 0.2f && off < absSweep - 0.2f) offsets.add(off);
                }
            }
            for (DrawingView.Line aux : auxLines) {
                for (PointF ip : intersectLineCircle(aux, tempSelf, true)) {
                    float off = normDeg(mathAngleDeg(bestArc.c, ip) - baseStart);
                    if (off > 0.2f && off < absSweep - 0.2f) offsets.add(off);
                }
            }
            for (DrawingView.Circle cir : circles) {
                for (PointF ip : intersectCircles(tempSelf, cir)) {
                    float off = normDeg(mathAngleDeg(bestArc.c, ip) - baseStart);
                    if (off > 0.2f && off < absSweep - 0.2f) offsets.add(off);
                }
            }
            Collections.sort(offsets);

            float clickOff = normDeg(ang - baseStart);
            float o1 = 0f;
            float o2 = absSweep;
            for (int i = 0; i < offsets.size() - 1; i++) {
                if (clickOff >= offsets.get(i) - 0.2f && clickOff <= offsets.get(i + 1) + 0.2f) {
                    o1 = offsets.get(i);
                    o2 = offsets.get(i + 1);
                    break;
                }
            }

            targetType = 3;
            targetArc = bestArc;
            highlightStartDeg = normDeg(baseStart + o1);
            highlightSweepDeg = o2 - o1;

            if (o1 > 0.5f) {
                circleRemainders.add(new DrawingView.Arc(
                        new PointF(bestArc.c.x, bestArc.c.y),
                        bestArc.r,
                        baseStart,
                        o1
                ));
            }
            if (absSweep - o2 > 0.5f) {
                circleRemainders.add(new DrawingView.Arc(
                        new PointF(bestArc.c.x, bestArc.c.y),
                        bestArc.r,
                        normDeg(baseStart + o2),
                        absSweep - o2
                ));
            }
        }

        boolean changed = (chosenType != prevType)
                || (chosenType == 1 && (bestLine != prevLine || prevA == null
                || Math.hypot(prevA.x - segA.x, prevA.y - segA.y) > 2
                || Math.hypot(prevB.x - segB.x, prevB.y - segB.y) > 2))
                || (chosenType == 2 && (bestCircle != prevCircle
                || Math.abs(prevStartDeg - highlightStartDeg) > 1f
                || Math.abs(prevSweepDeg - highlightSweepDeg) > 1f))
                || (chosenType == 3 && (bestArc != prevArc
                || Math.abs(prevStartDeg - highlightStartDeg) > 1f
                || Math.abs(prevSweepDeg - highlightSweepDeg) > 1f));
        if (changed) {
            host.performHaptic(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    public void commitTarget() {
        if (targetType == 0) return;
        host.pushUndo();
        List<DrawingView.Line> lines = host.getLines();
        List<DrawingView.Circle> circles = host.getCircles();
        List<DrawingView.Arc> arcs = host.getArcs();

        if (targetType == 1 && targetLine != null) {
            int idx = lines.indexOf(targetLine);
            if (idx != -1) {
                lines.remove(idx);
                int ins = idx;
                if (remainder1 != null && lineLen(remainder1) > 1f) {
                    lines.add(ins++, remainder1);
                }
                if (hasSplit && remainder2 != null && lineLen(remainder2) > 1f) {
                    lines.add(ins, remainder2);
                }
            }
        } else if (targetType == 2 && targetCircle != null) {
            circles.remove(targetCircle);
            if (!highlightFullCircle) {
                arcs.addAll(circleRemainders);
            }
        } else if (targetType == 3 && targetArc != null) {
            arcs.remove(targetArc);
            arcs.addAll(circleRemainders);
        }
        clearHighlight();
        host.requestRedraw();
    }

    public boolean drawLine(Canvas c, DrawingView.Line l, Paint normalPaint, Paint selectedPaint, boolean isExtraSelected) {
        if (targetType == 1 && l == targetLine && segA != null && segB != null) {
            if (remainder1 != null) {
                c.drawLine(remainder1.a.x, remainder1.a.y, remainder1.b.x, remainder1.b.y, normalPaint);
            }
            if (hasSplit && remainder2 != null) {
                c.drawLine(remainder2.a.x, remainder2.a.y, remainder2.b.x, remainder2.b.y, normalPaint);
            }
            c.drawLine(segA.x, segA.y, segB.x, segB.y, selectedPaint);
            return true;
        }
        if (isExtraSelected) {
            c.drawLine(l.a.x, l.a.y, l.b.x, l.b.y, selectedPaint);
            return true;
        }
        return false;
    }

    public boolean drawCircle(Canvas c, DrawingView.Circle cir, Paint normalPaint, Paint selectedPaint) {
        if (targetType == 2 && cir == targetCircle) {
            if (highlightFullCircle) {
                c.drawCircle(cir.c.x, cir.c.y, cir.r, selectedPaint);
            } else {
                for (DrawingView.Arc rem : circleRemainders) {
                    RectF oval = new RectF(rem.c.x - rem.r, rem.c.y - rem.r, rem.c.x + rem.r, rem.c.y + rem.r);
                    c.drawArc(oval, -rem.startDeg, -rem.sweepDeg, false, normalPaint);
                }
                RectF oval = new RectF(cir.c.x - cir.r, cir.c.y - cir.r, cir.c.x + cir.r, cir.c.y + cir.r);
                c.drawArc(oval, -highlightStartDeg, -highlightSweepDeg, false, selectedPaint);
            }
            return true;
        }
        return false;
    }

    public boolean drawArc(Canvas c, DrawingView.Arc arc, Paint normalPaint, Paint selectedPaint) {
        if (targetType == 3 && arc == targetArc) {
            for (DrawingView.Arc rem : circleRemainders) {
                RectF oval = new RectF(rem.c.x - rem.r, rem.c.y - rem.r, rem.c.x + rem.r, rem.c.y + rem.r);
                c.drawArc(oval, -rem.startDeg, -rem.sweepDeg, false, normalPaint);
            }
            RectF oval = new RectF(arc.c.x - arc.r, arc.c.y - arc.r, arc.c.x + arc.r, arc.c.y + arc.r);
            c.drawArc(oval, -highlightStartDeg, -highlightSweepDeg, false, selectedPaint);
            return true;
        }
        return false;
    }

    @Override
    public boolean onTouch(MotionEvent event, PointF rawWorld, PointF snappedWorld) {
        int action = event.getAction();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            updateTarget(rawWorld);
            host.requestRedraw();
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            updateTarget(rawWorld);
            commitTarget();
            crossPoint = null;
            host.requestRedraw();
            return true;
        }
        return true;
    }

    @Override
    public void onDraw(Canvas canvas) {
        if (crossPoint != null) {
            PointF offset = host.getOffset();
            float left = -offset.x;
            float right = -offset.x + host.getViewWidth();
            float top = -offset.y;
            float bottom = -offset.y + host.getViewHeight();
            Paint plusPaint = host.getPlusPaint();
            plusPaint.setColor(Color.BLUE);
            canvas.drawLine(left, crossPoint.y, right, crossPoint.y, plusPaint);
            canvas.drawLine(crossPoint.x, top, crossPoint.x, bottom, plusPaint);
        }
    }
}

package com.ymar.compas.tools;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PointF;
import android.view.MotionEvent;
import com.ymar.compas.DrawingView;

public class LineTool implements Tool {

    public interface Host {
        boolean isMagnetEnabled();
        int getMagnetRadius();
        float getScale();
        PointF getOffset();
        int getViewWidth();
        int getViewHeight();
        Paint getAuxPaint();
        Paint getPlusPaint();
        PointF getLastEnd();
        void setLastEnd(PointF lastEnd);
        PointF snapPoint(PointF raw);
        PointF findBestSnapX(float rawX, float maxDist);
        PointF findBestSnapY(float rawY, float maxDist);
        void pushUndo();
        void addLine(DrawingView.Line line);
        void notifyLineDone(float lenMm, float angleDeg);
        void requestRedraw();
    }

    private final Host host;
    private boolean straight = false;
    private boolean continueMode = false;

    private PointF start = null;
    private PointF current = null;
    private PointF crossPoint = null;
    private boolean plusSnapX = false;
    private boolean plusSnapY = false;

    public LineTool(Host host) {
        this.host = host;
    }

    @Override
    public int getId() {
        return 1;
    }

    public void setStraight(boolean straight) {
        this.straight = straight;
    }

    public boolean isStraight() {
        return straight;
    }

    public void setContinueMode(boolean continueMode) {
        this.continueMode = continueMode;
    }

    public boolean isContinueMode() {
        return continueMode;
    }

    @Override
    public void reset() {
        start = null;
        current = null;
        crossPoint = null;
        plusSnapX = false;
        plusSnapY = false;
    }

    private void updatePlus(PointF raw) {
        float px = raw.x;
        float py = raw.y;
        plusSnapX = false;
        plusSnapY = false;

        if (host.isMagnetEnabled()) {
            float radius = host.getMagnetRadius();
            PointF bestX = host.findBestSnapX(raw.x, radius);
            if (bestX != null) {
                px = bestX.x;
                plusSnapX = true;
            }
            PointF bestY = host.findBestSnapY(raw.y, radius);
            if (bestY != null) {
                py = bestY.y;
                plusSnapY = true;
            }
        }
        crossPoint = new PointF(px, py);
    }

    @Override
    public boolean onTouch(MotionEvent event, PointF rawWorld, PointF snappedWorld) {
        int action = event.getAction();
        if (action == MotionEvent.ACTION_DOWN) {
            PointF lastEnd = host.getLastEnd();
            start = (continueMode && lastEnd != null) ? lastEnd : snappedWorld;
            updatePlus(rawWorld);
            current = new PointF(crossPoint.x, crossPoint.y);
            if (plusSnapX && plusSnapY && start == null) {
                start = current;
            }
            host.requestRedraw();
            return true;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            updatePlus(rawWorld);
            current = new PointF(crossPoint.x, crossPoint.y);
            host.requestRedraw();
            return true;
        }

        if (action == MotionEvent.ACTION_UP) {
            crossPoint = null;
            plusSnapX = false;
            plusSnapY = false;

            if (start != null && current != null) {
                PointF end = new PointF(current.x, current.y);
                if (straight) {
                    float dx = Math.abs(end.x - start.x);
                    float dy = Math.abs(end.y - start.y);
                    if (dx > dy) {
                        end = new PointF(end.x, start.y);
                    } else {
                        end = new PointF(start.x, end.y);
                    }
                }
                host.pushUndo();
                host.addLine(new DrawingView.Line(new PointF(start.x, start.y), new PointF(end.x, end.y)));
                host.setLastEnd(new PointF(end.x, end.y));

                float scale = host.getScale();
                float lenMm = (float) Math.hypot(end.x - start.x, end.y - start.y) / scale;
                float angDeg = (float) Math.toDegrees(Math.atan2(-(end.y - start.y), end.x - start.x));
                host.notifyLineDone(lenMm, angDeg);
            }

            start = null;
            current = null;
            host.requestRedraw();
            return true;
        }

        return true;
    }

    @Override
    public void onDraw(Canvas canvas) {
        if (start != null && current != null) {
            canvas.drawLine(start.x, start.y, current.x, current.y, host.getAuxPaint());
        }
        if (crossPoint != null) {
            PointF offset = host.getOffset();
            float left = -offset.x;
            float right = -offset.x + host.getViewWidth();
            float top = -offset.y;
            float bottom = -offset.y + host.getViewHeight();

            Paint plusPaint = host.getPlusPaint();
            plusPaint.setColor(plusSnapY ? Color.parseColor("#00E676") : Color.BLUE);
            canvas.drawLine(left, crossPoint.y, right, crossPoint.y, plusPaint);

            plusPaint.setColor(plusSnapX ? Color.parseColor("#00E676") : Color.BLUE);
            canvas.drawLine(crossPoint.x, top, crossPoint.x, bottom, plusPaint);
        }
    }
}

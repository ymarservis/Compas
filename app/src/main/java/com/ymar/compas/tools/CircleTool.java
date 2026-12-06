package com.ymar.compas.tools;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PointF;
import android.view.MotionEvent;
import com.ymar.compas.DrawingView;

public class CircleTool implements Tool {

    public interface Host {
        float getScale();
        Paint getAuxPaint();
        Paint getPreviewPaint();
        boolean isDiameterLocked();
        void setDiameterLocked(boolean locked);
        float getPendingDiameter();
        void setPendingDiameter(float d);
        void pushUndo();
        void addCircle(DrawingView.Circle circle);
        void notifyCircleDone(float diamMm);
        void notifyCirclePreview(float diamMm);
        void requestRedraw();
    }

    private final Host host;
    private PointF start = null;
    private PointF current = null;
    private DrawingView.Circle previewCircle = null;
    private boolean tapDown = false;
    private PointF tapPoint = null;

    public CircleTool(Host host) {
        this.host = host;
    }

    @Override
    public int getId() {
        return 3;
    }

    @Override
    public void reset() {
        start = null;
        current = null;
        previewCircle = null;
        tapDown = false;
        tapPoint = null;
    }

    public boolean hasPreview() {
        return previewCircle != null;
    }

    public float getPreviewDiameter() {
        if (previewCircle == null) return 0f;
        return previewCircle.r * 2f / host.getScale();
    }

    public void setPreviewDiameter(float diamMm) {
        if (previewCircle == null) return;
        previewCircle.r = (diamMm / 2f) * host.getScale();
        host.requestRedraw();
        host.notifyCirclePreview(diamMm);
    }

    public void commitPreview() {
        if (previewCircle == null) return;
        host.pushUndo();
        host.addCircle(new DrawingView.Circle(new PointF(previewCircle.c.x, previewCircle.c.y), previewCircle.r));
        float d = previewCircle.r * 2f / host.getScale();
        reset();
        host.requestRedraw();
        host.notifyCircleDone(d);
    }

    public void cancelPreview() {
        reset();
        host.requestRedraw();
    }

    public void placeFixedAt(PointF worldPoint) {
        float pendingDiameter = host.getPendingDiameter();
        if (pendingDiameter <= 0f) return;
        host.pushUndo();
        host.addCircle(new DrawingView.Circle(new PointF(worldPoint.x, worldPoint.y), (pendingDiameter / 2f) * host.getScale()));
        host.requestRedraw();
        host.notifyCircleDone(pendingDiameter);
    }

    @Override
    public boolean onTouch(MotionEvent event, PointF rawWorld, PointF snappedWorld) {
        int action = event.getAction();
        boolean locked = host.isDiameterLocked();
        float pendingDiam = host.getPendingDiameter();
        float scale = host.getScale();

        if (action == MotionEvent.ACTION_DOWN) {
            if (locked && pendingDiam > 0f) {
                tapDown = true;
                tapPoint = new PointF(snappedWorld.x, snappedWorld.y);
                previewCircle = new DrawingView.Circle(new PointF(snappedWorld.x, snappedWorld.y), (pendingDiam / 2f) * scale);
                start = new PointF(snappedWorld.x, snappedWorld.y);
                current = new PointF(snappedWorld.x, snappedWorld.y);
                host.notifyCirclePreview(pendingDiam);
                host.requestRedraw();
                return true;
            }
            if (previewCircle != null) {
                previewCircle = null;
            }
            start = new PointF(snappedWorld.x, snappedWorld.y);
            current = new PointF(snappedWorld.x, snappedWorld.y);
            previewCircle = new DrawingView.Circle(new PointF(snappedWorld.x, snappedWorld.y), 0f);
            host.requestRedraw();
            return true;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            if (locked && previewCircle != null) {
                if (tapPoint != null && Math.hypot(snappedWorld.x - tapPoint.x, snappedWorld.y - tapPoint.y) > 15f) {
                    tapDown = false;
                }
                previewCircle.c.set(snappedWorld.x, snappedWorld.y);
                previewCircle.r = (pendingDiam / 2f) * scale;
            } else if (previewCircle != null && start != null) {
                previewCircle.c.set(start.x, start.y);
                previewCircle.r = (float) Math.hypot(snappedWorld.x - start.x, snappedWorld.y - start.y);
                host.notifyCirclePreview(previewCircle.r * 2f / scale);
            } else {
                current = new PointF(snappedWorld.x, snappedWorld.y);
            }
            host.requestRedraw();
            return true;
        }

        if (action == MotionEvent.ACTION_UP) {
            if (previewCircle != null) {
                if (locked && tapDown) {
                    PointF p = tapPoint != null ? tapPoint : new PointF(snappedWorld.x, snappedWorld.y);
                    reset();
                    placeFixedAt(p);
                    return true;
                }
                tapDown = false;
                tapPoint = null;
                host.pushUndo();
                host.addCircle(new DrawingView.Circle(new PointF(previewCircle.c.x, previewCircle.c.y), previewCircle.r));
                float d = previewCircle.r * 2f / scale;
                previewCircle = null;
                start = null;
                current = null;
                host.requestRedraw();
                host.notifyCircleDone(d);
                return true;
            }
            tapDown = false;
            tapPoint = null;
            return true;
        }

        return true;
    }

    @Override
    public void onDraw(Canvas canvas) {
        if (previewCircle != null) {
            canvas.drawCircle(previewCircle.c.x, previewCircle.c.y, previewCircle.r, host.getPreviewPaint());
        } else if (start != null && current != null) {
            canvas.drawCircle(start.x, start.y, (float) Math.hypot(current.x - start.x, current.y - start.y), host.getAuxPaint());
        }
    }
}

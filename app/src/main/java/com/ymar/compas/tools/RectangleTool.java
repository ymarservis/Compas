package com.ymar.compas.tools;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PointF;
import android.view.MotionEvent;
import com.ymar.compas.DrawingView;

public class RectangleTool implements Tool {

    public interface Host {
        float getScale();
        Paint getAuxPaint();
        void pushUndo();
        void addLine(DrawingView.Line line);
        void notifyRectDone(float widthMm, float heightMm);
        void requestRedraw();
    }

    private final Host host;
    private PointF start = null;
    private PointF current = null;

    public RectangleTool(Host host) {
        this.host = host;
    }

    @Override
    public int getId() {
        return 2;
    }

    @Override
    public void reset() {
        start = null;
        current = null;
    }

    @Override
    public boolean onTouch(MotionEvent event, PointF rawWorld, PointF snappedWorld) {
        int action = event.getAction();
        if (action == MotionEvent.ACTION_DOWN) {
            start = new PointF(snappedWorld.x, snappedWorld.y);
            current = new PointF(snappedWorld.x, snappedWorld.y);
            host.requestRedraw();
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            current = new PointF(snappedWorld.x, snappedWorld.y);
            host.requestRedraw();
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            if (start != null && current != null) {
                float x1 = Math.min(start.x, current.x);
                float y1 = Math.min(start.y, current.y);
                float x2 = Math.max(start.x, current.x);
                float y2 = Math.max(start.y, current.y);

                host.pushUndo();
                host.addLine(new DrawingView.Line(new PointF(x1, y1), new PointF(x2, y1)));
                host.addLine(new DrawingView.Line(new PointF(x2, y1), new PointF(x2, y2)));
                host.addLine(new DrawingView.Line(new PointF(x2, y2), new PointF(x1, y2)));
                host.addLine(new DrawingView.Line(new PointF(x1, y2), new PointF(x1, y1)));

                float scale = host.getScale();
                host.notifyRectDone((x2 - x1) / scale, (y2 - y1) / scale);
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
            canvas.drawRect(
                    Math.min(start.x, current.x),
                    Math.min(start.y, current.y),
                    Math.max(start.x, current.x),
                    Math.max(start.y, current.y),
                    host.getAuxPaint()
            );
        }
    }
}

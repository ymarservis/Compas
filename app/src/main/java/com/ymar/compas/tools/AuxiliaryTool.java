package com.ymar.compas.tools;

import android.graphics.Canvas;
import android.graphics.PointF;
import android.view.MotionEvent;
import com.ymar.compas.DrawingView;

public class AuxiliaryTool implements Tool {

    public interface Host {
        int getAuxMode();
        float getAuxAngle();
        DrawingView.Line findNearLine(PointF worldPoint, boolean includeAux);
        void setSelectedBase(DrawingView.Line line);
        void clearSelectedBase();
        void pushUndo();
        void addAuxLine(DrawingView.Line line);
        void notifyAuxLineSelected(DrawingView.Line line);
        void requestRedraw();
    }

    private final Host host;
    private DrawingView.Line pendingAuxBase = null;

    public AuxiliaryTool(Host host) {
        this.host = host;
    }

    @Override
    public int getId() {
        return 4;
    }

    @Override
    public void reset() {
        pendingAuxBase = null;
        host.clearSelectedBase();
    }

    public void onModeChanged() {
        pendingAuxBase = null;
        host.clearSelectedBase();
    }

    @Override
    public boolean onTouch(MotionEvent event, PointF rawWorld, PointF snappedWorld) {
        if (event.getAction() != MotionEvent.ACTION_DOWN) {
            return true;
        }

        int mode = host.getAuxMode();
        if (mode == DrawingView.AUX_V) {
            host.pushUndo();
            host.addAuxLine(new DrawingView.Line(new PointF(snappedWorld.x, -5000f), new PointF(snappedWorld.x, 5000f)));
            host.requestRedraw();
            return true;
        }

        if (mode == DrawingView.AUX_H) {
            host.pushUndo();
            host.addAuxLine(new DrawingView.Line(new PointF(-5000f, snappedWorld.y), new PointF(5000f, snappedWorld.y)));
            host.requestRedraw();
            return true;
        }

        if (mode == DrawingView.AUX_ANGLE) {
            host.pushUndo();
            double rad = Math.toRadians(host.getAuxAngle());
            float dx = (float) Math.cos(rad) * 5000f;
            float dy = -(float) Math.sin(rad) * 5000f;
            host.addAuxLine(new DrawingView.Line(
                    new PointF(snappedWorld.x - dx, snappedWorld.y - dy),
                    new PointF(snappedWorld.x + dx, snappedWorld.y + dy)
            ));
            host.requestRedraw();
            return true;
        }

        if (mode == DrawingView.AUX_PARALLEL) {
            DrawingView.Line found = host.findNearLine(snappedWorld, true);
            if (found != null) {
                host.notifyAuxLineSelected(found);
            }
            return true;
        }

        if (mode == DrawingView.AUX_PERP) {
            if (pendingAuxBase == null) {
                DrawingView.Line found = host.findNearLine(snappedWorld, true);
                if (found != null) {
                    pendingAuxBase = found;
                    host.setSelectedBase(found);
                }
                return true;
            } else {
                PointF a = pendingAuxBase.a;
                PointF b = pendingAuxBase.b;
                float dx = b.x - a.x;
                float dy = b.y - a.y;
                float len = (float) Math.hypot(dx, dy);
                if (len == 0f) {
                    return true;
                }
                host.pushUndo();
                float nx = -dy / len;
                float ny = dx / len;
                host.addAuxLine(new DrawingView.Line(
                        new PointF(snappedWorld.x - nx * 5000f, snappedWorld.y - ny * 5000f),
                        new PointF(snappedWorld.x + nx * 5000f, snappedWorld.y + ny * 5000f)
                ));
                pendingAuxBase = null;
                host.clearSelectedBase();
                host.requestRedraw();
                return true;
            }
        }

        return true;
    }

    @Override
    public void onDraw(Canvas canvas) {
        // Отрисовка вспомогательных линий и выбранной базы выполняется в DrawingView
    }
}

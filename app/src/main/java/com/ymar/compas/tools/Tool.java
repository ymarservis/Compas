package com.ymar.compas.tools;

import android.graphics.Canvas;
import android.graphics.PointF;
import android.view.MotionEvent;

public interface Tool {
    int getId();
    void reset();
    boolean onTouch(MotionEvent event, PointF rawWorld, PointF snappedWorld);
    void onDraw(Canvas canvas);
}

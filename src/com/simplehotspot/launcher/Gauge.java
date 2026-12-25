package com.simplehotspot.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

/** A ring that fills clockwise, with a value and a small caption in the middle. */
final class Gauge extends View {
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d = getResources().getDisplayMetrics().density;
    private final float sd = getResources().getDisplayMetrics().scaledDensity;
    private float shown, target;
    private int color;
    private String value = "", caption = "";
    private ValueAnimator anim;

    Gauge(Context c) {
        super(c);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeCap(Paint.Cap.ROUND);
        text.setTextAlign(Paint.Align.CENTER);
    }

    void set(float share, int color, String value, String caption) {
        this.color = color;
        this.value = value;
        this.caption = caption;
        setContentDescription(value + " " + caption);
        float to = Math.max(0, Math.min(1, share));
        if (to != target) {
            target = to;
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(shown, to).setDuration(500);
            anim.addUpdateListener(a -> { shown = (Float) a.getAnimatedValue(); invalidate(); });
            anim.start();
        }
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float stroke = 9 * d, size = Math.min(getWidth(), getHeight()), r = (size - stroke) / 2;
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        ring.setStrokeWidth(stroke);
        ring.setColor(0xFF263044);
        c.drawCircle(cx, cy, r, ring);
        if (shown > 0) {
            ring.setColor(color);
            c.drawArc(cx - r, cy - r, cx + r, cy + r, -90, Math.max(1, 360 * shown), false, ring);
        }
        text.setColor(0xFFFFFFFF);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        text.setTextSize(27 * sd);
        c.drawText(value, cx, cy + 5 * d, text);
        text.setColor(HomeActivity.DIM);
        text.setTypeface(Typeface.DEFAULT);
        text.setTextSize(12 * sd);
        c.drawText(caption, cx, cy + 23 * d, text);
    }
}

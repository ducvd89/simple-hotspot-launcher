package com.simplehotspot.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

/**
 * "Slide to unlock" style control: the knob has to be dragged all the way to the right.
 * Taps and part-way drags do nothing. When its state is already on, the knob rests at the right.
 * While a change is under way it shows a short status instead, such as "Switching to 5 GHz…".
 */
final class Slider extends View {
    private static final int TRACK = 0xFF0C111B, EDGE = 0xFF2C3547, KNOB = 0xFFF4F7FB;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Matrix shift = new Matrix();
    private final float d = getResources().getDisplayMetrics().density;
    private final String prompt, doneText;
    /** Left and right colour of the filled track; the left one also tints the knob's icon. */
    private final int from, to;
    private final Runnable action;
    private LinearGradient shine, fill;
    private ValueAnimator shimmer, slide;
    private boolean done, dragging;
    private String busy;
    /** Knob position from 0 (left) to 1 (right). */
    private float pos, downX, sweep;

    Slider(Context c, String prompt, String doneText, int from, int to, Runnable action) {
        super(c);
        this.prompt = prompt;
        this.doneText = doneText;
        this.from = from;
        this.to = to;
        this.action = action;
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(17 * getResources().getDisplayMetrics().scaledDensity);
        setContentDescription(prompt);
    }

    void setDone(boolean on) {
        done = on;
        setContentDescription(on ? doneText : prompt);
        if (!dragging && busy == null) moveTo(on ? 1 : 0);
        invalidate();
    }

    Slider copy() { return new Slider(getContext(), prompt, doneText, from, to, null); }

    /** Shows a status with the knob held at the right; null goes back to normal. */
    void setBusy(String text) {
        busy = text;
        if (text != null) { if (slide != null) slide.cancel(); pos = 1; setContentDescription(text); }
        else setDone(done);
        invalidate();
    }

    private void moveTo(float to) {
        if (slide != null) slide.cancel();
        if (pos == to) return;
        slide = ValueAnimator.ofFloat(pos, to).setDuration(180);
        slide.addUpdateListener(a -> { pos = (Float) a.getAnimatedValue(); invalidate(); });
        slide.start();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        shimmer = ValueAnimator.ofFloat(-0.4f, 1.4f).setDuration(2600);
        shimmer.setInterpolator(null);
        shimmer.setRepeatCount(ValueAnimator.INFINITE);
        shimmer.addUpdateListener(a -> { sweep = (Float) a.getAnimatedValue(); if (!done || busy != null) invalidate(); });
        shimmer.start();
    }

    @Override protected void onDetachedFromWindow() { shimmer.cancel(); super.onDetachedFromWindow(); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        fill = new LinearGradient(0, 0, w, 0, from, to, Shader.TileMode.CLAMP);
        float r = w * 0.22f;
        shine = new LinearGradient(-r, 0, r, 0, new int[] {0xFF8792A6, 0xFFFFFFFF, 0xFF8792A6}, null, Shader.TileMode.CLAMP);
    }

    private float pad() { return 5 * d; }
    private float knob() { return getHeight() - 2 * pad(); }
    private float travel() { return getWidth() - 2 * pad() - knob(); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (done || busy != null || e.getX() > pad() + knob() + 12 * d) return false;
                if (slide != null) slide.cancel();
                dragging = true;
                downX = e.getX();
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                pos = Math.max(0, Math.min(1, (e.getX() - downX) / travel()));
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                dragging = false;
                boolean reached = pos >= 0.9f;
                if (reached && !done) action.run();
                if (busy == null) moveTo(done ? 1 : 0);
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                moveTo(done ? 1 : 0);
                return true;
        }
        return false;
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), p = pad(), k = knob(), x = p + pos * travel();
        boolean on = done && busy == null;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(TRACK);
        if (on) paint.setShader(fill);
        c.drawRoundRect(0, 0, w, h, h / 2, h / 2, paint);
        paint.setShader(null);
        if (!on) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d);
            paint.setColor(EDGE);
            c.drawRoundRect(d / 2, d / 2, w - d / 2, h - d / 2, h / 2, h / 2, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        String text = busy != null ? busy : on ? doneText : prompt;
        float cx = on || busy != null ? (w - k) / 2 : (w + k) / 2;
        float y = h / 2 - (textPaint.ascent() + textPaint.descent()) / 2;
        if (on) {
            textPaint.setShader(null);
            textPaint.setColor(0xFFFFFFFF);
        } else {
            shift.setTranslate(sweep * w, 0);
            shine.setLocalMatrix(shift);
            textPaint.setShader(shine);
            textPaint.setAlpha(busy != null ? 255 : (int) (255 * Math.max(0, 1 - pos * 2)));
        }
        c.drawText(text, cx, y, textPaint);
        textPaint.setAlpha(255);

        paint.setColor(KNOB);
        c.drawCircle(x + k / 2, h / 2, k / 2, paint);
        float mx = x + k / 2, my = h / 2;
        paint.setColor(from);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3 * d);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        path.reset();
        if (busy != null) {
            float r = k * 0.26f;
            c.drawArc(mx - r, my - r, mx + r, my + r, sweep * 800, 250, false, paint);
            return;
        }
        if (on) {
            path.moveTo(mx - 9 * d, my + d); path.lineTo(mx - 3 * d, my + 7 * d); path.lineTo(mx + 9 * d, my - 6 * d);
        } else {
            path.moveTo(mx - 9 * d, my); path.lineTo(mx + 9 * d, my);
            path.moveTo(mx + 2 * d, my - 7 * d); path.lineTo(mx + 9 * d, my); path.lineTo(mx + 2 * d, my + 7 * d);
        }
        c.drawPath(path, paint);
    }
}

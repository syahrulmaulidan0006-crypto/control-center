package com.example.controlcenter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * Penggeser berbentuk kapsul kaca berisi cairan, versi mendatar dari penggeser di panel.
 * Ikon, nama, dan angkanya berada di dalam kapsul.
 */
class LiquidBar extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path(), clip = new Path();
    private final RectF box = new RectF();
    private final Drawable icon;
    private final String name;
    private final int max, slop;
    private final int[] colors;
    private final boolean wet;
    private final IntFunction<String> shown;
    private final IntConsumer moving, done;
    private int value;
    private float startX, startY, energy, phase;
    private boolean dragging;
    private long last;

    /** value dari 0 sampai max; moving dipanggil selagi digeser, done sesudah dilepas. */
    LiquidBar(Context context, int iconRes, String name, int max, int value, int[] colors,
            IntFunction<String> shown, IntConsumer moving, IntConsumer done) {
        super(context);
        this.icon = context.getDrawable(iconRes).mutate();
        this.name = name;
        this.max = max;
        this.value = Math.max(0, Math.min(max, value));
        this.colors = colors;
        this.shown = shown;
        this.moving = moving;
        this.done = done;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        wet = Prefs.is(context, "liquid", true);
        setFocusable(true);
        describe();
    }

    private void describe() { setContentDescription(name + ", " + shown.apply(value)); }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w),
                Math.round(54 * getResources().getDisplayMetrics().density));
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v,
                getResources().getDisplayMetrics());
    }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight(), r = h / 2;
        long now = SystemClock.uptimeMillis();
        float seconds = last == 0 ? 0 : Math.min(0.05f, (now - last) / 1000f);
        last = now;
        phase += seconds * (2.5f + 7 * energy);
        energy *= (float) Math.exp(-seconds * 1.8f);
        boolean alive = energy > 0.02f;
        if (!alive) {
            energy = 0;
            last = 0;
        }

        box.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(box, r, r, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(0x1CFFFFFF);
        c.drawRect(box, paint);
        float level = value / (float) max;
        if (level > 0) {
            float edge = w * level;
            float room = Math.min(1, Math.min(level, 1 - level) * 8);
            float tall = wet ? (3.5f + 5 * energy) * d * room : 0;
            path.reset();
            path.moveTo(0, 0);
            for (int i = 0; i <= 24; i++) {
                float y = h * i / 24f;
                float x = edge + tall * (float) Math.sin(i / 24f * 5.2f + phase);
                path.lineTo(level >= 1 ? w : x, y);
            }
            path.lineTo(0, h);
            path.close();
            paint.setColor(0xFFFFFFFF);
            paint.setShader(new LinearGradient(0, 0, 0, h, colors, null, Shader.TileMode.CLAMP));
            c.drawPath(path, paint);
            paint.setShader(null);
        }
        // Kilau tipis di bagian atas kaca.
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new LinearGradient(0, 0, 0, h * 0.5f, 0x2EFFFFFF, 0x00FFFFFF,
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h * 0.5f, paint);
        paint.setShader(null);
        c.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d);
        paint.setColor(0x6BFFFFFF);
        box.inset(d / 2, d / 2);
        c.drawRoundRect(box, r, r, paint);
        paint.setStyle(Paint.Style.FILL);

        int size = Math.round(22 * d), left = Math.round(18 * d);
        icon.setTint(0xFFFFFFFF);
        icon.setBounds(left, Math.round((h - size) / 2), left + size,
                Math.round((h + size) / 2));
        icon.draw(c);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setColor(0xFFFFFFFF);
        paint.setShadowLayer(4 * d, 0, d, 0x99000000);
        paint.setTextSize(sp(14));
        paint.setTextAlign(Paint.Align.RIGHT);
        String number = shown.apply(value);
        float base = h / 2 - (paint.ascent() + paint.descent()) / 2;
        c.drawText(number, w - 18 * d, base, paint);
        float numberWidth = paint.measureText(number);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(sp(13));
        float from = left + size + 10 * d, room = w - 18 * d - numberWidth - 8 * d - from;
        float wide = paint.measureText(name);
        // Nama panjang di layar sempit dikecilkan, bukan dipotong.
        if (wide > room && room > 0) paint.setTextSize(paint.getTextSize() * room / wide);
        c.drawText(name, from, h / 2 - (paint.ascent() + paint.descent()) / 2, paint);
        paint.clearShadowLayer();
        if (alive) postInvalidateOnAnimation();
    }

    private void set(int next) {
        next = Math.max(0, Math.min(max, next));
        if (next == value) return;
        energy = Math.min(1, energy + Math.abs(next - value) * 4f / max + 0.1f);
        value = next;
        if (value == 0 || value == max) Haptic.tick(getContext());
        describe();
        if (moving != null) moving.accept(value);
        invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            startX = e.getX();
            startY = e.getY();
            dragging = false;
            return true;
        }
        float dx = Math.abs(e.getX() - startX), dy = Math.abs(e.getY() - startY);
        // Geseran tegak diserahkan ke halaman agar tetap bisa digulir.
        if (action == MotionEvent.ACTION_MOVE && !dragging && dx > slop && dx > dy) {
            dragging = true;
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        boolean tap = action == MotionEvent.ACTION_UP && !dragging && dx <= slop && dy <= slop;
        if (dragging && action == MotionEvent.ACTION_MOVE || tap) {
            set(Math.round(e.getX() / getWidth() * max));
        }
        if (action == MotionEvent.ACTION_UP && (dragging || tap)
                || action == MotionEvent.ACTION_CANCEL && dragging) {
            dragging = false;
            if (done != null) done.accept(value);
        }
        return true;
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0, max, value));
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override public boolean performAccessibilityAction(int action, Bundle args) {
        int step = Math.max(1, max / 20);
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            set(value + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? step : -step));
            if (done != null) done.accept(value);
            return true;
        }
        return super.performAccessibilityAction(action, args);
    }
}

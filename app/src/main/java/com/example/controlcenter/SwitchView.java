package com.example.controlcenter;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Saklar kaca halaman aplikasi: bening saat mati, berisi warna tombol saat nyala. */
class SwitchView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final int[] colors;
    private boolean on;
    private float position;
    private ValueAnimator animator;

    SwitchView(Context context, int[] colors, boolean start) {
        super(context);
        this.colors = colors;
        on = start;
        position = start ? 1 : 0;
    }

    boolean isOn() { return on; }

    void setOn(boolean value) {
        if (value == on) return;
        on = value;
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(position, value ? 1 : 0);
        animator.setDuration(240);
        animator.addUpdateListener(v -> {
            position = (float) v.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight(), r = h / 2;
        box.set(d / 2, d / 2, w - d / 2, h - d / 2);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(0x24FFFFFF);
        c.drawRoundRect(box, r, r, paint);
        if (position > 0) {
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(Math.round(255 * position));
            paint.setShader(new LinearGradient(0, 0, 0, h, colors, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(box, r, r, paint);
            paint.setShader(null);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d);
        paint.setColor(0x80FFFFFF);
        c.drawRoundRect(box, r, r, paint);
        paint.setStyle(Paint.Style.FILL);
        // Di warna putih, bulatannya gelap agar tetap terlihat.
        boolean light = position > 0.5f && colors[0] == 0xFFFFFFFF;
        paint.setColor(light ? Ui.DARK : 0xFFFFFFFF);
        paint.setShadowLayer(3 * d, 0, d, 0x59000000);
        c.drawCircle(r + (w - h) * position, r, r - 3 * d, paint);
        paint.clearShadowLayer();
    }
}

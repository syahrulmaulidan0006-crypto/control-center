package com.example.controlcenter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.BatteryManager;
import android.os.SystemClock;

/** Isi kartu kapsul saat dicas: persen dan bilah cairan di bawah kamera. */
class ChargeFace extends Face {
    private final Island island;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();
    private String remaining = "";
    private long asked;

    ChargeFace(Context context, float unit, Island island) {
        super(context, unit);
        this.island = island;
        setWillNotDraw(false);
        setContentDescription("Mengisi daya " + island.level() + " persen");
    }

    /** Perkiraan waktu sampai penuh dari sistem; kosong bila belum diketahui. */
    static String remaining(Context c, int level) {
        if (level >= 100) return "Baterai penuh";
        long left = c.getSystemService(BatteryManager.class).computeChargeTimeRemaining();
        if (left <= 0) return "";
        long minutes = Math.max(1, left / 60000);
        return "Penuh dalam " + (minutes >= 60 ? minutes / 60 + " jam " : "")
                + minutes % 60 + " menit";
    }

    @Override boolean live() { return opened < 2.4f; }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        if (asked == 0 || now - asked > 1000) {
            asked = now;
            remaining = remaining(getContext(), island.level());
        }
        float shown = Water.smooth(0.2f, 0.6f, opened - 1.0f)
                * (closing < 0 ? 1 : 1 - Water.smooth(0, 0.25f, closing));
        if (shown <= 0) return;
        float rest = 1 - Water.clamp((opened - 0.3f) / 1.8f);
        float fill = 1 - rest * rest * rest;
        c.save();
        c.scale(u, u);
        c.saveLayerAlpha(0, 0, 314, 120, Math.round(255 * shown));
        float grow = Water.mix(0.7f, 1, Water.clamp(Water.spring(opened - 0.9f, 6.5f, 8)));
        c.scale(grow, grow, 157, 0);
        Drawable bolt = getContext().getDrawable(R.drawable.ic_bolt).mutate();
        bolt.setTint(0xFF7DFFB8);
        bolt.setBounds(0, 10, 20, 30);
        bolt.draw(c);
        paint.setShadowLayer(6, 0, 2, 0x73000000);
        paint.setColor(0xFFFFFFFF);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(15);
        paint.setTextAlign(Paint.Align.LEFT);
        c.drawText("Mengisi daya", 26, 25, paint);
        paint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        paint.setTextSize(38);
        paint.setTextAlign(Paint.Align.RIGHT);
        c.drawText(Math.round(island.level() * fill) + "%", 314, 33, paint);
        paint.clearShadowLayer();
        bar.set(0, 50, 314, 68);
        paint.setColor(0x59000000);
        c.drawRoundRect(bar, 9, 9, paint);
        float wide = Math.max(18, 314 * island.level() * fill / 100f);
        paint.setColor(0xFFFFFFFF);
        paint.setShadowLayer(10, 0, 0, 0xD95CF29A);
        paint.setShader(new LinearGradient(0, 0, wide, 0,
                island.level() <= 20 ? 0xFFF8781F : 0xFF1FC9A0,
                island.level() <= 20 ? 0xFFFFC14D : 0xFF5CF29A, Shader.TileMode.CLAMP));
        bar.right = wide;
        c.drawRoundRect(bar, 9, 9, paint);
        paint.setShader(null);
        paint.clearShadowLayer();
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(12);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(0xD9FFFFFF);
        c.drawText(remaining, 157, 94, paint);
        c.restore();
        c.restore();
    }
}

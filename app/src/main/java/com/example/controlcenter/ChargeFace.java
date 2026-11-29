package com.example.controlcenter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/** Isi kartu kapsul saat dicas: persen dan bilah cairan di bawah kamera. */
class ChargeFace extends Face {
    private final Island island;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();

    ChargeFace(Context context, float unit, Island island) {
        super(context, unit);
        this.island = island;
        setWillNotDraw(false);
        setContentDescription("Mengisi daya " + island.level() + " persen");
    }

    /** Perkiraan waktu sampai penuh dari sistem; kosong bila belum diketahui. */
    static String remaining(Context c, int level) {
        if (level >= 100) return "Baterai penuh";
        long left = c.getSystemService(android.os.BatteryManager.class)
                .computeChargeTimeRemaining();
        if (left <= 0) return "";
        long minutes = Math.max(1, left / 60000);
        return "Penuh dalam " + (minutes >= 60 ? minutes / 60 + " jam " : "")
                + minutes % 60 + " menit";
    }

    @Override boolean live() { return opened < 2.4f; }

    @Override protected void onDraw(Canvas c) {
        float shown = Water.smooth(0.2f, 0.6f, opened - 1.0f)
                * (closing < 0 ? 1 : 1 - Water.smooth(0, 0.25f, closing));
        if (shown <= 0) return;
        float rest = 1 - Water.clamp((opened - 0.3f) / 1.8f);
        float fill = 1 - rest * rest * rest;
        c.save();
        c.scale(u, u);
        c.saveLayerAlpha(0, 0, 390, 112, Math.round(255 * shown));
        float grow = Water.mix(0.8f, 1, Water.clamp(Water.spring(opened - 0.9f, 6.5f, 8)));
        c.scale(grow, grow, 195, 56);
        paint.setShadowLayer(6, 0, 1, 0x8C000000);
        paint.setColor(0xFFFFFFFF);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(15);
        paint.setTextAlign(Paint.Align.LEFT);
        c.drawText(island.level() >= 100 ? "Baterai penuh" : "Mengisi daya", 24, 46, paint);
        paint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        paint.setTextSize(34);
        paint.setTextAlign(Paint.Align.RIGHT);
        c.drawText(Math.round(island.level() * fill) + "%", 366, 53, paint);
        paint.clearShadowLayer();
        bar.set(24, 72, 366, 90);
        paint.setColor(0x4D000000);
        c.drawRoundRect(bar, 9, 9, paint);
        float wide = Math.max(18, 342 * island.level() * fill / 100f);
        paint.setColor(0xFFFFFFFF);
        paint.setShadowLayer(9, 0, 0, 0x995CF29A);
        paint.setShader(new LinearGradient(24, 0, 24 + wide, 0,
                island.level() <= 20 ? 0xFFF8781F : 0xFF1FC9A0,
                island.level() <= 20 ? 0xFFFFC14D : 0xFF5CF29A, Shader.TileMode.CLAMP));
        bar.right = 24 + wide;
        c.drawRoundRect(bar, 9, 9, paint);
        paint.setShader(null);
        paint.clearShadowLayer();
        c.restore();
        c.restore();
    }
}

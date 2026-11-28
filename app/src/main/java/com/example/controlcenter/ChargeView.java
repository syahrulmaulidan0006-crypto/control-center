package com.example.controlcenter;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.view.View;
import java.util.Date;

import static com.example.controlcenter.Water.clamp;
import static com.example.controlcenter.Water.mix;
import static com.example.controlcenter.Water.smooth;
import static com.example.controlcenter.Water.spring;

/**
 * Animasi pengisian daya selayar penuh: cahaya hijau menyapu, latar memburam, kapsul naik lalu
 * mekar menjadi kartu kaca, dan akhirnya terbang ke arah kamera. Ketuk untuk menutup.
 */
class ChargeView extends View {
    /** Detik saat kartu mulai pergi. */
    private static final float STAY = 5.4f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Bitmap back;
    private final int level;
    private final boolean endCapsule;
    private long began, dismissed;
    private float leaving = STAY;
    private String remaining = "";
    private long asked;
    private java.util.function.Consumer<Boolean> done;
    private boolean finished;
    private final Runnable end = () -> finish(true);

    /**
     * back: potret layar yang sudah diburamkan (boleh null). endCapsule: tutup dengan kapsul
     * persen sendiri, dipakai bila sesudahnya tidak disambung kapsul kamera.
     */
    ChargeView(Context context, int level, Bitmap back, boolean endCapsule) {
        super(context);
        this.level = level;
        this.back = back;
        this.endCapsule = endCapsule;
        setContentDescription("Mengisi daya " + level + " persen");
        setOnClickListener(v -> close());
    }

    private float length() { return leaving + (endCapsule ? 2.0f : 0.75f); }

    /** done menerima true bila pengisi daya masih terpasang. */
    void play(java.util.function.Consumer<Boolean> done) {
        this.done = done;
        began = SystemClock.uptimeMillis();
        // Dihapus dengan penjadwalan sendiri, tidak bergantung pada penggambaran.
        handler.postDelayed(end, (long) (length() * 1000));
        invalidate();
    }

    /** Ketukan: langsung ke gerakan penutup. */
    void close() {
        float now = (SystemClock.uptimeMillis() - began) / 1000f;
        if (now >= leaving) return;
        leaving = now;
        handler.removeCallbacks(end);
        handler.postDelayed(end, (long) ((length() - now) * 1000));
        invalidate();
    }

    /** Pengisi daya dicabut: memudar saja. */
    void dismiss() {
        if (dismissed != 0) return;
        dismissed = SystemClock.uptimeMillis();
        handler.removeCallbacks(end);
        handler.postDelayed(() -> finish(false), 320);
        invalidate();
    }

    private void finish(boolean plugged) {
        if (finished) return;
        finished = true;
        if (done != null) done.accept(plugged);
    }

    @Override protected void onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        if (asked == 0 || now - asked > 1000) {
            asked = now;
            remaining = ChargeFace.remaining(getContext(), level);
        }
        float t = (now - began) / 1000f, k = t - leaving;
        float w = getWidth(), h = getHeight();
        float u = Math.min(w, h) / 390f, wide = w / u, tall = h / u, cx = wide / 2;
        float gone = smooth(0, 0.7f, k);
        float here = smooth(0.1f, 0.75f, t) * (1 - gone);
        if (dismissed != 0) setAlpha(1 - clamp((now - dismissed) / 300f));
        c.save();
        c.scale(u, u);
        background(c, wide, tall, here);

        // Sapuan cahaya hijau dari bawah.
        float sweep = clamp(t / 1.3f);
        if (sweep < 1) {
            float y = mix(tall + 130, -130, sweep);
            c.save();
            c.scale(2.3f, 1, cx, y);
            glow(c, cx, y, 130, (float) Math.sin(Math.PI * sweep) * 0.85f);
            c.restore();
        }
        // Tepi layar bercahaya hijau.
        float spread = 46 + 16 * (float) Math.sin(t * 3);
        edge(c, 0, 0, 0, spread, 0, 0, wide, spread, here);
        edge(c, 0, tall, 0, tall - spread, 0, tall - spread, wide, tall, here);
        edge(c, 0, 0, spread, 0, 0, 0, spread, tall, here);
        edge(c, wide, 0, wide - spread, 0, wide - spread, 0, wide, tall, here);

        clock(c, cx, mix(40, 92, smooth(0.6f, 1.5f, t)) * tall / 844,
                smooth(0.6f, 1.3f, t) * (1 - gone));
        card(c, u, cx, tall, t, k, gone);
        if (endCapsule) capsule(c, cx, k);

        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(12);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(Theme.alpha(0xFFFFFFFF, Math.round(110 * here)));
        c.drawText("Ketuk untuk menutup", cx, tall - 48, paint);
        c.restore();
        if (!finished) postInvalidateOnAnimation();
    }

    /** Latar: potret yang diburamkan lalu digelapkan; tanpa potret hampir pekat. */
    private void background(Canvas c, float wide, float tall, float here) {
        paint.setShader(null);
        if (back != null) {
            paint.setColor(Theme.alpha(0xFF000000, Math.round(255 * clamp(here * 1.4f))));
            box.set(0, 0, wide, tall);
            c.drawBitmap(back, null, box, paint);
            paint.setColor(Theme.alpha(0xFF030610, Math.round(120 * here)));
            c.drawRect(box, paint);
        } else {
            paint.setColor(0xFFFFFFFF);
            paint.setShader(new LinearGradient(0, 0, 0, tall,
                    Theme.alpha(0xFF0B1226, Math.round(250 * here)),
                    Theme.alpha(0xFF03050B, Math.round(250 * here)), Shader.TileMode.CLAMP));
            c.drawRect(0, 0, wide, tall, paint);
            paint.setShader(null);
        }
    }

    /** Pita cahaya di satu tepi: terang di (x1,y1), habis di (x2,y2). */
    private void edge(Canvas c, float x1, float y1, float x2, float y2, float left, float top,
            float right, float bottom, float alpha) {
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new LinearGradient(x1, y1, x2, y2, new int[]{
                Theme.alpha(0xFF50F0AA, Math.round(120 * alpha)),
                Theme.alpha(0xFF50F0AA, Math.round(36 * alpha)), 0x0050F0AA},
                new float[]{0, 0.4f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(left, top, right, bottom, paint);
        paint.setShader(null);
    }

    private void glow(Canvas c, float x, float y, float r, float alpha) {
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new RadialGradient(x, y, r,
                Theme.alpha(0xFF6EFFBE, Math.round(255 * clamp(alpha))), 0x006EFFBE,
                Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, paint);
        paint.setShader(null);
    }

    private void clock(Canvas c, float cx, float y, float alpha) {
        if (alpha <= 0.01f) return;
        Date now = new Date();
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setShadowLayer(10, 0, 2, Theme.alpha(0xFF000000, Math.round(90 * alpha)));
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(17);
        paint.setColor(Theme.alpha(0xFFFFFFFF, Math.round(217 * alpha)));
        c.drawText(new java.text.SimpleDateFormat("EEEE, d MMMM",
                new java.util.Locale("id")).format(now), cx, y + 16, paint);
        paint.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        paint.setTextSize(92);
        paint.setColor(Theme.alpha(0xFFFFFFFF, Math.round(255 * alpha)));
        c.drawText(DateFormat.getTimeFormat(getContext()).format(now), cx, y + 104, paint);
        paint.clearShadowLayer();
    }

    private void card(Canvas c, float u, float cx, float tall, float t, float k, float gone) {
        float alpha = smooth(0.15f, 0.35f, t) * (1 - smooth(0.35f, 0.65f, k));
        if (alpha <= 0.01f) return;
        float open = spring(t - 0.55f, 6.5f, 8) * (1 - gone);
        float rise = spring(t - 0.2f, 6.5f, 8);
        float wide = mix(150, 326, open), high = mix(46, 330, open);
        float cy = mix(mix(tall + 56, tall * 470 / 844, rise), 28, gone);
        float radius = Math.max(23, mix(23, 62, open));
        radius = Math.min(radius, Math.min(wide, high) / 2);
        box.set(cx - wide / 2, cy - high / 2, cx + wide / 2, cy + high / 2);
        c.saveLayerAlpha(0, -60, cx * 2, tall + 80, Math.round(255 * alpha));
        path.reset();
        path.addRoundRect(box, radius, radius, Path.Direction.CW);
        // Bayangan hanya di luar kaca.
        c.save();
        c.clipOutPath(path);
        paint.setColor(0xFF000000);
        paint.setShadowLayer(34, 0, 14, 0x59000000);
        c.drawRoundRect(box, radius, radius, paint);
        paint.clearShadowLayer();
        c.restore();
        if (back != null) {
            BitmapShader shader = new BitmapShader(back, Shader.TileMode.CLAMP,
                    Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            m.setScale(getWidth() / u / back.getWidth(), getHeight() / u / back.getHeight());
            shader.setLocalMatrix(m);
            paint.setColor(0xFFFFFFFF);
            paint.setShader(shader);
            c.drawRoundRect(box, radius, radius, paint);
            // Sedikit digelapkan agar angka putih tetap terbaca di layar terang.
            paint.setShader(null);
            paint.setColor(0x380A1024);
            c.drawRoundRect(box, radius, radius, paint);
        } else {
            paint.setShader(null);
            paint.setColor(0xB3141C34);
            c.drawRoundRect(box, radius, radius, paint);
        }
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new LinearGradient(box.left, box.top, box.left + wide * 0.35f,
                box.bottom, new int[]{0x33FFFFFF, 0x0FFFFFFF, 0x1AFFFFFF},
                new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(box, radius, radius, paint);
        paint.setShader(null);
        c.save();
        c.clipPath(path);
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 1; i <= 3; i++) {
            paint.setColor(0x0DFFFFFF);
            paint.setStrokeWidth(i * 8);
            c.drawRoundRect(box, radius, radius, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        contents(c, cx, cy, t,
                smooth(0.8f, 1.35f, t) * (1 - smooth(0, 0.25f, k)), mix(0.7f, 1, clamp(open)));
        c.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new LinearGradient(0, box.top, 0, box.bottom,
                new int[]{0xBFFFFFFF, 0x24FFFFFF, 0x1FFFFFFF, 0x73FFFFFF},
                new float[]{0, 0.25f, 0.75f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(box, radius, radius, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        c.restore();
    }

    private void contents(Canvas c, float cx, float cy, float t, float alpha, float scale) {
        if (alpha <= 0.01f) return;
        float rest = 1 - clamp((t - 0.9f) / 1.8f);
        float fill = 1 - rest * rest * rest;
        int bright = level <= 20 ? 0xFFFFC14D : 0xFF5CF29A;
        int deep = level <= 20 ? 0xFFF8781F : 0xFF1FC9A0;
        int soft = level <= 20 ? 0xFFFFD28A : 0xFF8DFFC4;
        c.save();
        c.scale(scale, scale, cx, cy);
        c.saveLayerAlpha(cx - 170, cy - 130, cx + 170, cy + 130, Math.round(255 * alpha));
        paint.setShadowLayer(8, 0, 2, 0x40000000);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(15);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setColor(soft);
        float label = paint.measureText("Mengisi daya"), from = cx - (label + 22) / 2;
        Drawable bolt = getContext().getDrawable(R.drawable.ic_bolt).mutate();
        bolt.setTint(soft);
        bolt.setBounds((int) from, (int) cy - 112, (int) from + 18, (int) cy - 94);
        bolt.draw(c);
        c.drawText("Mengisi daya", from + 22, cy - 98, paint);

        String number = String.valueOf(Math.round(level * fill));
        paint.setColor(0xFFFFFFFF);
        paint.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        paint.setTextSize(112);
        float digits = paint.measureText(number);
        paint.setTextSize(40);
        float sign = paint.measureText("%");
        float left = cx - (digits + sign + 3) / 2;
        c.drawText("%", left + digits + 3, cy + 22, paint);
        paint.setTextSize(112);
        c.drawText(number, left, cy + 22, paint);
        paint.clearShadowLayer();

        box.set(cx - 125, cy + 48, cx + 125, cy + 78);
        paint.setColor(0x40000000);
        c.drawRoundRect(box, 15, 15, paint);
        box.right = box.left + Math.max(30, 250 * level * fill / 100f);
        paint.setColor(0xFFFFFFFF);
        paint.setShadowLayer(14, 0, 0, Theme.alpha(bright, 0xCC));
        paint.setShader(new LinearGradient(box.left, 0, box.right, 0, deep, bright,
                Shader.TileMode.CLAMP));
        c.drawRoundRect(box, 15, 15, paint);
        paint.setShader(null);
        paint.clearShadowLayer();

        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(14);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(0xD9FFFFFF);
        c.drawText(remaining, cx, cy + 110, paint);
        c.restore();
        c.restore();
    }

    /** Kapsul kecil hitam berisi persen di dekat status bar, penutup animasi. */
    private void capsule(Canvas c, float cx, float k) {
        float alpha = smooth(0.5f, 0.75f, k) * (1 - smooth(1.65f, 1.98f, k));
        if (alpha <= 0.01f) return;
        float grow = spring(k - 0.5f, 6.5f, 8);
        float y = mix(-10, 10, grow), half = 75 * mix(0.4f, 1, clamp(grow));
        c.saveLayerAlpha(cx - 90, -20, cx + 90, 70, Math.round(255 * alpha));
        paint.setColor(0xFF000000);
        c.drawRoundRect(cx - half, y, cx + half, y + 34, 17, 17, paint);
        Drawable bolt = getContext().getDrawable(R.drawable.ic_bolt).mutate();
        bolt.setTint(0xFF3BE08F);
        bolt.setBounds((int) (cx - half) + 14, (int) y + 9, (int) (cx - half) + 30,
                (int) y + 25);
        bolt.draw(c);
        paint.setColor(0xFF3BE08F);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(14);
        paint.setTextAlign(Paint.Align.RIGHT);
        c.drawText(level + "%", cx + half - 16, y + 22, paint);
        c.restore();
    }
}

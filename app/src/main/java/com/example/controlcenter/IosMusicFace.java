package com.example.controlcenter;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.media.session.MediaController;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;

/**
 * Kartu musik gaya Dynamic Island iOS 26: sampul persegi membulat di kiri, judul dan penyanyi,
 * batang equalizer di kanan, garis progres tipis dengan waktu, dan tiga tombol putih tanpa latar.
 * Semua ukuran memakai satuan desain (lebar layar = 390) sehingga menyesuaikan tiap HP.
 */
class IosMusicFace extends Face {
    /** Tinggi isi kartu dalam satuan desain (iOS: 132 pada layar 393). */
    static final float TALL = 170;
    private static final float LEFT = 24, RIGHT = 366, ART = 62, TOP = 22;
    private static final float[] KEY_X = {140, 195, 250};
    private static final float KEY_Y = 140;

    private final Island island;
    private final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();
    private final View[] keys = new View[3];
    private float bars = 0;
    private long ticked;
    private final float[] level = {0.3f, 0.6f, 0.45f, 0.8f, 0.5f, 0.7f, 0.35f};

    IosMusicFace(Context context, float unit, Island island) {
        super(context, unit);
        this.island = island;
        setWillNotDraw(false);
        String[] names = {"Lagu sebelumnya", "Putar atau jeda", "Lagu berikutnya"};
        for (int i = 0; i < 3; i++) {
            int index = i;
            View b = new View(context);
            b.setContentDescription(names[i]);
            b.setOnClickListener(v -> press(index));
            b.setOnTouchListener((v, e) -> { invalidate(); return false; });
            keys[i] = b;
            place(b, KEY_X[i] - 26, KEY_Y - 22, 52, 44);
        }
        View art = new View(context);
        art.setContentDescription("Buka aplikasi musik");
        art.setOnClickListener(v -> island.openPlayer());
        place(art, LEFT - 4, TOP - 4, ART + 8, ART + 8);
        View seek = new View(context);
        seek.setContentDescription("Posisi lagu");
        seek.setOnTouchListener((v, e) -> {
            long total = island.duration();
            if (total <= 0) return false;
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                MediaController player = island.player();
                if (player == null) return true;
                Haptic.tick(getContext());
                island.seek((long) (total * Water.clamp(e.getX() / Math.max(1, v.getWidth()))));
            }
            return true;
        });
        place(seek, LEFT + 40, 88, RIGHT - LEFT - 84, 24);
    }

    private void press(int which) {
        MediaController player = island.player();
        if (player == null) return;
        Haptic.click(getContext());
        MediaController.TransportControls t = player.getTransportControls();
        if (which == 0) t.skipToPrevious();
        else if (which == 2) t.skipToNext();
        else if (island.playing()) t.pause();
        else t.play();
        island.soon();
    }

    @Override boolean live() { return true; }

    /** Satu bagian muncul dengan gaya iOS: membesar dari 92% sambil menjadi jelas. */
    private int layer(Canvas c, float start) {
        float a = seen(start);
        int saved = c.saveLayerAlpha(-40, -40, 430, 190, Math.round(255 * a));
        float s = 0.92f + 0.08f * Water.spring(opened - start, 4.6f, 9f);
        c.scale(s, s, 195, 60);
        return saved;
    }

    @Override protected void onDraw(Canvas c) {
        c.save();
        c.scale(u, u);
        long total = island.duration(), now = island.position();
        boolean playing = island.playing();

        int saved = layer(c, 0.20f);
        cover(c);
        c.restoreToCount(saved);

        saved = layer(c, 0.28f);
        text(c, island.title().isEmpty() ? "Sedang diputar" : island.title(), LEFT + ART + 14, 47,
                17f, 0xFFFFFFFF, true, RIGHT - 52 - (LEFT + ART + 14));
        text(c, island.artist(), LEFT + ART + 14, 68, 15f, 0x99FFFFFF, false,
                RIGHT - 52 - (LEFT + ART + 14));
        equalizer(c, playing);
        c.restoreToCount(saved);

        saved = layer(c, 0.36f);
        progress(c, now, total);
        c.restoreToCount(saved);

        saved = layer(c, 0.44f);
        keys(c, playing);
        c.restoreToCount(saved);
        c.restore();
        if (closing < 0) postInvalidateOnAnimation();
    }

    private void cover(Canvas c) {
        box.set(LEFT, TOP, LEFT + ART, TOP + ART);
        paint.setColor(0xFF2A2A30);
        paint.setShadowLayer(10, 0, 4, 0x55000000);
        c.drawRoundRect(box, 13, 13, paint);
        paint.clearShadowLayer();
        Bitmap art = island.cover();
        if (art != null) {
            BitmapShader shader = new BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float scale = ART / Math.min(art.getWidth(), art.getHeight());
            Matrix m = new Matrix();
            m.setScale(scale, scale);
            m.postTranslate(box.centerX() - art.getWidth() * scale / 2,
                    box.centerY() - art.getHeight() * scale / 2);
            shader.setLocalMatrix(m);
            paint.setShader(shader);
        } else {
            paint.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom,
                    new int[]{0xFFFF7A9C, 0xFF8A6BFF, 0xFF4FC3FF}, null, Shader.TileMode.CLAMP));
        }
        c.drawRoundRect(box, 13, 13, paint);
        paint.setShader(null);
        // Tepi tipis supaya sampul gelap tetap terlihat.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.8f);
        paint.setColor(0x33FFFFFF);
        c.drawRoundRect(box, 13, 13, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void text(Canvas c, String value, float x, float y, float size, int color,
            boolean bold, float room) {
        paint.setTypeface(bold ? Typeface.create("sans-serif-medium", Typeface.BOLD)
                : Typeface.DEFAULT);
        paint.setTextSize(size);
        paint.setColor(color);
        String shown = TextUtils.ellipsize(value, paint, room, TextUtils.TruncateAt.END).toString();
        c.drawText(shown, x, y, paint);
    }

    /** Ikon gelombang suara di pojok kanan atas; bergerak saat lagu diputar, diam saat dijeda. */
    private void equalizer(Canvas c, boolean playing) {
        long now = SystemClock.uptimeMillis();
        if (now - ticked > 110) {
            ticked = now;
            for (int i = 0; i < level.length; i++) {
                float target = playing ? 0.2f + 0.8f * (float) Math.random() : 0.18f;
                level[i] += (target - level[i]) * 0.6f;
            }
        }
        float x = RIGHT - 34, mid = 44;
        for (int i = 0; i < level.length; i++) {
            float h = 5 + 22 * level[i];
            paint.setColor(i % 2 == 0 ? 0xFFB77AD0 : 0xFFD08CE0);
            paint.setAlpha(190);
            box.set(x + i * 5f, mid - h / 2, x + i * 5f + 2.6f, mid + h / 2);
            c.drawRoundRect(box, 1.3f, 1.3f, paint);
        }
    }

    private void progress(Canvas c, long now, long total) {
        float y = 100, from = LEFT + 40, to = RIGHT - 44;
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(12.5f);
        paint.setColor(0x99FFFFFF);
        c.drawText(clock(now), LEFT, y + 4.5f, paint);
        String end = total > 0 ? "-" + clock(Math.max(0, total - now)) : "--:--";
        c.drawText(end, RIGHT - paint.measureText(end), y + 4.5f, paint);
        paint.setColor(0x4DFFFFFF);
        box.set(from, y - 3, to, y + 3);
        c.drawRoundRect(box, 3, 3, paint);
        float f = total > 0 ? Water.clamp(now / (float) total) : 0;
        paint.setColor(0xFFFFFFFF);
        box.set(from, y - 3, from + (to - from) * f, y + 3);
        c.drawRoundRect(box, 3, 3, paint);
    }

    private void airplay(Canvas c, float x, float y) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.1f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0xFFFFFFFF);
        box.set(x - 11, y - 11, x + 11, y + 11);
        c.drawArc(box, 140, 260, false, paint);
        box.set(x - 6, y - 6, x + 6, y + 6);
        c.drawArc(box, 140, 260, false, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeCap(Paint.Cap.BUTT);
        path.reset();
        path.moveTo(x - 6.5f, y + 11);
        path.lineTo(x + 6.5f, y + 11);
        path.lineTo(x, y + 3.5f);
        path.close();
        c.drawPath(path, paint);
    }

    private void keys(Canvas c, boolean playing) {
        paint.setColor(0xFFFFFFFF);
        airplay(c, RIGHT - 12, KEY_Y - 2);
        for (int i = 0; i < 3; i++) {
            float x = KEY_X[i], y = KEY_Y - 2;
            c.save();
            // Ditekan: mengecil sedikit lalu melenting kembali, seperti iOS.
            if (keys[i].isPressed()) c.scale(0.84f, 0.84f, x, y);
            if (i == 1) {
                if (playing) {
                    box.set(x - 8.5f, y - 10, x - 2.5f, y + 10);
                    c.drawRoundRect(box, 2, 2, paint);
                    box.set(x + 2.5f, y - 10, x + 8.5f, y + 10);
                    c.drawRoundRect(box, 2, 2, paint);
                } else {
                    triangle(c, x - 6, y, 17, 21);
                }
            } else {
                c.scale(i == 0 ? -1 : 1, 1, x, y);
                triangle(c, x - 11, y, 11, 15);
                triangle(c, x, y, 11, 15);
            }
            c.restore();
        }
    }

    private void triangle(Canvas c, float x, float y, float w, float h) {
        path.reset();
        path.moveTo(x, y - h / 2);
        path.lineTo(x + w, y);
        path.lineTo(x, y + h / 2);
        path.close();
        c.drawPath(path, paint);
    }

    private static String clock(long ms) {
        long s = Math.max(0, ms / 1000);
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }
}

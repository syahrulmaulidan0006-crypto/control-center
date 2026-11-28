package com.example.controlcenter;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.media.session.MediaController;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import java.util.List;

/**
 * Pemutar ringkas: sampul dari aplikasi musik, piringan hitam yang berputar, lirik di samping
 * sampul, gelombang durasi, dan tiga tombol.
 */
class MusicFace extends Face {
    private static final float WIDE = 362;
    private static Bitmap disc;
    private static float angle;
    private static long turned;

    private final Island island;
    private final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();
    private final View[] buttons = new View[3];

    MusicFace(Context context, float unit, Island island) {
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
            buttons[i] = b;
            place(b, WIDE / 2 - 26 + (i - 1) * 90, 204, 52, 52);
        }
        View art = new View(context);
        art.setContentDescription("Buka aplikasi musik");
        art.setOnClickListener(v -> island.openPlayer());
        place(art, 18, 20, 104, 104);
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
        place(seek, WIDE / 2 - 159, 138, 318, 48);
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

    @Override boolean live() { return island.playing(); }

    static Bitmap disc(Context c) {
        if (disc == null) disc = BitmapFactory.decodeResource(c.getResources(), R.drawable.piringan);
        return disc;
    }

    /** Sudut putar piringan; hanya maju selagi lagu diputar. */
    static float angle(boolean playing) {
        long now = SystemClock.uptimeMillis();
        if (playing && turned != 0) angle = (angle + Math.min(200, now - turned) * 0.12f) % 360;
        turned = now;
        return angle;
    }

    static void drawDisc(Context context, Canvas c, Paint paint, float cx, float cy, float r,
            float turn) {
        Bitmap image = disc(context);
        c.save();
        c.rotate(turn, cx, cy);
        paint.setShader(null);
        c.drawBitmap(image, null, new RectF(cx - r, cy - r, cx + r, cy + r), paint);
        c.restore();
    }

    private int layer(Canvas c, float start) {
        int saved = c.saveLayerAlpha(-40, -40, WIDE + 40, 320, Math.round(255 * seen(start)));
        c.translate(0, lift(start));
        return saved;
    }

    @Override protected void onDraw(Canvas c) {
        c.save();
        c.scale(u, u);
        List<Lyrics.Line> lyrics = island.lyrics();
        long total = island.duration(), now = island.position();

        // Piringan keluar dari belakang sampul.
        int saved = layer(c, 0.6f);
        float out = Water.spring(opened - 1.0f)
                * (closing < 0 ? 1 : 1 - Water.smooth(0, 0.2f, closing));
        paint.setColor(0xFFFFFFFF);
        paint.setShadowLayer(10, 0, 6, 0x80000000);
        paint.setColor(0xFF000000);
        float dx = 70 + 39 * out;
        c.drawCircle(dx, 72, 48, paint);
        paint.clearShadowLayer();
        paint.setColor(0xFFFFFFFF);
        drawDisc(getContext(), c, paint, dx, 72, 49, angle(island.playing()));
        c.restoreToCount(saved);

        saved = layer(c, 0.55f);
        cover(c);
        c.restoreToCount(saved);

        saved = layer(c, 0.7f);
        // Tanpa lirik, judul diletakkan di tengah sampul.
        float top = lyrics.isEmpty() ? 46 : 18;
        words(c, island.title().isEmpty() ? "Sedang diputar" : island.title(), 172, top + 15, 174,
                17, 0xFFFFFFFF, true);
        words(c, island.artist(), 172, top + 34, 174, 13, 0xC0FFFFFF, false);
        c.restoreToCount(saved);

        if (!lyrics.isEmpty()) {
            saved = layer(c, 0.85f);
            lyrics(c, lyrics, now / 1000f, total > 0 ? total / 1000f : 0);
            c.restoreToCount(saved);
        }

        saved = layer(c, 1.0f);
        wave(c, now, total);
        c.restoreToCount(saved);

        saved = layer(c, 1.15f);
        controls(c);
        c.restoreToCount(saved);
        c.restore();
        if (seen(1.15f) < 1 && closing < 0) postInvalidateOnAnimation();
    }

    private void cover(Canvas c) {
        box.set(18, 20, 122, 124);
        paint.setColor(0xFF2A1E46);
        paint.setShadowLayer(14, 4, 8, 0x73000000);
        c.drawRoundRect(box, 12, 12, paint);
        paint.clearShadowLayer();
        Bitmap art = island.cover();
        paint.setColor(0xFFFFFFFF);
        if (art != null) {
            BitmapShader shader = new BitmapShader(art, Shader.TileMode.CLAMP,
                    Shader.TileMode.CLAMP);
            float scale = 104f / Math.min(art.getWidth(), art.getHeight());
            Matrix m = new Matrix();
            m.setScale(scale, scale);
            m.postTranslate(70 - art.getWidth() * scale / 2, 72 - art.getHeight() * scale / 2);
            shader.setLocalMatrix(m);
            paint.setShader(shader);
            c.drawRoundRect(box, 12, 12, paint);
        } else {
            paint.setShader(new LinearGradient(18, 20, 122, 124,
                    new int[]{0xFFFFD0A8, 0xFFFF8CBA, 0xFFA99BFF}, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(box, 12, 12, paint);
            icon(c, R.drawable.ic_music, 70, 72, 28);
        }
        paint.setShader(null);
    }

    private void words(Canvas c, String value, float x, float y, float width, float size,
            int color, boolean bold) {
        paint.setTextSize(size);
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setColor(color);
        paint.setShadowLayer(5, 0, 1, 0x80000000);
        c.drawText(TextUtils.ellipsize(value, paint, width, TextUtils.TruncateAt.END).toString(),
                x, y, paint);
        paint.clearShadowLayer();
    }

    /** Baris yang sedang dinyanyikan terisi putih mengikuti posisi lagu. */
    private void lyrics(Canvas c, List<Lyrics.Line> lines, float now, float total) {
        int current = -1;
        for (int i = 0; i < lines.size() && lines.get(i).at <= now; i++) current = i;
        float scroll = current <= 0 ? 0
                : current - 1 + Water.clamp((now - lines.get(current).at) / 0.45f);
        c.save();
        c.clipRect(170, 60, WIDE - 8, 132);
        for (int i = Math.max(0, current - 1); i < lines.size() && i < current + 4; i++) {
            float middle = 78 + (i - scroll) * 36;
            boolean active = i == current;
            String text = lines.get(i).text;
            float size = active ? 14 : 12;
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(size);
            // Baris panjang dikecilkan dulu sebelum dipotong.
            while (size > 10.5f && paint.measureText(text) > 174) paint.setTextSize(size -= 0.5f);
            String shown = TextUtils.ellipsize(text, paint, 174, TextUtils.TruncateAt.END)
                    .toString();
            float fade = middle > 100 ? Water.clamp((132 - middle) / 26f) : 1;
            paint.setColor(Theme.alpha(0xFFFFFFFF, Math.round((active ? 105 : 115) * fade)));
            paint.setShadowLayer(4, 0, 1, 0x66000000);
            c.drawText(shown, 172, middle + size * 0.35f, paint);
            paint.clearShadowLayer();
            if (!active) continue;
            float end = i + 1 < lines.size() ? lines.get(i + 1).at
                    : total > 0 ? total : lines.get(i).at + 5;
            float sung = Water.clamp((now - lines.get(i).at)
                    / Math.max(0.5f, end - lines.get(i).at - 0.3f));
            c.save();
            c.clipRect(172, middle - 18, 172 + paint.measureText(shown) * sung, middle + 18);
            paint.setColor(0xFFFFFFFF);
            c.drawText(shown, 172, middle + size * 0.35f, paint);
            c.restore();
        }
        c.restore();
    }

    private void wave(Canvas c, long now, long total) {
        float left = WIDE / 2 - 159, head = total > 0 ? 318f * now / total : 0;
        double time = SystemClock.uptimeMillis() / 1000.0;
        // Bentuk gelombang tetap untuk lagu yang sama.
        double seed = island.title().hashCode() % 997 / 97.0;
        for (int i = 0; i < 40; i++) {
            float x = i * 8 + 0.75f;
            float base = 8 + (float) (24 * Math.abs(Math.sin(i * 1.37 + seed)
                    * Math.cos(i * 0.53 + 1 + seed * 2)));
            float near = (float) Math.exp(-Math.pow((x - head) / 22, 2));
            float tall = Math.min(38, base + (island.playing()
                    ? near * (float) (12 * Math.abs(Math.sin(time * 11 + i))) : 0));
            paint.setColor(x <= head ? 0xFFFFFFFF : 0x4DFFFFFF);
            float y = 142 + (38 - tall) / 2;
            c.drawRoundRect(left + x, y, left + x + 4.5f, y + tall, 2.25f, 2.25f, paint);
        }
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(12);
        paint.setColor(0xCCFFFFFF);
        c.drawText(clock(now), left, 195, paint);
        paint.setTextAlign(Paint.Align.RIGHT);
        c.drawText(total > 0 ? clock(total) : "--:--", left + 318, 195, paint);
        paint.setTextAlign(Paint.Align.LEFT);
    }

    static String clock(long millis) {
        long s = Math.max(0, millis / 1000);
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format("%d:%02d", s / 60, s % 60);
    }

    private void controls(Canvas c) {
        float y = 230;
        for (int i = 0; i < 3; i++) {
            float x = WIDE / 2 + (i - 1) * 90;
            c.save();
            if (buttons[i].isPressed()) c.scale(0.86f, 0.86f, x, y);
            if (i == 1) {
                paint.setShader(new LinearGradient(x - 26, y - 26, x + 26, y + 26, 0x61FFFFFF,
                        0x1FFFFFFF, Shader.TileMode.CLAMP));
                paint.setColor(0xFFFFFFFF);
                c.drawCircle(x, y, 26, paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.2f);
                paint.setColor(0x80FFFFFF);
                c.drawCircle(x, y, 25.4f, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFFFFFFF);
                if (island.playing()) {
                    c.drawRoundRect(x - 9, y - 11, x - 3, y + 11, 2, 2, paint);
                    c.drawRoundRect(x + 3, y - 11, x + 9, y + 11, 2, 2, paint);
                } else {
                    triangle(c, x - 7, y, 18, 22);
                }
            } else {
                paint.setColor(0xFFFFFFFF);
                float way = i == 0 ? -1 : 1;
                c.scale(way, 1, x, y);
                triangle(c, x - 12, y, 12, 18);
                triangle(c, x, y, 12, 18);
            }
            c.restore();
        }
    }

    /** Segitiga mengarah ke kanan mulai dari x. */
    private void triangle(Canvas c, float x, float y, float w, float h) {
        path.reset();
        path.moveTo(x, y - h / 2);
        path.lineTo(x + w, y);
        path.lineTo(x, y + h / 2);
        path.close();
        c.drawPath(path, paint);
    }

    private void icon(Canvas c, int res, float x, float y, int half) {
        Drawable d = getContext().getDrawable(res).mutate();
        d.setTint(0xE6FFFFFF);
        d.setBounds((int) x - half, (int) y - half, (int) x + half, (int) y + half);
        d.draw(c);
    }
}

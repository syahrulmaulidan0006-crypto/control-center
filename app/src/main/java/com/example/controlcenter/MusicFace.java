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
 * Pemutar ringkas selebar layar: sampul dari aplikasi musik dengan piringan hitam yang
 * mengintip, judul dan lirik di ruang kanan, gelombang durasi, dan tiga tombol kaca.
 */
class MusicFace extends Face {
    private static final float WIDE = 390;
    /** Tengah ruang di kanan sampul, tempat judul dan lirik. */
    private static final float MIDDLE = 266, ROOM = 220;
    private static final float[] BUTTON_X = {125, 195, 265};
    private static final float BUTTON_Y = 168;
    private static Bitmap disc;
    private static float angle, phase;
    private static long turned, waved;

    private final Island island;
    private final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();
    private final View[] buttons = new View[3];
    private final View words;
    /** Baris yang sedang dinyanyikan dan saat ia berganti, untuk gerak halusnya. */
    private int line = -2, before = -2;
    private long changed;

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
            place(b, BUTTON_X[i] - 28, BUTTON_Y - 24, 56, 48);
        }
        View art = new View(context);
        art.setContentDescription("Buka aplikasi musik");
        art.setOnClickListener(v -> island.openPlayer());
        place(art, 18, 15, 90, 90);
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
        place(seek, 18, 110, 354, 34);
        words = new View(context);
        words.setContentDescription("Lirik");
        words.setOnClickListener(v -> {
            Haptic.click(getContext());
            island.lyricsAction();
            invalidate();
        });
        place(words, MIDDLE - ROOM / 2, 54, ROOM, 56);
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

    /** Sudut putar piringan; hanya maju selagi lagu diputar. Satu putaran enam detik. */
    static float angle(boolean playing) {
        long now = SystemClock.uptimeMillis();
        if (playing && turned != 0) angle = (angle + Math.min(200, now - turned) * 0.06f) % 360;
        turned = now;
        return angle;
    }

    /** Waktu gerak gelombang dalam detik; berhenti selagi lagu dijeda. */
    static float phase(boolean playing) {
        long now = SystemClock.uptimeMillis();
        if (playing && waved != 0) phase += Math.min(100, now - waved) / 1000f;
        waved = now;
        return phase;
    }

    static void drawDisc(Context context, Canvas c, Paint paint, float cx, float cy, float r,
            float turn) {
        drawDisc(context, c, paint, cx, cy, r, turn, null);
    }

    /** Piringan berputar: sampul lagu bila ada dan dipilih, kalau tidak gambar CD. */
    static void drawDisc(Context context, Canvas c, Paint paint, float cx, float cy, float r,
            float turn, Bitmap art) {
        c.save();
        c.rotate(turn, cx, cy);
        paint.setShader(null);
        if (art != null && Island.coverDisc(context)) {
            android.graphics.Path clip = new android.graphics.Path();
            clip.addCircle(cx, cy, r, android.graphics.Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            float side = Math.min(art.getWidth(), art.getHeight());
            android.graphics.Rect from = new android.graphics.Rect(
                    (art.getWidth() - (int) side) / 2, (art.getHeight() - (int) side) / 2,
                    (art.getWidth() + (int) side) / 2, (art.getHeight() + (int) side) / 2);
            c.drawBitmap(art, from, new RectF(cx - r, cy - r, cx + r, cy + r),
                    new Paint(Paint.FILTER_BITMAP_FLAG));
            c.restore();
            // Alur halus seperti permukaan piringan.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(0.5f, r * 0.012f));
            paint.setColor(0x22000000);
            c.drawCircle(cx, cy, r * 0.84f, paint);
            c.drawCircle(cx, cy, r * 0.70f, paint);
            c.drawCircle(cx, cy, r * 0.56f, paint);
            // Tepi piringan.
            paint.setStrokeWidth(Math.max(1, r * 0.05f));
            paint.setColor(0x66FFFFFF);
            c.drawCircle(cx, cy, r - paint.getStrokeWidth() / 2, paint);
            // Cincin pusat dan lubang tengah.
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x66101420);
            c.drawCircle(cx, cy, Math.max(3, r * 0.27f), paint);
            paint.setColor(0xFFE9ECF4);
            c.drawCircle(cx, cy, Math.max(2.4f, r * 0.17f), paint);
            paint.setColor(0xFF0B0F1C);
            c.drawCircle(cx, cy, Math.max(1.6f, r * 0.11f), paint);
        } else {
            c.drawBitmap(disc(context), null, new RectF(cx - r, cy - r, cx + r, cy + r), paint);
        }
        c.restore();
        if (art != null && Island.coverDisc(context)) {
            // Kilau tetap diam di atas piringan yang berputar.
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new android.graphics.SweepGradient(cx, cy,
                    new int[]{0x00FFFFFF, 0x4DFFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x38FFFFFF,
                            0x00FFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.08f, 0.2f, 0.5f, 0.58f, 0.7f, 1f}));
            c.drawCircle(cx, cy, r, paint);
            paint.setShader(null);
        }
    }

    private int layer(Canvas c, float start) {
        int saved = c.saveLayerAlpha(-40, -40, WIDE + 40, 240, Math.round(255 * seen(start)));
        c.translate(0, lift(start));
        return saved;
    }

    @Override protected void onDraw(Canvas c) {
        c.save();
        c.scale(u, u);
        Lyrics.Result lyrics = island.lyrics();
        long total = island.duration(), now = island.position();

        Bitmap art = island.cover();
        if (art != null && Island.coverDisc(getContext())) {
            // Satu piringan besar bergambar sampul lagu yang berputar pelan.
            int saved = layer(c, 0.55f);
            float pop = Math.max(0.01f, Water.spring(opened - 0.6f, 4.5f, 8f));
            float rr = 47 * Math.min(1.08f, pop);
            paint.setShadowLayer(16, 0, 7, 0x80000000);
            paint.setColor(0xFF000000);
            c.drawCircle(63, 60, rr - 1, paint);
            paint.clearShadowLayer();
            paint.setColor(0xFFFFFFFF);
            drawDisc(getContext(), c, paint, 63, 60, rr, angle(island.playing()), art);
            c.restoreToCount(saved);
        } else {
            // Piringan keluar dari belakang sampul.
            int saved = layer(c, 0.6f);
            float out = Water.spring(opened - 1.0f)
                    * (closing < 0 ? 1 : 1 - Water.smooth(0, 0.2f, closing));
            float dx = 63 + 42 * out;
            paint.setShadowLayer(10, 0, 6, 0x73000000);
            paint.setColor(0xFF000000);
            c.drawCircle(dx, 60, 42, paint);
            paint.clearShadowLayer();
            paint.setColor(0xFFFFFFFF);
            drawDisc(getContext(), c, paint, dx, 60, 43, angle(island.playing()), null);
            c.restoreToCount(saved);

            saved = layer(c, 0.55f);
            cover(c);
            c.restoreToCount(saved);
        }
        int saved;

        saved = layer(c, 0.7f);
        centered(c, island.title().isEmpty() ? "Sedang diputar" : island.title(), 32, 19,
                0xFFFFFFFF, true);
        centered(c, island.artist(), 50, 14, 0xD9FFFFFF, false);
        c.restoreToCount(saved);

        saved = layer(c, 0.85f);
        // Tombol hanya aktif selagi ada yang bisa dilakukan.
        words.setClickable(lyrics.state == Lyrics.OFF || lyrics.state == Lyrics.MISSING
                || lyrics.state == Lyrics.FAILED);
        if (lyrics.state == Lyrics.SYNCED) synced(c, lyrics.lines, now / 1000f,
                total > 0 ? total / 1000f : 0);
        else if (lyrics.state == Lyrics.PLAIN) plain(c, lyrics.lines, now, total);
        else status(c, lyrics.state);
        c.restoreToCount(saved);

        saved = layer(c, 1.0f);
        wave(c, now, total);
        c.restoreToCount(saved);

        saved = layer(c, 1.15f);
        controls(c, now, total);
        c.restoreToCount(saved);
        c.restore();
        if (seen(1.15f) < 1 && closing < 0) postInvalidateOnAnimation();
    }

    private void cover(Canvas c) {
        box.set(18, 15, 108, 105);
        paint.setColor(0xFF2A1E46);
        paint.setShadowLayer(16, 6, 6, 0x66000000);
        c.drawRoundRect(box, 12, 12, paint);
        paint.clearShadowLayer();
        Bitmap art = island.cover();
        paint.setColor(0xFFFFFFFF);
        if (art != null) {
            BitmapShader shader = new BitmapShader(art, Shader.TileMode.CLAMP,
                    Shader.TileMode.CLAMP);
            float scale = 90f / Math.min(art.getWidth(), art.getHeight());
            Matrix m = new Matrix();
            m.setScale(scale, scale);
            m.postTranslate(63 - art.getWidth() * scale / 2, 60 - art.getHeight() * scale / 2);
            shader.setLocalMatrix(m);
            paint.setShader(shader);
            c.drawRoundRect(box, 12, 12, paint);
        } else {
            paint.setShader(new LinearGradient(18, 15, 108, 105,
                    new int[]{0xFFFFD0A8, 0xFFFF8CBA, 0xFFA99BFF}, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(box, 12, 12, paint);
            icon(c, R.drawable.ic_music, 63, 60, 24);
        }
        paint.setShader(null);
    }

    /** Teks di tengah ruang kanan; dikecilkan sedikit dulu sebelum dipotong. */
    private void centered(Canvas c, String value, float y, float size, int color, boolean bold) {
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setTextSize(size);
        float s = size;
        while (s > size * 0.82f && paint.measureText(value) > ROOM) paint.setTextSize(s -= 0.5f);
        String shown = TextUtils.ellipsize(value, paint, ROOM, TextUtils.TruncateAt.END)
                .toString();
        paint.setColor(color);
        paint.setShadowLayer(6, 0, 1, 0x80000000);
        c.drawText(shown, MIDDLE - paint.measureText(shown) / 2, y, paint);
        paint.clearShadowLayer();
    }

    /**
     * Baris yang sedang dinyanyikan berada di atas dan terisi putih mengikuti posisi lagu;
     * baris berikutnya di bawahnya.
     */
    private void synced(Canvas c, List<Lyrics.Line> lines, float now, float total) {
        int current = -1;
        for (int i = 0; i < lines.size() && lines.get(i).at <= now; i++) current = i;
        long clock = SystemClock.uptimeMillis();
        if (current != line) {
            // Lompatan jauh (digeser) tidak dianimasikan.
            boolean next = current == line + 1;
            before = next ? line : current;
            line = current;
            changed = next ? clock : 0;
            if (current >= 0) {
                android.util.Log.d("ControlCenter", "lirik baris " + current + " mulai "
                        + lines.get(current).at + " posisi " + now);
            }
        }
        float move = Water.smooth(0, 0.5f, (clock - changed) / 1000f);
        float top = Math.max(0, current);
        float scroll = before >= 0 && current > 0 ? Water.mix(current - 1, current, move) : top;
        c.save();
        c.clipRect(MIDDLE - ROOM / 2, 56, MIDDLE + ROOM / 2, 108);
        for (int i = Math.max(0, (int) scroll - 1); i < lines.size() && i < scroll + 3; i++) {
            float middle = 69 + (i - scroll) * 26;
            float on = i == current ? move : i == before ? 1 - move : 0;
            float size = 13 + 2 * on;
            String text = lines.get(i).text;
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(size);
            // Baris panjang dikecilkan dulu sebelum dipotong.
            while (size > 11 && paint.measureText(text) > ROOM) paint.setTextSize(size -= 0.5f);
            String shown = TextUtils.ellipsize(text, paint, ROOM, TextUtils.TruncateAt.END)
                    .toString();
            float wide = paint.measureText(shown), x = MIDDLE - wide / 2;
            float fade = middle < 69 ? Water.clamp((middle - 50) / 19f) : 1;
            if (i == current) {
                float end = i + 1 < lines.size() ? lines.get(i + 1).at
                        : total > 0 ? total : lines.get(i).at + 5;
                float sung = Water.clamp((now - lines.get(i).at)
                        / Math.max(0.5f, end - lines.get(i).at - 0.3f));
                paint.setColor(0x73FFFFFF);
                paint.setShadowLayer(5, 0, 1, 0x66000000);
                c.drawText(shown, x, middle + size * 0.35f, paint);
                paint.clearShadowLayer();
                // Isian putih dengan ujung lembut. Gradasi pada tulisan sengaja tidak
                // dipakai: pengolah grafis tertentu berhenti bekerja karenanya.
                float edge = x + wide * sung;
                for (int step = 0; step < 4; step++) {
                    c.save();
                    c.clipRect(x - 2, middle - 18, edge + (step - 2) * 4, middle + 18);
                    paint.setColor(step == 0 ? 0xFFFFFFFF : 0x55FFFFFF);
                    c.drawText(shown, x, middle + size * 0.35f, paint);
                    c.restore();
                }
            } else {
                paint.setColor(Theme.alpha(0xFFFFFFFF, Math.round(140 * fade)));
                paint.setShadowLayer(5, 0, 1, Theme.alpha(0xFF000000, Math.round(110 * fade)));
                c.drawText(shown, x, middle + size * 0.35f, paint);
                paint.clearShadowLayer();
            }
        }
        c.restore();
    }

    /** Lirik tanpa penanda waktu: digulir mengikuti lagu, dan diberi tahu apa adanya. */
    private void plain(Canvas c, List<Lyrics.Line> lines, long now, long total) {
        centered(c, "Lirik tanpa penanda waktu", 66, 10.5f, 0xB3FFFFFF, false);
        float part = total > 0 ? Water.clamp(now / (float) total) : 0;
        float scroll = part * Math.max(0, lines.size() - 2);
        c.save();
        c.clipRect(MIDDLE - ROOM / 2, 71, MIDDLE + ROOM / 2, 109);
        for (int i = Math.max(0, (int) scroll); i < lines.size() && i < scroll + 3; i++) {
            centered(c, lines.get(i).text, 84 + (i - scroll) * 19, 13, 0xE6FFFFFF, true);
        }
        c.restore();
    }

    private void status(Canvas c, int state) {
        String head = state == Lyrics.OFF ? "Lirik masih dimatikan"
                : state == Lyrics.MISSING ? "Lirik belum tersedia"
                : state == Lyrics.FAILED ? "Gagal tersambung" : "Mencari lirik...";
        String note = state == Lyrics.MISSING ? "Tidak ada di sumber lirik"
                : state == Lyrics.FAILED ? "Periksa internet kamu"
                : state == Lyrics.OFF ? null : "Sebentar ya";
        String button = state == Lyrics.OFF ? "Nyalakan lirik"
                : state == Lyrics.MISSING ? "Cari lagi"
                : state == Lyrics.FAILED ? "Coba lagi" : null;
        centered(c, head, 69, 13, 0xFFFFFFFF, true);
        if (note != null) centered(c, note, 83, 11.5f, 0xBFFFFFFF, false);
        if (button == null) return;
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(11.5f);
        float half = paint.measureText(button) / 2 + 14;
        float y = note == null ? 76 : 88;
        box.set(MIDDLE - half, y, MIDDLE + half, y + 21);
        c.save();
        if (words.isPressed()) c.scale(0.92f, 0.92f, MIDDLE, y + 10);
        CapGlass.bubble(c, paint, box, 10.5f, 1, island.liquid());
        centered(c, button, y + 15, 11.5f, 0xFFFFFFFF, true);
        c.restore();
    }

    /** Gelombang durasi: tiap batang naik turun pelan dan merambat, tanpa loncatan. */
    private void wave(Canvas c, long now, long total) {
        float head = total > 0 ? 354f * now / total : 0;
        float t = phase(island.playing());
        // Bentuk gelombang tetap untuk lagu yang sama.
        double seed = island.title().hashCode() % 997 / 97.0;
        for (int pass = 0; pass < 2; pass++) {
            c.save();
            if (pass == 1) c.clipRect(18, 114, 18 + head, 142);
            paint.setColor(pass == 0 ? 0x57FFFFFF : 0xFFFFFFFF);
            for (int i = 0; i < 44; i++) {
                float base = 9 + (float) (15 * Math.abs(Math.sin(i * 1.37 + seed)
                        * Math.cos(i * 0.53 + 1 + seed * 2)));
                float swell = 0.5f + 0.5f * (float) Math.sin(t * 2.4f - i * 0.42f);
                float tall = (base + 11 * swell
                        * (0.55f + 0.45f * (float) Math.sin(t * 1.1f + i * 0.17f))) * 0.72f;
                float x = 18 + i * 8 + 1.75f, y = 128 - tall / 2;
                c.drawRoundRect(x, y, x + 4.5f, y + tall, 2.25f, 2.25f, paint);
            }
            c.restore();
        }
    }

    static String clock(long millis) {
        long s = Math.max(0, millis / 1000);
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format("%d:%02d", s / 60, s % 60);
    }

    private void controls(Canvas c, long now, long total) {
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(12);
        paint.setColor(0xFFFFFFFF);
        paint.setShadowLayer(5, 0, 1, 0x80000000);
        c.drawText(clock(now), 18, BUTTON_Y + 4, paint);
        String end = total > 0 ? clock(total) : "--:--";
        c.drawText(end, 372 - paint.measureText(end), BUTTON_Y + 4, paint);
        paint.clearShadowLayer();
        boolean liquid = island.liquid();
        for (int i = 0; i < 3; i++) {
            float x = BUTTON_X[i], y = BUTTON_Y, r = i == 1 ? 22 : 20;
            c.save();
            if (buttons[i].isPressed()) c.scale(0.86f, 0.86f, x, y);
            box.set(x - r, y - r, x + r, y + r);
            CapGlass.bubble(c, paint, box, r, 1, liquid);
            paint.setColor(0xFFFFFFFF);
            if (i == 1) {
                if (island.playing()) {
                    c.drawRoundRect(x - 9, y - 11, x - 2.5f, y + 11, 2, 2, paint);
                    c.drawRoundRect(x + 2.5f, y - 11, x + 9, y + 11, 2, 2, paint);
                } else {
                    triangle(c, x - 6, y, 16, 20);
                }
            } else {
                c.scale(i == 0 ? -1 : 1, 1, x, y);
                triangle(c, x - 9.5f, y, 9.5f, 14);
                triangle(c, x + 0.5f, y, 9.5f, 14);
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

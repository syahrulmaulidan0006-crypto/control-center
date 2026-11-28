package com.example.controlcenter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import static com.example.controlcenter.Water.clamp;
import static com.example.controlcenter.Water.mix;
import static com.example.controlcenter.Water.smooth;
import static com.example.controlcenter.Water.spring;
import static com.example.controlcenter.Water.wobble;

/**
 * Gambar kapsul di balik kamera dan semua gerak airnya. Hitungan letak memakai satuan desain:
 * lebar layar 390, kamera di atas tengah, dan y = 0 di tepi atas jendela.
 */
class CapsuleView extends FrameLayout {
    private static final int RED = 0xFFFF453A, AMBER = 0xFFFFB43C, MINT = 0xFF7DFFB8;
    private static final float CARD = 362;

    private final Island island;
    private final Camera camera;
    final float u;

    /** Bentuk kecil yang memeluk kamera. */
    private int hug = Island.NONE;
    private long hugAt, hugGone;
    private float hugWide;
    private Runnable gone;

    /** Kartu yang sedang terbuka. */
    private int card = Island.NONE;
    private Face face;
    private long cardAt, closeAt;
    private float top, tall;
    private Runnable closed;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path(), clip = new Path();
    private final RectF box = new RectF(), shape = new RectF(), glass = new RectF();
    private float radius, clear;
    private boolean scheduled;
    private long last;
    private float downX, downY;
    private final int slop;

    /** Letak kamera dalam satuan desain. */
    static class Camera {
        /** Geser dari tengah layar, lebar, dan tepi bawahnya. */
        float shift, width = 60, bottom = 28;
        /** Lebar kapsul saat memeluk kamera, sesuai pengaturan. */
        float hug = 228;
    }

    CapsuleView(Context context, Island island, Camera camera, float unit) {
        super(context);
        this.island = island;
        this.camera = camera;
        u = unit;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setWillNotDraw(false);
        setContentDescription("Kapsul melayang");
    }

    private static float since(long at) {
        return (SystemClock.uptimeMillis() - at) / 1000f;
    }

    int card() { return card; }

    int hug() { return hug; }

    private float hugTall() { return Math.max(36, camera.bottom + 8); }

    private float hugTarget() {
        float least = camera.width + 112;
        return hug == Island.IDLE ? camera.width + 50 : Math.max(camera.hug, least);
    }

    /** Tampilkan bentuk kecil; animate: keluar dari balik kamera. */
    void hug(int kind, boolean animate) {
        boolean fresh = hug == Island.NONE || hugGone != 0;
        hug = kind;
        hugGone = 0;
        gone = null;
        if (fresh) {
            hugAt = animate ? SystemClock.uptimeMillis() : 0;
            hugWide = hugTarget();
        }
        kick();
    }

    /** Masuk lagi ke balik kamera, lalu jalankan done. */
    void leave(Runnable done) {
        if (hugGone != 0) return;
        if (hug == Island.NONE) {
            done.run();
            return;
        }
        hugGone = SystemClock.uptimeMillis();
        gone = done;
        kick();
    }

    /** Ukuran kartu: letak atas dan tingginya. */
    private void measureCard(int kind) {
        top = kind == Island.CHARGE ? 0 : Math.max(kind == Island.NOTICE ? 48 : 50,
                camera.bottom + 14);
        tall = kind == Island.MUSIC ? 270 : kind == Island.NOTICE ? 172
                : kind == Island.CHARGE ? Math.max(44, camera.bottom + 8) + 124 : 150;
    }

    /** Tinggi jendela yang diperlukan kartu, dalam piksel. */
    int cardHeight(int kind) {
        measureCard(kind);
        return Math.round((top + tall * 1.16f + 20) * u);
    }

    int hugHeight() { return Math.round((hugTall() * 1.22f + 4) * u); }

    int hugWidth() {
        float wide = hug == Island.NONE ? Math.max(camera.hug, camera.width + 112)
                : hugTarget();
        return Math.round((wide * 1.16f + 2 * Math.abs(camera.shift)) * u);
    }

    void open(int kind, Face content) {
        if (face != null) removeView(face);
        card = kind;
        face = content;
        closed = null;
        closeAt = 0;
        cardAt = SystemClock.uptimeMillis();
        measureCard(kind);
        float wide = kind == Island.CHARGE ? 314 : CARD;
        float from = kind == Island.CHARGE ? Math.max(44, camera.bottom + 8) : top;
        LayoutParams p = new LayoutParams(Math.round(wide * u),
                Math.round((kind == Island.CHARGE ? 112 : tall) * u),
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        p.topMargin = Math.round(from * u);
        face.time(0, -1);
        addView(face, p);
        kick();
    }

    void close(Runnable done) {
        if (card == Island.NONE) {
            done.run();
            return;
        }
        if (closeAt != 0) return;
        closeAt = SystemClock.uptimeMillis();
        closed = done;
        kick();
    }

    private float closeTime() {
        return card == Island.NOTICE ? 1.95f : card == Island.CHARGE ? 0.65f : 1.05f;
    }

    void kick() {
        if (scheduled) removeCallbacks(frame);
        scheduled = true;
        postOnAnimation(frame);
    }

    private final Runnable frame = this::step;

    private void step() {
        scheduled = false;
        long now = SystemClock.uptimeMillis();
        float passed = Math.min(0.05f, (now - last) / 1000f);
        last = now;
        float target = hugTarget();
        hugWide += (target - hugWide) * Math.min(1, passed * 12);
        boolean moving = Math.abs(target - hugWide) > 0.5f;
        if (hugGone != 0) {
            moving = true;
            if (since(hugGone) > 0.55f) {
                hug = Island.NONE;
                hugGone = 0;
                Runnable done = gone;
                gone = null;
                if (done != null) done.run();
            }
        }
        if (hug != Island.NONE && hugAt != 0 && since(hugAt) < 1.4f) moving = true;
        if (card != Island.NONE) {
            float t = since(cardAt), c = closeAt == 0 ? -1 : since(closeAt);
            if (c >= closeTime()) {
                removeView(face);
                face = null;
                card = Island.NONE;
                Runnable done = closed;
                closed = null;
                if (done != null) done.run();
                moving = true;
            } else {
                face.time(t, c);
                if (t < 2.6f || c >= 0) moving = true;
                if (face.live() || card == Island.CHARGE || card == Island.MUSIC) {
                    face.invalidate();
                }
            }
        }
        invalidate();
        long wait = moving ? 0 : card == Island.MUSIC || card == Island.NOTICE ? 33
                : card != Island.NONE ? 200 : hug == Island.MUSIC && island.playing() ? 60
                : hug == Island.RECORD || hug == Island.TIMER ? 100 : -1;
        if (wait < 0 || !isAttachedToWindow()) return;
        scheduled = true;
        if (wait == 0) postOnAnimation(frame);
        else postDelayed(frame, wait);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        kick();
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(frame);
        scheduled = false;
        super.onDetachedFromWindow();
    }

    // Gambar.

    @Override protected void onDraw(Canvas c) {
        if (card != Island.NONE) {
            float t = since(cardAt), k = closeAt == 0 ? -1 : since(closeAt);
            if (card == Island.CHARGE) charge(c, t, k);
            else if (card == Island.NOTICE) drop(c, t, k);
            else flow(c, t, k);
        }
        if (hug != Island.NONE && card != Island.CHARGE) drawHug(c);
    }

    /** Dari satuan desain ke piksel jendela. */
    private void begin(Canvas c) {
        c.save();
        c.translate(getWidth() / 2f - 195 * u, 0);
        c.scale(u, u);
    }

    private float middle() { return 195 + camera.shift; }

    /** Air mengalir turun dari kamera menjadi kartu. */
    private void flow(Canvas c, float t, float k) {
        float down = spring(t) * (k < 0 ? 1 : 1 - smooth(0.2f, 0.95f, k));
        float air = wobble(t - 0.15f) + (k < 0 ? 0 : 0.5f * wobble(k - 0.9f));
        float w = mix(90, CARD, down) * (1 + 0.06f * air);
        float h = Math.max(1, mix(30, tall, down) * (1 - 0.1f * air));
        float y = mix(2, top, down);
        float x = mix(middle(), 195, clamp(down));
        shape.set(x - w / 2, y, x + w / 2, y + h);
        radius = Math.min(50, Math.min(h, w) / 2);
        clear = smooth(0.35f, 0.95f, t) * (k < 0 ? 1 : 1 - smooth(0.1f, 0.45f, k));
        float stretch = (float) Math.sin(Math.PI * clamp(k < 0 ? t / 0.7f : (k - 0.2f) / 0.75f));
        surface(c, t);
        if (clear >= 1) return;
        path.reset();
        path.addRoundRect(shape, radius, radius, Path.Direction.CW);
        if (stretch > 0.02f) {
            float cy = mix(hugTall(), y + 10, 0.5f), cx = (middle() + x) / 2;
            path.addOval(cx - 16 * stretch, cy - 32 * stretch, cx + 16 * stretch,
                    cy + 32 * stretch, Path.Direction.CW);
        }
        path.addRoundRect(middle() - camera.width / 2 - 8, -24, middle() + camera.width / 2 + 8,
                camera.bottom * 0.8f, 18, 18, Path.Direction.CW);
        water(c, 0xFF0B0818, (1 - clear) * (k < 0 ? 1 : 1 - smooth(0.75f, 1.05f, k)));
    }

    /** Tetesan jatuh dari kamera, menyebar jadi kartu pesan, lalu naik lagi. */
    private void drop(Canvas c, float t, float k) {
        float fall = smooth(0, 0.9f, t);
        float spread = spring(t - 0.85f) * (k < 0 ? 1 : 1 - smooth(0.3f, 0.95f, k));
        float back = k < 0 ? 0 : smooth(0.8f, 1.55f, k);
        float rest = top + 44;
        float y = mix(hug != Island.NONE ? hugTall() - 6 : 8, rest, fall * fall);
        y = mix(y, 4, back * back);
        float size = mix(12, 30, smooth(0, 0.55f, t)) * (k < 0 ? 1 : 1 - smooth(1.3f, 1.9f, k));
        float longer = 1 + 0.5f * (float) Math.sin(Math.PI * fall)
                + 0.35f * (float) Math.sin(Math.PI * back);
        float air = wobble(t - 0.95f) + (k < 0 ? 0 : 0.45f * wobble(k - 1.55f));
        boolean spreading = t > 0.8f && (k < 0 || k < 0.95f);
        if (spreading) {
            float w = Math.max(1, mix(40, CARD, spread) * (1 + 0.07f * air));
            float h = Math.max(1, mix(40, tall, spread) * (1 - 0.13f * air));
            float cy = mix(y, top + tall / 2, clamp(spread));
            shape.set(195 - w / 2, cy - h / 2, 195 + w / 2, cy + h / 2);
            radius = Math.min(46, Math.min(h, w) / 2);
        } else {
            shape.setEmpty();
        }
        clear = smooth(1.2f, 1.75f, t) * (k < 0 ? 1 : 1 - smooth(0.15f, 0.55f, k));
        surface(c, t);
        if (clear >= 1) return;
        path.reset();
        if (spreading) path.addRoundRect(shape, radius, radius, Path.Direction.CW);
        float tallDrop = size * longer * (1 - clamp(spread * 1.4f));
        float wideDrop = size / (float) Math.sqrt(longer);
        if (tallDrop > 1) {
            path.addOval(middle() - wideDrop, y - tallDrop, middle() + wideDrop, y + tallDrop,
                    Path.Direction.CW);
            // Leher air yang masih menyambung ke kamera.
            Water.neck(path, middle(), camera.bottom * 0.35f, 22, middle(), y, wideDrop * 0.8f);
        }
        // Percikan ke samping saat mendarat.
        float splash = clamp((t - 0.9f) / 0.85f);
        if (splash > 0 && splash < 1 && k < 0) {
            for (int i = 0; i < 4; i++) {
                float way = i % 2 == 0 ? -1 : 1, far = i < 2 ? 190 : 130, rise = i < 2 ? -40 : 115;
                float r = (i < 2 ? 11 : 9) * (float) Math.sin(Math.PI * splash);
                path.addCircle(195 + way * far * (float) Math.sin(Math.PI * splash * 0.92f),
                        top + 62 + rise * (float) Math.sin(Math.PI * splash), r,
                        Path.Direction.CW);
            }
        }
        float seen = (k < 0 ? smooth(0, 0.15f, t) : 1 - smooth(1.7f, 1.95f, k));
        if (hug == Island.NONE) {
            path.addRoundRect(middle() - camera.width / 2 - 5, -24,
                    middle() + camera.width / 2 + 5, camera.bottom * 0.7f, 18, 18,
                    Path.Direction.CW);
        }
        water(c, 0xFF080C18, (1 - clear) * seen);
    }

    private void water(Canvas c, int color, float alpha) {
        if (alpha <= 0.01f) return;
        begin(c);
        // Satu lapisan agar bagian yang bertumpuk tidak jadi lebih gelap.
        c.saveLayerAlpha(-20, -40, 410, 520, Math.round(255 * clamp(alpha)));
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        path.setFillType(Path.FillType.WINDING);
        c.drawPath(path, paint);
        c.restore();
        c.restore();
    }

    /** Persegi kartu dalam piksel jendela. */
    private void pixels() {
        float left = getWidth() / 2f - 195 * u;
        glass.set(left + shape.left * u, shape.top * u, left + shape.right * u,
                shape.bottom * u);
        clip.reset();
        clip.addRoundRect(glass, radius * u, radius * u, Path.Direction.CW);
    }

    /** Kaca tempat isi kartu berada. */
    private void surface(Canvas c, float t) {
        pixels();
        if (clear <= 0.01f || shape.isEmpty()) return;
        c.saveLayerAlpha(glass.left - 40 * u, Math.max(0, glass.top - 40 * u),
                glass.right + 40 * u, glass.bottom + 50 * u, Math.round(255 * clear));
        float r = radius * u;
        // Bayangan lembut di bawah kartu.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(0x33000000);
        c.save();
        c.clipOutPath(clip);
        paint.setShadowLayer(22 * u, 0, 10 * u, 0x59000000);
        c.drawRoundRect(glass, r, r, paint);
        paint.clearShadowLayer();
        c.restore();
        backing(c, r);
        c.save();
        c.clipPath(clip);
        if (card == Island.MUSIC) {
            paint.setColor(0x4D120C24);
            c.drawRect(glass, paint);
            blob(c, 60 + 40 * (float) Math.sin(t * 0.9f - 70), 140
                    + 26 * (float) Math.cos(t * 1.1f), 0x80FF4F9A);
            blob(c, 310 + 40 * (float) Math.sin(t * 0.9f + 180), 220
                    + 26 * (float) Math.cos(t * 1.1f + 220), 0x8C6A5CFF);
        } else {
            paint.setColor(0xFFFFFFFF);
            paint.setShader(new LinearGradient(glass.left, glass.top,
                    glass.left + glass.width() * 0.2f, glass.bottom,
                    new int[]{0x33FFFFFF, 0x800D1426, 0x6B0D1426, 0x24FFFFFF},
                    new float[]{0, 0.38f, 0.75f, 1}, Shader.TileMode.CLAMP));
            c.drawRect(glass, paint);
            paint.setShader(null);
        }
        if (card == Island.NOTICE) ripples(c, t);
        // Cahaya di tepi bagian dalam.
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 1; i <= 3; i++) {
            paint.setColor(0x0CFFFFFF);
            paint.setStrokeWidth(i * 7 * u);
            c.drawRoundRect(glass, r, r, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        c.restore();
        rim(c, r);
        c.restore();
    }

    /** Potret layar yang diburamkan, atau isian pekat bila potret tidak tersedia. */
    private void backing(Canvas c, float r) {
        Frost.begin(this);
        if (Frost.active()) {
            Frost.draw(c, glass, r, u, Glass.clear, true);
        } else {
            paint.setShader(null);
            paint.setColor(0xEB141028);
            c.drawRoundRect(glass, r, r, paint);
        }
        Frost.end();
    }

    private void rim(Canvas c, float r) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.4f * u);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new LinearGradient(0, glass.top, 0, glass.bottom,
                new int[]{0xBFFFFFFF, 0x24FFFFFF, 0x1FFFFFFF, 0x80FFFFFF},
                new float[]{0, 0.3f, 0.75f, 1}, Shader.TileMode.CLAMP));
        float inset = 0.7f * u;
        c.drawRoundRect(glass.left + inset, glass.top + inset, glass.right - inset,
                glass.bottom - inset, r - inset, r - inset, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    private void blob(Canvas c, float x, float y, int color) {
        float px = glass.left + x * u, py = glass.top + (y - 50) * u, r = 130 * u;
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new RadialGradient(px, py, r, color, color & 0x00FFFFFF,
                Shader.TileMode.CLAMP));
        c.drawCircle(px, py, r, paint);
        paint.setShader(null);
    }

    /** Dua cincin riak dan ombak tipis hijau di dasar kartu pesan. */
    private void ripples(Canvas c, float t) {
        float cx = glass.centerX(), cy = glass.top + glass.height() * 0.4f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * u);
        for (int i = 0; i < 2; i++) {
            float v = clamp((t - 1.25f - 0.3f * i) / 1.3f);
            if (v <= 0 || v >= 1) continue;
            paint.setColor(Theme.alpha(0xFFFFFFFF, Math.round(110 * (1 - v))));
            c.drawCircle(cx, cy, 45 * u * (0.2f + 5 * v), paint);
        }
        paint.setStyle(Paint.Style.FILL);
        float shift = (t * 70) % 390;
        path.reset();
        float base = glass.bottom - 16 * u, start = glass.left - shift * u;
        path.moveTo(start, base);
        for (int i = 0; i < 8; i++) {
            float x = start + i * 97.5f * u;
            path.quadTo(x + 48.75f * u, base + (i % 2 == 0 ? -18 : 18) * u, x + 97.5f * u, base);
        }
        path.lineTo(start + 780 * u, glass.bottom);
        path.lineTo(start, glass.bottom);
        path.close();
        paint.setColor(0x385CF2AA);
        c.drawPath(path, paint);
    }

    /** Dicas: melebar memeluk kamera, mekar ke bawah, lalu kembali. */
    private void charge(Canvas c, float t, float k) {
        float wider = spring(t, 6.5f, 8);
        float bloom = spring(t - 0.9f, 6.5f, 8) * (k < 0 ? 1 : 1 - smooth(0, 0.6f, k));
        float hugW = Math.max(camera.hug, camera.width + 112);
        float w = mix(mix(camera.width, hugW, wider), CARD, bloom);
        float h = Math.max(14, mix(mix(14, hugTall(), wider), tall, bloom));
        float x = mix(middle(), 195, clamp(bloom));
        radius = mix(18, 44, clamp(bloom));
        shape.set(x - w / 2, -radius - 4, x + w / 2, h);
        float open = clamp(bloom);
        glow(c, smooth(0, 0.3f, t) * (1 - smooth(0.5f, 1.5f, t)));
        pixels();
        float r = radius * u;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(0xFF000000);
        paint.setShadowLayer(24 * u, 0, 0, Theme.alpha(0xFF50F0AA,
                Math.round(110 * clamp(wider))));
        c.drawRoundRect(glass, r, r, paint);
        paint.clearShadowLayer();
        if (open > 0.01f) {
            c.saveLayerAlpha(glass.left, 0, glass.right, glass.bottom, Math.round(255 * open));
            backing(c, r);
            c.restore();
        }
        // Hitam di atas lalu membaur menjadi kaca.
        float black = camera.bottom * u, end = Math.max(black + 1, glass.bottom);
        float mid = Math.min(0.9f, (camera.bottom + 42) * u / end);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new LinearGradient(0, 0, 0, end, new int[]{0xFF000000, 0xFF000000,
                Theme.alpha(0xFF0A0E1E, Math.round(mix(255, 133, open))),
                Theme.alpha(open > 0.5f ? 0xFFFFFFFF : 0xFF0A0E1E,
                        Math.round(mix(255, 36, open)))},
                new float[]{0, Math.min(mid - 0.01f, black / end), mid, 1},
                Shader.TileMode.CLAMP));
        c.drawRoundRect(glass, r, r, paint);
        paint.setShader(null);
        if (open > 0.05f) rim(c, r);
        float side = smooth(0.2f, 0.45f, t) * (1 - clamp(bloom * 2.2f));
        if (side > 0.01f) {
            begin(c);
            sides(c, Island.CHARGE, middle() - hugW / 2, middle() + hugW / 2, side);
            c.restore();
        }
    }

    private void glow(Canvas c, float alpha) {
        if (alpha <= 0.01f) return;
        begin(c);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new RadialGradient(middle(), 10, 150,
                Theme.alpha(0xFF6EFFBE, Math.round(170 * alpha)), 0x006EFFBE,
                Shader.TileMode.CLAMP));
        c.drawCircle(middle(), 10, 150, paint);
        paint.setShader(null);
        c.restore();
    }

    private void drawHug(Canvas c) {
        float t = hugAt == 0 ? 10 : since(hugAt);
        float going = hugGone == 0 ? 0 : smooth(0, 0.5f, since(hugGone));
        float grow = spring(t) * (1 - going);
        float air = wobble(t - 0.15f);
        float w = mix(camera.width * 0.8f, hugWide, grow) * (1 + 0.07f * air);
        float h = mix(10, hugTall(), clamp(grow)) * (1 - 0.12f * air);
        float x = middle();
        begin(c);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Theme.alpha(0xFF000000, Math.round(255 * (1 - smooth(0.7f, 1,
                going)))));
        c.drawRoundRect(x - w / 2, -24, x + w / 2, h, 18, 18, paint);
        float side = smooth(0.35f, 0.7f, t) * (1 - clamp(going * 3));
        // Tulisan di samping kamera menyingkir selagi kartu air terbuka.
        if (card == Island.MUSIC || card == Island.TIMER || card == Island.RECORD) {
            side *= closeAt == 0 ? 1 - smooth(0, 0.3f, since(cardAt))
                    : smooth(0.6f, 0.95f, since(closeAt));
        }
        if (side > 0.01f) sides(c, hug, x - w / 2, x + w / 2, side);
        c.restore();
    }

    /** Isi di kiri dan kanan kamera. */
    private void sides(Canvas c, int kind, float left, float right, float alpha) {
        if (kind == Island.IDLE) return;
        float y = hugTall() / 2, from = left + 22, to = right - 16;
        c.saveLayerAlpha(left, 0, right, hugTall() + 4, Math.round(255 * alpha));
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(14);
        paint.setTextAlign(Paint.Align.RIGHT);
        float base = y - (paint.ascent() + paint.descent()) / 2;
        if (kind == Island.MUSIC) {
            float r = Math.min(14, y - 3);
            paint.setColor(0x59FFFFFF);
            c.drawCircle(from, y, r + 1, paint);
            paint.setColor(0xFFFFFFFF);
            MusicFace.drawDisc(getContext(), c, paint, from, y, r,
                    MusicFace.angle(island.playing()));
            double time = SystemClock.uptimeMillis() / 1000.0;
            paint.setColor(0xFFFFFFFF);
            for (int i = 0; i < 7; i++) {
                float h = island.playing() ? 5 + 16 * (float) Math.abs(
                        Math.sin(time * (6 + i * 0.9) + i * 1.9)) : 5;
                float x = to - 40.6f + i * 6.2f;
                c.drawRoundRect(x, y - h / 2, x + 3.4f, y + h / 2, 1.7f, 1.7f, paint);
            }
        } else if (kind == Island.RECORD) {
            float beat = 0.75f + 0.25f * (float) Math.sin(SystemClock.uptimeMillis() / 260.0);
            paint.setColor(RED);
            c.drawCircle(from, y, 7 * beat, paint);
            c.drawText(ActionFace.recorded(), to, base, paint);
        } else {
            boolean timer = kind == Island.TIMER;
            int color = timer ? AMBER : MINT;
            Drawable icon = getContext().getDrawable(timer ? R.drawable.ic_hourglass
                    : R.drawable.ic_bolt).mutate();
            icon.setTint(color);
            icon.setBounds((int) from - 9, (int) y - 9, (int) from + 9, (int) y + 9);
            icon.draw(c);
            paint.setColor(color);
            c.drawText(timer ? island.clock() : island.level() + "%", to, base, paint);
        }
        paint.setTextAlign(Paint.Align.LEFT);
        c.restore();
    }

    /** Isi kartu hanya terlihat di dalam bentuk kartunya. */
    @Override protected boolean drawChild(Canvas c, View child, long time) {
        c.save();
        pixels();
        c.clipPath(clip);
        boolean more = super.drawChild(c, child, time);
        c.restore();
        return more;
    }

    // Sentuhan.

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        island.touched(e.getActionMasked());
        return super.dispatchTouchEvent(e);
    }

    /** Geser ke atas menutup kartu, juga bila dimulai di atas tombol. */
    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
        }
        // Selagi kartunya menutup, tombol di dalamnya tidak lagi menerima sentuhan.
        if (closeAt != 0 && card != Island.NONE) return true;
        return card != Island.NONE && e.getActionMasked() == MotionEvent.ACTION_MOVE
                && downY - e.getY() > slop * 3 && downY - e.getY() > Math.abs(e.getX() - downX);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_OUTSIDE) {
            island.outside();
            return false;
        }
        if (a == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
        }
        if (card == Island.NONE) {
            if (hug != Island.NONE) island.hugTouch(this, e);
            return true;
        }
        if (a != MotionEvent.ACTION_UP || closeAt != 0) return true;
        if (downY - e.getY() > slop * 3) {
            island.closeCard();
        } else if (Math.hypot(e.getX() - downX, e.getY() - downY) < slop * 2) {
            if (!glass.contains(e.getX(), e.getY())) island.outside();
            else if (!face.tapped()) island.closeCard();
        }
        return true;
    }
}

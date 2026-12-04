package com.example.controlcenter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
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
    private static final float CARD = 390;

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
    /** Kaca kartu, dan latar seluruh layar bila dipilih. */
    private CapGlass skin;
    private View behind;
    private final Matrix place = new Matrix(), global = new Matrix();
    private boolean scheduled;
    private long last;
    private float downX, downY;
    private final int slop;

    /** Letak kamera dalam satuan desain. */
    static class Camera {
        /** Geser dari tengah layar, lebar, dan tepi bawahnya. */
        float shift, width = 60, bottom = 28, top = 6;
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

    /** Percepatan animasi notifikasi: 1 untuk pilihan Halus. */
    private float openRate = 1, closeRate = 1;
    /** Geseran kartu notifikasi oleh jari, dalam piksel. */
    private float dragX, dragY;
    /** 0 diam, 1 menyamping, 2 ke atas. */
    private int axis;
    private boolean swipeable, flying;
    private float startX, startY;
    private android.view.VelocityTracker velocity;
    private android.animation.ValueAnimator motion;

    /** Sisa waktu animasi buka dalam milidetik. */
    long opening() {
        if (card != Island.NOTICE) return 0;
        float lead = dropLike() ? 1.75f : 1.0f;
        return Math.max(0, Math.round((lead / openRate - since(cardAt)) * 1000));
    }

    private float openedFor() { return since(cardAt) * openRate; }

    private float closingFor() { return closeAt == 0 ? -1 : since(closeAt) * closeRate; }

    private void still() {
        if (motion != null) {
            motion.removeAllListeners();
            motion.cancel();
            motion = null;
        }
        flying = false;
        axis = 0;
        dragX = dragY = 0;
        if (face != null) face.setAlpha(1);
    }

    /** Kartu disingkirkan seketika, tanpa animasi tutup. */
    void vanish() {
        still();
        if (face != null) removeView(face);
        face = null;
        card = Island.NONE;
        closeAt = 0;
        closed = null;
        if (behind != null) behind.setVisibility(GONE);
        invalidate();
        kick();
    }

    /** Dipasang sebelum kartu pertama dibuka. */
    void skin(CapGlass glassSkin, View wall) {
        skin = glassSkin;
        behind = wall;
    }

    CapGlass skin() { return skin; }

    /** Layar di belakang akan berubah: latar buramnya disingkirkan. */
    void hideBehind() {
        if (behind != null) behind.setVisibility(GONE);
        behind = null;
    }

    int hug() { return hug; }

    /** Jarak kapsul dari tepi lubang kamera, dari pengaturan tinggi kapsul. */
    private float margin() {
        return 3 + Prefs.of(getContext()).getInt(Island.HIGH, 10) * 0.6f;
    }

    private float hugTall() { return Math.max(30, camera.bottom + margin()); }

    /** Tepi atas kapsul bulat penuh: memeluk lubang kamera dengan jarak yang sama di atas. */
    private float pillTop() { return Math.max(0.5f, camera.top - margin()); }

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
        top = Math.max(44, camera.bottom + 8);
        tall = kind == Island.MUSIC ? (Prefs.of(getContext()).getInt(Item.STYLE, 0) == 1
                ? IosMusicFace.TALL : 196) : kind == Island.CHARGE ? 112 : 128;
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
        still();
        if (face != null) removeView(face);
        boolean fast = kind == Island.NOTICE
                && Prefs.of(getContext()).getInt(Island.SPEED, 0) == 1;
        openRate = fast ? 1.75f / 1.2f : 1;
        closeRate = fast ? 1.95f / 1.2f : 1;
        swipeable = kind == Island.NOTICE && Prefs.is(getContext(), Island.SWIPE, true);
        card = kind;
        face = content;
        face.style = kind == Island.NOTICE ? Island.style(getContext()) : 0;
        closed = null;
        closeAt = 0;
        cardAt = SystemClock.uptimeMillis();
        measureCard(kind);
        LayoutParams p = new LayoutParams(Math.round(CARD * u), Math.round(tall * u),
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        p.topMargin = Math.round(top * u);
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

    /** Animasi notifikasi selain tetesan lebih singkat; isi kartu dimajukan menyesuaikan. */
    private int variant() {
        return card == Island.NOTICE ? Island.style(getContext()) : 0;
    }

    /** Tetesan dan Signature memakai gerak tetesan air; lainnya gerak sederhana. */
    private boolean dropLike() {
        int v = variant();
        return v == 0 || v == 6;
    }

    private float closeTime() {
        return card == Island.NOTICE ? (dropLike() ? 1.95f : 0.7f) : 1.05f;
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
            float t = openedFor(), c = closingFor();
            if (c >= closeTime()) {
                still();
                removeView(face);
                face = null;
                card = Island.NONE;
                if (behind != null) behind.setVisibility(GONE);
                Runnable done = closed;
                closed = null;
                if (done != null) done.run();
                moving = true;
            } else {
                face.time(dropLike() ? t : t + 1.0f, c);
                if (t < 2.6f || c >= 0) moving = true;
                // Cahaya aurora berputar selama kartu terbuka.
                if (card == Island.NOTICE && (variant() == 5 || variant() == 6)) moving = true;
                if (face.live() || card == Island.CHARGE || card == Island.MUSIC) {
                    face.invalidate();
                }
            }
        }
        invalidate();
        long wait = moving || card == Island.MUSIC && island.playing() ? 0
                : card == Island.MUSIC || card == Island.NOTICE ? 33
                : card != Island.NONE ? 200 : hug == Island.MUSIC && island.playing() ? 33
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
        still();
        removeCallbacks(frame);
        scheduled = false;
        super.onDetachedFromWindow();
    }

    // Gambar.

    @Override protected void onDraw(Canvas c) {
        if (card != Island.NONE) {
            float t = openedFor(), k = closingFor();
            boolean moved = dragX != 0 || dragY != 0;
            if (moved) {
                c.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(255 * fade()));
                c.translate(dragX, dragY);
            }
            if (card == Island.NOTICE && !dropLike()) simple(c, t, k, variant());
            else if (card == Island.NOTICE) drop(c, t, k);
            else flow(c, t, k);
            if (moved) c.restore();
            if (behind != null) {
                behind.setAlpha(clear * fade());
                behind.setVisibility(clear > 0.01f ? VISIBLE : GONE);
            }
        }
        if (hug != Island.NONE) drawHug(c);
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
        radius = Math.min(Island.corner(getContext(), skin.radius(38)), Math.min(h, w) / 2);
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
            radius = Math.min(Island.corner(getContext(), skin.radius(36)), Math.min(h, w) / 2);
        } else {
            shape.setEmpty();
        }
        clear = smooth(1.2f, 1.75f, t) * (k < 0 ? 1 : 1 - smooth(0.15f, 0.55f, k));
        surface(c, t);
        if (variant() == 6 && spreading) {
            // Signature: cahaya aurora menyala sesudah kartu mendarat, lalu satu kilau melintas.
            aurora(c, smooth(1.5f, 2.3f, t) * (k < 0 ? 1 : 1 - smooth(0, 0.4f, k))
                    * (1 - 0.45f * smooth(2.6f, 4.0f, t)));
            sweep(c, k < 0 ? clamp((t - 2.3f) / 1.1f) : 0);
        }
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

    /**
     * Animasi notifikasi pilihan: 1 pegas, 2 geser, 3 zoom, 4 memudar, 5 cahaya. Kartu kaca
     * langsung tumbuh atau muncul tanpa tetesan; tutupnya memutar balik gerak yang sama.
     */
    private static float outCubic(float x) { x = clamp(x); return 1 - (1 - x) * (1 - x) * (1 - x); }

    private static float inOut(float x) { x = clamp(x); return x * x * (3 - 2 * x); }

    private static float outBack(float x, float s) {
        x = clamp(x) - 1;
        return 1 + x * x * ((s + 1) * x + s);
    }

    private void simple(Canvas c, float t, float k, int v) {
        boolean open = k < 0;
        // Waktu per animasi: pegas dan zoom lebih lama karena ada pantulan.
        float dur = v == 1 ? 0.95f : v == 3 ? 0.8f : v == 2 ? 0.75f : 0.7f;
        float u = open ? clamp(t / dur) : 0;
        float p = open ? u : 1 - inOut(k / 0.55f);
        float q = clamp(p);
        float w0 = hug != Island.NONE ? hugWide : camera.width * 0.8f;
        float h0 = hug != Island.NONE ? hugTall() : 16;
        float x = 195, y = top, w = CARD, h = tall;
        float alpha = 1;
        if (v == 1) {
            // Tumbuh dari kapsul dengan pantulan pegas; lebar mendahului tinggi.
            float pw = open ? spring(t / 0.8f) : q, ph = open ? spring(Math.max(0, t - 0.06f) / 0.8f) : q;
            w = Math.max(1, mix(w0, CARD, pw));
            h = Math.max(1, mix(h0, tall, ph));
            x = mix(middle(), 195, clamp(pw));
            y = mix(2, top, clamp(ph));
        } else if (v == 2) {
            // Meluncur turun dari atas layar, melambat halus dan sedikit melewati lalu kembali.
            float e = open ? outBack(u, 0.9f) : outCubic(q);
            y = top - (tall + top + 16) * (1 - e);
            alpha = open ? clamp(u * 3) : 1;
            // Memanjang saat jatuh, lalu menggepeng sebentar saat mendarat.
            float fall = open ? clamp(1 - u / 0.62f) : 0;
            float land = open ? (float) Math.sin(Math.PI * clamp((u - 0.5f) / 0.4f)) : 0;
            w = CARD * (1 - 0.06f * fall + 0.04f * land);
            h = tall * (1 + 0.14f * fall - 0.07f * land);
            y += (tall - h) * land;
        } else if (v == 3) {
            // Membesar dari titik kamera dengan sedikit melampaui ukuran akhir.
            float e = open ? outBack(u, 1.15f) : outCubic(q);
            float g = clamp(open ? outCubic(u * 1.15f) : q);
            w = Math.max(1, mix(18, CARD, e));
            h = Math.max(1, mix(18, tall, e));
            x = mix(middle(), 195, g);
            y = mix(4, top, g);
        } else {
            // Memudar dan cahaya: kartu naik pelan dari bawah sambil jernih.
            float e = outCubic(q);
            float grow = v == 5 ? 0.88f : 0.94f;
            float s = mix(grow, 1, e);
            w = CARD * s;
            h = tall * s;
            y = top + tall * (1 - s) / 2 + (v == 4 ? 10 * (1 - e) : 0);
            alpha = inOut(q);
        }
        shape.set(x - w / 2, y, x + w / 2, y + h);
        radius = Math.min(Island.corner(getContext(), skin.radius(v == 1 || v == 3 ? 36 : 34)),
                Math.min(w, h) / 2);
        clear = (v == 1 || v == 3 ? smooth(0.3f, 0.8f, q) : v == 2 ? clamp(alpha)
                : alpha) * (open ? 1 : 1 - smooth(0.15f, 0.5f, k));
        if (v == 3 && p > 0 && p < 1) glow(c, open ? t / 0.9f : 1 - p);
        if (v == 4) veil(c, open ? smooth(0, 0.9f, t) : 1 - smooth(0, 0.5f, k));
        surface(c, t);
        if (v == 1 && open) rimLight(c, (float) Math.sin(Math.PI * clamp((t - 0.12f) / 0.6f)));
        if (v == 5) {
            // Cincin cahaya menyala besar, lalu mengecil jadi garis tipis yang terus berputar.
            aurora(c, open ? smooth(0.05f, 0.7f, t) * (1 - 0.55f * smooth(1.2f, 2.7f, t))
                    : 0.45f * (1 - smooth(0, 0.35f, k)));
            sweep(c, open ? clamp((t - 0.7f) / 1.1f) : 0);
        }
        if ((v == 1 || v == 3) && clear < 1) {
            path.reset();
            path.addRoundRect(shape, radius, radius, Path.Direction.CW);
            water(c, 0xFF080C18, (1 - clear) * clamp(p * 4));
        }
    }

    /** Cincin warna aurora yang berputar di tepi kartu, dengan pendar lembut di luarnya. */
    private void aurora(Canvas c, float s) {
        if (s <= 0.01f || shape.isEmpty()) return;
        begin(c);
        float turn = (SystemClock.uptimeMillis() % 3500) / 3500f * 360f;
        android.graphics.SweepGradient g = new android.graphics.SweepGradient(shape.centerX(),
                shape.centerY(), new int[]{0xFF5FD8FF, 0xFFA98BFF, 0xFFFF8FC8, 0xFFFFD58A,
                0xFF6DFFCF, 0xFF5FD8FF}, null);
        place.setRotate(turn, shape.centerX(), shape.centerY());
        g.setLocalMatrix(place);
        paint.setShader(g);
        paint.setStyle(Paint.Style.STROKE);
        float[] width = {16, 10, 5}, alpha = {26, 44, 70};
        for (int i = 0; i < 3; i++) {
            paint.setStrokeWidth(width[i]);
            paint.setAlpha(Math.round(alpha[i] * clamp(s)));
            c.drawRoundRect(shape, radius, radius, paint);
        }
        paint.setStrokeWidth(2.4f);
        paint.setAlpha(Math.round(255 * clamp(s)));
        c.drawRoundRect(shape, radius, radius, paint);
        paint.setShader(null);
        paint.setAlpha(255);
        paint.setStyle(Paint.Style.FILL);
        c.restore();
    }

    /** Kilat tepi putih sesaat saat kartu pegas membesar. */
    private void rimLight(Canvas c, float s) {
        if (s <= 0.01f || shape.isEmpty()) return;
        begin(c);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(7);
        paint.setColor(Theme.alpha(0xFF9CC8FF, Math.round(60 * s)));
        c.drawRoundRect(shape, radius, radius, paint);
        paint.setStrokeWidth(1.6f);
        paint.setColor(Theme.alpha(0xFFFFFFFF, Math.round(190 * s)));
        c.drawRoundRect(shape, radius, radius, paint);
        paint.setStyle(Paint.Style.FILL);
        c.restore();
    }

    /** Selubung gelap tipis dari atas supaya tulisan terbaca di wallpaper terang. */
    private void veil(Canvas c, float s) {
        if (s <= 0.01f) return;
        float w = getWidth(), h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new android.graphics.RadialGradient(w / 2, 0, w * 0.5f,
                Theme.alpha(0xFF0C0A28, Math.round(140 * clamp(s))), 0x000C0A28,
                android.graphics.Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    /** Kilau cahaya miring yang melintas di atas kaca kartu. */
    private void sweep(Canvas c, float s) {
        if (s <= 0 || s >= 1 || shape.isEmpty()) return;
        begin(c);
        path.reset();
        path.addRoundRect(shape, radius, radius, Path.Direction.CW);
        c.clipPath(path);
        float e = s * s * (3 - 2 * s);
        float x = mix(shape.left - 70, shape.right + 70, e);
        c.rotate(16, x, shape.centerY());
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new android.graphics.LinearGradient(x - 46, 0, x + 46, 0,
                new int[]{0x00FFFFFF, 0x70FFFFFF, 0x00FFFFFF}, null,
                android.graphics.Shader.TileMode.CLAMP));
        c.drawRect(x - 46, shape.top - 80, x + 46, shape.bottom + 80, paint);
        paint.setShader(null);
        c.restore();
    }

    /** Riak cahaya yang menyebar dari kamera. */
    private void glow(Canvas c, float s) {
        begin(c);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.2f);
        for (int i = 0; i < 3; i++) {
            float r = clamp(s - 0.12f * i);
            if (r <= 0 || r >= 1) continue;
            paint.setColor(Theme.alpha(0xFFB9CDFF, Math.round(150 * (1 - r))));
            c.drawCircle(middle(), camera.bottom * 0.4f, 16 + 230 * r, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        c.restore();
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
                glass.right + 40 * u, glass.bottom + 60 * u, Math.round(255 * clear));
        float r = radius * u;
        // Bayangan lembut di bawah kartu.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(0x33000000);
        c.save();
        c.clipOutPath(clip);
        paint.setShadowLayer(30 * u, 0, 16 * u, skin.liquid ? 0x47000000 : 0x38000000);
        c.drawRoundRect(glass, r, r, paint);
        paint.clearShadowLayer();
        c.restore();
        boolean live = skin.card != null && Frost.enabled(this);
        if (live) {
            // Potret diletakkan tepat sejajar dengan layar di belakang kartu.
            global.reset();
            transformMatrixToGlobal(global);
            if (global.invert(place)) {
                // Latar kaca tetap sejajar dengan layar walau kartunya digeser.
                place.preTranslate(-dragX, -dragY);
                place.preScale(skin.screenWidth / (float) skin.card.getWidth(),
                        skin.screenHeight / (float) skin.card.getHeight());
            }
        }
        skin.draw(c, glass, r, u, place, live, t);
        if (card == Island.NOTICE) {
            c.save();
            c.clipPath(clip);
            ripples(c, t);
            c.restore();
        }
        c.restore();
    }

    /** Dua cincin riak saat tetesan pesan mendarat. */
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
        if (Island.pill(getContext())) {
            // Bulat penuh: memeluk lubang kamera dengan ujung setengah lingkaran.
            float t0 = Math.min(pillTop(), h * 0.4f), edge = Math.min(w / 2, (h - t0) / 2);
            c.drawRoundRect(x - w / 2, t0, x + w / 2, h, edge, edge, paint);
        } else {
            float edge = Island.hugEdge(getContext());
            c.drawRoundRect(x - w / 2, -24, x + w / 2, h, edge, edge, paint);
        }
        float side = smooth(0.35f, 0.7f, t) * (1 - clamp(going * 3));
        // Tulisan di samping kamera menyingkir selagi kartu air terbuka.
        if (card != Island.NONE && card != Island.NOTICE) {
            side *= closeAt == 0 ? 1 - smooth(0, 0.3f, since(cardAt))
                    : smooth(0.6f, 0.95f, since(closeAt));
        }
        if (side > 0.01f) sides(c, hug, x - w / 2, x + w / 2, side);
        c.restore();
    }

    /** Isi di kiri dan kanan kamera. */
    private void sides(Canvas c, int kind, float left, float right, float alpha) {
        if (kind == Island.IDLE) return;
        float y = Island.pill(getContext()) ? (pillTop() + hugTall()) / 2 : hugTall() / 2,
                from = left + 22, to = right - 16;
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
                    MusicFace.angle(island.playing()), island.cover());
            if (RecordService.since > 0) {
                // Sedang merekam: titik merah kecil di pojok piringan.
                float beat = 0.8f + 0.2f * (float) Math.sin(SystemClock.uptimeMillis() / 260.0);
                float dx = from + r * 0.78f, dy = y - r * 0.78f;
                paint.setColor(0xFF000000);
                c.drawCircle(dx, dy, 6.2f, paint);
                paint.setColor(RED);
                c.drawCircle(dx, dy, 4.6f * beat, paint);
                paint.setColor(0xFFFFFFFF);
            }
            float time = MusicFace.phase(island.playing());
            paint.setColor(0xFFFFFFFF);
            for (int i = 0; i < 7; i++) {
                float h = 5 + 14 * (0.5f + 0.5f * (float) Math.sin(time * 2.4f - i * 0.7f))
                        * (0.6f + 0.4f * (float) Math.sin(time * 1.1f + i * 0.5f));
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
        c.translate(dragX, dragY);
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

    /** Kartu memudar semakin jauh digeser. */
    private float fade() {
        if (dragX == 0 && dragY == 0) return 1;
        float far = Math.max(Math.abs(dragX) / Math.max(1, getWidth()),
                Math.abs(dragY) / Math.max(1, getHeight()));
        return 1 - clamp(far) * (flying ? 1 : 0.6f);
    }

    private void moved() {
        if (face != null) face.setAlpha(fade());
        invalidate();
    }

    /** Mulai menggeser bila jari bergerak menyamping atau ke atas. */
    private boolean dragStarts(MotionEvent e) {
        if (!swipeable || card != Island.NOTICE || flying || island.typing()) return false;
        float dx = e.getRawX() - startX, dy = e.getRawY() - startY;
        if (Math.abs(dx) > slop * 1.5f && Math.abs(dx) > Math.abs(dy) * 1.2f) axis = 1;
        else if (-dy > slop * 1.5f && -dy > Math.abs(dx)) axis = 2;
        else return false;
        if (motion != null) {
            motion.removeAllListeners();
            motion.cancel();
            motion = null;
        }
        return true;
    }

    private void watch(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            startX = e.getRawX();
            startY = e.getRawY();
            if (!flying) axis = 0;
            if (velocity == null) velocity = android.view.VelocityTracker.obtain();
            velocity.clear();
        }
        if (velocity == null) return;
        MotionEvent raw = MotionEvent.obtain(e);
        raw.setLocation(e.getRawX(), e.getRawY());
        velocity.addMovement(raw);
        raw.recycle();
    }

    private void drag(MotionEvent e) {
        int a = e.getActionMasked();
        float dx = e.getRawX() - startX, dy = e.getRawY() - startY;
        if (a == MotionEvent.ACTION_MOVE) {
            dragX = axis == 1 ? dx : 0;
            dragY = axis == 2 ? Math.min(0, dy) : 0;
            moved();
            return;
        }
        if (a != MotionEvent.ACTION_UP && a != MotionEvent.ACTION_CANCEL) return;
        float density = getResources().getDisplayMetrics().density;
        velocity.computeCurrentVelocity(1000);
        float speed = axis == 1 ? velocity.getXVelocity() : velocity.getYVelocity();
        float along = axis == 1 ? dragX : dragY;
        // Jentikan membuang kartu bila searah; jentikan balik membatalkan.
        boolean flick = Math.abs(speed) > 700 * density && speed * along > 0
                && Math.abs(along) > 12 * density;
        boolean back = Math.abs(speed) > 500 * density && speed * along < 0;
        boolean far = Math.abs(along) > (axis == 1 ? 100 : 45) * u;
        boolean away = a == MotionEvent.ACTION_UP && !back && (far || flick);
        axis = 0;
        float toX = away && along == dragX && dragX != 0 ? Math.signum(dragX) * getWidth() : 0;
        float toY = away && dragY != 0 ? -getHeight() : 0;
        slide(toX, toY, away);
    }

    private void slide(float toX, float toY, boolean away) {
        float fromX = dragX, fromY = dragY;
        flying = away;
        motion = android.animation.ValueAnimator.ofFloat(0, 1);
        motion.setDuration(away ? 260 : 340);
        motion.setInterpolator(away ? new android.view.animation.DecelerateInterpolator(1.3f)
                : new android.view.animation.OvershootInterpolator(1.1f));
        motion.addUpdateListener(x -> {
            float v = (float) x.getAnimatedValue();
            dragX = mix(fromX, toX, v);
            dragY = mix(fromY, toY, v);
            moved();
        });
        motion.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator x) {
                motion = null;
                if (away) island.thrown(CapsuleView.this);
            }
        });
        motion.start();
    }

    /** Geser ke samping atau atas membuang kartu, juga bila dimulai di atas tombol. */
    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
        }
        watch(e);
        if (flying) return true;
        if (card == Island.NOTICE && swipeable) {
            if (e.getActionMasked() == MotionEvent.ACTION_MOVE && dragStarts(e)) return true;
            // Selagi menutup, tombol di dalamnya tidak lagi menerima sentuhan.
            return closeAt != 0;
        }
        if (closeAt != 0 && card != Island.NONE) return true;
        // Notifikasi dengan geser dimatikan tidak ditutup lewat geseran.
        return card != Island.NONE && card != Island.NOTICE
                && e.getActionMasked() == MotionEvent.ACTION_MOVE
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
        watch(e);
        if (flying) return true;
        if (axis != 0) {
            drag(e);
            return true;
        }
        if (a == MotionEvent.ACTION_MOVE && dragStarts(e)) {
            drag(e);
            return true;
        }
        if (a != MotionEvent.ACTION_UP || closeAt != 0) return true;
        if (downY - e.getY() > slop * 3) {
            if (card != Island.NOTICE) island.closeCard();
        } else if (Math.hypot(e.getX() - downX, e.getY() - downY) < slop * 2) {
            if (!glass.contains(e.getX(), e.getY())) island.outside();
            else if (!face.tapped()) island.closeCard();
        }
        return true;
    }
}

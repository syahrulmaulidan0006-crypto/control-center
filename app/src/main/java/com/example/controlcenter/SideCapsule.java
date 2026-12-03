package com.example.controlcenter;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.FrameLayout;

/**
 * Kapsul untuk layar mendatar (16:9): berdiri lurus di tepi layar sejajar kamera, seperti
 * Dynamic Island iPhone saat mendatar. Notifikasi melebar dari kapsul; musik dan rekaman dibuka
 * di tengah layar saat diketuk.
 */
final class SideCapsule extends FrameLayout {
    /** Letak kamera pada layar mendatar. */
    static final class Spot {
        /** Tepi kiri atau kanan; jarak tengah kamera dari tepi, tengah tegaknya, dan garis tengah. */
        boolean left = true;
        float inset, centerY, diameter;
    }

    private static final float CARD = 390;
    private final Island island;
    private final WindowManager wm;
    private final OverlayService service;
    private final Spot spot;
    private final float u, dp;
    private final float k;
    private final int shape;

    /** Sudut kapsul kecil: bulat penuh, kotak, atau kotak membulat. */
    private float hugRadius(float halfW) {
        return shape == 0 ? halfW : Math.min(halfW, (shape == 1 ? 10 : 18) * dp);
    }
    private final int variant;
    private final int screenW, screenH;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF hugR = new RectF(), cardR = new RectF(), shown = new RectF();
    private WindowManager.LayoutParams lp;
    private int ox, oy;

    private int hug = Island.NONE;
    private boolean recordingToo;
    private long hugAt, hugGone;
    private Runnable gone;

    private int card = Island.NONE;
    private boolean centered;
    private Face face;
    private long cardAt, closeAt;
    private Runnable closed;
    private boolean scheduled;
    private float lastP;
    private final Runnable frame = this::step;

    SideCapsule(OverlayService service, Island island, Spot spot, float unit) {
        super(service);
        this.service = service;
        this.island = island;
        this.spot = spot;
        this.u = unit;
        wm = service.getSystemService(WindowManager.class);
        dp = service.getResources().getDisplayMetrics().density;
        android.util.DisplayMetrics m = new android.util.DisplayMetrics();
        service.getSystemService(android.hardware.display.DisplayManager.class)
                .getDisplay(android.view.Display.DEFAULT_DISPLAY).getRealMetrics(m);
        screenW = m.widthPixels;
        screenH = m.heightPixels;
        setWillNotDraw(false);
        setContentDescription("Kapsul samping");
        // Kapsul kecil: lebarnya dari pengaturan (dp), tingginya mengikuti lebar.
        float widthDp = Math.max(30, Math.min(90, Prefs.of(service).getInt(Island.SIDE, 46)));
        k = widthDp / 44f;
        float half = widthDp * dp / 2;
        float reach = Math.max(10, Math.min(60, Prefs.of(service).getInt(Island.SIDE_HIGH, 32)));
        float h = spot.diameter + 2 * reach * k * dp;
        float cx = spot.left ? spot.inset : screenW - spot.inset;
        float left = spot.left ? Math.max(3 * dp, cx - half)
                : Math.min(screenW - 3 * dp - 2 * half, cx - half);
        hugR.set(left, spot.centerY - h / 2, left + 2 * half, spot.centerY + h / 2);
        shape = Island.shape(service);
        variant = Island.style(service);
    }

    float u() { return u; }

    int card() { return card; }

    int hug() { return hug; }

    private static float since(long at) { return (SystemClock.uptimeMillis() - at) / 1000f; }

    // Jendela.

    boolean attach() {
        lp = service.params(1, 1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        window(hugBounds());
        try { wm.addView(this, lp); }
        catch (RuntimeException e) { return false; }
        added = true;
        return true;
    }

    private boolean added;

    private Rect hugBounds() {
        int pad = Math.round(14 * dp);
        return new Rect((int) hugR.left - pad, (int) hugR.top - pad, (int) hugR.right + pad,
                (int) hugR.bottom + pad);
    }

    private void window(Rect r) {
        ox = Math.max(0, r.left);
        oy = Math.max(0, r.top);
        lp.x = ox;
        lp.y = oy;
        lp.width = Math.min(screenW, r.right) - ox;
        lp.height = Math.min(screenH, r.bottom) - oy;
        if (added) wm.updateViewLayout(this, lp);
    }

    void focusable(boolean yes) {
        if (yes) {
            lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        } else {
            lp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        }
        if (added) wm.updateViewLayout(this, lp);
    }

    // Bentuk kecil.

    void hug(int kind, boolean alsoRecording) {
        boolean fresh = hug == Island.NONE || hugGone != 0;
        hug = kind;
        recordingToo = alsoRecording;
        hugGone = 0;
        gone = null;
        if (fresh) hugAt = SystemClock.uptimeMillis();
        kick();
    }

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

    // Kartu.

    void open(int kind, Face content, boolean middle) {
        if (face != null) removeView(face);
        card = kind;
        centered = middle;
        face = content;
        face.style = kind == Island.NOTICE ? variant : 0;
        closed = null;
        closeAt = 0;
        cardAt = SystemClock.uptimeMillis();
        int tall = kind == Island.MUSIC ? 196 : kind == Island.CHARGE ? 112 : 128;
        float w = CARD * u, h = tall * u;
        float extra = 0;
        if (middle) {
            cardR.set((screenW - w) / 2, (screenH - h) / 2, (screenW + w) / 2, (screenH + h) / 2);
        } else {
            // Kartu menempel di sisi kamera; isinya bergeser agar tidak menimpa lubang kamera.
            float need = spot.inset + spot.diameter / 2 + 6 * dp - 24 * u;
            extra = Math.max(0, need);
            float top = Math.max(6 * dp, Math.min(screenH - h - 6 * dp, spot.centerY - h / 2));
            if (spot.left) cardR.set(5 * dp, top, 5 * dp + w + extra, top + h);
            else cardR.set(screenW - 5 * dp - w - extra, top, screenW - 5 * dp, top + h);
        }
        int pad = Math.round(16 * dp);
        Rect win = centered ? new Rect(0, 0, screenW, screenH)
                : new Rect((int) Math.min(cardR.left, hugR.left) - pad,
                        (int) Math.min(cardR.top, hugR.top) - pad,
                        (int) Math.max(cardR.right, hugR.right) + pad,
                        (int) Math.max(cardR.bottom, hugR.bottom) + pad);
        window(win);
        LayoutParams p = new LayoutParams(Math.round(w), Math.round(h));
        p.leftMargin = Math.round((spot.left || centered ? cardR.left + extra : cardR.left) - ox);
        p.topMargin = Math.round(cardR.top - oy);
        face.time(0, -1);
        face.setAlpha(0);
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

    void vanish() {
        if (face != null) removeView(face);
        face = null;
        card = Island.NONE;
        closeAt = 0;
        closed = null;
        window(hugBounds());
        invalidate();
        kick();
    }

    // Gerak.

    void kick() {
        if (scheduled) removeCallbacks(frame);
        scheduled = true;
        postOnAnimation(frame);
    }

    private void step() {
        scheduled = false;
        invalidate();
        if (card != Island.NONE) {
            float t = since(cardAt), c = closeAt == 0 ? -1 : since(closeAt);
            if (face != null) face.time(card == Island.NOTICE ? t + 1.0f : t, c);
            if (c > 0.6f) {
                Runnable done = closed;
                closed = null;
                if (face != null) removeView(face);
                face = null;
                card = Island.NONE;
                closeAt = 0;
                window(hugBounds());
                if (done != null) done.run();
            }
        }
        if (hugGone != 0 && since(hugGone) > 0.45f) {
            hug = Island.NONE;
            hugGone = 0;
            Runnable done = gone;
            gone = null;
            if (done != null) done.run();
        }
        boolean live = card != Island.NONE || hug != Island.NONE && (hugGone != 0
                || since(hugAt) < 1.4f || hug == Island.RECORD || recordingToo
                || hug == Island.MUSIC);
        if (live) kick();
    }

    // Gambar.

    @Override protected void onDraw(Canvas c) {
        c.save();
        c.translate(-ox, -oy);
        float cx = hugR.centerX();
        if (card != Island.NONE) drawCard(c, cx);
        else if (hug != Island.NONE) drawHug(c, cx);
        // Lubang kamera tetap terlihat.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF000000);
        if (card == Island.NONE && hug == Island.NONE) { c.restore(); return; }
        c.drawCircle(cx, spot.centerY, spot.diameter / 2, paint);
        c.restore();
    }

    private void drawBody(Canvas c, RectF r, float radius, int fill, boolean rim) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fill);
        paint.setShadowLayer(14 * dp, 0, 4 * dp, 0x55000000);
        c.drawRoundRect(r, radius, radius, paint);
        paint.clearShadowLayer();
        if (rim) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.1f * dp);
            paint.setColor(0x38FFFFFF);
            c.drawRoundRect(r, radius, radius, paint);
        }
    }

    private void drawHug(Canvas c, float cx) {
        float t = since(hugAt);
        float grow = Math.min(1.25f, Water.spring(t, 5.5f, 7.5f));
        if (hugGone != 0) grow *= 1 - Water.smooth(0, 0.4f, since(hugGone));
        float camR = spot.diameter / 2;
        float halfW = lerp(camR + 2 * dp, hugR.width() / 2, grow);
        float halfH = lerp(camR + 2 * dp, hugR.height() / 2, grow);
        shown.set(cx - halfW, spot.centerY - halfH, cx + halfW, spot.centerY + halfH);
        drawBody(c, shown, hugRadius(halfW), 0xFF000000, false);
        float show = Water.smooth(0.5f, 1.0f, grow) * (hugGone != 0 ? 0 : 1);
        if (show <= 0.02f) return;
        int a = Math.round(255 * show);
        float above = spot.centerY - camR - (hugR.height() / 2 - camR) / 2;
        float below = spot.centerY + camR + (hugR.height() / 2 - camR) / 2;
        float now = SystemClock.uptimeMillis() / 1000f;
        if (hug == Island.MUSIC) {
            disc(c, cx, above, Math.min(11 * k, hugR.width() / 2 / dp - 4) * dp, a);
            bars(c, cx, below, now, a);
            if (recordingToo) dot(c, cx + 9 * k * dp, above - 9 * k * dp, now, a, 3.2f * k * dp);
        } else {
            dot(c, cx, above, now, a, 4.5f * k * dp);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFF453A);
            paint.setAlpha(a);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            paint.setTextSize(11 * k * dp);
            c.drawText(MusicFace.clock(Math.max(0, SystemClock.elapsedRealtime()
                    - RecordService.since)), cx, below + 4 * dp, paint);
            paint.setTextAlign(Paint.Align.LEFT);
        }
    }

    private void dot(Canvas c, float x, float y, float now, int a, float r) {
        float pulse = 0.78f + 0.22f * (float) Math.sin(now * 5);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFF453A);
        paint.setAlpha(Math.round(a * pulse));
        c.drawCircle(x, y, r, paint);
    }

    private void disc(Canvas c, float x, float y, float r, int a) {
        int saved = c.saveLayerAlpha(x - r - 4, y - r - 4, x + r + 4, y + r + 4, a);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        MusicFace.drawDisc(service, c, paint, x, y, r, MusicFace.angle(island.playing()),
                island.cover());
        c.restoreToCount(saved);
    }

    private void bars(Canvas c, float x, float y, float now, int a) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(a);
        float w = 2.6f * k * dp, gap = 2.4f * k * dp;
        for (int i = 0; i < 3; i++) {
            float h = island.playing()
                    ? (0.35f + 0.65f * Math.abs((float) Math.sin(now * (3.1f + i * 1.3f) + i))) * 12 * k * dp
                    : 3 * k * dp;
            float bx = x + (i - 1) * (w + gap);
            c.drawRoundRect(bx - w / 2, y - h / 2, bx + w / 2, y + h / 2, w / 2, w / 2, paint);
        }
    }

    private void drawCard(Canvas c, float cx) {
        float t = since(cardAt);
        int v = card == Island.NOTICE && !centered ? variant : 1;
        // Signature memakai gerak tetesan (pegas) di samping, ditambah cincin cahaya.
        boolean signature = v == 6;
        if (signature) v = 0;
        float p = v == 0 ? Water.spring(t, 7f, 6.2f) : v == 1 ? Water.spring(t, 3.6f, 8.8f)
                : v == 2 ? cubic(t / 0.75f) : v == 3 ? Water.spring(t, 4.2f, 7.5f)
                : v == 4 ? cubic(t / 0.7f) : cubic(t / 0.8f);
        if (card != Island.NOTICE || centered) p = Water.spring(t, 5f, 7f);
        float out = closeAt == 0 ? 0 : since(closeAt);
        if (closeAt != 0) p = Math.min(p, 1) * (1 - Water.smooth(0, 0.55f, out));
        lastP = p;
        if (centered) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF000000);
            paint.setAlpha(Math.round(110 * Math.max(0, Math.min(1, p))));
            c.drawRect(0, 0, screenW, screenH, paint);
        }
        float fromX = cx, fromY = spot.centerY;
        float startHalfW = hugR.width() / 2, startHalfH = hugR.height() / 2;
        float alpha = 1;
        if (centered || v <= 1) {
            shown.set(lerp(fromX - startHalfW, cardR.left, p), lerp(fromY - startHalfH, cardR.top, p),
                    lerp(fromX + startHalfW, cardR.right, p), lerp(fromY + startHalfH, cardR.bottom, p));
        } else if (v == 2) {
            float shift = (spot.left ? -1 : 1) * (cardR.width() + 30 * dp) * (1 - Math.min(1, p));
            shown.set(cardR.left + shift, cardR.top, cardR.right + shift, cardR.bottom);
        } else if (v == 3) {
            float q = Math.min(1, p);
            if (p > 0 && p < 1) glow(c, fromX, fromY, closeAt == 0 ? p : 1 - p);
            shown.set(lerp(fromX - 9 * dp, cardR.left, q), lerp(fromY - 9 * dp, cardR.top, q),
                    lerp(fromX + 9 * dp, cardR.right, q), lerp(fromY + 9 * dp, cardR.bottom, q));
        } else {
            float q = Math.min(1, p);
            float sc = lerp(v == 5 ? 0.9f : 0.96f, 1, q);
            float cx2 = cardR.centerX(), cy2 = cardR.centerY();
            shown.set(cx2 - cardR.width() * sc / 2, cy2 - cardR.height() * sc / 2,
                    cx2 + cardR.width() * sc / 2, cy2 + cardR.height() * sc / 2);
            alpha = q;
        }
        float end = shape == 1 ? 7 * dp : shape == 2 ? 20 * u : 34 * u;
        float radius = lerp(hugRadius(startHalfW), end, Math.min(1, Math.max(0, p)));
        drawBody(c, shown, Math.min(radius, Math.min(shown.width(), shown.height()) / 2),
                Theme.alpha(0xFF000000, Math.round(242 * Math.max(0, Math.min(1, alpha)))),
                p > 0.4f);
        if (v == 5 || signature) aurora(c, signature ? Water.smooth(0.9f, 1.6f, t) : p, radius);
        if (face != null) {
            float seen = Water.smooth(0.45f, 0.9f, p) * (closeAt == 0 ? 1 : 1 - Water.smooth(0, 0.25f, out));
            face.setAlpha(seen);
        }
    }

    /** Cincin warna aurora yang berputar di tepi kartu. */
    private void aurora(Canvas c, float s, float radius) {
        float a = Math.max(0, Math.min(1, s)) * (closeAt == 0 ? 1 : 1 - Water.smooth(0, 0.3f,
                since(closeAt)));
        if (a <= 0.02f) return;
        android.graphics.SweepGradient g = new android.graphics.SweepGradient(shown.centerX(),
                shown.centerY(), new int[]{0xFF5FD8FF, 0xFFA98BFF, 0xFFFF8FC8, 0xFFFFD58A,
                0xFF6DFFCF, 0xFF5FD8FF}, null);
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setRotate((SystemClock.uptimeMillis() % 3500) / 3500f * 360f, shown.centerX(),
                shown.centerY());
        g.setLocalMatrix(m);
        paint.setShader(g);
        paint.setStyle(Paint.Style.STROKE);
        float[] width = {9, 5.5f, 3}, alpha = {26, 44, 70};
        for (int i = 0; i < 3; i++) {
            paint.setStrokeWidth(width[i] * dp);
            paint.setAlpha(Math.round(alpha[i] * a));
            c.drawRoundRect(shown, radius, radius, paint);
        }
        paint.setStrokeWidth(1.4f * dp);
        paint.setAlpha(Math.round(255 * a));
        c.drawRoundRect(shown, radius, radius, paint);
        paint.setShader(null);
        paint.setAlpha(255);
        paint.setStyle(Paint.Style.FILL);
    }

    private void glow(Canvas c, float x, float y, float s) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f * dp);
        for (int i = 0; i < 3; i++) {
            float r = Math.max(0, Math.min(1, s - 0.12f * i));
            if (r <= 0 || r >= 1) continue;
            paint.setColor(Theme.alpha(0xFFB9CDFF, Math.round(150 * (1 - r))));
            c.drawCircle(x, y, 14 * dp + 150 * dp * r, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private static float cubic(float x) {
        x = Math.max(0, Math.min(1, x));
        return 1 - (1 - x) * (1 - x) * (1 - x);
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    // Sentuhan.

    private float downX, downY;

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (card != Island.NONE) island.touched(e.getActionMasked());
        return super.dispatchTouchEvent(e);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX() + ox, y = e.getY() + oy;
        if (card == Island.NONE) {
            if (hug == Island.NONE) return false;
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = x;
                downY = y;
                return hugR.contains(x, y);
            }
            if (e.getActionMasked() == MotionEvent.ACTION_UP
                    && Math.hypot(x - downX, y - downY) < 14 * dp && hugR.contains(x, y)) {
                island.sideTap(hug);
            }
            return true;
        }
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && centered
                && !cardR.contains(x, y)) {
            island.closeCard();
        }
        return centered;
    }
}

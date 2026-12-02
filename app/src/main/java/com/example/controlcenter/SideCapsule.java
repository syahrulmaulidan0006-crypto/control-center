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
        // Kapsul kecil: tengahnya sejajar kamera, lebarnya simetris terhadap kamera.
        float half = Math.max(15 * dp, spot.inset - 4 * dp);
        float h = spot.diameter + 2 * 32 * dp;
        float cx = spot.left ? spot.inset : screenW - spot.inset;
        hugR.set(cx - half, spot.centerY - h / 2, cx + half, spot.centerY + h / 2);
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
        return true;
    }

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
        if (isAttachedToWindow()) wm.updateViewLayout(this, lp);
    }

    void focusable(boolean yes) {
        if (yes) {
            lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        } else {
            lp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        }
        if (isAttachedToWindow()) wm.updateViewLayout(this, lp);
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
            if (face != null) face.time(t, c);
            if (c > 0.5f) {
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
        float cx = spot.left ? spot.inset : screenW - spot.inset;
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
        drawBody(c, shown, halfW, 0xFF000000, false);
        float show = Water.smooth(0.5f, 1.0f, grow) * (hugGone != 0 ? 0 : 1);
        if (show <= 0.02f) return;
        int a = Math.round(255 * show);
        float above = spot.centerY - camR - (hugR.height() / 2 - camR) / 2;
        float below = spot.centerY + camR + (hugR.height() / 2 - camR) / 2;
        float now = SystemClock.uptimeMillis() / 1000f;
        if (hug == Island.MUSIC) {
            disc(c, cx, above, 11 * dp, a);
            bars(c, cx, below, now, a);
            if (recordingToo) dot(c, cx + 9 * dp, above - 9 * dp, now, a, 3.2f * dp);
        } else {
            dot(c, cx, above, now, a, 4.5f * dp);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFF453A);
            paint.setAlpha(a);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            paint.setTextSize(11 * dp);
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
        paint.setStyle(Paint.Style.FILL);
        Bitmap cover = island.cover();
        if (cover != null) {
            Path clip = new Path();
            clip.addCircle(x, y, r, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            p.setAlpha(a);
            c.drawBitmap(cover, null, new RectF(x - r, y - r, x + r, y + r), p);
            c.restore();
        } else {
            paint.setColor(0xFF3A3F55);
            paint.setAlpha(a);
            c.drawCircle(x, y, r, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(a);
            c.drawCircle(x, y, r * 0.22f, paint);
        }
    }

    private void bars(Canvas c, float x, float y, float now, int a) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(a);
        float w = 2.6f * dp, gap = 2.4f * dp;
        for (int i = 0; i < 3; i++) {
            float h = island.playing()
                    ? (0.35f + 0.65f * Math.abs((float) Math.sin(now * (3.1f + i * 1.3f) + i))) * 12 * dp
                    : 3 * dp;
            float bx = x + (i - 1) * (w + gap);
            c.drawRoundRect(bx - w / 2, y - h / 2, bx + w / 2, y + h / 2, w / 2, w / 2, paint);
        }
    }

    private void drawCard(Canvas c, float cx) {
        float t = since(cardAt);
        float p = Water.spring(t, 5f, 7f);
        float out = closeAt == 0 ? 0 : since(closeAt);
        if (closeAt != 0) p = Math.min(p, 1) * (1 - Water.smooth(0, 0.45f, out));
        lastP = p;
        if (centered) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF000000);
            paint.setAlpha(Math.round(110 * Math.max(0, Math.min(1, p))));
            c.drawRect(0, 0, screenW, screenH, paint);
        }
        float fromX = cx, fromY = spot.centerY;
        float startHalfW = hugR.width() / 2, startHalfH = hugR.height() / 2;
        if (centered) {
            // Dari kapsul di tepi menuju tengah layar.
            float l = lerp(fromX - startHalfW, cardR.left, p), r = lerp(fromX + startHalfW, cardR.right, p);
            float tp = lerp(fromY - startHalfH, cardR.top, p), b = lerp(fromY + startHalfH, cardR.bottom, p);
            shown.set(l, tp, r, b);
        } else {
            shown.set(lerp(fromX - startHalfW, cardR.left, p), lerp(fromY - startHalfH, cardR.top, p),
                    lerp(fromX + startHalfW, cardR.right, p), lerp(fromY + startHalfH, cardR.bottom, p));
        }
        float radius = lerp(startHalfW, 34 * u, Math.min(1, Math.max(0, p)));
        drawBody(c, shown, Math.min(radius, Math.min(shown.width(), shown.height()) / 2),
                0xF2000000, p > 0.4f);
        if (face != null) {
            float seen = Water.smooth(0.45f, 0.9f, p) * (closeAt == 0 ? 1 : 1 - Water.smooth(0, 0.25f, out));
            face.setAlpha(seen);
        }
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

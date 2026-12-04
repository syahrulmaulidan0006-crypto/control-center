package com.example.controlcenter;

import android.app.KeyguardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Matrix;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import java.util.Random;

/**
 * Animasi buka kunci ala Face ID di kapsul kamera. Pemindaian wajahnya tetap dilakukan sistem
 * HP; kita hanya menggambar: pindai saat layar kunci menyala, centang hijau saat HP terbuka,
 * lalu kembali ke lubang kamera.
 */
class Unlock {
    static final String ON = "faceAnim", HAPTIC = "faceHaptic";
    /** Lama menunggu hasil sebelum kapsul diam-diam kembali. */
    private static final long WAIT = 4200;

    private final OverlayService service;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private UnlockView view;

    Unlock(OverlayService service) {
        this.service = service;
        wm = service.getSystemService(WindowManager.class);
    }

    static boolean on(Context c) { return Prefs.is(c, ON, true); }

    /** Layar menyala: bila masih terkunci, mulai memindai. */
    void wake() {
        if (!on(service)) return;
        boolean locked = service.getSystemService(KeyguardManager.class).isKeyguardLocked();
        Log.i("ControlCenter", "buka kunci: layar menyala, terkunci=" + locked);
        if (!locked) return;
        stop();
        if (!add()) return;
        view.scan();
        buzz(false);
        handler.postDelayed(giveUp, WAIT);
        startWatching();
    }

    // ---- Membaca ikon kunci sistem dari gambar layar (tanpa bergantung pada teks Xiaomi) ----
    private final android.os.HandlerThread thread = startThread();
    private int[] base;
    private int strikes;
    private long watchId;

    private static android.os.HandlerThread startThread() {
        android.os.HandlerThread t = new android.os.HandlerThread("unlock-watch");
        t.start();
        return t;
    }

    private void startWatching() {
        base = null;
        strikes = 0;
        final long id = ++watchId;
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (id != watchId || view == null || !view.scanning()) return;
                sample(id);
                handler.postDelayed(this, 230);
            }
        }, 450);
    }

    /** Membandingkan gambar tempat ikon kunci sistem berada (di bawah kapsul kamera). */
    private void sample(final long id) {
        final DisplayMetrics screen = new DisplayMetrics();
        service.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY)
                .getRealMetrics(screen);
        final float dp = service.getResources().getDisplayMetrics().density;
        final int left = Math.round(screen.widthPixels / 2f - 30 * dp);
        final int top = Math.round(centerY + 36 * dp);
        final int width = Math.round(60 * dp), height = Math.round(30 * dp);
        try {
            service.takeScreenshot(Display.DEFAULT_DISPLAY, new android.os.Handler(thread.getLooper())::post,
                    new android.accessibilityservice.AccessibilityService.TakeScreenshotCallback() {
                @Override public void onSuccess(
                        android.accessibilityservice.AccessibilityService.ScreenshotResult r) {
                    int[] grid = null;
                    try (android.hardware.HardwareBuffer b = r.getHardwareBuffer()) {
                        android.graphics.Bitmap hard = android.graphics.Bitmap
                                .wrapHardwareBuffer(b, r.getColorSpace());
                        android.graphics.Bitmap full = hard.copy(android.graphics.Bitmap.Config.ARGB_8888, false);
                        hard.recycle();
                        int x = Math.max(0, Math.min(left, full.getWidth() - 2));
                        int y = Math.max(0, Math.min(top, full.getHeight() - 2));
                        int w = Math.min(width, full.getWidth() - x), h = Math.min(height, full.getHeight() - y);
                        android.graphics.Bitmap crop = android.graphics.Bitmap.createBitmap(full, x, y, w, h);
                        android.graphics.Bitmap small = android.graphics.Bitmap.createScaledBitmap(crop, 12, 6, true);
                        grid = new int[72];
                        for (int i = 0; i < 72; i++) {
                            int p = small.getPixel(i % 12, i / 12);
                            grid[i] = (android.graphics.Color.red(p) * 3 + android.graphics.Color.green(p) * 6
                                    + android.graphics.Color.blue(p)) / 10;
                        }
                        full.recycle();
                    } catch (RuntimeException | OutOfMemoryError e) {
                        Log.w("ControlCenter", "buka kunci: potret gagal " + e);
                    }
                    final int[] got = grid;
                    handler.post(() -> compare(id, got));
                }

                @Override public void onFailure(int code) { }
            });
        } catch (RuntimeException e) {
            Log.w("ControlCenter", "buka kunci: tidak bisa memotret " + e);
        }
    }

    private void compare(long id, int[] grid) {
        if (id != watchId || grid == null || view == null || !view.scanning()) return;
        if (base == null) { base = grid; return; }
        long sum = 0;
        for (int i = 0; i < 72; i++) sum += Math.abs(grid[i] - base[i]);
        float diff = sum / 72f;
        Log.i("ControlCenter", "buka kunci: beda ikon kunci=" + Math.round(diff));
        if (diff > 14) {
            if (++strikes >= 2) unlocked();
        } else {
            strikes = 0;
            // Pelan-pelan mengikuti perubahan kecil (cahaya wallpaper).
            for (int i = 0; i < 72; i++) base[i] = (base[i] * 3 + grid[i]) / 4;
        }
    }

    private String lastSeen = "";

    /** Ikon kunci sistem berubah: wajah dikenali, centang langsung ditampilkan. */
    void sense(android.view.accessibility.AccessibilityEvent e) {
        if (view == null || !view.scanning()) return;
        if (!"com.android.systemui".contentEquals(String.valueOf(e.getPackageName()))) return;
        StringBuilder sb = new StringBuilder();
        CharSequence d = e.getContentDescription();
        if (d != null) sb.append(d).append(' ');
        for (CharSequence t : e.getText()) if (t != null) sb.append(t).append(' ');
        String said = sb.toString().trim().toLowerCase(java.util.Locale.ROOT);
        if (said.isEmpty() || said.equals(lastSeen)) return;
        lastSeen = said;
        Log.i("ControlCenter", "buka kunci: sistem berkata '" + said + "'");
        boolean open = said.contains("unlocked") || said.contains("terbuka") || said.contains("dibuka")
                || said.contains("dikenali") || said.contains("recognized") || said.contains("face unlock")
                && said.contains("success") || said.contains("berhasil");
        if (open) unlocked();
    }

    /** HP berhasil dibuka. */
    void unlocked() {
        if (view == null || !view.scanning()) return;
        handler.removeCallbacks(giveUp);
        view.success();
        buzz(true);
    }

    /** Layar mati atau animasi tidak lagi dibutuhkan. */
    void stop() {
        watchId++;
        handler.removeCallbacks(giveUp);
        UnlockView old = view;
        view = null;
        if (old != null) {
            old.cancel();
            OverlayService.detach(wm, old);
        }
    }

    private final Runnable giveUp = new Runnable() {
        @Override public void run() {
            if (view != null && view.scanning()) view.leave();
        }
    };

    private void buzz(boolean done) {
        if (!Prefs.is(service, HAPTIC, true)) return;
        if (done) Haptic.click(service); else Haptic.tick(service);
    }

    private float centerY = 40;

    private boolean add() {
        DisplayMetrics screen = new DisplayMetrics();
        Display display = service.getSystemService(DisplayManager.class)
                .getDisplay(Display.DEFAULT_DISPLAY);
        display.getRealMetrics(screen);
        float dp = service.getResources().getDisplayMetrics().density;
        // Pusat dan ukuran lubang kamera; bila tidak ada, tengah atas.
        DisplayCutout cutout = display.getCutout();
        Rect hole = cutout == null ? null : cutout.getBoundingRectTop();
        float cx = screen.widthPixels / 2f, cy = 20 * dp, d = 14 * dp;
        if (hole != null && !hole.isEmpty() && hole.width() < screen.widthPixels * 0.5f) {
            cx = hole.exactCenterX();
            cy = hole.exactCenterY();
            d = Math.max(hole.width(), hole.height());
        }
        centerY = cy;
        int w = Math.round(190 * dp), h = Math.round(80 * dp);
        UnlockView made = new UnlockView(service, d, dp);
        WindowManager.LayoutParams p = service.params(w, h,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = Math.round(cx - w / 2f);
        p.y = Math.round(cy - h / 2f);
        made.pillY = h / 2f;
        try { wm.addView(made, p); }
        catch (RuntimeException e) {
            Log.w("ControlCenter", "animasi buka kunci gagal dipasang: " + e);
            return false;
        }
        made.onGone = () -> {
            if (view == made) {
                view = null;
                OverlayService.detach(wm, made);
            }
        };
        view = made;
        Log.i("ControlCenter", "animasi buka kunci dimulai");
        return true;
    }

    /** Kapsul pindai yang digambar sendiri. */
    static class UnlockView extends View {
        private static final int HIDDEN = 0, SCAN = 1, OK = 2, LEAVE = 3;
        private static final int[] AURORA = {0xFF5FD8FF, 0xFFA98BFF, 0xFFFF8FC8, 0xFFFFD58A,
                0xFF6DFFCF, 0xFF5FD8FF};
        private static final int[] GREEN = {0xFF7FF0A8, 0xFFC8FFD9, 0xFF7FF0A8};

        private final float hole, dp;
        float pillY;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Matrix matrix = new Matrix();
        private final RectF pill = new RectF();
        private final Random random = new Random();
        Runnable onGone;

        private int state = HIDDEN;
        private long since = SystemClock.uptimeMillis(), last = since;
        private float fromW, fromH, nowW, nowH;
        private float angle, speed = 260, speedTarget = 260;
        private long nextSpeed;
        /** Sudut-sudut bingkai wajah yang bergerak acak, dengan pegasnya. */
        private final float[] cornerX = new float[4], cornerY = new float[4],
                velX = new float[4], velY = new float[4], goalX = new float[4],
                goalY = new float[4];
        private final long[] nextGoal = new long[4];
        private float tilt, tiltVel, tiltGoal;
        private long nextTilt;
        private float fade = 1;
        private boolean cancelled;

        UnlockView(Context c, float hole, float dp) {
            super(c);
            this.hole = hole;
            this.dp = dp;
            fromW = nowW = hole + 8 * dp;
            fromH = nowH = hole + 8 * dp;
        }

        boolean scanning() { return state == SCAN; }

        void scan() { go(SCAN); }

        void success() { go(OK); }

        void leave() { go(LEAVE); }

        void cancel() { cancelled = true; }

        private void go(int next) {
            fromW = nowW;
            fromH = nowH;
            state = next;
            since = SystemClock.uptimeMillis();
            invalidate();
        }

        private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }

        private static float outBack(float t) {
            float c1 = 1.7f, c3 = c1 + 1, u = t - 1;
            return 1 + c3 * u * u * u + c1 * u * u;
        }

        private static float outCubic(float t) { float u = 1 - t; return 1 - u * u * u; }

        @Override
        protected void onDraw(Canvas c) {
            if (cancelled) return;
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(0.04f, (now - last) / 1000f);
            last = now;
            float el = now - since;
            float baseW = hole + 8 * dp, baseH = baseW;
            float toW, toH, k;
            switch (state) {
                case SCAN:
                    toW = 150 * dp; toH = 42 * dp;
                    k = outBack(clamp(el / 480f));
                    break;
                case OK:
                    toW = 100 * dp; toH = 38 * dp;
                    k = outBack(clamp(el / 420f));
                    break;
                case LEAVE:
                    toW = baseW; toH = baseH;
                    k = outCubic(clamp(el / 380f));
                    fade = 1 - clamp((el - 120) / 300f);
                    break;
                default:
                    return;
            }
            // Setelah centang tampil sebentar, kapsul kembali ke lubang kamera.
            if (state == OK && el > 1250) { go(LEAVE); return; }
            nowW = fromW + (toW - fromW) * k;
            nowH = fromH + (toH - fromH) * k;
            if (state == LEAVE && el > 420) {
                if (onGone != null) { Runnable r = onGone; onGone = null; post(r); }
                return;
            }
            pill.set(getWidth() / 2f - nowW / 2, pillY - nowH / 2,
                    getWidth() / 2f + nowW / 2, pillY + nowH / 2);
            float r = nowH / 2;
            int a = Math.round(255 * fade);

            // Isi kapsul.
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF000000);
            paint.setAlpha(a);
            c.drawRoundRect(pill, r, r, paint);

            // Cincin cahaya: berputar dengan kecepatan yang berubah-ubah; hijau saat berhasil.
            if (now > nextSpeed) {
                speedTarget = 200 + random.nextFloat() * 220;
                nextSpeed = now + 250 + random.nextInt(350);
            }
            speed += (speedTarget - speed) * 0.08f;
            angle = (angle + speed * dt) % 360;
            int[] colors = state == OK ? GREEN : AURORA;
            SweepGradient g = new SweepGradient(pill.centerX(), pill.centerY(), colors, null);
            matrix.setRotate(angle, pill.centerX(), pill.centerY());
            g.setLocalMatrix(matrix);
            paint.setShader(g);
            paint.setStyle(Paint.Style.STROKE);
            float ring = clamp(state == SCAN ? el / 250f : 1);
            float[] width = {9, 5.5f, 3};
            float[] alpha = {22, 40, 70};
            RectF edge = pill;
            for (int i = 0; i < 3; i++) {
                paint.setStrokeWidth(width[i] * dp);
                paint.setAlpha(Math.round(alpha[i] * ring * fade));
                c.drawRoundRect(edge, r, r, paint);
            }
            paint.setStrokeWidth(2.2f * dp);
            paint.setAlpha(Math.round(255 * ring * fade));
            c.drawRoundRect(edge, r, r, paint);
            paint.setShader(null);

            // Isi yang tampak hanya bila kapsul sudah cukup lebar.
            float show = clamp((nowW - baseW) / (60 * dp)) * fade;
            if (show > 0.05f) {
                if (state == SCAN) face(c, pill.left + 22 * dp, pill.centerY(), dt, now, show);
                else if (state == OK) tick(c, pill.right - 22 * dp, pill.centerY(),
                        clamp(el / 320f), show);
            }
            postInvalidateOnAnimation();
        }

        /** Bingkai wajah dengan empat sudut yang bergerak acak, miring, dan wajah kecil. */
        private void face(Canvas c, float x, float y, float dt, long now, float show) {
            for (int i = 0; i < 4; i++) {
                if (now > nextGoal[i]) {
                    goalX[i] = (random.nextFloat() * 2 - 1) * 2.4f * dp;
                    goalY[i] = (random.nextFloat() * 2 - 1) * 2.4f * dp;
                    nextGoal[i] = now + 120 + random.nextInt(260);
                }
                velX[i] += ((goalX[i] - cornerX[i]) * 140 - velX[i] * 12) * dt;
                velY[i] += ((goalY[i] - cornerY[i]) * 140 - velY[i] * 12) * dt;
                cornerX[i] += velX[i] * dt;
                cornerY[i] += velY[i] * dt;
            }
            if (now > nextTilt) {
                tiltGoal = (random.nextFloat() * 2 - 1) * 6;
                nextTilt = now + 200 + random.nextInt(320);
            }
            tiltVel += ((tiltGoal - tilt) * 90 - tiltVel * 10) * dt;
            tilt += tiltVel * dt;
            float s = 9 * dp, arm = 4.5f * dp;
            int[] sx = {-1, 1, 1, -1}, sy = {-1, -1, 1, 1};
            c.save();
            c.rotate(tilt, x, y);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(1.9f * dp);
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(Math.round(255 * show));
            for (int i = 0; i < 4; i++) {
                float px = x + sx[i] * s + cornerX[i], py = y + sy[i] * s + cornerY[i];
                path.reset();
                path.moveTo(px - sx[i] * arm, py);
                path.lineTo(px, py);
                path.lineTo(px, py - sy[i] * arm);
                c.drawPath(path, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            c.drawCircle(x - 2.8f * dp, y - 2.2f * dp, 1 * dp, paint);
            c.drawCircle(x + 2.8f * dp, y - 2.2f * dp, 1 * dp, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.3f * dp);
            c.drawArc(x - 3 * dp, y - 1 * dp, x + 3 * dp, y + 3.4f * dp, 20, 140, false, paint);
            c.restore();
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStyle(Paint.Style.FILL);
        }

        /** Centang hijau yang tergambar perlahan. */
        private void tick(Canvas c, float x, float y, float progress, float show) {
            path.reset();
            path.moveTo(x - 5.5f * dp, y + 0.5f * dp);
            path.lineTo(x - 1.5f * dp, y + 4.5f * dp);
            path.lineTo(x + 6 * dp, y - 4 * dp);
            PathMeasure m = new PathMeasure(path, false);
            Path part = new Path();
            m.getSegment(0, m.getLength() * outCubic(progress), part, true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(2.8f * dp);
            paint.setColor(0xFF7FF0A8);
            paint.setAlpha(Math.round(255 * show));
            c.drawPath(part, paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStrokeJoin(Paint.Join.MITER);
            paint.setStyle(Paint.Style.FILL);
        }
    }
}

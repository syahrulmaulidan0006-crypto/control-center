package com.example.controlcenter;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.View;
import android.view.ViewTreeObserver;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Kaca bening asli: layar dipotret sesaat sebelum jendela kita tampil, lalu tiap benda kaca
 * menggambar bagian yang tepat berada di belakangnya. Liquid glass hampir tidak diburamkan dan
 * membiaskan gambar di pinggirnya; glassmorphism diburamkan lembut dengan permukaan rata.
 * Permukaan berisi tulisan memakai gambar yang sedikit lebih buram agar tetap terbaca.
 * Potretnya hanya disimpan di memori. Memerlukan Android 11.
 */
final class Frost {
    private static final Executor worker = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());

    /** Untuk tombol (paling bening) dan untuk permukaan berisi tulisan. */
    private static Bitmap picture, soft;
    /** Potret terakhir berukuran setengah, belum diburamkan; dipakai kaca kapsul. */
    private static Bitmap half;
    /** Selaput gelap tambahan (0..255) bila layar di belakang sangat terang. */
    private static int veil;
    private static float[] bright;
    /** Letak benda yang sedang digambar di layar. */
    private static final Matrix global = new Matrix();
    private static boolean failed;
    private static int screenWidth, screenHeight, generation;

    /** Benda yang sedang digambar. */
    private static final Matrix toBitmap = new Matrix();
    private static boolean active, inner;

    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Map<View, Follower> followed = new WeakHashMap<>();

    /** "Kekuatan buram" 0 sampai 100; 50 adalah buram asli. */
    static final String STRENGTH = "frostStrength";
    static final int NORMAL = 50;

    static float amount(android.content.Context c) {
        float base = Math.max(0, Math.min(100, Prefs.of(c).getInt(STRENGTH, NORMAL)))
                / (float) NORMAL;
        // Liquid glass dengan latar buram: gambar di belakang kaca ikut diburamkan.
        if (PopupGlass.chosen(c) == PopupGlass.LIQUID) base *= BLUR_MORE[liquidBlur(c)];
        return Math.min(3.2f, base);
    }

    /** Latar buram liquid glass: 0 jernih, 1 sedang, 2 tebal. */
    static final String LIQUID_BLUR = "liquidBlur";
    private static final float[] BLUR_MORE = {1f, 2f, 3f};

    static int liquidBlur(android.content.Context c) {
        return Math.max(0, Math.min(2, Prefs.of(c).getInt(LIQUID_BLUR, 0)));
    }

    /** Memotret layar; done selalu dipanggil, berhasil atau tidak. */
    /** Saat potret kecil terakhir untuk warna status bar, dan saat potret kaca terakhir. */
    private static long sampledAt, askedAt;

    static void sampled() { sampledAt = SystemClock.uptimeMillis(); }

    static long shotAt() { return askedAt; }

    static void capture(AccessibilityService service, Runnable done) {
        capture(service, done, null);
    }

    /** Menambal bidang yang tertutup popup dengan baris di bawahnya yang dicerminkan. */
    private static void inpaint(Bitmap full, android.graphics.Rect cv) {
        int w = full.getWidth(), h = full.getHeight();
        int left = Math.max(0, cv.left), right = Math.min(w, cv.right);
        int top = Math.max(0, cv.top), bottom = Math.min(h, cv.bottom);
        int bh = bottom - top, bw = right - left;
        if (bh < 2 || bw < 2) return;
        boolean below = bottom + bh / 2 < h;
        int avail = below ? Math.min(bh, h - bottom) : Math.min(bh, top);
        if (avail < 1) return;
        Bitmap strip = Bitmap.createBitmap(full, left, below ? bottom : top - avail, bw, avail);
        float s = bh / (float) avail;
        Matrix m = new Matrix();
        m.postScale(1, -s);
        m.postTranslate(left, below ? bottom : bottom);
        Canvas cn = new Canvas(full);
        cn.clipRect(left, top, right, bottom);
        cn.drawBitmap(strip, m, new Paint(Paint.FILTER_BITMAP_FLAG));
        strip.recycle();
    }

    static void capture(AccessibilityService service, Runnable done,
            android.graphics.Rect cover) {
        if (Build.VERSION.SDK_INT < 30 || !Prefs.is(service, "frost", true)) {
            if (done != null) done.run();
            return;
        }
        // Sistem menolak dua potret yang terlalu rapat.
        long wait = sampledAt + 380 - SystemClock.uptimeMillis();
        if (wait > 0) {
            main.postDelayed(() -> capture(service, done, cover), wait);
            return;
        }
        askedAt = SystemClock.uptimeMillis();
        float clear = PopupGlass.clearness(service) / 100f;
        boolean liquid = PopupGlass.chosen(service) == PopupGlass.LIQUID;
        float amount = amount(service);
        // Buram lebih lemah berarti gambarnya juga tidak terlalu diperkecil.
        float size = 0.4f + 0.6f * amount;
        android.util.DisplayMetrics screen = new android.util.DisplayMetrics();
        service.getSystemService(android.hardware.display.DisplayManager.class)
                .getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(screen);
        try {
            service.takeScreenshot(Display.DEFAULT_DISPLAY, worker,
                    new AccessibilityService.TakeScreenshotCallback() {
                @Override public void onSuccess(AccessibilityService.ScreenshotResult result) {
                    Bitmap clearer = null, reading = null, plain = null;
                    int shade = 0;
                    float[] map = null;
                    try (HardwareBuffer buffer = result.getHardwareBuffer()) {
                        Bitmap hard = Bitmap.wrapHardwareBuffer(buffer, result.getColorSpace());
                        Bitmap full = hard.copy(Bitmap.Config.ARGB_8888, true);
                        hard.recycle();
                        if (cover != null) inpaint(full, cover);
                        float haze = 1 - clear;
                        // Mode buram sengaja tidak terlalu bening.
                        clearer = soften(full, scaled(liquid ? 3 : 8, size),
                                scaled(liquid ? 1 + Math.round(2 * haze)
                                        : 3 + Math.round(3 * haze), amount), Theme.vivid);
                        reading = soften(full, scaled(liquid ? 8 : 10, size),
                                scaled(liquid ? 3 + Math.round(3 * haze)
                                        : 4 + Math.round(3 * haze), amount), Theme.vivid);
                        plain = Bitmap.createScaledBitmap(full, Math.max(1, full.getWidth() / 2),
                                Math.max(1, full.getHeight() / 2), true);
                        if (plain != full) full.recycle();
                        shade = shade(reading);
                        map = lightMap(reading);
                    } catch (RuntimeException | OutOfMemoryError e) {
                        android.util.Log.w("ControlCenter", "potret gagal diolah: " + e);
                    }
                    Bitmap first = clearer, second = reading;
                    int darker = shade;
                    Bitmap unblurred = plain;
                    float[] lights = map;
                    main.post(() -> {
                        if (first != null && second != null) {
                            picture = first;
                            soft = second;
                            half = unblurred;
                            veil = darker;
                            bright = lights;
                            failed = false;
                            screenWidth = screen.widthPixels;
                            screenHeight = screen.heightPixels;
                            generation++;
                            android.util.Log.i("ControlCenter", "kaca bening siap");
                        } else {
                            failed = picture == null;
                        }
                        if (done != null) done.run();
                    });
                }

                @Override public void onFailure(int code) {
                    // Terlalu rapat dengan potret sebelumnya: gambar lama masih dipakai.
                    android.util.Log.i("ControlCenter", "potret ditolak: " + code);
                    main.post(() -> {
                        failed = picture == null;
                        if (done != null) done.run();
                    });
                }
            });
        } catch (RuntimeException e) {
            android.util.Log.w("ControlCenter", "potret tidak tersedia: " + e);
            failed = picture == null;
            if (done != null) done.run();
        }
    }

    private static int scaled(int value, float by) {
        return Math.max(1, Math.round(value * by));
    }

    /** Potret terakhir yang sangat buram, untuk latar selayar penuh; null bila belum ada. */
    static Bitmap deep() {
        if (soft == null) return null;
        try { return soften(soft, 2, 7, 1.25f); }
        catch (RuntimeException | OutOfMemoryError e) { return null; }
    }

    static Bitmap half() { return half; }

    static int screenWidth() { return screenWidth; }

    static int screenHeight() { return screenHeight; }

    /** Diperkecil, diburamkan seperlunya, dan warnanya sedikit dihidupkan. */
    static Bitmap soften(Bitmap full, int shrink, int radius, float saturation) {
        int w = Math.max(1, full.getWidth() / shrink), h = Math.max(1, full.getHeight() / shrink);
        // Pengecilan bertahap agar tidak bergerigi.
        Bitmap small = full;
        while (small.getWidth() / 2 > w) {
            Bitmap next = Bitmap.createScaledBitmap(small, small.getWidth() / 2,
                    small.getHeight() / 2, true);
            if (small != full) small.recycle();
            small = next;
        }
        Bitmap sized = Bitmap.createScaledBitmap(small, w, h, true);
        if (small != full && small != sized) small.recycle();

        int[] from = new int[w * h], to = new int[w * h];
        sized.getPixels(from, 0, w, 0, 0, w, h);
        if (sized != full) sized.recycle();
        // Tiga kali rata-rata kotak mendekati buram Gauss.
        for (int pass = 0; pass < 3; pass++) {
            box(from, to, w, h, radius, true);
            box(to, from, w, h, radius, false);
        }
        Bitmap blurred = Bitmap.createBitmap(from, w, h, Bitmap.Config.ARGB_8888);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        ColorMatrix vivid = new ColorMatrix();
        vivid.setSaturation(saturation);
        Paint colors = new Paint();
        colors.setColorFilter(new ColorMatrixColorFilter(vivid));
        new Canvas(out).drawBitmap(blurred, 0, 0, colors);
        blurred.recycle();
        return out;
    }

    /** Ikon dan tulisan putih perlu latar sedikit digelapkan bila layarnya terang. */
    private static int shade(Bitmap small) {
        Bitmap tiny = Bitmap.createScaledBitmap(small, 16, 32, true);
        float sum = 0;
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 16; x++) sum += android.graphics.Color.luminance(tiny.getPixel(x, y));
        }
        if (tiny != small) tiny.recycle();
        // Luminance bernilai linear; 0,25 kira-kira abu-abu sedang.
        return Math.round(255 * Math.max(0, Math.min(0.3f, (sum / 512 - 0.25f) * 0.6f)));
    }

    private static final int COLUMNS = 24, ROWS = 52;

    /** Terang tiap bagian layar, untuk menggelapkan kaca yang berada di atas bagian terang. */
    private static float[] lightMap(Bitmap small) {
        Bitmap tiny = Bitmap.createScaledBitmap(small, COLUMNS, ROWS, true);
        float[] out = new float[COLUMNS * ROWS];
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLUMNS; x++) {
                out[y * COLUMNS + x] = android.graphics.Color.luminance(tiny.getPixel(x, y));
            }
        }
        if (tiny != small) tiny.recycle();
        return out;
    }

    /** Tambahan gelap (0..100) untuk benda sedang digambar di bidang r. */
    private static int under(RectF r) {
        if (bright == null) return 0;
        RectF on = new RectF(r);
        global.mapRect(on);
        int left = clamp(on.left / screenWidth * COLUMNS, COLUMNS);
        int right = clamp(on.right / screenWidth * COLUMNS, COLUMNS);
        int top = clamp(on.top / screenHeight * ROWS, ROWS);
        int bottom = clamp(on.bottom / screenHeight * ROWS, ROWS);
        float sum = 0;
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) sum += bright[y * COLUMNS + x];
        }
        float average = sum / ((right - left + 1) * (bottom - top + 1));
        return Math.round(Math.max(0, Math.min(100, (average - 0.28f) * 230)));
    }

    private static int clamp(float value, int size) {
        return Math.max(0, Math.min(size - 1, (int) value));
    }

    private static void box(int[] in, int[] out, int w, int h, int r, boolean across) {
        int lines = across ? h : w, length = across ? w : h;
        int step = across ? 1 : w, next = across ? w : 1, size = 2 * r + 1;
        for (int line = 0; line < lines; line++) {
            int start = line * next, red = 0, green = 0, blue = 0;
            for (int i = -r; i <= r; i++) {
                int p = in[start + Math.max(0, Math.min(length - 1, i)) * step];
                red += p >> 16 & 255;
                green += p >> 8 & 255;
                blue += p & 255;
            }
            for (int i = 0; i < length; i++) {
                out[start + i * step] = 0xFF000000 | red / size << 16 | green / size << 8
                        | blue / size;
                int add = in[start + Math.min(length - 1, i + r + 1) * step];
                int drop = in[start + Math.max(0, i - r) * step];
                red += (add >> 16 & 255) - (drop >> 16 & 255);
                green += (add >> 8 & 255) - (drop >> 8 & 255);
                blue += (add & 255) - (drop & 255);
            }
        }
    }

    /**
     * Kegelapan (0..150) yang sama untuk bagian di dalam dan di luar kaca, supaya keduanya
     * menyambung: lebih gelap bila layarnya terang atau kaca dibuat pekat.
     */
    static int dark(float clear) { return Math.min(150, veil + Math.round(16 + 100 * (1 - clear))); }

    /** Benar bila potret tidak bisa dipakai sama sekali di HP ini. */
    static boolean failed() { return failed; }

    /** Nomor potret; berubah tiap ada potret baru. */
    static int generation() { return generation; }

    /** Jendela ini kembali memakai kaca biasa yang tembus, misalnya karena layarnya berganti. */
    static void disable(View window) {
        window.setTag(R.id.frost, null);
        redraw(window);
    }

    static boolean enabled(View window) {
        return window.getTag(R.id.frost) != null;
    }

    static void redraw(View view) {
        view.invalidate();
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) redraw(group.getChildAt(i));
        }
    }

    /** Benda berikutnya berada di atas kaca lain, jadi cukup diberi isian tipis. */
    static void inner(boolean value) { inner = value; }

    static boolean isInner() { return inner; }

    /** Hanya jendela yang memintanya yang memakai kaca buram (panel, popup, volume). */
    static void enable(View window) { window.setTag(R.id.frost, Boolean.TRUE); }

    /** Dipanggil di awal penggambaran sebuah benda; selalu diakhiri dengan end(). */
    static void begin(View view) {
        active = false;
        inner = false;
        if (view == null || view.getRootView().getTag(R.id.frost) == null) return;
        follow(view);
        if (picture == null) return;
        Matrix place = new Matrix();
        view.transformMatrixToGlobal(place);
        // Potret dari arah layar lain tidak dipakai.
        android.util.DisplayMetrics now = view.getResources().getDisplayMetrics();
        if (now.widthPixels > now.heightPixels != screenWidth > screenHeight) return;
        if (!place.invert(toBitmap)) return;
        global.set(place);
        toBitmap.preScale(screenWidth / (float) picture.getWidth(),
                screenHeight / (float) picture.getHeight());
        active = true;
        // Kaca di atas kaca akan terlihat seperti piringan tempelan.
        for (android.view.ViewParent p = view.getParent(); p instanceof View;
                p = p.getParent()) {
            android.graphics.drawable.Drawable under = ((View) p).getBackground();
            if (under instanceof Glass || under instanceof PopupGlass) {
                inner = true;
                break;
            }
        }
    }

    static void end() { active = false; }

    static boolean active() { return active; }

    // Jaring pembiasan: beberapa cincin titik dari tepi ke dalam. Isinya menyatu tanpa garis.
    private static final float[] DEPTH = {0, 0.06f, 0.13f, 0.22f, 0.33f, 0.46f, 0.62f, 0.8f, 1};
    private static final int ARC = 14, AROUND = ARC * 4;
    private static final float[] points = new float[(DEPTH.length * AROUND + 1) * 2];
    private static final float[] samples = new float[points.length];
    private static final short[] triangles =
            new short[(DEPTH.length - 1) * AROUND * 6 + AROUND * 3];

    static {
        int n = 0;
        for (int ring = 0; ring < DEPTH.length - 1; ring++) {
            for (int i = 0; i < AROUND; i++) {
                int a = ring * AROUND + i, b = ring * AROUND + (i + 1) % AROUND;
                int c = a + AROUND, d = b + AROUND;
                for (int v : new int[]{a, b, c, b, d, c}) triangles[n++] = (short) v;
            }
        }
        int last = (DEPTH.length - 1) * AROUND, middle = DEPTH.length * AROUND;
        for (int i = 0; i < AROUND; i++) {
            triangles[n++] = (short) (last + i);
            triangles[n++] = (short) (last + (i + 1) % AROUND);
            triangles[n++] = (short) middle;
        }
    }

    /**
     * Isi kaca. Liquid glass membelokkan gambar di pinggir seperti lensa cembung; glassmorphism
     * rata. reading dipakai permukaan berisi tulisan.
     */
    static void draw(Canvas c, RectF r, float radius, float density, float clear,
            boolean reading) {
        boolean liquid = Glass.style == PopupGlass.LIQUID;
        Bitmap source = reading ? soft : picture;
        BitmapShader shader = new BitmapShader(source, Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP);
        Matrix place = new Matrix(toBitmap);
        // toBitmap dibuat untuk gambar bening; gambar lain disesuaikan ukurannya.
        place.preScale(picture.getWidth() / (float) source.getWidth(),
                picture.getHeight() / (float) source.getHeight());
        shader.setLocalMatrix(place);
        paint.setStyle(Paint.Style.FILL);
        paint.setColorFilter(null);
        paint.setShader(shader);
        c.drawRoundRect(r, radius, radius, paint);
        if (liquid) lens(c, r, radius, density, paint);
        paint.setShader(null);

        light.setShader(null);
        light.setStyle(Paint.Style.FILL);
        // Di dalam kaca hanya sedikit lebih terang daripada sekelilingnya.
        // Peredam di atas latar terang dibatasi dan berwarna, bukan hitam: kaca tidak jadi abu keruh.
        int extra = Theme.scrim == 0xFF000000 ? under(r) : Math.min(under(r), 26);
        light.setColor(Theme.alpha(Theme.scrim,
                Math.min(Theme.scrim == 0xFF000000 ? 190 : 120,
                        dark(clear) + (reading ? 18 : 0) + extra)));
        c.drawRoundRect(r, radius, radius, light);
        light.setColor(Theme.alpha(Theme.glaze, liquid ? 14 : 34));
        c.drawRoundRect(r, radius, radius, light);
        if (Theme.glaze != 0xFFFFFFFF) {
            // Tema bergradasi: kaca terasa berwarna, paling kuat di bagian atas.
            light.setShader(new LinearGradient(0, r.top, 0, r.bottom,
                    Theme.alpha(Theme.glaze, reading ? 48 : 40), Theme.alpha(Theme.glaze, 6),
                    Shader.TileMode.CLAMP));
            c.drawRoundRect(r, radius, radius, light);
            light.setShader(null);
        }
    }

    static void lens(Canvas c, RectF r, float radius, float density, Paint paint) {
        float small = Math.min(r.width(), r.height());
        float bezel = Math.min(small * 0.34f, 24 * density);
        if (bezel < 3 * density) return;
        float bend = bezel * 0.42f;
        int n = 0;
        for (float depth : DEPTH) {
            // Satu piksel ke dalam agar tepi halus dari gambar dasar tetap terlihat.
            float inset = 1 + depth * (bezel - 1);
            float corner = Math.max(0, Math.min(radius, small / 2) - inset);
            float away = 1 - depth;
            // Pembiasan memudar tepat di tepi, memuncak sedikit di dalamnya, lalu hilang.
            float shift = bend * (float) Math.pow(away, 2.2) * Math.min(1, 0.55f + depth * 6);
            for (int q = 0; q < 4; q++) {
                float cx = q == 0 || q == 3 ? r.right - inset - corner : r.left + inset + corner;
                float cy = q < 2 ? r.bottom - inset - corner : r.top + inset + corner;
                for (int i = 0; i < ARC; i++) {
                    double angle = Math.PI / 2 * (q + i / (double) (ARC - 1));
                    float nx = (float) Math.cos(angle), ny = (float) Math.sin(angle);
                    points[n] = cx + nx * corner;
                    points[n + 1] = cy + ny * corner;
                    samples[n] = points[n] - nx * shift;
                    samples[n + 1] = points[n + 1] - ny * shift;
                    n += 2;
                }
            }
        }
        points[n] = samples[n] = r.centerX();
        points[n + 1] = samples[n + 1] = r.centerY();
        c.drawVertices(Canvas.VertexMode.TRIANGLES, points.length, points, 0, samples, 0,
                null, 0, triangles, 0, triangles.length, paint);
    }

    /** Latar mode buram: seluruh layar di belakang panel diburamkan. */
    static final class Wall extends android.graphics.drawable.Drawable {
        private final Paint fill = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final float clear;
        private int alpha = 255;

        Wall(float clear) { this.clear = clear; }

        @Override public void draw(Canvas c) {
            Callback host = getCallback();
            if (host instanceof View) Frost.begin((View) host);
            RectF all = new RectF(getBounds());
            if (active) {
                BitmapShader shader = new BitmapShader(picture, Shader.TileMode.CLAMP,
                        Shader.TileMode.CLAMP);
                shader.setLocalMatrix(toBitmap);
                fill.setShader(shader);
                fill.setAlpha(alpha);
                c.drawRect(all, fill);
                fill.setShader(null);
                fill.setColor(Theme.alpha(0xFF000000, dark(clear) * alpha / 255));
                c.drawRect(all, fill);
                fill.setColor(Theme.alpha(0xFFFFFFFF, 10 * alpha / 255));
                c.drawRect(all, fill);
            } else {
                // Potret belum siap: gelapkan saja.
                fill.setShader(null);
                fill.setColor(Theme.alpha(0xFF000000, 150 * alpha / 255));
                c.drawRect(all, fill);
            }
            Frost.end();
        }

        @Override public void setAlpha(int value) {
            if (value == alpha) return;
            alpha = value;
            invalidateSelf();
        }

        @Override public int getAlpha() { return alpha; }

        @Override public void setColorFilter(android.graphics.ColorFilter filter) { }

        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Satu garis tipis di tepi: terang di kiri atas dan kanan bawah. */
    static void rim(Canvas c, RectF r, float radius, float density) {
        boolean liquid = Glass.style == PopupGlass.LIQUID;
        light.setStyle(Paint.Style.STROKE);
        light.setColor(Glass.quiet ? 0x30FFFFFF : 0xFFFFFFFF);
        light.setShader(Glass.quiet ? null
                : new LinearGradient(r.left, r.top, r.right, r.bottom, liquid
                ? new int[]{Theme.alpha(Theme.glaze, 0xB3), Theme.alpha(Theme.glaze, 0x26),
                        Theme.alpha(Theme.glaze, 0x1F), Theme.alpha(Theme.glaze, 0x73)}
                : new int[]{0x66FFFFFF, 0x40FFFFFF, 0x38FFFFFF, 0x52FFFFFF},
                new float[]{0f, 0.35f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        light.setStrokeWidth(density);
        float inset = density * 0.5f;
        c.drawRoundRect(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset,
                Math.max(0, radius - inset), Math.max(0, radius - inset), light);
        light.setShader(null);
        light.setStyle(Paint.Style.FILL);
    }

    private static void follow(View view) {
        if (followed.containsKey(view) || !view.isAttachedToWindow()) return;
        Follower f = new Follower(view);
        followed.put(view, f);
        view.getViewTreeObserver().addOnPreDrawListener(f);
        view.addOnAttachStateChangeListener(f);
    }

    /** Menggambar ulang benda kaca saat ia berpindah, agar latarnya tetap diam di tempat. */
    private static class Follower implements ViewTreeObserver.OnPreDrawListener,
            View.OnAttachStateChangeListener {
        private final java.lang.ref.WeakReference<View> target;
        private final float[] last = new float[9], now = new float[9];
        private final Matrix place = new Matrix();
        private int seen = -1;

        Follower(View view) { target = new java.lang.ref.WeakReference<>(view); }

        @Override public boolean onPreDraw() {
            View view = target.get();
            if (view == null || !view.isShown()) return true;
            place.reset();
            view.transformMatrixToGlobal(place);
            place.getValues(now);
            boolean moved = seen != generation;
            for (int i = 0; i < 9 && !moved; i++) moved = Math.abs(now[i] - last[i]) > 0.4f
                    || i < 2 && Math.abs(now[i] - last[i]) > 0.002f;
            if (moved) {
                seen = generation;
                System.arraycopy(now, 0, last, 0, 9);
                view.invalidate();
            }
            return true;
        }

        @Override public void onViewAttachedToWindow(View v) { }

        @Override public void onViewDetachedFromWindow(View v) {
            v.getViewTreeObserver().removeOnPreDrawListener(this);
            v.removeOnAttachStateChangeListener(this);
            followed.remove(v);
        }
    }
}

package com.example.controlcenter;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Kaca kartu kapsul: Liquid Glass atau Glassmorphism, dengan latar transparan atau buram.
 * Pengaturannya terpisah dari kaca control center. Angkanya memakai satuan desain kapsul.
 */
final class CapGlass {
    static final String STYLE = "capStyle", BACK = "capBack", STRENGTH = "capStrength",
            BEHIND = "capBehind";
    static final int LIQUID = 0, FROSTED = 1;
    /** "Satu tema untuk semua": kapsul mengikuti gaya kaca panel. */
    static final String ONE = "oneTheme";

    static boolean one(Context c) {
        android.content.SharedPreferences p = Prefs.of(c);
        // Gaya kapsul yang dulu sengaja dibedakan tidak ditimpa.
        return p.getBoolean(ONE, !p.contains(STYLE)
                || p.getInt(STYLE, LIQUID) == PopupGlass.chosen(c));
    }
    static final int CLEAR = 0, BLURRED = 1;

    final boolean liquid, blurred, behind, ios;
    private final int strength;
    /** Potret layar untuk isi kartu, dan untuk latar seluruh layar. */
    Bitmap card, wall;
    int screenWidth, screenHeight;

    CapGlass(Context c) {
        liquid = one(c) ? PopupGlass.chosen(c) == PopupGlass.LIQUID
                : Prefs.of(c).getInt(STYLE, LIQUID) == LIQUID;
        blurred = Prefs.of(c).getInt(BACK, CLEAR) == BLURRED;
        behind = Prefs.is(c, BEHIND, false);
        ios = Prefs.of(c).getInt(Item.STYLE, 0) == 1;
        strength = Prefs.of(c).getInt(STRENGTH, 60);
    }

    /** Mengolah potret layar (setengah ukuran); dijalankan di luar utas utama. */
    void prepare(Bitmap half, float u) {
        float soft = blurred ? 8 + strength * 0.3f : liquid ? 1.5f : 7;
        card = blur(half, soft * u / 2, liquid ? 1.8f : 1.25f);
        if (behind) wall = blur(half, 16 * u / 2, 1.1f);
    }

    /** Buram mendekati Gauss dengan simpangan sigma, dalam piksel gambar asal. */
    private static Bitmap blur(Bitmap source, float sigma, float saturation) {
        int shrink = Math.max(1, (int) (sigma / 3));
        float left = sigma / shrink;
        int radius = Math.max(1, Math.round((float) Math.sqrt(left * left + 0.25f) - 0.5f));
        return Frost.soften(source, shrink, radius, saturation);
    }

    float radius(float liquidRadius) { return ios ? Math.max(liquidRadius, 44) : liquid ? liquidRadius : 24; }

    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    /**
     * Isi dan tepi kartu pada persegi r (piksel). place memetakan potret ke kanvas; live salah
     * bila potret tidak ada atau layar di belakang sudah berganti.
     */
    void draw(Canvas c, RectF r, float radius, float u, Matrix place, boolean live, float t) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        if (ios) {
            // Dynamic Island iOS: hitam pekat dengan tepi tipis agar menyatu dengan kamera.
            fill(c, r, radius, 0xFF000000);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(u);
            paint.setColor(0x24FFFFFF);
            c.drawRoundRect(r.left + u / 2, r.top + u / 2, r.right - u / 2, r.bottom - u / 2,
                    radius, radius, paint);
            paint.setStyle(Paint.Style.FILL);
            return;
        }
        if (live && card != null) {
            BitmapShader shader = new BitmapShader(card, Shader.TileMode.CLAMP,
                    Shader.TileMode.CLAMP);
            shader.setLocalMatrix(place);
            paint.setColor(0xFFFFFFFF);
            paint.setShader(shader);
            c.drawRoundRect(r, radius, radius, paint);
            // Liquid glass membiaskan gambar di pinggirnya seperti lensa.
            if (liquid) Frost.lens(c, r, radius, u, paint);
            paint.setShader(null);
            if (liquid) {
                fill(c, r, radius, blurred ? 0x520E0E22 : 0x290E0E22);
            } else if (blurred) {
                fill(c, r, radius, 0x4D0E1024);
                paint.setColor(0xFFFFFFFF);
                paint.setShader(new LinearGradient(0, r.top, 0, r.bottom, 0x2BFFFFFF,
                        0x1AFFFFFF, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, radius, radius, paint);
                paint.setShader(null);
            } else {
                fill(c, r, radius, 0x1FFFFFFF);
                // Sedikit gelap agar tulisan putih tetap terbaca di layar terang.
                fill(c, r, radius, 0x24000000);
            }
        } else {
            fill(c, r, radius, 0xDB12112A);
            if (!liquid) fill(c, r, radius, 0x17FFFFFF);
        }
        rim(c, r, radius, u, t);
    }

    private static void fill(Canvas c, RectF r, float radius, int color) {
        paint.setColor(color);
        c.drawRoundRect(r, radius, radius, paint);
    }

    private void rim(Canvas c, RectF r, float radius, float u, float t) {
        paint.setStyle(Paint.Style.STROKE);
        float width = (liquid ? 1.4f : 1) * u;
        paint.setStrokeWidth(width);
        if (liquid) {
            // Garis tipis berkilau; sudut kilaunya bergoyang pelan.
            double angle = Math.toRadians(150 + 8 * Math.sin(t * 0.6));
            float dx = (float) Math.sin(angle), dy = (float) -Math.cos(angle);
            float half = (r.width() * Math.abs(dx) + r.height() * Math.abs(dy)) / 2;
            paint.setColor(0xFFFFFFFF);
            paint.setShader(new LinearGradient(r.centerX() - dx * half, r.centerY() - dy * half,
                    r.centerX() + dx * half, r.centerY() + dy * half,
                    new int[]{0xF2FFFFFF, 0x38FFFFFF, 0x1AFFFFFF, 0xBFFFFFFF},
                    new float[]{0, 0.28f, 0.68f, 1}, Shader.TileMode.CLAMP));
        } else {
            paint.setColor(0x66FFFFFF);
        }
        float in = width / 2;
        c.drawRoundRect(r.left + in, r.top + in, r.right - in, r.bottom - in, radius - in,
                radius - in, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    /** Tombol bulat atau lonjong dari kaca, di atas kartu. */
    static void bubble(Canvas c, Paint p, RectF r, float radius, float u, boolean liquid) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(liquid ? 0x17FFFFFF : 0x29FFFFFF);
        if (liquid) p.setShadowLayer(7 * u, 0, 4 * u, 0x33000000);
        c.drawRoundRect(r, radius, radius, p);
        p.clearShadowLayer();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u);
        if (liquid) {
            p.setColor(0xFFFFFFFF);
            p.setShader(new LinearGradient(r.left, r.top, r.left + r.height(), r.bottom,
                    new int[]{0xCCFFFFFF, 0x29FFFFFF, 0x29FFFFFF, 0x8CFFFFFF},
                    new float[]{0, 0.35f, 0.65f, 1}, Shader.TileMode.MIRROR));
        } else {
            p.setColor(0x57FFFFFF);
        }
        float in = u / 2;
        c.drawRoundRect(r.left + in, r.top + in, r.right - in, r.bottom - in,
                Math.max(0, radius - in), Math.max(0, radius - in), p);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    /** Latar tombol kaca untuk View biasa. */
    static Drawable bubble(float u, boolean liquid) {
        return new Drawable() {
            private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF box = new RectF();

            @Override public void draw(Canvas c) {
                box.set(getBounds());
                CapGlass.bubble(c, fill, box, box.height() / 2, u, liquid);
            }

            @Override public void setAlpha(int alpha) { }
            @Override public void setColorFilter(ColorFilter filter) { }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }
}

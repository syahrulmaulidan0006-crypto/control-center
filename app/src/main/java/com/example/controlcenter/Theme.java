package com.example.controlcenter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Warna tombol aktif: tujuh warna polos, lalu delapan tema bergradasi. */
final class Theme {
    static final String[] NAMES = {"Biru", "Merah", "Hitam", "Abu-abu", "Putih kaca",
            "Kuning", "Ungu", "Samudra", "Aurora", "Senja", "Sakura", "Zamrud", "Galaksi",
            "Emas", "Pelangi"};
    /** Warna polos yang mewakili tiap pilihan. */
    static final int[] COLORS = {0xFF2F8CFF, 0xFFE5394A, 0xFF101014, 0xFF7C8290, 0xE6FFFFFF,
            0xFFFFC93C, 0xFF8B5CF6, 0xFF1470D0, 0xFF3C67BC, 0xFFDF3F3E, 0xFFCD3C7F,
            0xFF0E847B, 0xFF5A35DB, 0xFFF0C044, 0xFF1E78E5};
    /** Pilihan pertama yang bertema. */
    static final int FIRST = 7;
    private static final int GOLD = 13, RAINBOW = 14;

    /** Per tema: aktif (2), kecerahan (2), volume (2), semburat latar (3). */
    private static final int[][] THEMES = {
            {0xFF0A84C8, 0xFF1E4FD8, 0xFF12B8C9, 0xFF08718F, 0xFF3B82F6, 0xFF1E3A9E,
                    0xFF0E7FB5, 0xFF1D4ED8, 0xFF0F766E},
            {0xFF0B8F82, 0xFF6D3FE0, 0xFF2DD4A7, 0xFF0F766E, 0xFF8B5CF6, 0xFF4C1D95,
                    0xFF10B981, 0xFF7C3AED, 0xFF0891B2},
            {0xFFE8590C, 0xFFD6246E, 0xFFFB923C, 0xFFC2410C, 0xFFEC4899, 0xFF9D174D,
                    0xFFF97316, 0xFFDB2777, 0xFF7C3AED},
            {0xFFE5487F, 0xFFB4307F, 0xFFFB7185, 0xFFBE185D, 0xFFC084FC, 0xFF7E22CE,
                    0xFFF472B6, 0xFFA855F7, 0xFFFB7185},
            {0xFF109C58, 0xFF0B7285, 0xFF84CC16, 0xFF3F6212, 0xFF14B8A6, 0xFF0F5E59,
                    0xFF16A34A, 0xFF0E7490, 0xFF65A30D},
            {0xFF7C3AED, 0xFF3730C9, 0xFFE879F9, 0xFF86198F, 0xFF6366F1, 0xFF312E81,
                    0xFF6D28D9, 0xFF2563EB, 0xFFC026D3},
            {0xFFFFE08A, 0xFFE0A100, 0xFFFCD34D, 0xFFB45309, 0xFFD6B25E, 0xFF7A5B16,
                    0xFFB7791F, 0xFF78350F, 0xFF475569},
            {0xFF1E88F5, 0xFF1565D8, 0xFFFFB020, 0xFFE8590C, 0xFF1F86FF, 0xFF0646B8,
                    0xFF7C3AED, 0xFF0EA5E9, 0xFFE11D74}};

    static int index(Context c) {
        int i = Prefs.of(c).getInt("color", 0);
        return i >= 0 && i < COLORS.length ? i : 0;
    }

    static int accent(Context c) { return COLORS[index(c)]; }

    static int mix(int from, int to, float amount) { return StatusRow.mix(from, to, amount); }

    /** Warna sinar di permukaan kaca: putih, atau putih berwarna tema untuk tema bergradasi. */
    static int glaze = 0xFFFFFFFF;

    static void load(Context c) {
        int i = index(c);
        glaze = i < FIRST ? 0xFFFFFFFF
                : mix(THEMES[i - FIRST][i == GOLD ? 4 : 6], 0xFFFFFFFF, 0.3f);
    }

    /** Gradasi sebuah pilihan, terang ke pekat; null untuk warna polos. */
    static int[] gradient(int index) {
        if (index < FIRST || index >= COLORS.length) return null;
        return new int[]{THEMES[index - FIRST][0], THEMES[index - FIRST][1]};
    }

    /** Gradasi tombol aktif; tema Pelangi memberi warna sendiri untuk tiap tombol. */
    static int[] gradient(Context c, Item item) {
        int i = index(c);
        if (i == RAINBOW) return rainbow(item);
        return gradient(i);
    }

    private static int[] rainbow(Item item) {
        switch (item) {
            case AIRPLANE: return new int[]{0xFFFB8C1A, 0xFFD9620B};
            case WIFI: return new int[]{0xFF1E88F5, 0xFF1565D8};
            case DATA: return new int[]{0xFF22A94F, 0xFF15803D};
            case BLUETOOTH: return new int[]{0xFF3B6FF0, 0xFF2A4FC4};
            case ROTATION: return new int[]{0xFFEF4444, 0xFFC01F2F};
            case DND: return new int[]{0xFF6D5BE8, 0xFF4C3BC0};
            case TORCH: return new int[]{0xFF1E88F5, 0xFF1565D8};
            case HOTSPOT: return new int[]{0xFF0E9F9A, 0xFF0B7A80};
            default:
                int[][] more = {{0xFF0E9F9A, 0xFF0B7A80}, {0xFFE5487F, 0xFFB4307F},
                        {0xFF7C3AED, 0xFF5B21B6}, {0xFF22A94F, 0xFF15803D},
                        {0xFFE8700C, 0xFFB94F08}};
                return more[item.ordinal() % more.length];
        }
    }

    /** Isian cairan kecerahan atau volume milik tema; null bila memakai bawaan. */
    static Liquid liquid(Context c, boolean volume) {
        int i = index(c);
        if (i < FIRST) return null;
        int at = volume ? 4 : 2;
        int top = THEMES[i - FIRST][at], bottom = THEMES[i - FIRST][at + 1];
        return new Liquid(top, StatusRow.mix(top, bottom, 0.55f),
                StatusRow.mix(bottom, 0xFF000000, 0.2f));
    }

    /** Warna ikon di atas warna aktif. */
    static int onAccent(Context c) {
        int i = index(c);
        return i == 4 || i == 5 ? 0xFF1A1D29 : i == GOLD ? 0xFF241A00 : 0xFFFFFFFF;
    }

    /** Warna ikon slider ketika tertutup isian putih. */
    static int onWhite(Context c) {
        int i = index(c);
        return i == 4 ? 0xFF4A5568 : i == 5 || i == GOLD ? 0xFFB57F00 : COLORS[i];
    }

    /** Semburat warna tipis di latar panel; null untuk warna polos. */
    static Drawable wash(Context c) {
        int i = index(c);
        if (i < FIRST) return null;
        int[] t = THEMES[i - FIRST];
        return new Wash(new int[]{t[6], t[7], t[8]});
    }

    private static final class Wash extends Drawable {
        private final Paint[] paints = new Paint[3];
        private final int[] colors;
        private int alpha = 255;

        Wash(int[] colors) { this.colors = colors; }

        @Override protected void onBoundsChange(Rect b) {
            float[][] spots = {{0.12f, 0.14f}, {0.92f, 0.34f}, {0.30f, 0.94f}};
            float radius = Math.max(1, Math.max(b.width(), b.height()) * 0.55f);
            for (int i = 0; i < 3; i++) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
                p.setShader(new RadialGradient(b.left + b.width() * spots[i][0],
                        b.top + b.height() * spots[i][1], radius,
                        Theme.alpha(colors[i], 0x5C), Theme.alpha(colors[i], 0),
                        Shader.TileMode.CLAMP));
                paints[i] = p;
            }
        }

        @Override public void draw(Canvas c) {
            for (Paint p : paints) {
                if (p == null) continue;
                p.setAlpha(alpha);
                c.drawRect(getBounds(), p);
            }
        }

        @Override public void setAlpha(int value) { alpha = value; invalidateSelf(); }

        @Override public void setColorFilter(ColorFilter filter) { }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    static int alpha(int color, int alpha) { return (color & 0x00FFFFFF) | (alpha << 24); }
}

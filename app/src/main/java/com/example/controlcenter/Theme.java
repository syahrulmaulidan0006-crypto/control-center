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
            "Emas", "Pelangi", "Neon Kota", "Hutan Pagi", "Lava", "Es Kutub", "Lavender",
            "Karamel", "Permen", "Tengah Malam", "Matcha", "Koral", "Siber", "Anggur",
            "Senja Ungu", "Laguna", "Rimba", "Mentari", "Kelopak", "Nebula"};
    /** Warna polos yang mewakili tiap pilihan. */
    static final int[] COLORS = {0xFF2F8CFF, 0xFFE5394A, 0xFF101014, 0xFF7C8290, 0xE6FFFFFF,
            0xFFFFC93C, 0xFF8B5CF6, 0xFF1470D0, 0xFF3C67BC, 0xFFDF3F3E, 0xFFCD3C7F,
            0xFF0E847B, 0xFF5A35DB, 0xFFF0C044, 0xFF1E78E5,
            0xFFE0239F, 0xFF3FA34D, 0xFFE8540F, 0xFF4FA8E8, 0xFFA58BF2, 0xFFB5702F,
            0xFFE86FB5, 0xFF2B3A9E, 0xFF7CB342, 0xFFF0675A, 0xFF00B386, 0xFF9C2F7A,
            0xFFC2308F, 0xFF1769E8, 0xFF0C9A58, 0xFFEE4A1E, 0xFFD1357F, 0xFF4A35D6};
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
                    0xFF7C3AED, 0xFF0EA5E9, 0xFFE11D74},
            // Neon Kota
            {0xFFFF2BD6, 0xFFB5179E, 0xFF19E3FF, 0xFF0891B2, 0xFFFF2BD6, 0xFF7B1FA2,
                    0xFFFF2BD6, 0xFF19E3FF, 0xFF7C3AED},
            // Hutan Pagi
            {0xFF3FA34D, 0xFF1F6B3E, 0xFFA3E635, 0xFF4D7C0F, 0xFF34D399, 0xFF0F766E,
                    0xFF7DDF64, 0xFF1F7A4D, 0xFF65A30D},
            // Lava
            {0xFFE8540F, 0xFFB91C1C, 0xFFFFC400, 0xFFEA580C, 0xFFFF5A1F, 0xFF9A1B0B,
                    0xFFFF5A1F, 0xFFFFC400, 0xFFB91C1C},
            // Es Kutub
            {0xFF4FA8E8, 0xFF1E6FB8, 0xFFBDE9FF, 0xFF4FB3FF, 0xFF7DD3FC, 0xFF0369A1,
                    0xFF7DD3FC, 0xFFC9F1FF, 0xFF3B82F6},
            // Lavender
            {0xFFA58BF2, 0xFF7C5CD6, 0xFFE9B8FF, 0xFFA78BFA, 0xFFFF9ED8, 0xFFC026D3,
                    0xFFC4A7FF, 0xFFFF9ED8, 0xFF8B5CF6},
            // Karamel
            {0xFFC47A33, 0xFF7A4420, 0xFFF1C27D, 0xFFB45309, 0xFFE2A05A, 0xFF7C2D12,
                    0xFFE2A05A, 0xFFB45309, 0xFF78350F},
            // Permen
            {0xFFE86FB5, 0xFFB83280, 0xFF8AFFD6, 0xFF14B8A6, 0xFFFF8AC7, 0xFFC026D3,
                    0xFFFF8AC7, 0xFF8AFFD6, 0xFFA855F7},
            // Tengah Malam
            {0xFF3B4CCA, 0xFF1E2A8A, 0xFF818CF8, 0xFF312E81, 0xFF6366F1, 0xFF1E1B4B,
                    0xFF3B4CCA, 0xFF1E1B4B, 0xFF4338CA},
            // Matcha
            {0xFF7CB342, 0xFF4E7A3A, 0xFFD9F99D, 0xFF65A30D, 0xFFA8D672, 0xFF3F6212,
                    0xFFA8D672, 0xFF4E7A3A, 0xFF84CC16},
            // Koral
            {0xFFF0675A, 0xFFC2410C, 0xFFFFD0A6, 0xFFFB923C, 0xFFFF7B6B, 0xFFBE123C,
                    0xFFFF7B6B, 0xFFFFD0A6, 0xFFE11D48},
            // Siber
            {0xFF00B386, 0xFF0369A1, 0xFF00FFA3, 0xFF0D9488, 0xFF22D3EE, 0xFF0077FF,
                    0xFF00FFA3, 0xFF0077FF, 0xFF0891B2},
            // Anggur
            {0xFF9C2F7A, 0xFF5B1A4A, 0xFFE04FA0, 0xFF9D174D, 0xFFC026D3, 0xFF581C87,
                    0xFFE04FA0, 0xFF8C2F6D, 0xFF7E22CE},
            // Senja Ungu
            {0xFFFF7AB5, 0xFFC2308F, 0xFFFFC46B, 0xFFFF6A5C, 0xFFFFD0EA, 0xFFFF4F9E,
                    0xFF33D6FF, 0xFFA23CD0, 0xFFFF5C9A},
            // Laguna
            {0xFF4FD0FF, 0xFF1769E8, 0xFFFFE27A, 0xFFFFA23A, 0xFFD4F4FF, 0xFF33AAFF,
                    0xFF18D6C8, 0xFF0A86D8, 0xFFFF6BD6},
            // Rimba
            {0xFF7DFF9C, 0xFF0C9A58, 0xFFFFF08A, 0xFFB6E02A, 0xFFE1FFD8, 0xFF37D478,
                    0xFF0FA06A, 0xFF9BE34A, 0xFF33E0D0},
            // Mentari
            {0xFFFFC44A, 0xFFEE4A1E, 0xFFFFF0C0, 0xFFFF8F2A, 0xFFFFD0A6, 0xFFFF4B36,
                    0xFFFF4B36, 0xFFFF9C2A, 0xFFB8164E},
            // Kelopak
            {0xFFFF9AC8, 0xFFD1357F, 0xFFFFF0F8, 0xFFFFA0CC, 0xFFFFD6EA, 0xFFFF73B8,
                    0xFFFF5FA8, 0xFFA23AD8, 0xFFFFA0C0},
            // Nebula
            {0xFF8D7BFF, 0xFF4A35D6, 0xFFD6D0FF, 0xFF7A68FF, 0xFFFF9AD0, 0xFFB04AFF,
                    0xFF3A6BFF, 0xFF7A2A9A, 0xFFFF4FA0}};

    static int index(Context c) {
        int i = Prefs.of(c).getInt("color", 0);
        return i >= 0 && i < COLORS.length ? i : 0;
    }

    static int accent(Context c) { return COLORS[index(c)]; }

    /** Warna penggeser pilihan sendiri; 0 bila mengikuti tema. */
    static int sliderColor(Context c, boolean volume) {
        return Prefs.of(c).getInt(volume ? "sliderV" : "sliderB", 0);
    }

    static boolean isLight(int color) {
        return (0.299f * ((color >> 16) & 255) + 0.587f * ((color >> 8) & 255)
                + 0.114f * (color & 255)) > 190f;
    }

    /** Isian cairan dari satu warna: terang di atas, pekat di bawah. */
    static Liquid fromColor(int c) {
        c |= 0xFF000000;
        return new Liquid(mix(c, 0xFFFFFFFF, 0.28f), c, mix(c, 0xFF000000, 0.4f));
    }

    static int mix(int from, int to, float amount) { return StatusRow.mix(from, to, amount); }

    /** Warna sinar di permukaan kaca: putih, atau putih berwarna tema untuk tema bergradasi. */
    static int glaze = 0xFFFFFFFF;

    /** Warna lapisan peredam di dalam kaca: hitam untuk tema polos, biru tua berwarna tema untuk lainnya. */
    static int scrim = 0xFF000000;

    /** Kejenuhan gambar di dalam kaca: tema berwarna lebih hidup, warna polos sedikit saja. */
    static float vivid = 1.25f;

    static void load(Context c) {
        int i = index(c);
        vivid = i < FIRST ? 1.25f : 1.7f;
        glaze = i < FIRST ? 0xFFFFFFFF
                : mix(THEMES[i - FIRST][i == GOLD ? 4 : 6], 0xFFFFFFFF, 0.3f);
        scrim = i < FIRST ? 0xFF000000 : mix(0xFF0A0624, THEMES[i - FIRST][i == GOLD ? 4 : 6], 0.42f);
    }

    /** Tiga warna latar halaman aplikasi: tiap pilihan punya suasananya sendiri. */
    static int[] page(Context c) {
        int i = index(c);
        int night = 0xFF070B16;
        if (i == 0) return new int[]{0xFF1F3F7E, 0xFF141B3D, 0xFF10171F};
        if (i == 2) return new int[]{0xFF1A1A1F, 0xFF0F0F13, 0xFF050507};
        if (i == 3) return new int[]{0xFF4B5262, 0xFF2B303C, 0xFF14171E};
        if (i == 4) return new int[]{0xFF8798B8, 0xFF4A5875, 0xFF1C2336};
        if (i < FIRST) {
            int a = COLORS[i];
            return new int[]{mix(a, night, 0.50f), mix(a, night, 0.78f), mix(a, night, 0.92f)};
        }
        int[] t = THEMES[i - FIRST];
        int a = t[i == GOLD ? 4 : 0], b = t[6], d = t[8];
        return new int[]{mix(a, night, 0.42f), mix(b, night, 0.72f), mix(d, night, 0.9f)};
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
        private final Paint[] paints = new Paint[4];
        private final int[] colors;
        private int alpha = 255;

        Wash(int[] colors) { this.colors = colors; }

        @Override protected void onBoundsChange(Rect b) {
            float[][][] sets = {{{0.12f, 0.14f}, {0.92f, 0.34f}, {0.30f, 0.94f}},
                    {{0.88f, 0.10f}, {0.10f, 0.50f}, {0.80f, 0.92f}},
                    {{0.50f, 0.05f}, {0.05f, 0.80f}, {0.95f, 0.65f}}};
            float[][] spots = sets[Math.abs(Integer.hashCode(colors[0])) % 3];
            float radius = Math.max(1, Math.max(b.width(), b.height()) * 0.55f);
            for (int i = 0; i < 3; i++) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
                p.setShader(new RadialGradient(b.left + b.width() * spots[i][0],
                        b.top + b.height() * spots[i][1], radius,
                        Theme.alpha(colors[i], 0xB4), Theme.alpha(colors[i], 0),
                        Shader.TileMode.CLAMP));
                paints[i] = p;
            }
            // Bayangan lembut di bawah: dasar panel terasa dalam, tombol di atasnya menonjol.
            Paint v = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            v.setShader(new RadialGradient(b.left + b.width() * 0.5f, b.bottom + b.height() * 0.08f,
                    Math.max(1, b.height() * 0.62f), 0x57000000, 0x00000000,
                    Shader.TileMode.CLAMP));
            paints[3] = v;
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

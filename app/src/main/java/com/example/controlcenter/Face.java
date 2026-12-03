package com.example.controlcenter;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Isi kartu kapsul. Ukuran di dalamnya memakai satuan desain (lebar layar = 390). */
abstract class Face extends FrameLayout {
    /** Satu satuan desain dalam piksel. */
    final float u;
    /** Detik sejak kartu dibuka, dan sejak mulai ditutup (negatif bila belum). */
    float opened, closing = -1;

    Face(Context context, float unit) {
        super(context);
        u = unit;
    }

    /** Dipanggil tiap bingkai gambar. */
    void time(float t, float c) {
        opened = t;
        closing = c;
    }

    /** Ketukan pada bagian kosong kartu; true bila sudah ditangani. */
    boolean tapped() { return false; }

    /** Benar selagi isinya bergerak sendiri. */
    boolean live() { return false; }

    /** Seberapa terlihat bagian yang mulai muncul pada detik tertentu. */
    float seen(float start) {
        return Water.smooth(start, start + 0.45f, opened)
                * (closing < 0 ? 1 : 1 - Water.smooth(0, 0.25f, closing));
    }

    /** Geser naik-turun bagian yang baru muncul, dalam satuan desain. */
    float lift(float start) {
        return 28 * (1 - Water.spring(opened - start)) + 7 * Water.wobble(opened - start - 0.05f);
    }

    /** Gaya gerak masuk isi: 0 tetesan, 1 pegas, 2 geser, 3 zoom, 4 kabut, 5 aurora, 6 Signature. */
    int style;

    private static float cubic(float x) {
        x = Math.max(0, Math.min(1, x));
        return 1 - (1 - x) * (1 - x) * (1 - x);
    }

    /** Menampilkan satu bagian isi dengan gerak masuk sesuai gaya animasi. */
    void enter(View v, float start) {
        float a = seen(start);
        float p = opened - start;
        float tx = 0, ty = 0, s = 1;
        switch (style) {
            case 1: s = 0.78f + 0.22f * Water.spring(p, 4.2f, 10f); break;
            case 2: tx = -54 * (1 - cubic(p / 0.55f)); break;
            case 3: s = 0.5f + 0.5f * Water.spring(p, 4.6f, 9f); break;
            case 4: ty = 16 * (1 - cubic(p / 0.7f)); break;
            case 5: s = 1.09f - 0.09f * cubic(p / 0.7f); break;
            case 6: s = 1.1f - 0.1f * cubic(p / 0.8f); ty = lift(start) * 0.5f; break;
            default: ty = lift(start); break;
        }
        v.setPivotX(v.getWidth() / 2f);
        v.setPivotY(v.getHeight() / 2f);
        v.setAlpha(a);
        v.setTranslationX(tx * u);
        v.setTranslationY(ty * u);
        v.setScaleX(s);
        v.setScaleY(s);
        v.setVisibility(a <= 0 ? INVISIBLE : VISIBLE);
    }

    int px(float v) { return Math.round(v * u); }

    TextView text(String value, float size, int color, boolean bold) {
        TextView t = new TextView(getContext());
        t.setText(value);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * u);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        t.setShadowLayer(5 * u, 0, u, 0x80000000);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    void place(View v, float x, float y, float w, float h) {
        LayoutParams p = new LayoutParams(w < 0 ? -2 : px(w), h < 0 ? -2 : px(h));
        p.leftMargin = px(x);
        p.topMargin = px(y);
        addView(v, p);
    }

}

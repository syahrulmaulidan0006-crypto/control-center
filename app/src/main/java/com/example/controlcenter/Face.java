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

    /** Bentuk bulat tembus pandang dengan tepi terang di atas. */
    android.graphics.drawable.Drawable pill(int from, int to) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{from, to});
        d.setCornerRadius(100 * u);
        d.setStroke(Math.max(1, px(1)), 0x59FFFFFF);
        return d;
    }
}

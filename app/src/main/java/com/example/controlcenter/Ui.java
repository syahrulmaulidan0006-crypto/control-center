package com.example.controlcenter;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.IntConsumer;

/** Bagian-bagian halaman aplikasi: kartu kaca, baris, tombol, pilihan, dan tab. */
final class Ui {
    static final int WHITE = 0xFFFFFFFF, SOFT = 0xFFC4CBEA, GREEN = 0xFF5CF29B,
            AMBER = 0xFFFFC857, RED = 0xFFFF8C7D, LINK = 0xFF9CC3FF, DARK = 0xFF141B3D;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT,
            FULL = ViewGroup.LayoutParams.MATCH_PARENT;

    private final Context c;
    private final float d;
    private int[] colors;
    private Integer on;

    Ui(Context context) {
        c = context;
        d = context.getResources().getDisplayMetrics().density;
    }

    int dp(float v) { return Math.round(v * d); }

    /** Latar halaman: biru tua yang menggelap ke bawah. */
    static Drawable page(android.content.Context c) {
        int[] k = Theme.page(c);
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, k);
    }

    static Drawable page() {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF1F3F7E, 0xFF141B3D, 0xFF10171F});
        return g;
    }

    // Warna dan latar.

    static int mix(int a, int b, float t) {
        int out = 0;
        for (int s = 0; s <= 24; s += 8) {
            int x = a >>> s & 255, y = b >>> s & 255;
            out |= Math.round(x + (y - x) * t) << s;
        }
        return out;
    }

    /** Gradasi warna aktif, mengikuti "Warna tombol": terang di atas, pekat di bawah. */
    int[] accents() {
        // Dibaca sekali per halaman; pengaturan diambil lewat proses layanan.
        if (colors == null) colors = readAccents();
        return colors;
    }

    private int[] readAccents() {
        int a = Theme.accent(c) | 0xFF000000;
        int[] themed = Theme.gradient(Theme.index(c));
        if (themed != null) {
            return new int[]{themed[0], mix(themed[0], themed[1], 0.5f), themed[1]};
        }
        if (Theme.accent(c) == Theme.COLORS[0]) {
            return new int[]{0xFF4AA3FF, 0xFF1D74E6, 0xFF135CC8};
        }
        if (Theme.accent(c) == Theme.COLORS[4]) {
            return new int[]{0xFFFFFFFF, 0xFFEDF0F8, 0xFFD5DAEA};
        }
        return new int[]{mix(a, WHITE, 0.2f), a, mix(a, 0xFF000000, 0.2f)};
    }

    int onAccent() {
        if (on == null) on = Theme.onAccent(c);
        return on;
    }

    GradientDrawable shape(int fill, int stroke, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    /** Kaca berwarna untuk tombol utama dan pilihan yang dipakai. */
    GradientDrawable blue(float radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                accents());
        g.setCornerRadius(dp(radius));
        g.setStroke(dp(1), 0x8CFFFFFF);
        return g;
    }

    /** Kaca bening untuk tombol kedua. */
    GradientDrawable clear(float radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x2BFFFFFF, 0x17FFFFFF, 0x1FFFFFFF});
        g.setCornerRadius(dp(radius));
        g.setStroke(dp(1), 0x6BFFFFFF);
        return g;
    }

    // Tulisan dan ikon.

    TextView text(CharSequence value, float size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    ImageView icon(int res, int color) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setColorFilter(color);
        return v;
    }

    /** Ikon di dalam kotak membulat. */
    View tile(int res, int fill, int color, int size) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(shape(fill, 0, size / 3f));
        int in = dp(size * 0.56f);
        f.addView(icon(res, color), new FrameLayout.LayoutParams(in, in, Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return f;
    }

    View accentTile(int res, int size) {
        FrameLayout f = (FrameLayout) tile(res, 0, onAccent(), size);
        f.setBackground(blue(size / 3f));
        return f;
    }

    // Susunan.

    LinearLayout column() {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setClipChildren(false);
        return v;
    }

    LinearLayout line() {
        LinearLayout v = new LinearLayout(c);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setClipChildren(false);
        return v;
    }

    /** Menambahkan dengan jarak atas dalam dp. */
    <T extends View> T add(LinearLayout into, T v, float gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(FULL, WRAP);
        p.topMargin = dp(gap);
        into.addView(v, p);
        return v;
    }

    LinearLayout card(int fill, int stroke, float side, float top) {
        LinearLayout v = column();
        v.setBackground(shape(fill, stroke, 22));
        v.setPadding(dp(side), dp(top), dp(side), dp(top));
        return v;
    }

    LinearLayout card() { return card(0x17FFFFFF, 0x38FFFFFF, 14, 2); }

    /** Baris berikon. Bagian kanan boleh null. */
    LinearLayout row(int res, CharSequence title, CharSequence sub, View right, int tint) {
        LinearLayout r = line();
        r.setMinimumHeight(dp(60));
        r.setPadding(0, dp(7), 0, dp(7));
        r.addView(tile(res, tint == WHITE ? 0x24FFFFFF : Theme.alpha(tint, 0x29), tint, 36));
        LinearLayout words = column();
        words.addView(text(title, 14, WHITE, true));
        if (sub != null && sub.length() > 0) words.addView(text(sub, 12, SOFT, false));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
        p.leftMargin = dp(12);
        p.rightMargin = dp(right == null ? 0 : 10);
        r.addView(words, p);
        if (right != null) {
            ViewGroup.LayoutParams own = right.getLayoutParams();
            r.addView(right, own != null ? new LinearLayout.LayoutParams(own.width, own.height)
                    : new LinearLayout.LayoutParams(WRAP, WRAP));
        }
        r.setContentDescription(title + (sub == null || sub.length() == 0 ? "" : ", " + sub));
        return r;
    }

    LinearLayout row(int res, CharSequence title, CharSequence sub, View right) {
        return row(res, title, sub, right, WHITE);
    }

    /** Menambah baris ke kartu, dengan garis pemisah bila bukan yang pertama. */
    <T extends View> T put(LinearLayout card, T row) {
        if (card.getChildCount() > 0) {
            View line = new View(c);
            line.setBackgroundColor(0x21FFFFFF);
            card.addView(line, new LinearLayout.LayoutParams(FULL, Math.max(1, dp(1))));
        }
        card.addView(row, new LinearLayout.LayoutParams(FULL, WRAP));
        return row;
    }

    void click(View v, Runnable run) {
        v.setOnClickListener(x -> {
            Haptic.tick(c);
            run.run();
        });
        Motion.press(v);
    }

    View chevron() { return text("›", 22, LINK, true); }

    View check() {
        ImageView v = icon(R.drawable.ui_check, GREEN);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24)));
        return v;
    }

    SwitchView toggle(boolean on) {
        SwitchView s = new SwitchView(c, accents(), on);
        s.setLayoutParams(new LinearLayout.LayoutParams(dp(54), dp(31)));
        return s;
    }

    /** Baris bersaklar; seluruh baris dapat diketuk. */
    LinearLayout switchRow(int res, CharSequence title, CharSequence sub, boolean on,
            java.util.function.Consumer<Boolean> changed) {
        SwitchView s = toggle(on);
        LinearLayout r = row(res, title, sub, s);
        r.setContentDescription(title + (on ? ", nyala" : ", mati"));
        r.setOnClickListener(v -> {
            boolean next = !s.isOn();
            Haptic.click(c);
            s.setOn(next);
            r.setContentDescription(title + (next ? ", nyala" : ", mati"));
            changed.accept(next);
        });
        return r;
    }

    /** Tombol pil kecil atau besar. */
    TextView button(CharSequence value, boolean primary, int height, Runnable run) {
        TextView t = text(value, height >= 48 ? 15 : 13.5f, primary ? onAccent() : WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(height));
        t.setMinimumHeight(dp(height));
        t.setPadding(dp(18), dp(4), dp(18), dp(4));
        t.setBackground(primary ? blue(height / 2f) : clear(height / 2f));
        click(t, run);
        return t;
    }

    TextView small(CharSequence value, boolean primary, Runnable run) {
        TextView t = button(value, primary, 40, run);
        t.setLayoutParams(new LinearLayout.LayoutParams(WRAP, WRAP));
        return t;
    }

    /** Pilihan berjajar dalam satu pil kaca. */
    LinearLayout segment(String name, String[] options, int[] icons, int chosen, IntConsumer pick) {
        LinearLayout box = new LinearLayout(c);
        box.setBackground(clear(26));
        box.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < options.length; i++) {
            int index = i;
            boolean on = i == chosen;
            LinearLayout item = new LinearLayout(c);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(dp(44));
            item.setPadding(dp(4), dp(2), dp(4), dp(2));
            if (on) item.setBackground(blue(22));
            int color = on ? onAccent() : WHITE;
            if (icons != null) {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(17), dp(17));
                p.rightMargin = dp(5);
                item.addView(icon(icons[i], color), p);
            }
            TextView t = text(options[i], 12, color, true);
            t.setGravity(Gravity.CENTER);
            item.addView(t, new LinearLayout.LayoutParams(WRAP, WRAP));
            item.setContentDescription(name + ": " + options[i] + (on ? ", dipakai" : ""));
            click(item, () -> pick.accept(index));
            box.addView(item, new LinearLayout.LayoutParams(0, FULL, 1));
        }
        return box;
    }

    /** Tab bawah berikon. */
    LinearLayout nav(String[] names, int[] icons, int chosen, IntConsumer pick) {
        LinearLayout box = new LinearLayout(c);
        box.setBackground(shape(0x1FFFFFFF, 0x47FFFFFF, 32));
        box.setPadding(dp(5), dp(5), dp(5), dp(5));
        for (int i = 0; i < names.length; i++) {
            int index = i;
            boolean on = i == chosen;
            LinearLayout item = column();
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(dp(52));
            if (on) item.setBackground(blue(26));
            int color = on ? onAccent() : WHITE;
            item.addView(icon(icons[i], color), new LinearLayout.LayoutParams(dp(21), dp(21)));
            TextView t = text(names[i], 10, color, true);
            t.setSingleLine(true);
            t.setGravity(Gravity.CENTER);
            item.addView(t, new LinearLayout.LayoutParams(FULL, WRAP));
            item.setContentDescription("Tab " + names[i] + (on ? ", dibuka" : ""));
            click(item, () -> pick.accept(index));
            box.addView(item, new LinearLayout.LayoutParams(0, WRAP, 1));
        }
        return box;
    }

    /** Titik langkah penyiapan: hijau yang beres, berwarna yang sedang dikerjakan. */
    LinearLayout steps(int[] icons, boolean[] done, int current) {
        LinearLayout box = line();
        box.setContentDescription("Langkah " + (current + 1) + " dari " + icons.length);
        for (int i = 0; i < icons.length; i++) {
            boolean ok = done[i] && i != current;
            if (i > 0) {
                View bar = new View(c);
                bar.setBackground(shape(i <= current ? GREEN : 0x33FFFFFF, 0, 2));
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(3), 1);
                p.leftMargin = p.rightMargin = dp(4);
                box.addView(bar, p);
            }
            FrameLayout dot = (FrameLayout) tile(ok ? R.drawable.ui_check : icons[i], 0,
                    ok ? 0xFF0E2A1B : i == current ? onAccent() : 0xFFB4BCDF, 40);
            dot.setBackground(ok ? shape(GREEN, 0, 20) : i == current ? blue(20)
                    : shape(0x1FFFFFFF, 0, 20));
            box.addView(dot);
        }
        return box;
    }
}

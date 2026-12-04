package com.example.controlcenter;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/** Tombol bulat kaca dengan animasi warna menyebar saat menyala. */
class TileView extends View {
    final Item item;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Drawable icon;
    private final int accent, onAccent;
    /** Gradasi tema; null bila warnanya polos. */
    private int[] shades;
    private boolean ios;
    private android.graphics.Shader shade;
    private float shadeX, shadeY, shadeR;
    private boolean on;
    /** Tombol 2x2: ikon di atas, nama di bawah. */
    boolean large;
    private float fill;
    private ValueAnimator animator, motion;
    private float t = 1;
    private final Runnable wave1, wave2, wave3;

    TileView(Context context, Item item) {
        super(context);
        this.item = item;
        accent = Theme.accent(context);
        onAccent = Theme.onAccent(context);
        int[] themed = Theme.gradient(context, item);
        // Warna polos pun bergradasi: terang di atas, lebih dalam di bawah.
        shades = themed != null ? themed : new int[]{Theme.mix(accent, 0xFFFFFFFF, 0.22f),
                Theme.mix(accent, 0xFF000000, 0.2f)};
        ios = Prefs.of(context).getInt(Item.STYLE, 0) == 1;
        if (ios) shades = item.iosShades();
        setIcon(item.glyph(context));
        setContentDescription(item.label);
        wave1 = () -> setIcon(R.drawable.ic_wifi1);
        wave2 = () -> setIcon(R.drawable.ic_wifi2);
        wave3 = () -> setIcon(item.glyph(context));
    }

    private void setIcon(int res) {
        icon = getContext().getDrawable(res).mutate();
        invalidate();
    }

    void setOn(boolean value, boolean animate) {
        if (value == on) return;
        on = value;
        if (animate) act();
        if (animator != null) animator.cancel();
        if (!animate) { fill = value ? 1 : 0; invalidate(); return; }
        animator = ValueAnimator.ofFloat(fill, value ? 1 : 0);
        animator.setDuration(380);
        animator.setInterpolator(new DecelerateInterpolator(1.6f));
        animator.addUpdateListener(a -> { fill = (float) a.getAnimatedValue(); invalidate(); });
        animator.start();
        animate().cancel();
        setScaleX(0.84f);
        setScaleY(0.84f);
        animate().scaleX(1).scaleY(1).setDuration(420)
                .setInterpolator(new OvershootInterpolator(3f)).start();
        // Garis sinyal Wi-Fi menyala satu per satu.
        if (value && item == Item.WIFI && !ios) {
            wave1.run();
            postDelayed(wave2, 160);
            postDelayed(wave3, 320);
        }
    }

    private int face;

    /** Mengganti gambar ikon, misalnya sesuai mode fokus yang aktif. */
    void face(int res) {
        int now = face == 0 ? item.glyph(getContext()) : face;
        if (res == now) return;
        face = res;
        setIcon(res);
        if (isAttachedToWindow()) act();
    }

    /** Gerakan khas tiap ikon. */
    void act() {
        if (motion != null && motion.isRunning()) return;
        motion = ValueAnimator.ofFloat(0, 1);
        motion.setDuration(560);
        motion.setInterpolator(new android.view.animation.LinearInterpolator());
        motion.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
        motion.start();
    }

    @Override public boolean performClick() {
        Haptic.click(getContext());
        act();
        return super.performClick();
    }

    /** Mengubah kanvas sesuai waktu t (0..1) dan mengembalikan kepekatan ikon. */
    private float pose(Canvas c, float cx, float cy, float r) {
        if (t >= 1) return 1;
        float wave = (float) Math.sin(Math.PI * t), left = 1 - t;
        float ease = 1 - left * left * left;
        if (ios) {
            switch (item) {
                case WIFI: case DATA:
                    // Garis sinyal tumbuh dari bawah, lalu penuh.
                    c.scale(1, 0.55f + 0.45f * ease, cx, cy + r * 0.45f);
                    return 0.45f + 0.55f * ease;
                case BLUETOOTH: case AIRPLANE:
                    c.scale(1 + 0.16f * wave, 1 + 0.16f * wave, cx, cy);
                    if (item == Item.AIRPLANE) c.rotate(-14 * wave, cx, cy);
                    return 1;
                case ROTATION:
                    c.rotate(-20 * wave, cx, cy);
                    return 1;
                default: {
                    float s = 1 + 0.2f * (float) Math.sin(t * Math.PI) * left;
                    c.scale(s, s, cx, cy);
                    return 1;
                }
            }
        }
        switch (item) {
            case AIRPLANE: {
                // Terbang keluar ke kanan atas, lalu masuk lagi dari kiri bawah.
                float p = t < 0.5f ? t * 2 : (1 - t) * 2;
                float way = (t < 0.5f ? 1 : -1) * p * p * r;
                c.translate(way, -way);
                return 1 - p;
            }
            case ROTATION: case SYNC: case AUTO_LIGHT: case SETTINGS: case DARK:
                c.rotate(360 * ease, cx, cy);
                break;
            case DND:
                c.rotate((float) Math.sin(t * Math.PI * 3) * 40 * left, cx, cy);
                break;
            case VIBRATE: case NOTIFICATIONS: case ALARM: case PHONE:
                c.rotate((float) Math.sin(t * Math.PI * 6) * 28 * left, cx, cy - r * 0.4f);
                break;
            case TIMER:
                c.rotate(180 * ease, cx, cy);
                break;
            case BLUETOOTH:
                // Berputar seperti keping lalu diam kembali.
                c.scale((float) Math.cos(Math.PI * 2 * ease), 1 + 0.18f * wave, cx, cy);
                break;
            case HOTSPOT:
                c.scale(1 + 0.22f * wave, 1 + 0.22f * wave, cx, cy);
                break;
            case BATTERY:
                c.translate((float) Math.sin(t * Math.PI * 4) * r * 0.1f * left, 0);
                break;
            case TORCH:
                c.scale(1 + 0.25f * wave, 1 + 0.25f * wave, cx, cy);
                return t < 0.5f && (int) (t * 12) % 2 == 0 ? 0.3f : 1;
            case DATA: case USAGE: case VOLUME:
                c.scale(1, 0.2f + 0.8f * ease + 0.2f * wave, cx, cy + r * 0.45f);
                break;
            case LOCATION: case LOCK: case MAPS: case HOME:
                c.translate(0, -(float) Math.abs(Math.sin(t * Math.PI * 2)) * r * 0.35f * left);
                break;
            case CAMERA: case SCREENSHOT: case QR: case VIDEO: case RECORD:
                c.scale(1 - 0.4f * wave, 1 - 0.4f * wave, cx, cy);
                break;
            default: {
                float s = 1 + (float) Math.sin(t * Math.PI * 3) * 0.3f * left;
                c.scale(s, s, cx, cy);
            }
        }
        return 1;
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float d = getResources().getDisplayMetrics().density;
        float cx = w / 2, cy = h / 2, r = Math.min(cx, cy) - d;
        Frost.begin(this);
        // Bentuk dikenali dari ukurannya: persegi, lebar, atau besar.
        boolean wide = w > h * 1.5f;
        if (wide) {
            Glass.draw(c, paint, new RectF(d, d, w - d, h - d), h / 2 - d, d, 0x1FFFFFFF);
            r = h / 2 - Math.max(6 * d, h * 0.11f);
            cx = h / 2;
        } else if (large) {
            Glass.draw(c, paint, new RectF(d, d, w - d, h - d), 36 * d, d, 0x1FFFFFFF);
            r = Math.min(w, h) * 0.24f;
            cy = h * 0.37f;
        }
        RectF circle = new RectF(cx - r, cy - r, cx + r, cy + r);
        if (wide || large) Frost.inner(true);
        // iOS 26: tombol koneksi tetap bundar, tombol lain berbentuk persegi membulat.
        boolean squ = ios && !wide && !large && item != Item.WIFI && item != Item.DATA
                && item != Item.BLUETOOTH && item != Item.AIRPLANE;
        float rad = squ ? r * 0.84f : r;
        Glass.draw(c, paint, circle, rad, d, 0x1FFFFFFF);
        if (fill > 0) {
            paint.setColor(Theme.alpha(accent, 0xE0));
            if (shades != null) paint.setShader(shade(cx, cy, r));
            fillShape(c, cx, cy, r * fill, rad * fill);
            // Kilau di separuh atas dan cahaya dalam di bawah: tombol aktif terlihat menyala.
            paint.setShader(new android.graphics.LinearGradient(0, cy - r, 0, cy + r * 0.1f,
                    Theme.alpha(0xFFFFFFFF, Math.round(88 * fill)), 0x00FFFFFF,
                    android.graphics.Shader.TileMode.CLAMP));
            fillShape(c, cx, cy, r * fill, rad * fill);
            paint.setShader(new android.graphics.RadialGradient(cx, cy + r * 0.95f, r * 1.1f,
                    Theme.alpha(shades[0], Math.round(110 * fill)), 0x00FFFFFF,
                    android.graphics.Shader.TileMode.CLAMP));
            fillShape(c, cx, cy, r * fill, rad * fill);
            paint.setShader(null);
            Glass.shine(c, paint, circle, rad, d);
        }
        if (ios && !wide && !large) {
            // Kaca tebal iOS 26: lingkar cahaya di tepi dan pantulan lembut di atas.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d * 1.4f);
            paint.setShader(new android.graphics.LinearGradient(0, cy - r, 0, cy + r,
                    0xB0FFFFFF, 0x30FFFFFF, android.graphics.Shader.TileMode.CLAMP));
            fillShape(c, cx, cy, r - d * 0.7f, squ ? (r - d * 0.7f) * 0.84f : r - d * 0.7f);
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
        }
        Frost.end();
        if (wide) {
            float x = h + 2 * d;
            words(c, x, h / 2, w - x - 12 * d, Layout.Alignment.ALIGN_NORMAL);
        } else if (large) {
            words(c, 10 * d, h * 0.77f, w - 20 * d, Layout.Alignment.ALIGN_CENTER);
        }
        int half = Math.round(r * 0.48f);
        icon.setBounds(Math.round(cx) - half, Math.round(cy) - half,
                Math.round(cx) + half, Math.round(cy) + half);
        icon.setTint(ios ? (fill > 0.5f ? (item.iosShades()[0] == 0xFFFFFFFF ? 0xFF2A2A33 : 0xFFFFFFFF) : 0xFFFFFFFF)
                : fill > 0.5f ? onAccent : 0xFFFFFFFF);
        ripples(c, cx, cy, r, d);
        c.save();
        float alpha = pose(c, cx, cy, r);
        icon.setAlpha(Math.round(255 * alpha));
        icon.draw(c);
        if (item == Item.BATTERY && t < 1) {
            // Isi baterai pada ikon naik lalu turun lagi (satuan gambar 24x24).
            float unit = half / 12f, wave = (float) Math.sin(Math.PI * t);
            float x = cx - half, y = cy - half;
            paint.setColor(fill > 0.5f ? onAccent : 0xFFFFFFFF);
            c.drawRect(x + 9.2f * unit, y + 10.3f * unit, x + (9.7f + 6.3f * wave) * unit,
                    y + 13.7f * unit, paint);
        }
        c.restore();
    }

    private final RectF box = new RectF();

    private void fillShape(Canvas c, float cx, float cy, float r, float rad) {
        if (rad >= r - 0.01f) {
            c.drawCircle(cx, cy, r, paint);
        } else {
            box.set(cx - r, cy - r, cx + r, cy + r);
            c.drawRoundRect(box, rad, rad, paint);
        }
    }

    @Override public void setPressed(boolean pressed) {
        boolean was = isPressed();
        super.setPressed(pressed);
        if (!ios || was == pressed) return;
        // Seperti iOS: tombol mengecil saat disentuh lalu melenting kembali.
        animate().cancel();
        if (pressed) {
            animate().scaleX(0.92f).scaleY(0.92f).setDuration(110).setInterpolator(new DecelerateInterpolator()).start();
        } else {
            animate().scaleX(1).scaleY(1).setDuration(380).setInterpolator(new OvershootInterpolator(3.2f)).start();
        }
    }

    private android.graphics.Shader shade(float cx, float cy, float r) {
        if (shade == null || cx != shadeX || cy != shadeY || r != shadeR) {
            shadeX = cx;
            shadeY = cy;
            shadeR = r;
            shade = new android.graphics.LinearGradient(cx - r * 0.5f, cy - r,
                    cx + r * 0.5f, cy + r, Theme.alpha(shades[0], 0xF0),
                    Theme.alpha(shades[1], 0xF0), android.graphics.Shader.TileMode.CLAMP);
        }
        return shade;
    }

    /** Cincin pancaran untuk tombol nirkabel dan daya saat disentuh atau berubah. */
    private void ripples(Canvas c, float cx, float cy, float r, float d) {
        if (t >= 1 || (item != Item.AIRPLANE && item != Item.BLUETOOTH
                && item != Item.HOTSPOT && item != Item.BATTERY)) {
            return;
        }
        int ink = item == Item.AIRPLANE ? 0xFFFF9F0A : item == Item.BLUETOOTH ? 0xFF7DB7FF
                : item == Item.HOTSPOT ? 0xFF5CF29A : 0xFFFFD60A;
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 2; i++) {
            float p = t * 1.35f - i * 0.35f;
            if (p <= 0 || p >= 1) continue;
            paint.setStrokeWidth(d * (0.6f + 2.2f * (1 - p)));
            paint.setColor(Theme.alpha(ink, Math.round(230 * (1 - p))));
            c.drawCircle(cx, cy, r * (0.35f + 0.63f * p), paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    /** Nama (paling banyak dua baris) dan keadaan, dipusatkan pada tinggi middle. */
    private void words(Canvas c, float x, float middle, float width,
            Layout.Alignment align) {
        if (width <= 0) return;
        float sp = getResources().getDisplayMetrics().scaledDensity;
        // Huruf sistem yang sangat besar dibatasi agar tetap muat di dalam tombol.
        sp = Math.min(sp, getResources().getDisplayMetrics().density * 1.15f);
        StaticLayout name = block(item.label, 13 * sp, 0xFFFFFFFF, true, 2, width, align);
        StaticLayout state = !item.stateful() ? null
                : block(on ? "Aktif" : "Mati", 11 * sp, 0xB3FFFFFF, false, 1, width, align);
        float total = name.getHeight() + (state == null ? 0 : state.getHeight());
        c.save();
        c.translate(x, middle - total / 2);
        name.draw(c);
        if (state != null) {
            c.translate(0, name.getHeight());
            state.draw(c);
        }
        c.restore();
    }

    private static StaticLayout block(String value, float size, int color, boolean bold,
            int lines, float width, Layout.Alignment align) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(size);
        p.setColor(color);
        p.setShadowLayer(size * 0.25f, 0, size * 0.08f, 0xA6000000);
        if (bold) p.setTypeface(Typeface.DEFAULT_BOLD);
        return StaticLayout.Builder.obtain(value, 0, value.length(), p, (int) width)
                .setAlignment(align).setMaxLines(lines)
                .setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            animate().scaleX(0.88f).scaleY(0.88f).setDuration(110).start();
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            animate().scaleX(1).scaleY(1).setDuration(180).start();
        }
        return super.onTouchEvent(e);
    }
}

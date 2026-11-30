package com.example.controlcenter;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Contoh kartu notifikasi di atas latar berwarna; berubah selagi tema dan buram diatur. */
class GlassSample extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF box = new RectF(), card = new RectF();
    private final Path clip = new Path();
    private final Drawable bell;
    private Bitmap scene, soft;
    private int style, clear, strength;
    private boolean frost;

    GlassSample(Context context) {
        super(context);
        bell = context.getDrawable(R.drawable.ui_bell).mutate();
        load();
    }

    /** Membaca ulang pengaturan. */
    void load() {
        style = PopupGlass.chosen(getContext());
        clear = PopupGlass.clearness(getContext());
        strength = Prefs.of(getContext()).getInt(Frost.STRENGTH, 50);
        frost = Prefs.is(getContext(), "frost", true);
        soft = null;
        setContentDescription("Contoh " + PopupGlass.NAMES[style]);
        invalidate();
    }

    void preview(int nextClear, int nextStrength) {
        clear = nextClear;
        strength = nextStrength;
        soft = null;
        invalidate();
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w),
                Math.round(150 * getResources().getDisplayMetrics().density));
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        scene = null;
        soft = null;
    }

    private void paintScene(Canvas c, float w, float h, float d) {
        paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFF2F8CFF, 0xFF8B5CF6, 0xFFFF8A5B}, new float[]{0, 0.55f, 1},
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        paint.setColor(0xFFFFE08A);
        c.drawCircle(61 * d, 51 * d, 37 * d, paint);
        paint.setColor(0xFF43E0C0);
        c.save();
        c.rotate(18, w - 88 * d, h - 56 * d);
        c.drawRoundRect(w - 136 * d, h - 104 * d, w - 40 * d, h - 8 * d, 30 * d, 30 * d, paint);
        c.restore();
    }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (scene == null) {
            scene = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            paintScene(new Canvas(scene), w, h, d);
        }
        boolean frosted = style == PopupGlass.FROSTED;
        float haze = 1 - clear / 100f, amount = strength / 50f;
        if (soft == null) {
            float base = frosted ? 11 : 3.5f;
            float sigma = frost ? base * (0.6f + haze) * amount * d : 0;
            soft = sigma < 0.5f ? scene : Frost.soften(scene,
                    Math.max(1, Math.round(sigma / 3)),
                    Math.max(1, Math.round(sigma / Math.max(1, Math.round(sigma / 3)))), 1.25f);
        }
        box.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(box, 24 * d, 24 * d, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        c.drawBitmap(scene, 0, 0, paint);
        card.set(16 * d, 38 * d, w - 16 * d, 112 * d);
        clip.reset();
        clip.addRoundRect(card, 24 * d, 24 * d, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        c.drawBitmap(soft, null, box, paint);
        paint.setColor(Theme.alpha(frosted ? 0xFFFFFFFF : 0xFF0A1020,
                Math.round((frosted ? 34 : 14) + haze * (frosted ? 60 : 110))));
        c.drawRect(card, paint);
        c.restore();
        c.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(frosted ? d : 1.4f * d);
        paint.setColor(0xFFFFFFFF);
        if (frosted) {
            paint.setAlpha(0x66);
        } else {
            paint.setShader(new LinearGradient(card.left, card.top, card.right, card.bottom,
                    new int[]{0xF2FFFFFF, 0x30FFFFFF, 0x26FFFFFF, 0xBFFFFFFF},
                    new float[]{0, 0.3f, 0.7f, 1}, Shader.TileMode.CLAMP));
        }
        c.drawRoundRect(card, 24 * d, 24 * d, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x40FFFFFF);
        c.drawRoundRect(card.left + 14 * d, card.top + 17 * d, card.left + 54 * d,
                card.top + 57 * d, 13 * d, 13 * d, paint);
        bell.setTint(0xFFFFFFFF);
        bell.setBounds(Math.round(card.left + 23 * d), Math.round(card.top + 26 * d),
                Math.round(card.left + 45 * d), Math.round(card.top + 48 * d));
        bell.draw(c);
        paint.setColor(0xFFFFFFFF);
        paint.setShadowLayer(3 * d, 0, d, 0x80000000);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(14 * d);
        c.drawText("Rina", card.left + 66 * d, card.top + 33 * d, paint);
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(13 * d);
        c.drawText("Sampai ketemu nanti sore", card.left + 66 * d, card.top + 53 * d, paint);
        paint.clearShadowLayer();
    }
}

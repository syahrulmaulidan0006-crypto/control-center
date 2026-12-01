package com.example.controlcenter;

import android.app.Notification;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sisi kiri status bar: jam dan ikon notifikasi, dengan ukuran dan warna yang sama dengan
 * ikon di sisi kanan.
 */
class LeftBar extends View {
    private static final int DARK = 0xFF111318, MOST = 3;
    private final int barHeight, barWidth, colorMode;
    private final float density, padding, lift;
    private final boolean manual;
    private final boolean forced;
    private int hidden;
    private final BarView right;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Ikon yang sudah dimuat, dan kapan pertama kali tampil. */
    private final Map<String, Drawable> icons = new HashMap<>();
    private final Map<String, Long> born = new HashMap<>();
    private List<String> shown = new ArrayList<>();
    private String time = "", logged = "";
    /** Ikon atau jam bawaan belum bisa disembunyikan, jadi ditutup tambalan. */
    private boolean exposed;
    private int under;
    private float tint = -1, alpha = 1;
    private long drawn;

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            read();
            postDelayed(this, 1000);
        }
    };

    LeftBar(Context context, int height, int width, BarView right) {
        super(context);
        barHeight = height;
        barWidth = width;
        this.right = right;
        density = context.getResources().getDisplayMetrics().density;
        colorMode = Prefs.of(context).getInt(IconBar.COLOR, IconBar.AUTO);
        manual = Prefs.is(context, IconBar.COVER_LEFT, false);
        forced = Prefs.is(context, IconBar.FORCE, false);
        hidden = IconBar.level(context);
        float start = Math.max(Math.max(dimen("status_bar_padding_start"),
                dimen("rounded_corner_content_padding")), IconBar.EDGE * density);
        // Geseran: 30 di tengah; makin besar makin ke kanan.
        padding = Math.max(0, start
                + (Prefs.of(context).getInt(IconBar.LEFT_X, 30) - 30) * density);
        lift = (Prefs.of(context).getInt(IconBar.Y, 8) - 8) * density;
        under = (context.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES ? Color.BLACK
                : 0xFF202020;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private int dimen(String name) {
        int id = getResources().getIdentifier(name, "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    /** level: yang disembunyikan lewat Shizuku. open: jam bawaan mungkin masih terlihat. */
    void exposed(int level, boolean open) {
        if (hidden == level && exposed == open) return;
        hidden = level;
        exposed = open;
        Log.i("ControlCenter", "sisi kiri ditutup tambalan: " + cover());
        invalidate();
    }

    private boolean cover() {
        return forced || hidden < IconBar.BOTH && (manual || exposed);
    }

    boolean needsBackdrop() {
        return !right.away() && (cover() || colorMode == IconBar.AUTO);
    }

    void backdrop(int color) {
        if (color == under) return;
        under = color;
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        MusicListener.badges(this::read);
        post(poll);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(poll);
        MusicListener.badges(null);
        super.onDetachedFromWindow();
    }

    private void read() {
        Context c = getContext();
        long now = System.currentTimeMillis();
        String clock = DateFormat.format(DateFormat.is24HourFormat(c) ? "HH:mm" : "h:mm", now)
                .toString();
        List<String> keys = new ArrayList<>();
        Map<String, Drawable> found = new HashMap<>();
        for (StatusBarNotification n : MusicListener.statusIcons()) {
            Notification v = n.getNotification();
            if (v.getSmallIcon() == null) continue;
            // Satu ikon per aplikasi untuk setiap bentuk ikon.
            String key = n.getPackageName() + "/" + (v.getSmallIcon().getType()
                    == android.graphics.drawable.Icon.TYPE_RESOURCE
                    ? v.getSmallIcon().getResId() : 0);
            if (found.containsKey(key)) continue;
            Drawable icon = icons.get(key);
            if (icon == null) {
                try { icon = v.getSmallIcon().loadDrawable(c); }
                catch (RuntimeException e) { icon = null; }
                // Ikon yang tidak bisa dibaca diganti lonceng.
                if (icon == null) icon = c.getDrawable(R.drawable.ic_bell);
                icon = icon.mutate();
            }
            keys.add(key);
            found.put(key, icon);
        }
        boolean changed = !clock.equals(time) || !keys.equals(shown);
        long at = SystemClock.uptimeMillis();
        for (String key : keys) if (!born.containsKey(key)) born.put(key, at);
        born.keySet().retainAll(keys);
        icons.clear();
        icons.putAll(found);
        shown = keys;
        time = clock;
        String summary = keys.size() + " " + keys;
        if (!summary.equals(logged)) {
            logged = summary;
            Log.i("ControlCenter", "ikon notifikasi: " + summary);
        }
        if (changed) invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float seconds = Math.min(0.05f, Math.max(0, (now - drawn) / 1000f));
        drawn = now;
        if (right.away()) {
            alpha = 0;
            return;
        }
        boolean moving = false;
        boolean darkInk = colorMode == IconBar.BLACK
                || colorMode == IconBar.AUTO && Color.luminance(under) > 0.5f;
        float goal = darkInk ? 1 : 0;
        if (tint < 0) tint = goal;
        if (tint != goal) {
            tint += Math.signum(goal - tint) * Math.min(Math.abs(goal - tint), seconds * 6);
            moving = true;
        }
        int ink = StatusRow.mix(0xFFFFFFFF, DARK, tint);
        if (alpha < 1) {
            alpha = Math.min(1, alpha + seconds * 8);
            moving = true;
        }
        if (cover()) {
            paint.reset();
            paint.setColor(under | 0xFF000000);
            // Dua baris teratas dibiarkan agar warna latarnya tetap bisa dibaca.
            c.drawRect(0, 2, getWidth(), barHeight, paint);
        }

        paint.reset();
        paint.setAntiAlias(true);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setFakeBoldText(true);
        float d = right.scale();
        if (d <= 0) d = density;
        // Jam dan satu ikon harus selalu muat di samping kamera.
        paint.setTextSize(14.5f);
        float least = paint.measureText(time) + 6 + 19 + 16;
        d = Math.min(d, (barWidth - padding) / least);
        paint.setTextSize(14.5f * d);
        float mid = barHeight / 2f + lift;
        float baseline = mid - (paint.ascent() + paint.descent()) / 2;
        paint.setColor(ink);
        paint.setAlpha(Math.round(255 * alpha));
        if (ink == 0xFFFFFFFF) {
            paint.setShadowLayer(3 * d, 0, d, Math.round(0x99 * alpha) << 24);
        }
        c.drawText(time, padding, baseline, paint);
        float x = padding + paint.measureText(time) + 6 * d;

        int total = shown.size();
        float room = barWidth - x;
        int fit = Math.min(MOST, total);
        while (fit > 0 && fit * 19 * d + (total > fit ? 16 * d : 0) > room) fit--;
        for (int i = 0; i < fit; i++) {
            String key = shown.get(i);
            Drawable icon = icons.get(key);
            Long since = born.get(key);
            float t = since == null ? 1 : Math.min(1, (now - since) / 320f);
            // Ikon baru membesar dengan sedikit pantulan.
            float u = t - 1;
            float grow = 1 + u * u * (2.7f * u + 1.7f);
            if (t < 1) moving = true;
            float half = 8 * d * Math.max(0, grow);
            float cx = x + 8.5f * d;
            icon.setTint(ink);
            icon.setAlpha(Math.round(255 * alpha * Math.min(1, t * 2)));
            icon.setBounds(Math.round(cx - half), Math.round(mid - half),
                    Math.round(cx + half), Math.round(mid + half));
            icon.draw(c);
            x += 19 * d;
        }
        if (total > fit && 16 * d <= barWidth - x) {
            paint.setTextSize(11 * d);
            c.drawText("+" + (total - fit), x, mid - (paint.ascent() + paint.descent()) / 2,
                    paint);
        }
        paint.clearShadowLayer();
        if (moving) postInvalidateOnAnimation();
    }
}

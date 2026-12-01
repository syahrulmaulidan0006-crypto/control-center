package com.example.controlcenter;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.WindowInsets;

/** Gambar ikon kanan di status bar, dari baterai ke kiri. */
class BarView extends StatusRow {
    private static final int DARK = 0xFF111318;
    private final int barHeight, barWidth, colorMode;
    private final boolean badges, manual, forced;
    /** Ikon bawaan sisi ini sudah disembunyikan lewat Shizuku. */
    private boolean hushed;
    private final float density, padding, lift, size;
    private final Mark alarm, silent, quiet, moon, vpn;
    private final Mark[] extras, smalls;
    /** Pengintai layar penuh; null bila izinnya belum ada. */
    View probe;
    private boolean full, hidden, vibrating;
    private int under;
    private float tint = -1, shownAlpha = 1, scale;
    /** Dipanggil saat ikon kembali tampil. */
    Runnable shown;
    /** Sisi kiri, yang mengikuti ukuran dan keadaan sisi ini. */
    View peer;

    BarView(Context context, int height, int width) {
        super(context);
        barHeight = height;
        barWidth = width;
        density = context.getResources().getDisplayMetrics().density;
        colorMode = Prefs.of(context).getInt(IconBar.COLOR, IconBar.AUTO);
        badges = Prefs.is(context, IconBar.BADGES, true);
        manual = Prefs.is(context, IconBar.COVER, false);
        forced = Prefs.is(context, IconBar.FORCE, false);
        hushed = IconBar.level(context) >= IconBar.RIGHT;
        int end = Math.max(dimen("status_bar_padding_end"),
                dimen("rounded_corner_content_padding"));
        end = Math.max(end, Math.round(IconBar.EDGE * density));
        // Geseran: 30 di tengah; makin besar makin ke kanan.
        padding = Math.max(0, end - (Prefs.of(context).getInt(IconBar.X, 30) - 30) * density);
        lift = (Prefs.of(context).getInt(IconBar.Y, 8) - 8) * density;
        size = (60 + Prefs.of(context).getInt(IconBar.SIZE, 40)) / 100f;
        alarm = new Mark();
        silent = new Mark();
        quiet = new Mark();
        moon = new Mark();
        vpn = new Mark();
        extras = new Mark[]{alarm, silent, quiet, moon, vpn};
        smalls = new Mark[]{rotation, alarm, silent, quiet, moon, vpn};
        under = (context.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES ? Color.BLACK
                : 0xFF202020;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        read();
    }

    private int dimen(String name) {
        int id = getResources().getIdentifier(name, "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    /** Apakah status bar sedang disembunyikan aplikasi di depan. */
    void look() {
        if (probe == null) {
            full(getResources().getConfiguration().orientation
                    == android.content.res.Configuration.ORIENTATION_LANDSCAPE);
            return;
        }
        if (!probe.isAttachedToWindow() || probe.getHeight() == 0) return;
        int[] at = new int[2];
        probe.getLocationOnScreen(at);
        boolean gone = at[1] <= 0;
        if (Build.VERSION.SDK_INT >= 30 && probe.getRootWindowInsets() != null) {
            gone |= !probe.getRootWindowInsets().isVisible(WindowInsets.Type.statusBars());
        }
        full(gone);
    }

    private void full(boolean value) {
        if (full == value) return;
        full = value;
        Log.i("ControlCenter", "ikon bar layar penuh: " + value);
        changed();
    }

    void covered(boolean value) {
        if (hidden == value) return;
        hidden = value;
        changed();
    }

    private void changed() {
        if (!full && !hidden) {
            shownAlpha = 0;
            if (shown != null) shown.run();
        }
        invalidate();
        if (peer != null) peer.invalidate();
    }

    /** Layar penuh atau tertutup panel. */
    boolean away() { return full || hidden; }

    float scale() { return scale; }

    /** Tambalan tidak diperlukan bila ikon bawaan sudah benar-benar disembunyikan. */
    private boolean cover() { return forced || manual && !hushed; }

    void hushed(boolean value) {
        if (hushed == value) return;
        hushed = value;
        Log.i("ControlCenter", "sisi kanan ditutup tambalan: " + cover());
        invalidate();
    }

    boolean needsBackdrop() {
        return !full && !hidden && (cover() || colorMode == IconBar.AUTO);
    }

    void backdrop(int color) {
        if (color == under) return;
        under = color;
        Log.i("ControlCenter", "ikon bar latar: " + Integer.toHexString(color));
        invalidate();
    }

    @Override void read() {
        super.read();
        // Dipanggil juga oleh pembuat kelas induk, sebelum bagian ini siap.
        if (extras == null) return;
        Context c = getContext();
        look();
        rotation.want = wantRotation;
        try {
            alarm.want = c.getSystemService(AlarmManager.class).getNextAlarmClock() != null;
            int ringer = c.getSystemService(AudioManager.class).getRingerMode();
            vibrating = ringer == AudioManager.RINGER_MODE_VIBRATE;
            silent.want = vibrating;
            quiet.want = ringer == AudioManager.RINGER_MODE_SILENT;
            moon.want = c.getSystemService(NotificationManager.class)
                    .getCurrentInterruptionFilter()
                    > NotificationManager.INTERRUPTION_FILTER_ALL;
            boolean tunnel = false;
            ConnectivityManager net = c.getSystemService(ConnectivityManager.class);
            Network active = net.getActiveNetwork();
            NetworkCapabilities caps = active == null ? null : net.getNetworkCapabilities(active);
            if (caps != null) tunnel = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
            vpn.want = tunnel;
        } catch (RuntimeException e) {
            Log.w("ControlCenter", "tanda status bar gagal dibaca", e);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        long now = SystemClock.uptimeMillis();
        for (Mark m : extras) { m.value = 0; m.speed = 0; m.since = 0; m.after = now; }
    }

    @Override boolean waving(Mark m, long now) {
        // Di status bar gelombangnya hanya beberapa detik, agar hemat daya.
        return m.since != 0 && now - m.since < 5000;
    }

    /** Lebar yang diperlukan, dalam dp pada ukuran biasa. */
    private float need(boolean spare) {
        paint.setTextSize(13);
        float wide = 31;
        if (!inside && spare) wide += paint.measureText(battery + "%") + 5;
        wide += 5 + 17;
        if (!mobile.isEmpty()) wide += paint.measureText(mobile) * 12 / 13 + 3;
        if (wireless.want) wide += 20;
        for (Mark m : new Mark[]{hotspot, bluetooth}) if (m.want) wide += 20;
        if (badges && saver.want) wide += 20;
        if (spare) for (Mark m : smalls) if (m.want) wide += 17;
        return wide + 6;
    }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float seconds = Math.min(0.05f, Math.max(0, (now - drawn) / 1000f));
        drawn = now;
        if (full || hidden) return;
        paint.reset();
        paint.setAntiAlias(true);
        paint.setFakeBoldText(true);
        boolean moving = false;
        for (Mark m : marks) moving |= m.step(seconds, now);
        for (Mark m : extras) moving |= m.step(seconds, now);

        // Warna ikon berpindah halus antara putih dan hitam.
        boolean darkInk = colorMode == IconBar.BLACK
                || colorMode == IconBar.AUTO && Color.luminance(under) > 0.5f;
        float goal = darkInk ? 1 : 0;
        if (tint < 0) tint = goal;
        if (tint != goal) {
            tint += Math.signum(goal - tint) * Math.min(Math.abs(goal - tint), seconds * 6);
            moving = true;
        }
        int before = ink;
        ink = mix(0xFFFFFFFF, DARK, tint);
        if (ink != before && !charging && !saver.want && battery > 20) color = ink;
        moving |= tone(seconds);

        // Ukuran menyesuaikan ruang: tambahan dikorbankan sebelum ikon dikecilkan terlalu jauh.
        float room = barWidth - padding;
        float largest = Math.min(density * size, barHeight / 18f);
        boolean spare = room / need(true) >= largest * 0.78f;
        float target = Math.min(largest, room / need(spare));
        float last = scale;
        if (scale == 0) scale = target;
        if (Math.abs(target - scale) > 0.005f) {
            scale += (target - scale) * Math.min(1, seconds * 10);
            moving = true;
        } else {
            scale = target;
        }
        d = scale;
        if (peer != null && scale != last) peer.invalidate();

        if (shownAlpha < 1) {
            shownAlpha = Math.min(1, shownAlpha + seconds * 8);
            moving = true;
        }
        c.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(255 * shownAlpha));
        float mid = barHeight / 2f + lift;
        float right = getWidth() - padding;
        boolean cover = cover();
        if (cover) {
            float wide = Math.max(need(spare) * d + padding, 125 * density);
            paint.setColor(under | 0xFF000000);
            // Dua baris teratas dibiarkan agar warna latarnya tetap bisa dibaca.
            c.drawRect(Math.max(0, getWidth() - wide), 2, getWidth(), barHeight, paint);
        }

        paint.setTextSize(13 * d);
        battery(c, right, mid, now);
        float x = right - 33 * d;
        if (!inside && spare) {
            String level = battery + "%";
            paint.setTextSize(13 * d);
            float baseline = mid - (paint.ascent() + paint.descent()) / 2;
            x -= paint.measureText(level) + 3 * d;
            text(c, level, x, baseline, saver.want ? color : ink, 1);
            x -= 2 * d;
        }
        x -= 5 * d;

        // Sinyal, berganti menjadi pesawat saat mode pesawat.
        float flying = airplane.shown();
        float left = x - 16 * d;
        for (int i = 0; i < 4; i++) {
            paint.setColor(Theme.alpha(ink, Math.round((i < signal ? 255 : 90) * (1 - flying))));
            float from = left + i * 4.3f * d;
            float tall = (4 + i * 2.5f) * d * (1 - flying);
            c.drawRoundRect(from, mid + 5.5f * d - tall, from + 2.9f * d, mid + 5.5f * d, d, d,
                    paint);
        }
        if (flying > 0.01f) {
            if (badges) {
                plane(c, x - 8.5f * d, mid, now);
            } else {
                c.save();
                c.rotate(45, x - 8.5f * d, mid);
                tinted(c, R.drawable.ic_airplane, x - 8.5f * d, mid,
                        15 * d * Math.max(0, airplane.value), flying, ink);
                c.restore();
            }
        }
        x -= 20 * d;
        // Jaringan data di samping sinyal; hilang saat data dimatikan.
        if (!mobile.isEmpty() && flying < 0.5f) {
            paint.setTextSize(12 * d);
            float wide = paint.measureText(mobile);
            text(c, mobile, x - wide + 2 * d,
                    mid - (paint.ascent() + paint.descent()) / 2, ink, 1);
            x -= wide + 2 * d;
        }

        float online = wireless.shown();
        if (online > 0.01f) {
            int res = wifi == 0 ? R.drawable.ic_wifi1 : wifi == 1 ? R.drawable.ic_wifi2
                    : R.drawable.ic_wifi;
            tinted(c, res, x - 8 * d, mid, 17 * d * Math.max(0, wireless.value), online, ink);
            x -= 20 * d * online;
        }
        for (Mark m : new Mark[]{hotspot, bluetooth}) {
            float a = m.shown();
            if (a <= 0.01f) continue;
            if (badges) {
                badge(c, m, x - 8.5f * d, mid, now);
            } else {
                tinted(c, m == hotspot ? R.drawable.ic_hotspot : R.drawable.ic_bluetooth,
                        x - 8.5f * d, mid, 15 * d * Math.max(0, m.value), a, ink);
            }
            x -= 20 * d * a;
        }
        if (badges && saver.shown() > 0.01f) {
            leafBadge(c, x - 8.5f * d, mid, now);
            x -= 20 * d * saver.shown();
        }
        if (spare) {
            for (Mark m : smalls) {
                float a = m.shown();
                if (a <= 0.01f) continue;
                small(c, m, x - 7 * d, mid, a);
                x -= 17 * d * a;
            }
        }
        c.restore();

        boolean intro = false;
        for (Mark m : marks) intro |= m.since != 0 && now - m.since < 800;
        if (moving || intro) postInvalidateOnAnimation();
        else if (hotspot.want && badges && waving(hotspot, now)) postInvalidateDelayed(32);
    }

    private void leafBadge(Canvas c, float cx, float cy, long now) {
        float a = saver.shown(), t = saver.intro(now, 700);
        ring(c, cx, cy, 8 * d, 12 * d, t, YELLOW, a);
        c.save();
        c.scale(saver.value, saver.value, cx, cy);
        disc(c, cx, cy, 8.5f * d, YELLOW, a);
        c.rotate(-90 * (1 - t) * (1 - t), cx, cy);
        Path leaf = new Path();
        leaf.moveTo(cx - 4 * d, cy + 4 * d);
        leaf.cubicTo(cx - 5 * d, cy - 2 * d, cx - d, cy - 5 * d, cx + 4.8f * d, cy - 4.6f * d);
        leaf.cubicTo(cx + 5 * d, cy + 2 * d, cx + d, cy + 5 * d, cx - 4 * d, cy + 4 * d);
        leaf.close();
        paint.setColor(Color.WHITE);
        paint.setAlpha(Math.round(255 * a));
        c.drawPath(leaf, paint);
        paint.setColor(YELLOW);
        paint.setAlpha(Math.round(255 * a));
        paint.setStrokeWidth(0.9f * d);
        paint.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(cx - 3.6f * d, cy + 3.6f * d, cx + 1.5f * d, cy - 1.5f * d, paint);
        c.restore();
    }

    /** Kunci rotasi, alarm, getar, senyap, Jangan Ganggu, dan VPN. */
    private void small(Canvas c, Mark m, float cx, float cy, float a) {
        int res = m == rotation ? R.drawable.ic_rotation : m == alarm ? R.drawable.ic_alarm : m == silent ? R.drawable.ic_vibrate
                : m == quiet ? R.drawable.ic_mute : m == moon ? R.drawable.ic_moon
                : R.drawable.ic_vpn;
        tinted(c, res, cx, cy, 14 * d * Math.max(0, m.value), a, ink);
    }
}

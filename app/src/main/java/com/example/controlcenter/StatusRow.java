package com.example.controlcenter;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.telephony.SignalStrength;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;

/**
 * Baris status: sinyal, operator, Wi-Fi, jenis internet, baterai, serta lencana
 * mode pesawat, Bluetooth, hotspot, dan hemat baterai yang muncul dengan gerakan.
 */
class StatusRow extends View {
    static final int ORANGE = 0xFFFF9F0A, BLUE = 0xFF2F8CFF, GREEN = 0xFF30D158,
            YELLOW = 0xFFFFD60A, RED = 0xFFFF5C5C, CHARGE = 0xFF37D98A;

    /** Satu tanda yang muncul dan hilang dengan pegas. */
    static final class Mark {
        boolean want;
        float value, speed;
        /** Saat mulai muncul, untuk gerakan khasnya. */
        long since;
        /** Jeda pertama agar tanda datang berurutan ketika panel dibuka. */
        long after;

        boolean step(float seconds, long now) {
            float goal = want && now >= after ? 1 : 0;
            if (goal == 1 && since == 0) since = now;
            if (goal == 0 && value < 0.02f) since = 0;
            for (float left = seconds; left > 0; left -= 0.008f) {
                float h = Math.min(left, 0.008f);
                speed += ((goal - value) * 300 - speed * 24) * h;
                value += speed * h;
            }
            if (Math.abs(goal - value) < 0.002f && Math.abs(speed) < 0.02f) {
                value = goal;
                speed = 0;
                return want && now < after;
            }
            return true;
        }

        /** Kepekatan dan lebar: 0 sampai 1, tanpa pantulan. */
        float shown() { return Math.max(0, Math.min(1, value)); }

        /** Kemajuan gerakan khas, 0 sampai 1. */
        float intro(long now, int millis) {
            return since == 0 ? 0 : Math.min(1, (now - since) / (float) millis);
        }
    }

    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Piksel per dp; baris di status bar mengubahnya untuk mengatur ukuran. */
    float d;
    String carrier = "";
    private String oldCarrier = "", network = "";
    /** "4G" atau "5G" selagi data seluler menyala; kosong bila mati. */
    String mobile = "";
    int signal, wifi = 2, battery, color;
    boolean charging;
    private boolean connected;
    float fill;
    private float carrierTurn = 1;
    long drawn;
    /** Warna tulisan dan ikon polos: putih di panel, bisa hitam di status bar. */
    int ink = 0xFFFFFFFF;
    /** Angka baterai ditulis di dalam baterai. */
    boolean inside;
    final Mark airplane = new Mark(), bluetooth = new Mark(), hotspot = new Mark(),
            rotation = new Mark(), location = new Mark(), saver = new Mark(),
            wireless = new Mark(), internet = new Mark(), linked = new Mark();
    final Mark[] marks = {airplane, bluetooth, hotspot, rotation, location, saver,
            wireless, internet, linked};
    boolean wantRotation;
    private boolean wantLocation, wantInternet;
    private String logged = "";
    private boolean listening;
    private final TextPaint digits = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            read();
            postDelayed(this, 700);
        }
    };

    /** Perubahan dari sistem langsung ditampilkan, tanpa menunggu putaran berikutnya. */
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { read(); }
    };

    StatusRow(Context context) {
        super(context);
        d = context.getResources().getDisplayMetrics().density;
        inside = IconBar.insideBattery(context);
        read();
        fill = battery;
        carrierTurn = 1;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        long now = SystemClock.uptimeMillis();
        Mark[] order = {airplane, hotspot, bluetooth, rotation, location, saver};
        for (Mark m : marks) { m.value = 0; m.speed = 0; m.since = 0; m.after = now; }
        for (int i = 0; i < order.length; i++) order[i].after = now + 160 + i * 70;
        drawn = now;
        IntentFilter f = new IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        f.addAction("android.bluetooth.adapter.action.STATE_CHANGED");
        f.addAction("android.bluetooth.adapter.action.CONNECTION_STATE_CHANGED");
        f.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Radios.AP_CHANGED);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                getContext().registerReceiver(changes, f, Context.RECEIVER_EXPORTED);
            } else {
                getContext().registerReceiver(changes, f);
            }
            listening = true;
        } catch (RuntimeException e) {
            Log.w("ControlCenter", "baris status tidak bisa mendengarkan", e);
        }
        post(poll);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(poll);
        if (listening) {
            listening = false;
            getContext().unregisterReceiver(changes);
        }
        super.onDetachedFromWindow();
    }

    private int global(String key) {
        return Settings.Global.getInt(getContext().getContentResolver(), key, 0);
    }

    void read() {
        Context c = getContext();
        try {
            Intent b = c.registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b != null) {
                battery = b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100
                        / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                charging = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            }
            airplane.want = global(Settings.Global.AIRPLANE_MODE_ON) == 1;
            bluetooth.want = global("bluetooth_on") == 1;
            connected = bluetooth.want && Radios.bluetoothConnected(c);
            linked.want = connected;
            hotspot.want = Radios.hotspot(c);
            saver.want = c.getSystemService(PowerManager.class).isPowerSaveMode();
            wantRotation = Settings.System.getInt(c.getContentResolver(),
                    Settings.System.ACCELEROMETER_ROTATION, 1) == 0;
            wantLocation = c.getSystemService(LocationManager.class).isLocationEnabled();
            TelephonyManager phone = c.getSystemService(TelephonyManager.class);
            // Pada HP dua SIM, tampilkan SIM yang dipakai untuk data.
            int sim = SubscriptionManager.getDefaultDataSubscriptionId();
            if (sim != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                phone = phone.createForSubscriptionId(sim);
            }
            String name = airplane.want ? "Mode pesawat" : operator(phone);
            if (!name.equals(carrier)) {
                oldCarrier = carrier;
                carrier = name;
                carrierTurn = 0;
            }
            SignalStrength s = phone.getSignalStrength();
            signal = airplane.want || s == null ? 0 : s.getLevel();
            ConnectivityManager net = c.getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps = net.getNetworkCapabilities(net.getActiveNetwork());
            boolean onWifi = false;
            String kind = "Tanpa internet";
            if (caps != null) {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    @SuppressWarnings("deprecation")
                    int rssi = c.getApplicationContext().getSystemService(WifiManager.class)
                            .getConnectionInfo().getRssi();
                    @SuppressWarnings("deprecation")
                    int level = WifiManager.calculateSignalLevel(rssi, 3);
                    wifi = level;
                    onWifi = true;
                    kind = "";
                } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                    kind = "Data";
                } else {
                    kind = "Internet";
                }
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                    kind = "Tanpa internet";
                }
            }
            mobile = Mobile.label(c, phone, airplane.want);
            // Di panel, tulisan jaringan data menggantikan kata "Data".
            if (!mobile.isEmpty() && !kind.equals("Tanpa internet")) kind = mobile;
            wireless.want = onWifi;
            // Saat mode pesawat, tulisan "Tanpa internet" tidak perlu diulang.
            wantInternet = !kind.isEmpty() && !airplane.want;
            if (!kind.isEmpty()) network = kind;
        } catch (Exception e) {
            Log.w("ControlCenter", "baris status gagal dibaca", e);
        }
        String now = "pesawat " + airplane.want + " bluetooth " + bluetooth.want
                + " hotspot " + hotspot.want + " hemat " + saver.want;
        if (!now.equals(logged)) {
            logged = now;
            Log.i("ControlCenter", "status: " + now);
        }
        setContentDescription(carrier + " " + network
                + (mobile.isEmpty() ? "" : ", data " + mobile) + ", baterai " + battery + "%"
                + (charging ? ", mengisi daya" : "")
                + (airplane.want ? ", mode pesawat" : "")
                + (bluetooth.want ? ", Bluetooth menyala" : "")
                + (hotspot.want ? ", hotspot menyala" : "")
                + (saver.want ? ", penghemat baterai" : ""));
        invalidate();
    }

    private static String operator(TelephonyManager phone) {
        String name = phone.getNetworkOperatorName();
        if (name == null || name.isEmpty()) name = phone.getSimOperatorName();
        if (name != null && !name.isEmpty()) return name;
        return phone.getSimState() == TelephonyManager.SIM_STATE_ABSENT
                ? "Tanpa SIM" : "Seluler";
    }

    static int mix(int from, int to, float amount) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = (from >>> shift) & 0xFF, b = (to >>> shift) & 0xFF;
            out |= Math.round(a + (b - a) * amount) << shift;
        }
        return out;
    }

    void icon(Canvas c, int res, float cx, float cy, float size, float alpha) {
        tinted(c, res, cx, cy, size, alpha, 0xFFFFFFFF);
    }

    void tinted(Canvas c, int res, float cx, float cy, float size, float alpha, int tint) {
        Drawable icon = getContext().getDrawable(res).mutate();
        icon.setTint(tint);
        icon.setBounds(Math.round(cx - size / 2), Math.round(cy - size / 2),
                Math.round(cx + size / 2), Math.round(cy + size / 2));
        icon.setAlpha(Math.round(255 * Math.max(0, Math.min(1, alpha))));
        icon.draw(c);
    }

    void text(Canvas c, String value, float x, float y, int tone, float alpha) {
        if (alpha <= 0.01f) return;
        paint.setColor(tone);
        paint.setAlpha(Math.round(255 * Math.min(1, alpha)));
        // Bayangan gelap hanya membantu tulisan terang.
        if (ink == 0xFFFFFFFF) {
            paint.setShadowLayer(3 * d, 0, d, Math.round(0x99 * Math.min(1, alpha)) << 24);
        }
        c.drawText(value, x, y, paint);
        paint.clearShadowLayer();
    }

    /** Lingkaran berwarna dengan kilau tipis, tempat ikon putih berada. */
    void disc(Canvas c, float cx, float cy, float radius, int ink, float alpha) {
        paint.setColor(ink);
        paint.setAlpha(Math.round(255 * alpha));
        paint.setShadowLayer(3 * d, 0, d, Math.round(0x70 * alpha) << 24);
        c.drawCircle(cx, cy, radius, paint);
        paint.clearShadowLayer();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.8f * d);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(Math.round(110 * alpha));
        RectF edge = new RectF(cx - radius + 0.8f * d, cy - radius + 0.8f * d,
                cx + radius - 0.8f * d, cy + radius - 0.8f * d);
        c.drawArc(edge, 200, 140, false, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    /** Cincin yang melebar lalu memudar. */
    void ring(Canvas c, float cx, float cy, float from, float to, float t, int ink,
            float alpha) {
        if (t <= 0 || t >= 1) return;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.4f * d * (1 - t) + 0.4f * d);
        paint.setColor(ink);
        paint.setAlpha(Math.round(220 * (1 - t) * alpha));
        c.drawCircle(cx, cy, from + (to - from) * (1 - (1 - t) * (1 - t)), paint);
        paint.setStyle(Paint.Style.FILL);
    }

    void plane(Canvas c, float cx, float cy, long now) {
        float a = airplane.shown(), t = airplane.intro(now, 620);
        float far = (1 - t) * (1 - t) * (1 - t);
        c.save();
        c.scale(airplane.value, airplane.value, cx, cy);
        disc(c, cx, cy, 8.5f * d, ORANGE, a);
        c.restore();
        ring(c, cx, cy, 8 * d, 12 * d, t, ORANGE, a);
        // Pesawat meluncur masuk dari kiri bawah dengan jejak tipis.
        float px = cx - 11 * d * far, py = cy + 8 * d * far;
        if (t < 1) {
            paint.setColor(0xFFFFFFFF);
            paint.setStrokeWidth(1.2f * d);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setAlpha(Math.round(170 * (1 - t) * a));
            c.drawLine(px - 9 * d * (1 - t), py + 6.5f * d * (1 - t), px - 2 * d,
                    py + 1.5f * d, paint);
        }
        c.save();
        c.rotate(45 + 40 * far, px, py);
        icon(c, R.drawable.ic_airplane, px, py, 12 * d, a);
        c.restore();
    }

    void badge(Canvas c, Mark m, float cx, float cy, long now) {
        float a = m.shown();
        if (a <= 0.01f) return;
        float t = m.intro(now, 700);
        if (m == hotspot && waving(m, now)) {
            // Gelombang pancaran terus berulang selama hotspot menyala.
            float wave = (now % 1800) / 1800f;
            ring(c, cx, cy, 8.5f * d, 12 * d, wave, GREEN, a);
            ring(c, cx, cy, 8.5f * d, 12 * d, (wave + 0.5f) % 1, GREEN, a * 0.7f);
        } else if (m != hotspot) {
            ring(c, cx, cy, 8 * d, 12 * d, t, BLUE, a);
            ring(c, cx, cy, 8 * d, 12 * d, t * 1.4f - 0.4f, BLUE, a);
        }
        c.save();
        c.scale(m.value, m.value, cx, cy);
        if (m == bluetooth) c.rotate(-120 * (1 - t) * (1 - t), cx, cy);
        disc(c, cx, cy, 8.5f * d, m == hotspot ? GREEN : BLUE, a);
        float dots = m == bluetooth ? linked.shown() : 0;
        icon(c, m == hotspot ? R.drawable.ic_hotspot : R.drawable.ic_bluetooth, cx, cy,
                (12 - 2 * dots) * d, a);
        if (dots > 0.01f) {
            // Dua titik: ada perangkat yang tersambung.
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(Math.round(255 * dots * a));
            c.drawCircle(cx - 5.6f * d, cy, 1.1f * d * linked.value, paint);
            c.drawCircle(cx + 5.6f * d, cy, 1.1f * d * linked.value, paint);
        }
        c.restore();
    }

    /** Gelombang pancaran hotspot terus berulang di panel. */
    boolean waving(Mark m, long now) { return true; }

    /** Warna baterai berpindah halus mengikuti keadaannya; true selagi masih bergerak. */
    boolean tone(float seconds) {
        boolean moving = false;
        int goal = saver.want ? YELLOW : charging ? CHARGE : battery <= 20 ? RED : ink;
        if (color == 0) color = goal;
        if (color != goal) {
            int next = mix(color, goal, Math.min(1, seconds * 9));
            color = next == color ? goal : next;
            moving = true;
        }
        fill += (battery - fill) * Math.min(1, seconds * 7);
        if (Math.abs(battery - fill) > 0.5f) moving = true;
        else fill = battery;
        return moving;
    }

    void battery(Canvas c, float right, float mid, long now) {
        paint.setColor(Theme.alpha(ink, 0x80));
        c.drawRoundRect(right - 2 * d, mid - 2.5f * d, right, mid + 2.5f * d, d, d, paint);
        RectF body = new RectF(right - 30 * d, mid - 7 * d, right - 3 * d, mid + 7 * d);
        // Dengan angka di dalam, bagian kosong dibuat lebih pekat agar angkanya terbaca.
        paint.setColor(Theme.alpha(ink, inside ? 0x8C : 0x59));
        c.drawRoundRect(body, 4.5f * d, 4.5f * d, paint);
        paint.setColor(color);
        c.save();
        c.clipRect(body.left, body.top, body.left + body.width() * fill / 100f, body.bottom);
        c.drawRoundRect(body, 4.5f * d, 4.5f * d, paint);
        c.restore();
        // Kilau menyapu sekali ketika penghemat baterai mulai menyala.
        float sweep = saver.intro(now, 750);
        if (saver.want && sweep > 0 && sweep < 1) {
            c.save();
            c.clipRect(body.left + d, body.top, body.right - d, body.bottom);
            float x = body.left - 10 * d + (body.width() + 20 * d) * sweep;
            paint.setColor(0xCCFFFFFF);
            c.rotate(20, x, mid);
            c.drawRect(x - 2.5f * d, mid - 14 * d, x + 2.5f * d, mid + 14 * d, paint);
            c.restore();
        }
        float cx = body.centerX();
        if (inside) {
            number(c, body, mid);
        } else if (charging) {
            Path bolt = new Path();
            bolt.moveTo(cx + 1.5f * d, mid - 6 * d);
            bolt.lineTo(cx - 4 * d, mid + d);
            bolt.lineTo(cx - 0.5f * d, mid + d);
            bolt.lineTo(cx - 1.5f * d, mid + 6 * d);
            bolt.lineTo(cx + 4 * d, mid - d);
            bolt.lineTo(cx + 0.5f * d, mid - d);
            bolt.close();
            paint.setColor(0xFF10261B);
            c.drawPath(bolt, paint);
        } else if (saver.shown() > 0.01f) {
            // Daun kecil tumbuh di dalam baterai.
            c.save();
            c.scale(saver.value, saver.value, cx, mid);
            c.rotate(-60 * (1 - saver.intro(now, 600)), cx, mid);
            Path leaf = new Path();
            leaf.moveTo(cx - 4.5f * d, mid + 4 * d);
            leaf.cubicTo(cx - 5 * d, mid - 3 * d, cx - d, mid - 5 * d, cx + 5 * d,
                    mid - 4.5f * d);
            leaf.cubicTo(cx + 5 * d, mid + 2 * d, cx + d, mid + 5 * d, cx - 4.5f * d,
                    mid + 4 * d);
            leaf.close();
            paint.setColor(0xFF3D3100);
            paint.setAlpha(Math.round(255 * saver.shown()));
            c.drawPath(leaf, paint);
            paint.setColor(YELLOW);
            paint.setAlpha(Math.round(255 * saver.shown()));
            paint.setStrokeWidth(0.9f * d);
            paint.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(cx - 4 * d, mid + 3.6f * d, cx + 2 * d, mid - 2 * d, paint);
            c.restore();
        }
    }

    /** Angka di dalam baterai; warnanya berbalik di bagian yang sudah terisi. */
    private void number(Canvas c, RectF body, float mid) {
        digits.setTextSize((battery >= 100 ? 9.5f : 11) * d);
        digits.setFakeBoldText(true);
        digits.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        digits.setTextAlign(Paint.Align.CENTER);
        String value = String.valueOf(battery);
        float bolt = charging ? 5.5f * d : 0;
        float cx = body.centerX() - bolt / 2;
        float base = mid - (digits.descent() + digits.ascent()) / 2;
        // Satu warna untuk seluruh angka: gelap, kecuali di atas isian yang gelap.
        boolean dark = ink == 0xFFFFFFFF || color == YELLOW || color == CHARGE
                || Color.luminance(color) > 0.35f;
        digits.setColor(dark ? 0xFF111318 : 0xFFFFFFFF);
        c.drawText(value, cx, base, digits);
        if (charging) {
            float x = cx + digits.measureText(value) / 2 + 3 * d;
            Path mark = new Path();
            mark.moveTo(x + d, mid - 4.5f * d);
            mark.lineTo(x - 2.4f * d, mid + 0.7f * d);
            mark.lineTo(x - 0.2f * d, mid + 0.7f * d);
            mark.lineTo(x - d, mid + 4.5f * d);
            mark.lineTo(x + 2.4f * d, mid - 0.7f * d);
            mark.lineTo(x + 0.2f * d, mid - 0.7f * d);
            mark.close();
            c.drawPath(mark, digits);
        }
    }

    @Override protected void onDraw(Canvas c) {
        float h = getHeight(), mid = h / 2, width = getWidth();
        long now = SystemClock.uptimeMillis();
        float seconds = Math.min(0.05f, Math.max(0, (now - drawn) / 1000f));
        drawn = now;
        paint.reset();
        paint.setAntiAlias(true);
        paint.setTextSize(13 * d);
        paint.setFakeBoldText(true);
        float baseline = mid - (paint.ascent() + paint.descent()) / 2;
        String level = battery + "%";

        // Ruang yang terbatas: tulisan internet mengalah dulu, lalu ikon lokasi.
        float rightNeed = 33 * d + 6 * d + (inside ? 0 : paint.measureText(level)) + 7 * d
                + (bluetooth.want ? 22 * d : 0) + (hotspot.want ? 22 * d : 0)
                + (wantRotation ? 21 * d : 0);
        float leftNeed = 27 * d + paint.measureText(carrier)
                + (wireless.want ? 29 * d : 7 * d);
        float spare = width - rightNeed - leftNeed - 6 * d;
        // Tulisan 4G atau 5G selalu tampil; bila sempit, nama operator yang dipendekkan.
        boolean data = wantInternet && !mobile.isEmpty() && network.equals(mobile);
        float label = data ? paint.measureText(network) : 0;
        spare -= label;
        location.want = wantLocation && spare >= 18 * d;
        if (location.want) spare -= 18 * d;
        internet.want = data || wantInternet && spare >= paint.measureText(network);
        rotation.want = wantRotation;

        boolean moving = false;
        for (Mark m : marks) moving |= m.step(seconds, now);

        // Kanan: dari baterai ke kiri.
        moving |= tone(seconds);
        float right = width - 2 * d;
        battery(c, right, mid, now);
        float x = right - 34 * d;
        if (!inside) {
            x = right - 36 * d - paint.measureText(level);
            text(c, level, x, baseline, saver.want ? color : 0xFFFFFFFF, 1);
        }
        x -= 7 * d;
        for (Mark m : new Mark[]{hotspot, bluetooth}) {
            float a = m.shown();
            badge(c, m, x - 8.5f * d, mid, now);
            x -= 22 * d * a;
        }
        if (rotation.shown() > 0.01f) {
            float cx = x - 7.5f * d;
            c.save();
            c.rotate(-180 * (1 - rotation.intro(now, 520)), cx, mid);
            icon(c, R.drawable.ic_rotation, cx, mid,
                    15 * d * Math.max(0, rotation.value), rotation.shown());
            c.restore();
        }
        x -= 21 * d * rotation.shown();
        if (location.shown() > 0.01f) {
            float drop = (1 - location.intro(now, 480));
            icon(c, R.drawable.ic_arrow, x - 6 * d, mid - 7 * d * drop * drop,
                    12 * d * Math.max(0, location.value), location.shown());
        }
        x -= 18 * d * location.shown();
        float limit = x;

        // Kiri: sinyal berganti menjadi pesawat saat mode pesawat.
        float flying = airplane.shown();
        for (int i = 0; i < 4; i++) {
            paint.setColor(i < signal ? 0xFFFFFFFF : 0x59FFFFFF);
            paint.setAlpha(Math.round(paint.getAlpha() * (1 - flying)));
            float left = 4 * d + i * 4.5f * d;
            float tall = (4 + i * 2.7f) * d * (1 - flying);
            c.drawRoundRect(left, mid + 6 * d - tall, left + 3 * d, mid + 6 * d, d, d, paint);
        }
        if (flying > 0.01f) plane(c, 12.5f * d, mid, now);
        x = 27 * d;
        carrierTurn = Math.min(1, carrierTurn + seconds * 3.2f);
        if (carrierTurn < 1) moving = true;
        float room = Math.max(0, limit - x - (wireless.want ? 24 * d : 0)
                - (data ? label + 7 * d : 0));
        TextPaint measure = new TextPaint(paint);
        String name = TextUtils.ellipsize(carrier, measure, room,
                TextUtils.TruncateAt.END).toString();
        float ease = 1 - (1 - carrierTurn) * (1 - carrierTurn);
        c.save();
        c.clipRect(x - 3 * d, 0, width, h);
        if (carrierTurn < 1 && !oldCarrier.isEmpty()) {
            text(c, TextUtils.ellipsize(oldCarrier, measure, room, TextUtils.TruncateAt.END)
                    .toString(), x, baseline - 13 * d * ease, 0xFFFFFFFF, 1 - 1.8f * ease);
        }
        // Nama lama pudar lebih dulu supaya dua tulisan tidak bertumpuk.
        text(c, name, x, baseline + 13 * d * (1 - ease), 0xFFFFFFFF, (ease - 0.25f) / 0.75f);
        c.restore();
        float before = TextUtils.isEmpty(oldCarrier) ? 0 : paint.measureText(oldCarrier);
        float after = paint.measureText(name);
        x += (carrierTurn < 1 ? before + (after - before) * ease : after) + 7 * d;
        float online = wireless.shown();
        if (online > 0.01f) {
            int res = wifi == 0 ? R.drawable.ic_wifi1 : wifi == 1 ? R.drawable.ic_wifi2
                    : R.drawable.ic_wifi;
            icon(c, res, x + 8 * d, mid, 16 * d * Math.max(0, wireless.value), online);
            x += 22 * d * online;
        }
        float words = internet.shown();
        if (words > 0.01f && x + paint.measureText(network) <= limit + 2 * d) {
            text(c, network, x + 6 * d * (1 - words), baseline, 0xFFFFFFFF, words);
        }

        if (moving) postInvalidateOnAnimation();
        else if (hotspot.want) postInvalidateDelayed(32);
        else {
            // Gerakan khas masih berjalan sesaat setelah pegasnya diam.
            for (Mark m : marks) {
                if (m.since != 0 && now - m.since < 800) {
                    postInvalidateOnAnimation();
                    break;
                }
            }
        }
    }
}

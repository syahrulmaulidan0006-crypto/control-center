package com.example.controlcenter;

import android.accessibilityservice.AccessibilityService;
import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.app.KeyguardManager;
import android.os.PowerManager;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.ColorDrawable;
import android.media.AudioManager;
import android.view.KeyEvent;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.animation.DecelerateInterpolator;

public class OverlayService extends AccessibilityService {
    /** Gelap latar: 00 = bening penuh, FF = pekat. */
    private static final int BACKGROUND = 0x59000000;

    private WindowManager wm;
    private static OverlayService instance;
    private View handle, leftHandle;
    private Sheet panel;
    private Deck deck;
    private Banner banner;
    private WindowManager.LayoutParams bannerParams;
    private WindowManager.LayoutParams panelParams;
    private Controls controls;
    private ValueAnimator animator;
    private int blur;
    private boolean closing;

    /** Dikirim layar pengaturan saat area geser perlu dibuat ulang. */
    static final String REFRESH = "com.example.controlcenter.REFRESH";
    /** Permintaan tes dari aplikasi, jawabannya, dan izin milik aplikasi ini sendiri. */
    static final String TEST = "com.example.controlcenter.TEST",
            TESTED = "com.example.controlcenter.TESTED",
            OWN = "com.example.controlcenter.OWN";
    private final BroadcastReceiver testing = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String what = i.getStringExtra("apa");
            if (what != null) test(what, i.getBooleanExtra("tetap", false));
        }
    };
    private final BroadcastReceiver refresh = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            MusicListener.applyHints();
            removePanel();
            removeHandles();
            showHandles();
            // Dipasang sebelum kapsul agar kapsul tetap berada di atasnya.
            if (icons != null) icons.sync();
            if (island != null) island.reset();
        }
    };

    /** Memeriksa jadwal tidur tiap menit dan saat layar menyala. */
    private final BroadcastReceiver ticker = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            Focus.check(OverlayService.this, controls);
            islandRefresh();
            if (icons != null) icons.keyguard();
            if (unlock != null) {
                String action = i.getAction();
                if (Intent.ACTION_SCREEN_ON.equals(action)) unlock.wake();
                else if (Intent.ACTION_USER_PRESENT.equals(action)) unlock.unlocked();
                else if (Intent.ACTION_SCREEN_OFF.equals(action)) unlock.stop();
            }
            // Dicolok saat layar mati: tampilkan begitu layarnya menyala.
            if (Intent.ACTION_SCREEN_ON.equals(i.getAction()) && waiting != 0) {
                boolean recent = SystemClock.elapsedRealtime() - waiting < 8000;
                waiting = 0;
                if (recent) showCharging();
            }
        }
    };

    private Island island;
    private IconBar icons;
    private Unlock unlock;

    private void iconsCovered() {
        // Ikon kita bertahan sampai panel cukup pekat, dan kembali selagi panel menutup.
        if (icons != null) {
            icons.covered(charging != null
                    || panel != null && panel.progress() > (closing ? 0.35f : 0.2f));
        }
    }

    /** Panel atau popup sedang tampil, jadi kapsul menyingkir. */
    boolean busy() { return panel != null || banner != null || charging != null; }

    private void islandRefresh() { if (island != null) island.refresh(); }

    private ChargeView charging;
    /** Saat pengisi daya dicolok selagi layar mati; 0 bila tidak ada yang ditunggu. */
    private long waiting;
    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_POWER_DISCONNECTED.equals(i.getAction())) {
                waiting = 0;
                capturing = false;
                if (charging != null) charging.dismiss();
                if (island != null) island.unplugged();
                return;
            }
            showCharging();
        }
    };

    /** Menunggu potret layar untuk latar animasi cas. */
    private boolean capturing;

    private void showCharging() {
        int show = Island.chargeShow(this);
        if (show == Island.CHARGE_SYSTEM || charging != null || capturing
                || getSystemService(android.media.AudioManager.class).getMode()
                        != android.media.AudioManager.MODE_NORMAL) return;
        if (!getSystemService(PowerManager.class).isInteractive()) {
            // Layar biasanya dinyalakan sistem sesaat setelah dicolok.
            waiting = SystemClock.elapsedRealtime();
            return;
        }
        if (Prefs.is(this, "hideFullscreen", true) && fullscreen()) return;
        if (show == Island.CHARGE_CAPSULE) {
            if (island != null) island.charging();
            return;
        }
        openCharging(show == Island.CHARGE_BOTH);
    }

    private void openCharging(boolean thenCapsule) {
        Glass.load(this);
        capturing = true;
        thaw();
        int before = Frost.generation();
        Runnable open = () -> {
            if (!capturing) return;
            capturing = false;
            addCharging(Frost.generation() != before, thenCapsule);
        };
        // Layar dipotret dulu agar latarnya bisa diburamkan.
        Frost.capture(this, open);
        keys.postDelayed(open, 900);
    }

    private void addCharging(boolean fresh, boolean thenCapsule) {
        // Sumber yang sama dengan angka baterai di status bar.
        Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery == null || charging != null || wm == null) return;
        int level = battery.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, 0) * 100
                / Math.max(1, battery.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100));
        boolean capsule = thenCapsule && Island.mode(this) != Island.OFF;
        ChargeView view = new ChargeView(this, Math.max(0, Math.min(100, level)),
                fresh ? Frost.deep() : null, !capsule);
        // Selayar penuh di atas animasi bawaan; satu ketukan menutupnya.
        WindowManager.LayoutParams lp = params(-1, -1,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try { wm.addView(view, lp); }
        catch (RuntimeException e) { return; }
        charging = view;
        iconsCovered();
        android.util.Log.i("ControlCenter", "animasi cas: " + level);
        islandRefresh();
        view.play(plugged -> {
            removeCharging();
            if (plugged && capsule && island != null) island.chargingHug();
        });
    }

    private void removeCharging() {
        ChargeView old = charging;
        charging = null;
        detach(wm, old);
        iconsCovered();
        islandRefresh();
    }

    /** Menampilkan sesuatu atas permintaan halaman Tes, lalu melaporkan hasilnya. */
    private void test(String what, boolean stay) {
        if (wm == null) return;
        if (!getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            report(this, what, false, "Layar terkunci");
            return;
        }
        switch (what) {
            case "panel":
            case "pusat":
                if (banner != null) banner.leave();
                removePanel();
                thaw();
                boolean[] opened = new boolean[1];
                Runnable open = () -> {
                    if (opened[0] || instance != this) return;
                    opened[0] = true;
                    addPanel(what.equals("pusat"));
                    openFully();
                    report(this, what, panel != null, null);
                    Deck mine = deck;
                    // Ditutup sendiri, kecuali sedang dipakai menyusun tombol.
                    if (!stay) {
                        keys.postDelayed(() -> { if (deck == mine) closePanel(); }, 5000);
                    }
                };
                Frost.capture(this, open);
                keys.postDelayed(open, 900);
                break;
            case "volume":
                if (!Prefs.is(this, "volumeHud", true)) {
                    report(this, what, false, "Popup volume sedang dimatikan di Beranda");
                    return;
                }
                if (panel != null) removePanel();
                showVolume();
                report(this, what, volume != null, null);
                break;
            case "cas":
                if (charging == null && !capturing) {
                    if (panel != null) removePanel();
                    openCharging(false);
                }
                report(this, what, true, null);
                break;
            case "kapsul":
            case "musik":
                String why = island == null ? "Layanan belum siap"
                        : island.demo(what.equals("musik"));
                report(this, what, why == null, why);
                break;
            default:
                break;
        }
    }

    static void report(Context c, String what, boolean ok, String why) {
        c.sendBroadcast(new Intent(TESTED).setPackage(c.getPackageName())
                .putExtra("apa", what).putExtra("ok", ok).putExtra("pesan", why));
    }

    private VolumeHud volume;
    private int heldKey;
    private int repeats;
    private final android.os.Handler keys =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable repeat = new Runnable() {
        @Override public void run() {
            // Dibatasi agar tidak terus berjalan bila tanda tombol dilepas tidak sampai.
            if (heldKey == 0 || repeats++ > 60) return;
            step(heldKey);
            keys.postDelayed(this, 90);
        }
    };

    /** Tombol volume di luar panel memakai popup cairan, bukan popup bawaan. */
    @Override protected boolean onKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false;
        }
        if (e.getAction() == KeyEvent.ACTION_UP) {
            // Hanya tombol yang tekanannya kita ambil yang pelepasannya ditahan.
            if (heldKey != code) return false;
            heldKey = 0;
            keys.removeCallbacks(repeat);
            return true;
        }
        if (heldKey == code) return true;
        AudioManager audio = getSystemService(AudioManager.class);
        // Panggilan, dering, layar mati, dan layar kunci dibiarkan ditangani sistem.
        if (!Prefs.is(this, "volumeHud", true) || panel != null || controls == null
                || audio.getMode() != AudioManager.MODE_NORMAL
                || !getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            return false;
        }
        heldKey = code;
        repeats = 0;
        keys.removeCallbacks(repeat);
        keys.postDelayed(repeat, 420);
        showVolume();
        step(code);
        return true;
    }

    private void step(int code) {
        try {
            getSystemService(AudioManager.class).adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    code == KeyEvent.KEYCODE_VOLUME_UP ? AudioManager.ADJUST_RAISE
                            : AudioManager.ADJUST_LOWER, 0);
        } catch (SecurityException ignored) { }
        if (volume != null) volume.update();
    }

    private void showVolume() {
        if (volume != null && !volume.leaving()) return;
        if (volume != null) removeVolume(volume);
        Glass.load(this);
        VolumeHud next = new VolumeHud(this);
        try { wm.addView(next, VolumeHud.place(this)); }
        catch (RuntimeException e) { return; }
        volume = next;
        android.util.Log.i("ControlCenter", "popup volume tampil");
        // Kacanya sama dengan control center: layar dipotret tepat saat popup muncul.
        thaw();
        int before = Frost.generation();
        Frost.capture(this, () -> {
            if (next.entered()) return;
            if (Frost.generation() != before) Frost.enable(next);
            next.enter();
        });
        next.postDelayed(next::enter, 450);
    }

    /**
     * Melepas jendela. Jendela yang baru ditambahkan belum dianggap terpasang sampai
     * digambar pertama kali, jadi tetap harus dilepas; kalau tidak, ia tertinggal di layar.
     */
    static void detach(WindowManager windows, android.view.View v) {
        if (v == null) return;
        try { windows.removeViewImmediate(v); }
        catch (IllegalArgumentException ignored) { }
    }

    void removeVolume(VolumeHud target) {
        detach(wm, target);
        if (volume == target) volume = null;
    }

    /** Membuka pilihan suara untuk merekam layar. */
    void pickRecord() {
        if (panel instanceof Panel) ((Panel) panel).showRecord();
    }

    /** Dipanggil perekam saat mulai dan selesai. */
    static void recordingChanged() {
        if (instance != null) instance.islandRefresh();
    }

    /** Jendela yang terakhir tampil di depan. */
    private String front = "";

    /** Layar berganti: potret di dalam popup sudah usang, jadi popup dibuat tembus. */
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (unlock != null) unlock.sense(event);
            return;
        }
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        // Jendela kita sendiri (popup, panel) diabaikan; layar aplikasi kita tetap dihitung.
        if (getPackageName().contentEquals(String.valueOf(event.getPackageName()))
                && !String.valueOf(event.getClassName()).endsWith("Activity")) {
            return;
        }
        String now = event.getPackageName() + "/" + event.getClassName();
        if (now.equals(front)) return;
        front = now;
        if (icons != null) icons.soon();
        if (island != null) island.thaw();
        if (banner instanceof Banner && !((Banner) banner).typing()
                && Frost.enabled(banner)) {
            Frost.disable(banner);
            android.util.Log.i("ControlCenter", "popup dibuat tembus: layar berganti");
        }
        if (volume != null && Frost.enabled(volume)) Frost.disable(volume);
        // Setelah layar tenang, latar dipotret lagi supaya kaca popup kembali bening.
        late.removeCallbacks(again);
        late.postDelayed(again, 450);
    }

    private final android.os.Handler late = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable again = this::recapture;

    private static android.graphics.Rect onScreen(android.view.View v) {
        int[] at = new int[2];
        v.getLocationOnScreen(at);
        int pad = Math.round(8 * v.getResources().getDisplayMetrics().density);
        return new android.graphics.Rect(at[0] - pad, at[1] - pad, at[0] + v.getWidth() + pad,
                at[1] + v.getHeight() + pad);
    }

    /** Potret ulang tanpa berkedip: bidang popup ditambal dari baris di bawahnya. */
    private void recapture() {
        final Banner b = banner instanceof Banner && banner.isAttachedToWindow()
                && !((Banner) banner).typing() && !Frost.enabled(banner) ? (Banner) banner : null;
        final VolumeHud v = volume != null && volume.isAttachedToWindow()
                && !Frost.enabled(volume) ? volume : null;
        if (b == null && v == null) return;
        android.graphics.Rect cover = onScreen(b != null ? b : v);
        if (b != null && v != null) cover.union(onScreen(v));
        int before = Frost.generation();
        Frost.capture(this, () -> {
            if (Frost.generation() == before) return;
            if (b != null && banner == b && b.isAttachedToWindow()) {
                Frost.enable(b);
                Frost.redraw(b);
            }
            if (v != null && volume == v && v.isAttachedToWindow()) {
                Frost.enable(v);
                Frost.redraw(v);
            }
            android.util.Log.i("ControlCenter", "popup kembali bening setelah layar berganti");
        }, cover);
    }

    @Override public void onInterrupt() { }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        if (handle != null) return;
        wm = getSystemService(WindowManager.class);
        controls = new Controls(this);
        instance = this;
        showHandles();
        keepAlive();
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(refresh, new IntentFilter(REFRESH), Context.RECEIVER_NOT_EXPORTED);
            registerReceiver(testing, new IntentFilter(TEST), Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(refresh, new IntentFilter(REFRESH), OWN, null);
            registerReceiver(testing, new IntentFilter(TEST), OWN, null);
        }
        IntentFilter time = new IntentFilter(Intent.ACTION_TIME_TICK);
        time.addAction(Intent.ACTION_SCREEN_ON);
        time.addAction(Intent.ACTION_SCREEN_OFF);
        time.addAction(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(ticker, time, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(ticker, time);
        }
        Focus.check(this, controls);
        IntentFilter plugged = new IntentFilter(Intent.ACTION_POWER_CONNECTED);
        plugged.addAction(Intent.ACTION_POWER_DISCONNECTED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(power, plugged, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(power, plugged);
        }
        icons = new IconBar(this);
        unlock = new Unlock(this);
        icons.sync();
        island = new Island(this);
        island.start();
        android.service.notification.NotificationListenerService.requestRebind(
                new android.content.ComponentName(this, MusicListener.class));
    }

    /** Notifikasi latar depan agar sistem tidak mudah mematikan layanan. */
    private void keepAlive() {
        try {
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel("aktif", "S Center aktif",
                            NotificationManager.IMPORTANCE_LOW));
            Notification n = new Notification.Builder(this, "aktif")
                    .setContentTitle("S Center aktif")
                    .setOngoing(true)
                    .setSmallIcon(R.drawable.ic_settings)
                    .setContentIntent(PendingIntent.getActivity(this, 0,
                            new Intent(this, MainActivity.class),
                            PendingIntent.FLAG_IMMUTABLE))
                    .build();
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(1, n);
            }
        } catch (Exception ignored) {
            // Panel tetap bekerja tanpa notifikasi.
        }
    }

    @Override public void onDestroy() {
        if (instance != null) {
            unregisterReceiver(refresh);
            unregisterReceiver(testing);
            unregisterReceiver(ticker);
            unregisterReceiver(power);
        }
        instance = null;
        // Layanan dimatikan: ikon bawaan harus kembali.
        if (icons != null) icons.stop();
        if (unlock != null) unlock.stop();
        icons = null;
        if (island != null) island.stop();
        island = null;
        capturing = false;
        removePanel();
        removeCharging();
        keys.removeCallbacks(repeat);
        if (volume != null) removeVolume(volume);
        if (banner != null) removeBanner(banner);
        removeHandles();
        if (controls != null) controls.release();
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (handle == null) return;
        // Perubahan mode gelap tidak perlu menutup panel.
        if (handle.getTag().equals(config.orientation)) {
            if (island != null) island.resized();
            if (icons != null) icons.resized();
            return;
        }
        removePanel();
        removeHandles();
        showHandles();
        if (icons != null) icons.sync();
        if (island != null) island.reset();
    }

    @Override public boolean onUnbind(Intent intent) {
        if (icons != null) {
            IconBar.restoreNative(this);
            IconBar.quiet(this, IconBar.NONE, ok -> { });
        }
        return super.onUnbind(intent);
    }

    private void showHandles() {
        handle = showHandle(false);
        leftHandle = showHandle(true);
    }

    private void removeHandles() {
        if (handle != null) wm.removeView(handle);
        if (leftHandle != null) wm.removeView(leftHandle);
        handle = null;
        leftHandle = null;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    WindowManager.LayoutParams params(int w, int h, int flags) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                flags | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        if (Build.VERSION.SDK_INT >= 30) lp.setFitInsetsTypes(0);
        lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        return lp;
    }

    /** Area transparan di status bar: kanan S Center, kiri pusat notifikasi. */
    private View showHandle(boolean left) {
        if (left && !Prefs.is(this, "leftSwipe", true)) return null;
        boolean land = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        // Saat mendatar (game): "kecil" (bawaan) atau mati, agar tombol game tetap bisa disentuh.
        boolean offInLand = Prefs.is(this, "noSwipeLand", false);
        View area = new View(this);
        area.setTag(getResources().getConfiguration().orientation);
        int width = getResources().getDisplayMetrics().widthPixels * 2 / 5;
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        int height = id > 0 ? getResources().getDimensionPixelSize(id) : dp(28);
        if (land) {
            width = dp(56);
            height = dp(10);
        }
        WindowManager.LayoutParams lp = params(width, height,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        lp.gravity = Gravity.TOP | (left ? Gravity.LEFT : Gravity.RIGHT);
        if (land && offInLand) lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;

        area.setOnTouchListener(swipeListener(left));
        wm.addView(area, lp);
        return area;
    }

    /** Gerakan tarik ke bawah yang sama untuk kapsul; null bila sisi itu dimatikan. */
    View.OnTouchListener swipe(boolean left) {
        return left && !Prefs.is(this, "leftSwipe", true) ? null : swipeListener(left);
    }

    private View.OnTouchListener swipeListener(boolean left) {
        final float[] start = new float[1];
        final boolean[] active = new boolean[1];
        final VelocityTracker[] tracker = new VelocityTracker[1];
        return (v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                start[0] = e.getRawY();
                active[0] = false;
                tracker[0] = VelocityTracker.obtain();
                snapshot();
            }
            if (tracker[0] == null) return true;
            MotionEvent raw = MotionEvent.obtain(e);
            raw.setLocation(e.getRawX(), e.getRawY());
            tracker[0].addMovement(raw);
            raw.recycle();
            float dy = e.getRawY() - start[0];
            if (a == MotionEvent.ACTION_MOVE) {
                if (!active[0] && dy > dp(8)) {
                    active[0] = true;
                    addPanel(left);
                }
                if (active[0]) drag(Math.min(1f, dy / dp(280)));
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                tracker[0].computeCurrentVelocity(1000);
                float speed = tracker[0].getYVelocity();
                tracker[0].recycle();
                tracker[0] = null;
                if (a == MotionEvent.ACTION_CANCEL && dy > dp(16)) {
                    // Sistem merebut geseran untuk membuka panel bawaan: ambil alih kembali.
                    if (!active[0]) addPanel(left);
                    openFully();
                    dismissNative();
                    return true;
                }
                boolean open = speed > dp(400) || dy > dp(130);
                if (speed < -dp(400)) open = false;
                if (active[0]) {
                    if (open) openFully(); else closePanel();
                } else if (a == MotionEvent.ACTION_UP && dy > dp(40)) {
                    // Geseran sangat cepat bisa tiba tanpa kejadian gerak sama sekali.
                    addPanel(left);
                    openFully();
                }
            }
            return true;
        };
    }

    /**
     * Sebelum memotret lagi, popup yang masih tampil dibuat tembus supaya ia tidak
     * menggambar potret yang berisi dirinya sendiri.
     */
    void thaw() {
        if (island != null) island.thaw();
        if (banner != null && Frost.enabled(banner)) Frost.disable(banner);
        if (volume != null && Frost.enabled(volume)) Frost.disable(volume);
    }

    private boolean frosting() {
        return Build.VERSION.SDK_INT >= 30 && Prefs.is(this, "frost", true) && !Frost.failed();
    }

    /**
     * Buram langsung dari sistem (Android 12+): layar di belakang panel ikut bergerak. Bila
     * perangkat mematikannya (hemat baterai atau efek buram dimatikan), kembali ke potret layar.
     */
    private boolean liveBlur() {
        return Build.VERSION.SDK_INT >= 31 && Prefs.is(this, "liveBlur", true)
                && wm != null && wm.isCrossWindowBlurEnabled();
    }

    /** Latar di sekeliling kaca. */
    private android.graphics.drawable.Drawable backdrop() {
        if (frosting() && liveBlur()) {
            // Buramnya digambar sistem secara langsung; kita hanya memberi warna gelap.
            return new ColorDrawable(Theme.alpha(BACKGROUND, Frost.dark(Glass.clear)));
        }
        if (frosting()) {
            // Mode buram: seluruh latar diburamkan. Mode bening: gelapnya disamakan saja.
            return Glass.style == PopupGlass.FROSTED || Frost.liquidBlur(this) > 0
                    ? new Frost.Wall(Glass.clear)
                    : new ColorDrawable(Theme.alpha(BACKGROUND, Frost.dark(Glass.clear)));
        }
        return new ColorDrawable(Theme.alpha(BACKGROUND,
                Math.round(Color.alpha(BACKGROUND) * (1 - 0.75f * Glass.clear))));
    }

    /** Layar dipotret selagi belum tertutup jendela kita. */
    private void snapshot() {
        if (panel != null) return;
        thaw();
        Frost.capture(this, () -> {
            if (deck == null) return;
            deck.shade(backdrop());
            deck.invalidate();
        });
    }

    private void addPanel(boolean notifications) {
        removePanel();
        if (volume != null) removeVolume(volume);
        if (banner != null) banner.leave();
        Glass.load(this);
        panel = notifications ? new Center(this, controls) : new Panel(this, controls);
        android.util.Log.i("ControlCenter", "panel dibuka, pusat=" + notifications);
        panelParams = params(-1, -1, WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        // Efek blur kaca hanya didukung Android 12+ (dan tergantung perangkat).
        if (Build.VERSION.SDK_INT >= 31) {
            panelParams.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            panelParams.setBlurBehindRadius(1);
        }
        blur = 1;
        deck = new Deck(this, panel);
        Frost.enable(deck);
        deck.setBackground(backdrop());
        panel.setProgress(0);
        deck.fade(0);
        wm.addView(deck, panelParams);
        // Kapsul dan ikon status langsung menyingkir.
        iconsCovered();
        islandRefresh();
    }

    /** Menutup panel notifikasi bawaan yang ikut terbuka (Android 12+). */
    private void dismissNative() {
        if (Build.VERSION.SDK_INT < 31 || handle == null) return;
        Runnable dismiss = () -> performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
        dismiss.run();
        handle.postDelayed(dismiss, 120);
        handle.postDelayed(dismiss, 400);
    }

    /** Izinkan keyboard muncul untuk kolom kata sandi. */
    void setKeyboard(boolean enabled) {
        if (panel == null) return;
        int flag = WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
        boolean has = (panelParams.flags & flag) != 0;
        if (has == !enabled) return;
        panelParams.flags ^= flag;
        panelParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN;
        wm.updateViewLayout(deck, panelParams);
    }

    /** Tampilkan popup notifikasi bila keadaan layar memungkinkan. */
    static boolean running() { return instance != null; }

    static boolean banner(StatusBarNotification note) {
        return instance != null && instance.showBanner(note);
    }

    private boolean showBanner(StatusBarNotification note) {
        int mode = Island.notifyMode(this);
        if (mode == Island.NOTIFY_SYSTEM) return skip("dipilih popup bawaan HP");
        if (panel != null) return skip("panel sedang terbuka");
        if (!getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            return skip("layar mati atau terkunci");
        }
        if (Prefs.is(this, "hideFullscreen", true) && fullscreen()) {
            return skip("layar mendatar (mode game)");
        }
        if (island != null && island.typing()) return skip("sedang mengetik balasan");
        if (mode == Island.NOTIFY_CAPSULE && island != null && island.notify(note)) {
            Diag.popup(this, "tampil di kapsul");
            return true;
        }
        boolean reuse = false, replacing = banner != null;
        // Jangan ganti popup yang sedang dipakai mengetik balasan.
        if (banner != null) {
            if ((bannerParams.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0) {
                return skip("sedang mengetik balasan");
            }
            // Popup lama keluar dengan animasi selagi yang baru masuk.
            reuse = Frost.enabled(banner);
            banner.leave();
        }
        Glass.load(this);
        Banner next = new Banner(this, note);
        bannerParams = params(Math.min(getResources().getDisplayMetrics().widthPixels, dp(440)),
                -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        bannerParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        bannerParams.y = id > 0 ? getResources().getDimensionPixelSize(id) : dp(28);
        try { wm.addView(next, bannerParams); }
        catch (RuntimeException e) { return skip("gagal menampilkan: " + e.getMessage()); }
        banner = next;
        islandRefresh();
        if (reuse) {
            // Popup lama masih terlihat, jadi potret sebelum ia muncul dipakai lagi.
            Frost.enable(next);
            next.post(next::enter);
        } else if (replacing) {
            // Popup lama masih di layar, jadi memotret sekarang akan ikut memuatnya.
            next.post(next::enter);
        } else {
            thaw();
            int before = Frost.generation();
            Frost.capture(this, () -> {
                if (next.entered()) return;
                if (Frost.generation() != before) Frost.enable(next);
                next.enter();
            });
            next.postDelayed(next::enter, 600);
        }
        Diag.popup(this, "tampil");
        android.util.Log.i("ControlCenter", "popup tampil: " + note.getPackageName());
        return true;
    }

    private boolean skip(String why) {
        Diag.popup(this, "tidak tampil, " + why);
        android.util.Log.i("ControlCenter", "popup tidak tampil: " + why);
        return false;
    }

    /** Mode game dikenali dari layar mendatar. */
    private boolean fullscreen() {
        return getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
    }

    void bannerKeyboard(Banner target) {
        if (banner != target) return;
        bannerParams.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        bannerParams.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        wm.updateViewLayout(banner, bannerParams);
    }

    void removeBanner(Banner target) {
        detach(wm, target);
        if (banner == target) banner = null;
        islandRefresh();
    }

    void drag(float progress) {
        if (panel == null) return;
        panel.setProgress(progress);
        iconsCovered();
        deck.fade(Math.max(0, Math.min(1, progress)));
        if (Build.VERSION.SDK_INT >= 31) {
            boolean live = frosting() && liveBlur() && (Glass.style == PopupGlass.FROSTED
                    || Frost.liquidBlur(this) > 0);
            int target = Math.max(1, Math.round(
                    // Dengan kaca bening asli, buramnya kita gambar sendiri.
                    (frosting() && !live ? 0 : dp(40) * (frosting() ? 1 : 1 - 0.8f * Glass.clear)
                            * Frost.amount(this))
                            * Math.max(0, Math.min(1, progress))));
            if (Math.abs(target - blur) >= dp(3) || progress >= 1 || progress <= 0) {
                blur = target;
                panelParams.setBlurBehindRadius(blur);
                wm.updateViewLayout(deck, panelParams);
            }
        }
    }

    /** Mulai berpindah dari satu halaman ke halaman sebelahnya. */
    boolean startPage(Sheet from) {
        if (panel != from || closing || deck.paging()) return false;
        stopAnimation();
        drag(1);
        deck.begin(() -> neighbor(from));
        return true;
    }

    private Sheet neighbor(Sheet of) {
        Sheet other = of instanceof Center ? new Panel(this, controls)
                : new Center(this, controls);
        return other;
    }

    /** Dipanggil setelah panel diam agar pembuatannya tidak mengganggu gerakan. */
    private void prepareNeighbor() {
        Deck target = deck;
        if (target == null) return;
        target.postDelayed(() -> {
            if (deck != target || closing || target.paging() || target.prepared()) return;
            target.prepare(neighbor(panel));
        }, 80);
    }

    void dots(boolean visible) { if (deck != null) deck.dots(visible); }

    void page(float dx) { if (deck != null) deck.drag(dx); }

    void endPage(float velocity, boolean lifted) {
        if (deck == null) return;
        deck.release(velocity, lifted, chosen -> {
            setKeyboard(false);
            panel = chosen;
            prepareNeighbor();
        });
    }

    void stopAnimation() {
        closing = false;
        if (animator == null) return;
        animator.removeAllListeners();
        animator.cancel();
        animator = null;
    }

    private void animateTo(float target, Runnable end) {
        stopAnimation();
        animator = ValueAnimator.ofFloat(panel.progress(), target);
        animator.setDuration(target > 0 ? 380 : 220);
        animator.setInterpolator(target > 0
                ? new android.view.animation.PathInterpolator(0.2f, 0.9f, 0.25f, 1.04f)
                : new DecelerateInterpolator(1.4f));
        animator.addUpdateListener(a -> drag((float) a.getAnimatedValue()));
        if (end != null) {
            animator.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) { end.run(); }
            });
        }
        animator.start();
    }

    void openFully() {
        if (panel == null) return;
        closing = false;
        animateTo(1, this::prepareNeighbor);
    }

    void closePanel() {
        if (panel == null || closing) return;
        animateTo(0, this::removePanel);
        closing = true;
        iconsCovered();
    }

    private void removePanel() {
        stopAnimation();
        closing = false;
        if (panel == null) return;
        wm.removeView(deck);
        deck = null;
        panel = null;
        islandRefresh();
        iconsCovered();
    }
}

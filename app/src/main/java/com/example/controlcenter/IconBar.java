package com.example.controlcenter;

import android.accessibilityservice.AccessibilityService;
import android.app.AppOpsManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Ikon status bar bagian kanan (sinyal, Wi-Fi, baterai, dan tanda lain) diganti dengan gaya
 * control center. Ikon bawaan disembunyikan lewat pengaturan sistem "icon_blacklist", atau
 * ditutup dengan tambalan sewarna bila HP mengabaikannya.
 */
class IconBar {
    static final String ON = "barOn", BATTERY = "barBattery", COLOR = "barColor",
            BADGES = "barBadges", COVER = "barCover", X = "barX", Y = "barY", SIZE = "barSize";
    /** Pilihan warna ikon. */
    static final int AUTO = 0, WHITE = 1, BLACK = 2;
    private static final String HIDDEN = "barHidden", BEFORE = "barBefore", KEY = "icon_blacklist";
    /** Nama ikon bagian kanan di Android dan sebagian MIUI; jam dan ikon notifikasi tidak ikut. */
    private static final String[] SLOTS = {"mobile", "wifi", "airplane", "bluetooth", "hotspot",
            "battery", "alarm_clock", "zen", "volume", "mute", "vpn", "rotate", "location",
            "headset", "nfc", "cast", "data_saver", "speakerphone", "ethernet", "no_sim",
            "volte", "vowifi", "hd"};

    static boolean on(Context c) { return Prefs.is(c, ON, false); }

    static boolean insideBattery(Context c) {
        return on(c) && Prefs.of(c).getInt(BATTERY, 0) == 0;
    }

    /** Izin menulis pengaturan sistem, diberikan sekali lewat Shizuku. */
    static boolean permitted(Context c) {
        return c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == 0;
    }

    /**
     * Izin "tampil di atas aplikasi lain". Dibaca langsung dari AppOps karena
     * Settings.canDrawOverlays sering terlambat berubah.
     */
    static boolean overlayAllowed(Context c) {
        try {
            int mode = c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, android.os.Process.myUid(),
                    c.getPackageName());
            // Mode bawaan berarti belum diizinkan untuk aplikasi biasa.
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException e) {
            return Settings.canDrawOverlays(c);
        }
    }

    /** Meminta Shizuku memberi izin itu; hasilnya diperiksa ulang. */
    static void grant(Context c, java.util.function.Consumer<Boolean> done) {
        Shell.run(c, shell -> {
            int code = shell.toggle("secure", true);
            // Untuk mengenali layar penuh; kegagalannya tidak menghalangi yang lain.
            shell.toggle("overlay", true);
            return code;
        }, ok -> done.accept(permitted(c)));
    }

    private static Set<String> split(String value) {
        Set<String> out = new LinkedHashSet<>();
        if (value != null) {
            for (String s : value.split(",")) if (!s.trim().isEmpty()) out.add(s.trim());
        }
        return out;
    }

    /** Menyembunyikan ikon bawaan; false bila belum diizinkan atau ditolak sistem. */
    static boolean hideNative(Context c) {
        if (!permitted(c)) return false;
        try {
            String now = Settings.Secure.getString(c.getContentResolver(), KEY);
            Set<String> list = split(now);
            if (!Prefs.is(c, HIDDEN, false)) {
                Set<String> before = split(now);
                // Sisa dari pemasangan sebelumnya tidak dianggap pengaturan asli.
                if (before.containsAll(Arrays.asList("mobile", "wifi", "battery", "zen"))) {
                    before.removeAll(Arrays.asList(SLOTS));
                }
                // Dicatat lebih dulu supaya selalu bisa dikembalikan.
                Prefs.of(c).edit().putString(BEFORE, String.join(",", before))
                        .putBoolean(HIDDEN, true).commit();
            }
            if (list.addAll(Arrays.asList(SLOTS))) {
                Settings.Secure.putString(c.getContentResolver(), KEY, String.join(",", list));
                Log.i("ControlCenter", "ikon bawaan disembunyikan");
            }
            return true;
        } catch (RuntimeException e) {
            Log.w("ControlCenter", "ikon bawaan tidak bisa disembunyikan: " + e);
            return false;
        }
    }

    /** Mengembalikan daftar ikon seperti sebelum disembunyikan. */
    static boolean restoreNative(Context c) {
        if (!Prefs.is(c, HIDDEN, false)) return true;
        if (!permitted(c)) return false;
        try {
            String before = Prefs.of(c).getString(BEFORE, "");
            Settings.Secure.putString(c.getContentResolver(), KEY,
                    before.isEmpty() ? null : before);
            Prefs.of(c).edit().putBoolean(HIDDEN, false).commit();
            Log.i("ControlCenter", "ikon bawaan dikembalikan");
            return true;
        } catch (RuntimeException e) {
            Log.w("ControlCenter", "ikon bawaan gagal dikembalikan: " + e);
            return false;
        }
    }

    private final OverlayService service;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private BarView view;
    /** Jendela sepiksel di bawah status bar, satu-satunya yang diberi tahu layar penuh. */
    private View probe;
    private WindowManager probeWindows;
    private boolean covered;
    private long shotAt;

    private final Runnable sample = this::sample;
    /** Latar status bar diperiksa berkala untuk warna otomatis dan mode tutup. */
    private final Runnable watch = new Runnable() {
        @Override public void run() {
            sample();
            handler.postDelayed(this, 4000);
        }
    };

    IconBar(OverlayService service) {
        this.service = service;
        wm = service.getSystemService(WindowManager.class);
    }

    /** Dipasang, diperbarui, atau dilepas sesuai pengaturan. */
    void sync() {
        remove();
        if (!on(service)) {
            restoreNative(service);
            return;
        }
        hideNative(service);
        add();
    }

    void stop() {
        remove();
        restoreNative(service);
        worker.shutdownNow();
    }

    /** Panel atau animasi cas menutupi layar. */
    void covered(boolean value) {
        covered = value;
        if (view != null) view.covered(value);
        if (!value) soon();
    }

    /** Layar di belakang berganti: warnanya diperiksa lagi sebentar kemudian. */
    void soon() {
        if (view == null) return;
        handler.removeCallbacks(sample);
        handler.postDelayed(sample, 600);
        handler.postDelayed(sample, 1900);
    }

    private void add() {
        DisplayMetrics screen = new DisplayMetrics();
        Display display = service.getSystemService(DisplayManager.class)
                .getDisplay(Display.DEFAULT_DISPLAY);
        display.getRealMetrics(screen);
        float density = service.getResources().getDisplayMetrics().density;
        int id = service.getResources().getIdentifier("status_bar_height", "dimen", "android");
        int height = id > 0 ? service.getResources().getDimensionPixelSize(id)
                : Math.round(28 * density);
        // Selebar sisi kanan kamera, agar tidak menimpa kamera.
        DisplayCutout cutout = display.getCutout();
        Rect hole = cutout == null ? null : cutout.getBoundingRectTop();
        int width = Math.round(screen.widthPixels * 0.48f);
        if (hole != null && !hole.isEmpty() && hole.width() < screen.widthPixels * 0.7f) {
            width = screen.widthPixels - hole.right - Math.round(3 * density);
        }
        width = Math.max(Math.round(120 * density),
                Math.min(width, Math.round(230 * density)));
        BarView made = new BarView(service, height, width);
        WindowManager.LayoutParams p = service.params(width,
                height + Math.round(16 * density),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        p.gravity = Gravity.TOP | Gravity.RIGHT;
        try { wm.addView(made, p); }
        catch (RuntimeException e) {
            Log.w("ControlCenter", "ikon bar gagal dipasang: " + e);
            return;
        }
        view = made;
        made.covered(covered);
        made.shown = this::soon;
        addProbe(made, display);
        Log.i("ControlCenter", "ikon bar dipasang: " + width + "x" + height);
        handler.postDelayed(watch, 500);
    }

    /**
     * Jendela aksesibilitas berada di atas status bar sehingga tidak tahu apakah status bar
     * sedang disembunyikan. Pengintai ini memakai izin "tampil di atas aplikasi lain":
     * jendela selebar satu piksel yang selalu diletakkan sistem di bawah status bar, jadi
     * naik ke puncak layar ketika status bar hilang. Tanpa izin itu, ikon disembunyikan saat
     * layar mendatar saja.
     */
    @SuppressWarnings("deprecation")
    private void addProbe(BarView target, Display display) {
        if (!overlayAllowed(service)) return;
        int type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        try {
            Context context = Build.VERSION.SDK_INT >= 30
                    ? service.createDisplayContext(display).createWindowContext(type, null)
                    : service.getApplicationContext();
            View made = new View(context);
            // Setiap perpindahan atau perubahan inset langsung diperiksa.
            made.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> target.look());
            if (Build.VERSION.SDK_INT >= 30) {
                made.setOnApplyWindowInsetsListener((v, insets) -> {
                    v.post(target::look);
                    return insets;
                });
            } else {
                made.setOnSystemUiVisibilityChangeListener(flags -> target.look());
            }
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(1,
                    WindowManager.LayoutParams.MATCH_PARENT, type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT);
            p.gravity = Gravity.TOP | Gravity.LEFT;
            // Sepenuhnya tembus, agar sentuhan di bawahnya tidak pernah dihalangi.
            p.alpha = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                p.setFitInsetsTypes(WindowInsets.Type.statusBars());
                p.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            probeWindows = context.getSystemService(WindowManager.class);
            probeWindows.addView(made, p);
            probe = made;
            target.probe = made;
        } catch (RuntimeException e) {
            Log.w("ControlCenter", "pengintai layar penuh gagal dipasang: " + e);
        }
    }

    private void remove() {
        handler.removeCallbacks(watch);
        handler.removeCallbacks(sample);
        View spy = probe;
        probe = null;
        if (spy != null && spy.isAttachedToWindow()) probeWindows.removeViewImmediate(spy);
        BarView old = view;
        view = null;
        if (old != null && old.isAttachedToWindow()) wm.removeViewImmediate(old);
    }

    private void sample() {
        BarView target = view;
        if (target == null || Build.VERSION.SDK_INT < 30 || !target.needsBackdrop()
                || service.busy() || target.getWidth() == 0
                || !service.getSystemService(PowerManager.class).isInteractive()) return;
        long now = SystemClock.uptimeMillis();
        if (now - shotAt < 900 || now - Frost.shotAt() < 900) return;
        shotAt = now;
        int[] at = new int[2];
        target.getLocationOnScreen(at);
        int from = at[0], to = at[0] + target.getWidth();
        Frost.sampled();
        try {
            service.takeScreenshot(Display.DEFAULT_DISPLAY, worker,
                    new AccessibilityService.TakeScreenshotCallback() {
                @Override public void onSuccess(AccessibilityService.ScreenshotResult result) {
                    int found = 0;
                    try (HardwareBuffer buffer = result.getHardwareBuffer()) {
                        Bitmap hard = Bitmap.wrapHardwareBuffer(buffer, result.getColorSpace());
                        Bitmap full = hard.copy(Bitmap.Config.ARGB_8888, false);
                        hard.recycle();
                        found = median(full, from, to);
                        full.recycle();
                    } catch (RuntimeException | OutOfMemoryError e) {
                        Log.w("ControlCenter", "warna status bar gagal dibaca: " + e);
                    }
                    int color = found;
                    handler.post(() -> {
                        if (view == target && color != 0) target.backdrop(color);
                    });
                }

                @Override public void onFailure(int code) { }
            });
        } catch (RuntimeException e) {
            Log.w("ControlCenter", "warna status bar tidak tersedia: " + e);
        }
    }

    /**
     * Warna tengah dua baris piksel teratas. Ikon dan tambalan tidak pernah mencapai baris
     * itu, jadi yang terbaca selalu latar aplikasi di belakangnya.
     */
    private static int median(Bitmap full, int from, int to) {
        from = Math.max(0, from);
        to = Math.min(full.getWidth(), to);
        int count = Math.max(0, (to - from) / 3) * 2;
        if (count == 0) return 0;
        int[] r = new int[count], g = new int[count], b = new int[count];
        int n = 0;
        for (int y = 0; y < 2; y++) {
            for (int i = 0; i < count / 2; i++) {
                int pixel = full.getPixel(from + i * 3, y);
                r[n] = Color.red(pixel);
                g[n] = Color.green(pixel);
                b[n] = Color.blue(pixel);
                n++;
            }
        }
        Arrays.sort(r);
        Arrays.sort(g);
        Arrays.sort(b);
        return Color.rgb(r[count / 2], g[count / 2], b[count / 2]);
    }
}

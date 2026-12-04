package com.example.controlcenter;

import android.accessibilityservice.AccessibilityService;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.ComponentName;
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
 * Ikon status bar (kanan: sinyal, Wi-Fi, baterai, dan tanda lain; kiri: jam dan ikon
 * notifikasi) diganti dengan gaya control center. Ikon bawaan disembunyikan lewat pengaturan sistem "icon_blacklist", atau
 * ditutup dengan tambalan sewarna bila HP mengabaikannya.
 */
class IconBar {
    static final String ON = "barOn", BATTERY = "barBattery", COLOR = "barColor",
            BADGES = "barBadges", COVER = "barCover", X = "barX2", Y = "barY", SIZE = "barSize",
            LEFT = "barLeft", LEFT_X = "barLeftX", COVER_LEFT = "barCoverLeft";
    /** Jarak terkecil dari tepi layar dalam dp, sama di kiri dan kanan. */
    static final int EDGE = 17;
    /** Nomor penyalaan HP saat ikon bawaan disembunyikan, dan seberapa banyak. */
    private static final String QUIET = "barNoteBoot", LEVEL = "barQuiet";
    /** Yang disembunyikan lewat Shizuku: tidak ada, sisi kanan, atau kedua sisi. */
    static final int NONE = 0, RIGHT = 1, BOTH = 2;
    /** Tambalan dipakai walau Shizuku melapor berhasil, untuk HP yang mengabaikannya. */
    static final String FORCE = "barForceCover";
    /** Pilihan warna ikon. */
    static final int AUTO = 0, WHITE = 1, BLACK = 2;
    private static final String HIDDEN = "barHidden", BEFORE = "barBefore", KEY = "icon_blacklist";
    private static final String CLOCK = "clock";
    /** Nama ikon bagian kanan di Android dan sebagian MIUI. */
    private static final String[] SLOTS = {"mobile", "wifi", "airplane", "bluetooth", "hotspot",
            "battery", "alarm_clock", "zen", "volume", "mute", "vpn", "rotate", "location",
            "headset", "nfc", "cast", "data_saver", "speakerphone", "ethernet", "no_sim",
            "volte", "vowifi", "hd"};

    static boolean on(Context c) { return Prefs.is(c, ON, false); }

    static boolean insideBattery(Context c) {
        return on(c) && Prefs.of(c).getInt(BATTERY, 0) == 0;
    }

    /** Jam dan ikon notifikasi hanya bisa diganti bila notifikasinya boleh dibaca. */
    static boolean leftWanted(Context c) {
        return on(c) && Prefs.is(c, LEFT, true) && c.getSystemService(NotificationManager.class)
                .isNotificationListenerAccessGranted(
                        new ComponentName(c, MusicListener.class));
    }

    private static int boot(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
    }

    /** Yang sedang disembunyikan lewat Shizuku. Hilang saat HP dimulai ulang. */
    static int level(Context c) {
        return Prefs.of(c).getInt(QUIET, -1) == boot(c) ? Prefs.of(c).getInt(LEVEL, NONE)
                : NONE;
    }

    static boolean quieted(Context c) { return level(c) != NONE; }

    /** Yang seharusnya disembunyikan menurut pengaturan sekarang. */
    static int wanted(Context c) { return !on(c) ? NONE : leftWanted(c) ? BOTH : RIGHT; }

    /** Permintaan yang masih menunggu Shizuku; null bila tidak ada. */
    private static Integer pending;

    /**
     * Menyembunyikan atau memunculkan ikon bawaan lewat Shizuku. Hasil true bila keadaannya
     * sudah sesuai permintaan.
     */
    static void quiet(Context c, int want, java.util.function.Consumer<Boolean> done) {
        // Selagi ada permintaan yang berjalan, catatan lama belum bisa dipercaya.
        if (pending == null && want == level(c)) {
            done.accept(true);
            return;
        }
        Context app = c.getApplicationContext();
        pending = want;
        Shell.run(app, shell -> {
            // Agar ikon kita tetap tampil saat layar mendatar dan hilang saat layar penuh.
            if (want != NONE) shell.toggle("overlay", true);
            return want == RIGHT ? shell.toggle("icons_right", true)
                    : shell.toggle("icons_all", want == BOTH);
        }, ok -> {
            if (ok) {
                Prefs.of(app).edit().putInt(QUIET, want == NONE ? -1 : boot(app))
                        .putInt(LEVEL, want).commit();
                Log.i("ControlCenter", "ikon bawaan lewat Shizuku: " + want);
            }
            if (pending != null && pending == want) pending = null;
            done.accept(ok);
        });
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
                    before.remove(CLOCK);
                }
                // Dicatat lebih dulu supaya selalu bisa dikembalikan.
                Prefs.of(c).edit().putString(BEFORE, String.join(",", before))
                        .putBoolean(HIDDEN, true).commit();
            }
            boolean changed = list.addAll(Arrays.asList(SLOTS));
            if (leftWanted(c)) {
                changed |= list.add(CLOCK);
            } else if (!split(Prefs.of(c).getString(BEFORE, "")).contains(CLOCK)) {
                changed |= list.remove(CLOCK);
            }
            if (changed) {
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
    private LeftBar left;
    private boolean asking, stopped;
    private int tries;
    /** Jendela sepiksel di bawah status bar, satu-satunya yang diberi tahu layar penuh. */
    private View probe;
    private WindowManager probeWindows;
    private boolean covered;
    /** Ukuran layar saat ikon dipasang. */
    private String screenShape = "";
    private long shotAt;

    private final Runnable sample = this::sample;
    /** Latar status bar diperiksa berkala untuk warna otomatis dan mode tutup. */
    private final Runnable watch = new Runnable() {
        @Override public void run() {
            keyguard();
            // Akses notifikasi baru diberikan atau dicabut: susun ulang.
            if (leftWanted(service) != (left != null)) {
                sync();
                return;
            }
            // Shizuku bisa baru menyala belakangan, misalnya sesudah HP dimulai ulang.
            if (level(service) != wanted(service) && tries < 3 && Shell.ready()) {
                hushNative();
            }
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
            hushNative();
            return;
        }
        hideNative(service);
        tries = 0;
        add();
        hushNative();
    }

    private void hushNative() {
        if (asking) return;
        asking = true;
        int want = wanted(service);
        if (want != level(service) && Shell.ready()) tries++;
        quiet(service, want, ok -> {
            asking = false;
            if (stopped) return;
            expose();
            // Pengaturan berubah selagi menunggu Shizuku.
            if (ok && want != wanted(service)) hushNative();
        });
    }

    /** Tambalan dipakai selama ikon bawaan masih terlihat. */
    private void expose() {
        int hidden = level(service);
        if (view != null) {
            view.hushed(hidden >= RIGHT);
            // Izin layar penuh baru diberikan bersama penyembunyian ikon.
            if (probe == null) {
                addProbe(view, service.getSystemService(DisplayManager.class)
                        .getDisplay(Display.DEFAULT_DISPLAY));
            }
        }
        if (left != null) left.exposed(hidden, !permitted(service) || hidden == NONE);
    }

    /** Resolusi atau ukuran tampilan diubah: ikon harus disusun ulang. */
    void resized() {
        if (view != null && !shape().equals(screenShape)) sync();
        else soon();
    }

    @SuppressWarnings("deprecation")
    private String shape() {
        DisplayMetrics screen = new DisplayMetrics();
        service.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY)
                .getRealMetrics(screen);
        int id = service.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return screen.widthPixels + "x" + screen.heightPixels + " "
                + service.getResources().getDisplayMetrics().density + " "
                + (id > 0 ? service.getResources().getDimensionPixelSize(id) : 0);
    }

    void stop() {
        stopped = true;
        remove();
        restoreNative(service);
        quiet(service, NONE, ok -> { });
        worker.shutdownNow();
    }

    /** Layar kunci sedang tampil: sisi kiri menyingkir agar tidak menumpuk ikon bawaan. */
    private boolean locked;

    /**
     * Layar kunci punya baris status sendiri (nama operator dan ikon notifikasi). Ikon sisi
     * kiri kita disembunyikan selama terkunci dan muncul lagi sesudah dibuka.
     */
    void keyguard() {
        locked = service.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked();
        if (left == null) return;
        int want = locked ? View.INVISIBLE : View.VISIBLE;
        if (left.getVisibility() == want) return;
        left.setVisibility(want);
        Log.i("ControlCenter", "ikon kiri " + (locked ? "disembunyikan di layar kunci" : "tampil"));
        if (!locked) soon();
    }

    /** Panel atau animasi cas menutupi layar. */
    void covered(boolean value) {
        covered = value;
        if (view != null) view.covered(value);
        if (left != null) left.invalidate();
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
        // Saat mendatar, poni berada di samping: ikon digeser sejauh itu ke dalam.
        boolean sideways = screen.widthPixels > screen.heightPixels && cutout != null;
        int inLeft = sideways ? cutout.getSafeInsetLeft() : 0;
        int inRight = sideways ? cutout.getSafeInsetRight() : 0;
        BarView made = new BarView(service, height, width);
        if (!place(made, width, height, density, Gravity.RIGHT, inRight)) return;
        view = made;
        screenShape = shape();
        if (leftWanted(service)) {
            // Selebar sisi kiri kamera.
            int room = Math.round(screen.widthPixels * 0.48f);
            if (hole != null && !hole.isEmpty() && hole.width() < screen.widthPixels * 0.7f) {
                room = hole.left - Math.round(3 * density);
            }
            room = Math.max(Math.round(120 * density),
                    Math.min(room, Math.round(230 * density)));
            LeftBar other = new LeftBar(service, height, room, made);
            if (place(other, room, height, density, Gravity.LEFT, inLeft)) {
                left = other;
                made.peer = other;
                locked = service.getSystemService(android.app.KeyguardManager.class)
                        .isKeyguardLocked();
                other.setVisibility(locked ? View.INVISIBLE : View.VISIBLE);
                Log.i("ControlCenter", "sisi kiri dipasang: " + room + "x" + height);
            }
        }
        made.covered(covered);
        made.shown = this::soon;
        addProbe(made, display);
        expose();
        Log.i("ControlCenter", "ikon bar dipasang: " + width + "x" + height);
        handler.postDelayed(watch, 500);
    }

    private boolean place(View made, int width, int height, float density, int side,
            int inset) {
        WindowManager.LayoutParams p = service.params(width,
                height + Math.round(16 * density),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        p.gravity = Gravity.TOP | side;
        p.x = inset;
        try { wm.addView(made, p); }
        catch (RuntimeException e) {
            Log.w("ControlCenter", "ikon bar gagal dipasang: " + e);
            return false;
        }
        return true;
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
        OverlayService.detach(probeWindows, spy);
        BarView old = view;
        view = null;
        OverlayService.detach(wm, old);
        LeftBar other = left;
        left = null;
        OverlayService.detach(wm, other);
    }

    private void sample() {
        BarView target = view;
        LeftBar other = left;
        if (target == null || Build.VERSION.SDK_INT < 30
                || !target.needsBackdrop() && (other == null || !other.needsBackdrop())
                || service.busy() || target.getWidth() == 0
                || !service.getSystemService(PowerManager.class).isInteractive()) return;
        long now = SystemClock.uptimeMillis();
        if (now - shotAt < 900 || now - Frost.shotAt() < 900) return;
        shotAt = now;
        int[] at = new int[2];
        target.getLocationOnScreen(at);
        int from = at[0], to = at[0] + target.getWidth();
        int[] side = new int[2];
        if (other != null) other.getLocationOnScreen(side);
        int begin = side[0], end = other == null ? 0 : side[0] + other.getWidth();
        Frost.sampled();
        try {
            service.takeScreenshot(Display.DEFAULT_DISPLAY, worker,
                    new AccessibilityService.TakeScreenshotCallback() {
                @Override public void onSuccess(AccessibilityService.ScreenshotResult result) {
                    int found = 0, near = 0;
                    try (HardwareBuffer buffer = result.getHardwareBuffer()) {
                        Bitmap hard = Bitmap.wrapHardwareBuffer(buffer, result.getColorSpace());
                        Bitmap full = hard.copy(Bitmap.Config.ARGB_8888, false);
                        hard.recycle();
                        found = median(full, from, to);
                        near = median(full, begin, end);
                        full.recycle();
                    } catch (RuntimeException | OutOfMemoryError e) {
                        Log.w("ControlCenter", "warna status bar gagal dibaca: " + e);
                    }
                    int color = found, beside = near;
                    handler.post(() -> {
                        if (view == target && color != 0) target.backdrop(color);
                        if (other != null && left == other && beside != 0) {
                            other.backdrop(beside);
                        }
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

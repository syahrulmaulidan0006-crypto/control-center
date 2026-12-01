package com.example.controlcenter;

import android.Manifest;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

/**
 * Semua izin yang dipakai aplikasi, berurutan sesuai langkah penyiapan. Satu daftar ini dipakai
 * oleh penyiapan, halaman "Semua izin", dan pemeriksaan Beranda, agar tidak ada yang tertinggal.
 */
enum Need {
    SERVICE(0, R.drawable.ui_access, "Layanan aksesibilitas",
            "Panel, kapsul, popup, status bar, popup volume, kaca buram"),
    LISTENER(1, R.drawable.ui_listen, "Akses notifikasi",
            "Popup masuk, kapsul, musik, lirik, ikon notifikasi"),
    NOTIFY(1, R.drawable.ui_appnote, "Notifikasi aplikasi ini",
            "Tanda \"Control Center aktif\", tes popup, kontrol rekam"),
    BATTERY(2, R.drawable.ui_battery, "Bebas penghemat baterai",
            "Layanan tidak dimatikan sistem"),
    AUTOSTART(2, R.drawable.ui_rocket, "Mulai otomatis",
            "Hidup lagi setelah HP dimulai ulang"),
    BACKGROUND(2, R.drawable.ui_popwin, "Pop-up di latar belakang",
            "Tombol panel bisa membuka aplikasi dan jendela"),
    LOCK(2, R.drawable.ui_lock, "Gembok di aplikasi terbaru",
            "Tidak ikut terbersihkan"),
    WRITE(3, R.drawable.ui_sun, "Ubah pengaturan sistem", "Kecerahan, rotasi"),
    DND(3, R.drawable.ui_moon, "Jangan Ganggu", "Senyap, mode fokus, jadwal tidur"),
    LOCATION(3, R.drawable.ui_pin, "Lokasi", "Daftar jaringan Wi-Fi"),
    PHONE(3, R.drawable.ui_net, "Telepon", "Tulisan 4G atau 5G di status bar"),
    BLUETOOTH(3, R.drawable.ui_bt, "Perangkat sekitar", "Daftar perangkat Bluetooth"),
    MIC(3, R.drawable.ui_mic, "Mikrofon", "Rekam layar dengan suara"),
    OVERLAY(3, R.drawable.ui_layers, "Tampil di atas aplikasi",
            "Ikon kita sembunyi saat layar penuh"),
    SHIZUKU(4, R.drawable.ui_user, "Izin Shizuku",
            "Wi-Fi, data, Bluetooth, NFC, pesawat, lokasi, gelap, hotspot langsung"),
    ALL(4, R.drawable.ui_wand, "Izinkan semua",
            "Ikon status bar, hemat baterai, rekam tanpa tanya");

    /** Ditandai sendiri oleh pengguna karena aplikasi tidak bisa memeriksanya. */
    static final String MANUAL_DONE = "xiaomiDone";

    final int step, icon;
    final String title, use;

    Need(int step, int icon, String title, String use) {
        this.step = step;
        this.icon = icon;
        this.title = title;
        this.use = use;
    }

    boolean manual() { return this == AUTOSTART || this == BACKGROUND || this == LOCK; }

    boolean applies() {
        if (this == PHONE) return Build.VERSION.SDK_INT < 33;
        return this != BLUETOOTH || Build.VERSION.SDK_INT >= 31;
    }

    boolean skipped(Context c) { return Prefs.is(c, "skip_" + name(), false); }

    static boolean serviceEnabled(Context c) {
        String enabled = Settings.Secure.getString(c.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        ComponentName service = new ComponentName(c, OverlayService.class);
        return enabled != null && (enabled.contains(service.flattenToString())
                || enabled.contains(service.flattenToShortString()));
    }

    static boolean recordsSilently(Context c) {
        try {
            return c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(
                    "android:project_media", android.os.Process.myUid(), c.getPackageName())
                    == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    boolean granted(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        switch (this) {
            case SERVICE: return serviceEnabled(c);
            case LISTENER: return nm.isNotificationListenerAccessGranted(
                    new ComponentName(c, MusicListener.class));
            case NOTIFY: return nm.areNotificationsEnabled();
            case BATTERY: return c.getSystemService(PowerManager.class)
                    .isIgnoringBatteryOptimizations(c.getPackageName());
            case AUTOSTART: case BACKGROUND: case LOCK: return Prefs.is(c, MANUAL_DONE, false);
            case WRITE: return Settings.System.canWrite(c);
            case DND: return nm.isNotificationPolicyAccessGranted();
            case LOCATION: return has(c, Manifest.permission.ACCESS_FINE_LOCATION);
            case PHONE: return Build.VERSION.SDK_INT >= 33
                    || has(c, Manifest.permission.READ_PHONE_STATE);
            case BLUETOOTH: return Build.VERSION.SDK_INT < 31
                    || has(c, Manifest.permission.BLUETOOTH_CONNECT);
            case MIC: return has(c, Manifest.permission.RECORD_AUDIO);
            case OVERLAY: return IconBar.overlayAllowed(c);
            case SHIZUKU: return Shell.ready();
            default: return IconBar.permitted(c) && IconBar.overlayAllowed(c)
                    && recordsSilently(c);
        }
    }

    private static boolean has(Context c, String permission) {
        return c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }
}

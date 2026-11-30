package com.example.controlcenter;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

/**
 * Pengaturan yang dibaca oleh layar pengaturan dan layanan (beda proses). Berkasnya hanya
 * dipegang proses layanan; halaman aplikasi membaca dan menulis lewat {@link PrefsProvider}.
 * Dua proses yang membuka berkas yang sama dapat saling menimpa sampai semua pengaturan hilang.
 */
final class Prefs {
    static SharedPreferences of(Context c) {
        return c.getPackageName().equals(Application.getProcessName()) ? file(c)
                : new RemotePrefs(c.getContentResolver());
    }

    /** Berkas aslinya; hanya boleh dipanggil di proses layanan. */
    static SharedPreferences file(Context c) {
        return c.getSharedPreferences("cc", Context.MODE_PRIVATE);
    }

    static boolean is(Context c, String key, boolean fallback) {
        return of(c).getBoolean(key, fallback);
    }

    static Set<String> blocked(Context c) {
        return new HashSet<>(of(c).getStringSet("blocked", new HashSet<>()));
    }
}

package com.example.controlcenter;

import android.content.Context;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Catatan hasil popup terakhir, untuk ditampilkan di halaman status. */
final class Diag {
    static String read(Context c) {
        return Prefs.of(c).getString("diagPopup", "belum ada notifikasi yang diterima");
    }

    static void popup(Context c, String result) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        Prefs.of(c).edit().putString("diagPopup", time + " " + result).commit();
    }
}

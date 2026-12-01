package com.example.controlcenter;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.SystemClock;
import android.util.Log;

/** Nama jaringan Wi-Fi yang sedang tersambung, bila boleh diketahui. */
final class WifiName {
    private final Context context;
    private final Runnable changed;
    private String fromShell, logged = "";
    private long askedAt;

    WifiName(Context context, Runnable changed) {
        this.context = context;
        this.changed = changed;
    }

    /** null bila tidak tersambung atau namanya tidak bisa dibaca. */
    String get() {
        String name = direct();
        // Android menyamarkan nama bila izin lokasi kurang: tanyakan lewat Shizuku.
        if (name == null) {
            long now = SystemClock.uptimeMillis();
            if ((askedAt == 0 || now - askedAt > 4000) && Shell.ready()) {
                askedAt = now;
                String[] answer = {null};
                Shell.run(context, shell -> {
                    answer[0] = shell.wifiName();
                    return 0;
                }, ok -> {
                    String next = answer[0] == null || answer[0].isEmpty() ? null : answer[0];
                    if (java.util.Objects.equals(next, fromShell)) return;
                    fromShell = next;
                    changed.run();
                });
            }
            name = fromShell;
        }
        String now = String.valueOf(name);
        if (!now.equals(logged)) {
            logged = now;
            Log.i("ControlCenter", "nama Wi-Fi: " + now);
        }
        return name;
    }

    @SuppressWarnings("deprecation")
    private String direct() {
        try {
            String name = context.getApplicationContext().getSystemService(WifiManager.class)
                    .getConnectionInfo().getSSID();
            if (name == null || name.startsWith("<")) return null;
            if (name.length() > 1 && name.startsWith("\"") && name.endsWith("\"")) {
                name = name.substring(1, name.length() - 1);
            }
            return name.isEmpty() || name.startsWith("0x") ? null : name;
        } catch (RuntimeException e) {
            return null;
        }
    }
}

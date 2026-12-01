package com.example.controlcenter;

import java.util.concurrent.TimeUnit;

/**
 * Berjalan lewat Shizuku dengan hak shell. Hanya menerima perintah tetap di bawah,
 * bukan perintah bebas.
 */
public class ShellService extends IShell.Stub {
    public ShellService() { }

    @Override public void destroy() { System.exit(0); }

    @Override public int toggle(String target, boolean on) {
        String word = on ? "enable" : "disable";
        switch (target) {
            case "headsup":
                return exec("settings", "put", "global", "heads_up_notifications_enabled",
                        on ? "1" : "0");
            case "record_consent":
                // Izin merekam layar tanpa jendela persetujuan, hanya untuk aplikasi ini.
                return exec("appops", "set", "com.example.controlcenter", "PROJECT_MEDIA",
                        on ? "allow" : "default");
            case "secure":
                // Izin menulis pengaturan sistem, hanya untuk aplikasi ini.
                return exec("pm", on ? "grant" : "revoke", "com.example.controlcenter",
                        "android.permission.WRITE_SECURE_SETTINGS");
            // Ikon bawaan di status bar; kembali sendiri saat HP dimulai ulang.
            case "icons_right":
                // Sinyal, Wi-Fi, dan baterai saja.
                return exec("cmd", "statusbar", "send-disable-flag",
                        on ? "system-icons" : "none");
            case "icons_all":
                // Ditambah jam dan ikon notifikasi.
                return on ? exec("cmd", "statusbar", "send-disable-flag", "system-icons",
                        "clock", "notification-icons")
                        : exec("cmd", "statusbar", "send-disable-flag", "none");
            case "overlay":
                return exec("appops", "set", "com.example.controlcenter",
                        "SYSTEM_ALERT_WINDOW", on ? "allow" : "default");
            case "battery":
                String value = on ? "1" : "0";
                int done = exec("settings", "put", "global", "low_power", value);
                if (!on) exec("settings", "put", "global", "low_power_sticky", "0");
                if ("xiaomi".equalsIgnoreCase(android.os.Build.MANUFACTURER)) {
                    exec("settings", "put", "system", "POWER_SAVE_MODE_OPEN", value);
                }
                return done;
            case "wifi": return exec("svc", "wifi", word);
            case "data": return exec("svc", "data", word);
            case "nfc": return exec("svc", "nfc", word);
            case "bluetooth":
                int code = exec("cmd", "bluetooth_manager", word);
                return code == 0 ? 0 : exec("svc", "bluetooth", word);
            case "airplane": return exec("cmd", "connectivity", "airplane-mode", word);
            case "location":
                return exec("cmd", "location", "set-location-enabled", String.valueOf(on));
            case "dark": return exec("cmd", "uimode", "night", on ? "yes" : "no");
            default: return -1;
        }
    }

    @Override public int hotspot(boolean on, String ssid, String password) {
        return on ? exec("cmd", "wifi", "start-softap", ssid, "wpa2", password)
                : exec("cmd", "wifi", "stop-softap");
    }

    @Override public int connectWifi(String ssid, String security, String password) {
        if ("open".equals(security)) {
            return exec("cmd", "wifi", "connect-network", ssid, "open");
        }
        if (!"wpa2".equals(security) && !"wpa3".equals(security)) return -1;
        return exec("cmd", "wifi", "connect-network", ssid, security, password);
    }

    /** Hanya nama jaringan yang tersambung, dari keluaran perintah tetap. */
    @Override public String wifiName() {
        try {
            Process p = new ProcessBuilder("cmd", "wifi", "status")
                    .redirectErrorStream(true).start();
            String found = "";
            try (java.io.BufferedReader out = new java.io.BufferedReader(
                    new java.io.InputStreamReader(p.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = out.readLine()) != null) {
                    String mark = "Wifi is connected to \"";
                    int from = line.indexOf(mark), to = line.lastIndexOf('"');
                    if (from >= 0 && to > from + mark.length() && found.isEmpty()) {
                        found = line.substring(from + mark.length(), to);
                    }
                }
            }
            if (!p.waitFor(8, TimeUnit.SECONDS)) p.destroy();
            return found;
        } catch (Exception e) {
            return "";
        }
    }

    /** Argumen dikirim terpisah sehingga tidak ditafsirkan oleh shell. */
    private int exec(String... command) {
        try {
            Process p = new ProcessBuilder(command)
                    .redirectOutput(new java.io.File("/dev/null"))
                    .redirectErrorStream(true).start();
            if (!p.waitFor(8, TimeUnit.SECONDS)) { p.destroy(); return -1; }
            return p.exitValue();
        } catch (Exception e) {
            return -1;
        }
    }
}

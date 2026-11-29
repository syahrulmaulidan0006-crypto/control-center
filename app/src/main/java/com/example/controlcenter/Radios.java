package com.example.controlcenter;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.WifiManager;
import android.util.Log;
import java.net.NetworkInterface;
import java.util.Collections;

/** Keadaan hotspot dan Bluetooth yang tidak disediakan langsung oleh Android. */
final class Radios {
    static final String AP_CHANGED = "android.net.wifi.WIFI_AP_STATE_CHANGED";
    private static String lastWay = "";

    /** Mencoba tiga cara, karena tiap HP membatasi cara yang berbeda. */
    static boolean hotspot(Context c) {
        try {
            WifiManager wifi = c.getApplicationContext().getSystemService(WifiManager.class);
            Object on = WifiManager.class.getMethod("isWifiApEnabled").invoke(wifi);
            return said("sistem", (Boolean) on);
        } catch (Throwable ignored) { }
        try {
            Intent last = c.getApplicationContext()
                    .registerReceiver(null, new IntentFilter(AP_CHANGED));
            if (last != null) {
                // 13 berarti titik akses menyala.
                return said("siaran", last.getIntExtra("wifi_state", 11) == 13);
            }
        } catch (Throwable ignored) { }
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                String name = n.getName();
                if ((name.startsWith("ap") || name.startsWith("swlan")
                        || name.startsWith("softap")) && n.isUp()
                        && n.getInetAddresses().hasMoreElements()) {
                    return said("antarmuka", true);
                }
            }
        } catch (Throwable ignored) { }
        return said("antarmuka", false);
    }

    private static boolean said(String way, boolean on) {
        String now = way + " " + on;
        if (!now.equals(lastWay)) {
            lastWay = now;
            Log.i("ControlCenter", "hotspot lewat " + now);
        }
        return on;
    }

    /** Ada perangkat suara yang tersambung; false bila izinnya belum diberikan. */
    static boolean bluetoothConnected(Context c) {
        try {
            BluetoothAdapter a = c.getSystemService(BluetoothManager.class).getAdapter();
            return a != null && (a.getProfileConnectionState(BluetoothProfile.A2DP)
                    == BluetoothProfile.STATE_CONNECTED
                    || a.getProfileConnectionState(BluetoothProfile.HEADSET)
                    == BluetoothProfile.STATE_CONNECTED);
        } catch (Throwable e) {
            return false;
        }
    }
}

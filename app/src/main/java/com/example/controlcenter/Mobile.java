package com.example.controlcenter;

import android.content.Context;
import android.os.Build;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyDisplayInfo;
import android.telephony.TelephonyManager;
import android.util.Log;

/** Tulisan jenis jaringan data seluler (5G, 4G, ...), hanya selagi datanya menyala. */
final class Mobile {
    /** Android melaporkan 5G yang menumpang jaringan 4G lewat info tampilan ini. */
    private static volatile boolean nrOver4g;
    private static boolean watching;
    private static String logged = "-";

    /** Kosong bila data mati, mode pesawat, atau jenisnya tidak boleh dibaca. */
    static String label(Context c, TelephonyManager phone, boolean airplane) {
        String out = "";
        try {
            if (!airplane && phone.isDataEnabled()) {
                if (Build.VERSION.SDK_INT >= 31) watch(c, phone);
                out = name(phone.getDataNetworkType());
            }
        } catch (RuntimeException e) {
            // Izin Telepon belum diberikan: tulisannya tidak ditampilkan.
            out = "";
        }
        if (!out.equals(logged)) {
            logged = out;
            Log.i("ControlCenter", "jaringan data: " + (out.isEmpty() ? "tidak ada" : out));
        }
        return out;
    }

    private static String name(int type) {
        switch (type) {
            case TelephonyManager.NETWORK_TYPE_NR: return "5G";
            // 19: gabungan beberapa pita 4G.
            case TelephonyManager.NETWORK_TYPE_LTE: case 19: return nrOver4g ? "5G" : "4G";
            case TelephonyManager.NETWORK_TYPE_UMTS: case TelephonyManager.NETWORK_TYPE_HSDPA:
            case TelephonyManager.NETWORK_TYPE_HSUPA: case TelephonyManager.NETWORK_TYPE_HSPA:
            case TelephonyManager.NETWORK_TYPE_HSPAP: case TelephonyManager.NETWORK_TYPE_EVDO_0:
            case TelephonyManager.NETWORK_TYPE_EVDO_A:
            case TelephonyManager.NETWORK_TYPE_EVDO_B:
            case TelephonyManager.NETWORK_TYPE_EHRPD:
            case TelephonyManager.NETWORK_TYPE_TD_SCDMA: return "3G";
            case TelephonyManager.NETWORK_TYPE_GPRS: case TelephonyManager.NETWORK_TYPE_EDGE:
            case TelephonyManager.NETWORK_TYPE_CDMA: case TelephonyManager.NETWORK_TYPE_1xRTT:
            case TelephonyManager.NETWORK_TYPE_GSM: return "2G";
            default: return "";
        }
    }

    private static void watch(Context c, TelephonyManager phone) {
        if (watching || Build.VERSION.SDK_INT < 31) return;
        watching = true;
        try {
            phone.registerTelephonyCallback(c.getApplicationContext().getMainExecutor(),
                    new Listener());
        } catch (RuntimeException e) {
            Log.w("ControlCenter", "info 5G tidak tersedia: " + e);
        }
    }

    @android.annotation.TargetApi(31)
    private static final class Listener extends TelephonyCallback
            implements TelephonyCallback.DisplayInfoListener {
        @Override public void onDisplayInfoChanged(TelephonyDisplayInfo info) {
            int over = info.getOverrideNetworkType();
            // 3, 4, 5: NR non-mandiri, gelombang milimeter, dan 5G lanjutan.
            nrOver4g = over == 3 || over == 4 || over == 5;
        }
    }
}

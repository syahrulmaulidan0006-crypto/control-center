package com.example.controlcenter;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Pintu bagi halaman aplikasi ke pengaturan yang dipegang proses layanan. */
public class PrefsProvider extends ContentProvider {
    static final Uri URI = Uri.parse("content://com.example.controlcenter.prefs");
    static final String READ = "baca", WRITE = "tulis", MAP = "isi", CLEAR = "kosongkan";

    @Override public boolean onCreate() { return true; }

    @SuppressWarnings("unchecked")
    @Override public Bundle call(String method, String arg, Bundle extras) {
        SharedPreferences prefs = Prefs.file(getContext());
        Bundle out = new Bundle();
        if (READ.equals(method)) {
            out.putSerializable(MAP, new HashMap<String, Object>(prefs.getAll()));
        } else if (WRITE.equals(method) && extras != null) {
            SharedPreferences.Editor e = prefs.edit();
            if (extras.getBoolean(CLEAR)) e.clear();
            Map<String, Object> changes = (Map<String, Object>) extras.getSerializable(MAP);
            for (Map.Entry<String, Object> one : changes.entrySet()) {
                String key = one.getKey();
                Object v = one.getValue();
                if (v == null) e.remove(key);
                else if (v instanceof Boolean) e.putBoolean(key, (Boolean) v);
                else if (v instanceof Integer) e.putInt(key, (Integer) v);
                else if (v instanceof Long) e.putLong(key, (Long) v);
                else if (v instanceof Float) e.putFloat(key, (Float) v);
                else if (v instanceof String) e.putString(key, (String) v);
                else e.putStringSet(key, (Set<String>) v);
            }
            out.putBoolean(WRITE, e.commit());
        }
        return out;
    }

    // Tidak dipakai: hanya call() yang dilayani.
    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) {
        return null;
    }

    @Override public String getType(Uri uri) { return null; }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }

    @Override public int delete(Uri uri, String s, String[] a) { return 0; }

    @Override public int update(Uri uri, ContentValues values, String s, String[] a) { return 0; }
}

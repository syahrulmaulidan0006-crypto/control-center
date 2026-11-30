package com.example.controlcenter;

import android.content.ContentResolver;
import android.content.SharedPreferences;
import android.os.Bundle;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Pengaturan dilihat dari proses lain: dibaca sekali saat dibuat, ditulis sekaligus. */
final class RemotePrefs implements SharedPreferences {
    private final ContentResolver resolver;
    private final Map<String, Object> values;

    @SuppressWarnings("unchecked")
    RemotePrefs(ContentResolver resolver) {
        this.resolver = resolver;
        Bundle b = resolver.call(PrefsProvider.URI, PrefsProvider.READ, null, null);
        values = (Map<String, Object>) b.getSerializable(PrefsProvider.MAP);
    }

    private <T> T get(String key, T fallback, Class<T> type) {
        Object v = values.get(key);
        return v == null ? fallback : type.cast(v);
    }

    @Override public Map<String, ?> getAll() { return new HashMap<>(values); }

    @Override public String getString(String key, String fallback) {
        return get(key, fallback, String.class);
    }

    @SuppressWarnings("unchecked")
    @Override public Set<String> getStringSet(String key, Set<String> fallback) {
        Object v = values.get(key);
        return v == null ? fallback : (Set<String>) v;
    }

    @Override public int getInt(String key, int fallback) {
        return get(key, fallback, Integer.class);
    }

    @Override public long getLong(String key, long fallback) {
        return get(key, fallback, Long.class);
    }

    @Override public float getFloat(String key, float fallback) {
        return get(key, fallback, Float.class);
    }

    @Override public boolean getBoolean(String key, boolean fallback) {
        return get(key, fallback, Boolean.class);
    }

    @Override public boolean contains(String key) { return values.containsKey(key); }

    @Override public void registerOnSharedPreferenceChangeListener(
            OnSharedPreferenceChangeListener listener) {
        throw new UnsupportedOperationException();
    }

    @Override public void unregisterOnSharedPreferenceChangeListener(
            OnSharedPreferenceChangeListener listener) {
        throw new UnsupportedOperationException();
    }

    @Override public Editor edit() { return new Changes(); }

    private final class Changes implements Editor {
        /** Nilai null berarti dihapus. */
        private final HashMap<String, Object> changes = new HashMap<>();
        private boolean clear;

        private Editor set(String key, Object value) {
            changes.put(key, value);
            return this;
        }

        @Override public Editor putString(String key, String v) { return set(key, v); }

        @Override public Editor putStringSet(String key, Set<String> v) {
            return set(key, v == null ? null : new HashSet<>(v));
        }

        @Override public Editor putInt(String key, int v) { return set(key, v); }

        @Override public Editor putLong(String key, long v) { return set(key, v); }

        @Override public Editor putFloat(String key, float v) { return set(key, v); }

        @Override public Editor putBoolean(String key, boolean v) { return set(key, v); }

        @Override public Editor remove(String key) { return set(key, null); }

        @Override public Editor clear() {
            clear = true;
            return this;
        }

        @Override public boolean commit() {
            Bundle extras = new Bundle();
            extras.putSerializable(PrefsProvider.MAP, changes);
            extras.putBoolean(PrefsProvider.CLEAR, clear);
            boolean ok = resolver.call(PrefsProvider.URI, PrefsProvider.WRITE, null, extras)
                    .getBoolean(PrefsProvider.WRITE);
            if (clear) values.clear();
            for (Map.Entry<String, Object> one : changes.entrySet()) {
                if (one.getValue() == null) values.remove(one.getKey());
                else values.put(one.getKey(), one.getValue());
            }
            return ok;
        }

        @Override public void apply() { commit(); }
    }
}

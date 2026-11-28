package com.example.controlcenter;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lirik bersinkron dari LRCLIB (lrclib.net). Hanya berjalan bila sakelar lirik dinyalakan;
 * yang dikirim hanya judul lagu, nama penyanyi, nama album, dan panjang lagu.
 */
final class Lyrics {
    static final String KEY = "lyrics";

    /** Satu baris lirik dan detik mulainya. */
    static class Line {
        final float at;
        final String text;

        Line(float at, String text) {
            this.at = at;
            this.text = text;
        }
    }

    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Map<String, List<Line>> cache = new LinkedHashMap<String, List<Line>>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, List<Line>> eldest) {
            return size() > 24;
        }
    };
    private static final Map<String, Long> pending = new java.util.HashMap<>();
    private static final Pattern STAMP = Pattern.compile("\\[(\\d{1,3}):(\\d{2}(?:[.:]\\d{1,3})?)]");
    private static final Pattern NOISE = Pattern.compile(
            "(?i)\\s*[(\\[][^)\\]]*(official|video|audio|lyric|lirik|visuali[sz]er|\\bmv\\b)"
                    + "[^)\\]]*[)\\]]");

    /**
     * Lirik lagu ini bila sudah ada. Bila belum, diambil di latar belakang dan sementara itu
     * dikembalikan daftar kosong. Hanya dipanggil dari utas utama.
     */
    static List<Line> of(Context c, String title, String artist, String album, long millis) {
        if (!Prefs.is(c, KEY, false) || title.isEmpty()) return java.util.Collections.emptyList();
        String key = title + "\n" + artist + "\n" + millis / 1000;
        List<Line> found = cache.get(key);
        if (found != null) return found;
        Long asked = pending.get(key);
        long now = android.os.SystemClock.elapsedRealtime();
        // Gagal tersambung dicoba lagi paling cepat setengah menit kemudian.
        if (asked == null || now - asked > 30000) {
            pending.put(key, now);
            worker.execute(() -> {
                List<Line> got = fetch(title, artist, album, millis / 1000);
                if (got == null) return;
                main.post(() -> {
                    cache.put(key, got);
                    pending.remove(key);
                    android.util.Log.i("ControlCenter", "lirik: " + got.size() + " baris");
                });
            });
        }
        return java.util.Collections.emptyList();
    }

    /** Daftar baris, daftar kosong bila memang tidak ada, atau null bila gagal tersambung. */
    private static List<Line> fetch(String title, String artist, String album, long seconds) {
        String song = NOISE.matcher(title).replaceAll("").trim();
        String by = artist.replaceAll("(?i)\\s*-\\s*topic$", "").trim();
        int dash = song.indexOf(" - ");
        if (by.isEmpty() && dash > 0) {
            by = song.substring(0, dash).trim();
            song = song.substring(dash + 3).trim();
        }
        if (song.isEmpty() || by.isEmpty()) return new ArrayList<>();
        try {
            Uri.Builder exact = Uri.parse("https://lrclib.net/api/get").buildUpon()
                    .appendQueryParameter("track_name", song)
                    .appendQueryParameter("artist_name", by);
            if (!album.isEmpty()) exact.appendQueryParameter("album_name", album);
            if (seconds > 0) exact.appendQueryParameter("duration", String.valueOf(seconds));
            String body = read(exact.build().toString());
            if (body != null) {
                List<Line> lines = parse(new JSONObject(body));
                if (!lines.isEmpty()) return lines;
            }
            body = read(Uri.parse("https://lrclib.net/api/search").buildUpon()
                    .appendQueryParameter("track_name", song)
                    .appendQueryParameter("artist_name", by).build().toString());
            if (body == null) return new ArrayList<>();
            JSONArray all = new JSONArray(body);
            List<Line> best = new ArrayList<>();
            double closest = Double.MAX_VALUE;
            for (int i = 0; i < all.length(); i++) {
                JSONObject one = all.getJSONObject(i);
                double gap = seconds > 0 ? Math.abs(one.optDouble("duration", 0) - seconds) : i;
                // Versi dengan panjang jauh berbeda tidak akan sinkron.
                if (gap >= closest || seconds > 0 && gap > 4) continue;
                List<Line> lines = parse(one);
                if (lines.isEmpty()) continue;
                best = lines;
                closest = gap;
            }
            return best;
        } catch (Exception e) {
            android.util.Log.i("ControlCenter", "lirik gagal diambil: " + e);
            return null;
        }
    }

    /** Isi jawaban, null bila tidak ditemukan. */
    private static String read(String address) throws java.io.IOException {
        HttpURLConnection link = (HttpURLConnection) new URL(address).openConnection();
        link.setConnectTimeout(8000);
        link.setReadTimeout(8000);
        link.setRequestProperty("User-Agent", "ControlCenter/28 "
                + "(https://github.com/syahrulmaulidan0006-crypto/control-center)");
        try {
            int code = link.getResponseCode();
            if (code >= 400 && code < 500) return null;
            if (code != 200) throw new java.io.IOException("kode " + code);
            try (InputStream in = link.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] part = new byte[8192];
                for (int n; (n = in.read(part)) > 0 && out.size() < 1_000_000; ) {
                    out.write(part, 0, n);
                }
                return out.toString("UTF-8");
            }
        } finally {
            link.disconnect();
        }
    }

    private static List<Line> parse(JSONObject song) {
        List<Line> out = new ArrayList<>();
        if (song.isNull("syncedLyrics")) return out;
        for (String row : song.optString("syncedLyrics").split("\n")) {
            Matcher m = STAMP.matcher(row);
            if (!m.find() || m.start() != 0) continue;
            float at = Integer.parseInt(m.group(1)) * 60
                    + Float.parseFloat(m.group(2).replace(':', '.'));
            String text = STAMP.matcher(row).replaceAll("").trim();
            out.add(new Line(at, text.isEmpty() ? "♪" : text));
        }
        java.util.Collections.sort(out, (a, b) -> Float.compare(a.at, b.at));
        return out;
    }
}

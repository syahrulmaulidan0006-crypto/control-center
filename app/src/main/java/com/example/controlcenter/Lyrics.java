package com.example.controlcenter;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lirik dari LRCLIB (lrclib.net). Yang dikirim hanya judul lagu, nama penyanyi, nama album, dan
 * panjang lagu; bisa dimatikan di pengaturan. Judul dari aplikasi musik sering membawa tambahan
 * ("Official Video", "feat."), jadi dicari dengan beberapa bentuk.
 */
final class Lyrics {
    static final String KEY = "lyrics", SHIFT = "lyricsShift";
    static final int OFF = 0, SEARCHING = 1, SYNCED = 2, PLAIN = 3, MISSING = 4, FAILED = 5;

    /** Satu baris lirik dan detik mulainya. */
    static class Line {
        final float at;
        final String text;

        Line(float at, String text) {
            this.at = at;
            this.text = text;
        }
    }

    static class Result {
        final int state;
        final List<Line> lines;

        Result(int state, List<Line> lines) {
            this.state = state;
            this.lines = lines;
        }

        private static Result only(int state) {
            return new Result(state, Collections.<Line>emptyList());
        }
    }

    private static final ExecutorService worker = Executors.newFixedThreadPool(2);
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Map<String, Result> cache = new LinkedHashMap<String, Result>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Result> eldest) {
            return size() > 24;
        }
    };
    /** Sejak kapan tiap lagu dicari. */
    private static final Map<String, Long> pending = new java.util.HashMap<>();
    private static final Pattern STAMP = Pattern.compile("\\[(\\d{1,3}):(\\d{2}(?:[.:]\\d{1,3})?)]");
    private static final Pattern NOISE = Pattern.compile(
            "(?i)\\s*[(\\[【][^)\\]】]*(official|video|audio|lyric|lirik|visuali[sz]er|\\bmv\\b|"
                    + "\\bhd\\b|\\bhq\\b|remaster|feat\\.?|\\bft\\.?)[^)\\]】]*[)\\]】]");
    private static final Pattern TAIL = Pattern.compile(
            "(?i)(\\s*\\|.*$)|(\\s+(feat\\.?|ft\\.)\\s.*$)|(\\s*-?\\s*(official\\s+)?"
                    + "(music\\s+video|lyrics?\\s*video|official\\s+(video|audio)|lyrics|lirik"
                    + "(\\s+lagu)?)\\s*$)");

    private static String key(String title, String artist, long millis) {
        return title + "\n" + artist + "\n" + millis / 1000;
    }

    /**
     * Keadaan lirik lagu ini. Bila belum ada, diambil di latar belakang dan sementara itu
     * keadaannya "mencari". Hanya dipanggil dari utas utama.
     */
    static Result of(Context c, String title, String artist, String album, long millis) {
        if (!Prefs.is(c, KEY, true)) return Result.only(OFF);
        if (title.isEmpty()) return Result.only(MISSING);
        String key = key(title, artist, millis);
        Result found = cache.get(key);
        Long asked = pending.get(key);
        long now = SystemClock.elapsedRealtime();
        // Gagal tersambung dicoba lagi sendiri setelah setengah menit.
        boolean again = found != null && found.state == FAILED
                && (asked == null || now - asked > 30000);
        if (found == null && asked == null || again) {
            pending.put(key, now);
            cache.remove(key);
            found = null;
            worker.execute(() -> {
                Result got = fetch(title, artist, album, millis / 1000);
                main.post(() -> {
                    cache.put(key, got);
                    if (got.state != FAILED) pending.remove(key);
                    android.util.Log.i("ControlCenter", "lirik: " + got.lines.size()
                            + " baris, keadaan " + got.state);
                });
            });
        }
        if (found == null) return Result.only(SEARCHING);
        float shift = (Prefs.of(c).getInt(SHIFT, 10) - 10) * 0.5f;
        if (shift == 0 || found.state != SYNCED) return found;
        // Nilai positif membuat lirik muncul lebih cepat.
        List<Line> moved = new ArrayList<>(found.lines.size());
        for (Line l : found.lines) moved.add(new Line(l.at - shift, l.text));
        return new Result(SYNCED, moved);
    }

    /** Lupakan hasil lagu ini supaya dicari lagi. */
    static void forget(String title, String artist, long millis) {
        String key = key(title, artist, millis);
        cache.remove(key);
        pending.remove(key);
    }

    private static String clean(String title) {
        String s = NOISE.matcher(title).replaceAll("");
        for (int i = 0; i < 2; i++) s = TAIL.matcher(s).replaceAll("");
        return s.replace('“', '"').replace('”', '"').replaceAll("^\"|\"$", "").trim();
    }

    /** Huruf kecil tanpa aksen dan tanda baca, untuk membandingkan. */
    private static String plainName(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private static boolean sameTitle(String a, String b) {
        String x = plainName(clean(a)), y = plainName(b);
        if (x.isEmpty() || y.isEmpty()) return false;
        return x.equals(y) || (" " + x + " ").contains(" " + y + " ")
                || (" " + y + " ").contains(" " + x + " ");
    }

    private static boolean sameArtist(String a, String b) {
        String x = plainName(a).replace(" ", ""), y = plainName(b).replace(" ", "");
        if (x.isEmpty() || y.isEmpty()) return false;
        return x.contains(y) || y.contains(x);
    }

    /** Bentuk-bentuk {judul, penyanyi} yang mungkin. */
    private static List<String[]> guesses(String title, String artist) {
        String song = clean(title);
        String by = artist.replaceAll("(?i)\\s*-\\s*topic$", "").replaceAll("(?i)vevo$", "")
                .replaceAll("(?i)\\s*official$", "").trim();
        String first = by.split("(?i)\\s*(,|&|;|/|\\sx\\s|\\sfeat\\.?\\s|\\sft\\.?\\s)\\s*")[0]
                .trim();
        List<String[]> out = new ArrayList<>();
        int dash = song.indexOf(" - ");
        if (dash > 0) {
            String left = song.substring(0, dash).trim(), right = song.substring(dash + 3).trim();
            if (by.isEmpty() || sameArtist(left, first)) out.add(new String[]{right, left});
            else if (sameArtist(right, first)) out.add(new String[]{left, right});
            else {
                out.add(new String[]{song, first});
                out.add(new String[]{right, left});
            }
        } else {
            out.add(new String[]{song, first});
        }
        if (!by.equals(first) && dash < 0) out.add(new String[]{song, by});
        return out;
    }

    private static Result fetch(String title, String artist, String album, long seconds) {
        List<String[]> guesses = guesses(title, artist);
        Pick pick = new Pick(seconds);
        try {
            String[] best = guesses.get(0);
            if (!best[0].isEmpty() && !best[1].isEmpty()) {
                Uri.Builder exact = Uri.parse("https://lrclib.net/api/get").buildUpon()
                        .appendQueryParameter("track_name", best[0])
                        .appendQueryParameter("artist_name", best[1]);
                if (!album.isEmpty()) exact.appendQueryParameter("album_name", album);
                if (seconds > 0) exact.appendQueryParameter("duration", String.valueOf(seconds));
                String body = read(exact.build().toString());
                if (body != null) pick.offer(new JSONObject(body));
            }
            Set<String> queries = new LinkedHashSet<>();
            for (String[] g : guesses) {
                if (g[0].isEmpty() || g[1].isEmpty()) continue;
                queries.add(search().appendQueryParameter("track_name", g[0])
                        .appendQueryParameter("artist_name", g[1]).build().toString());
            }
            for (String[] g : guesses) {
                if (g[0].isEmpty()) continue;
                queries.add(search().appendQueryParameter("q", (g[0] + " " + g[1]).trim())
                        .build().toString());
            }
            if (!guesses.get(0)[0].isEmpty()) {
                queries.add(search().appendQueryParameter("track_name", guesses.get(0)[0])
                        .build().toString());
            }
            for (String address : queries) {
                if (pick.synced != null) break;
                String body = read(address);
                if (body == null) continue;
                JSONArray all = new JSONArray(body);
                for (int i = 0; i < all.length(); i++) {
                    JSONObject one = all.getJSONObject(i);
                    if (matches(one, guesses, seconds)) pick.offer(one);
                }
            }
        } catch (Exception e) {
            android.util.Log.i("ControlCenter", "lirik gagal diambil: " + e);
            if (pick.synced == null) return Result.only(FAILED);
        }
        if (pick.synced != null) return new Result(SYNCED, pick.synced);
        if (pick.plain != null) return new Result(PLAIN, pick.plain);
        return Result.only(MISSING);
    }

    private static Uri.Builder search() {
        return Uri.parse("https://lrclib.net/api/search").buildUpon();
    }

    /** Hasil pencarian harus lagu yang sama, bukan sekadar mirip. */
    private static boolean matches(JSONObject one, List<String[]> guesses, long seconds) {
        String name = one.optString("trackName"), singer = one.optString("artistName");
        double gap = seconds > 0 ? Math.abs(one.optDouble("duration", 0) - seconds) : 99;
        for (String[] g : guesses) {
            if (!sameTitle(name, g[0])) continue;
            if (sameArtist(singer, g[1])) return true;
            // Nama penyanyi tidak cocok (misalnya nama kanal): panjangnya harus sama persis.
            if (gap <= 2 && plainName(clean(name)).equals(plainName(g[0]))) return true;
        }
        return false;
    }

    /** Memilih versi yang panjangnya paling dekat; hanya itu yang akan sinkron. */
    private static final class Pick {
        private final long seconds;
        private double syncedGap = Double.MAX_VALUE, plainGap = Double.MAX_VALUE;
        List<Line> synced, plain;

        Pick(long seconds) { this.seconds = seconds; }

        void offer(JSONObject song) {
            double gap = seconds > 0 ? Math.abs(song.optDouble("duration", 0) - seconds) : 0;
            List<Line> timed = parse(song);
            if (!timed.isEmpty() && gap <= 4 && gap < syncedGap) {
                synced = timed;
                syncedGap = gap;
            }
            if (gap >= plainGap) return;
            List<Line> loose = new ArrayList<>();
            if (!song.isNull("plainLyrics")) {
                for (String row : song.optString("plainLyrics").split("\n")) {
                    if (!row.trim().isEmpty()) loose.add(new Line(0, row.trim()));
                }
            }
            // Versi bertanda waktu yang panjangnya beda tetap berguna sebagai teks biasa.
            if (loose.isEmpty()) {
                for (Line l : timed) loose.add(new Line(0, l.text));
            }
            if (!loose.isEmpty()) {
                plain = loose;
                plainGap = gap;
            }
        }
    }

    /** Isi jawaban, null bila tidak ditemukan. */
    private static String read(String address) throws java.io.IOException {
        HttpURLConnection link = (HttpURLConnection) new URL(address).openConnection();
        link.setConnectTimeout(8000);
        link.setReadTimeout(10000);
        link.setRequestProperty("User-Agent", "ControlCenter/29 "
                + "(https://github.com/syahrulmaulidan0006-crypto/control-center)");
        try {
            int code = link.getResponseCode();
            if (code == 429) throw new java.io.IOException("terlalu sering");
            if (code >= 400 && code < 500) return null;
            if (code != 200) throw new java.io.IOException("kode " + code);
            try (InputStream in = link.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] part = new byte[8192];
                for (int n; (n = in.read(part)) > 0 && out.size() < 2_000_000; ) {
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
        Collections.sort(out, (a, b) -> Float.compare(a.at, b.at));
        return out;
    }
}

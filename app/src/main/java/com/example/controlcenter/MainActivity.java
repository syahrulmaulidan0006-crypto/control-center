package com.example.controlcenter;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.ApplicationExitInfo;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.GradientDrawable;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import rikka.shizuku.Shizuku;

/** Halaman aplikasi: penyiapan bertahap, Beranda, Tes, dan semua pengaturan. */
public class MainActivity extends Activity {
    private static final String DEVELOPER = "Syahrul Maulidan";
    private static final String COVER_AUTO = "barCoverAuto";
    private static final String SETUP = "setupDone", PERMS_DONE = "step4Done";
    private static final String[] TABS = {"Beranda", "Tes", "Tampilan", "Notifikasi",
            "Lanjutan"};
    private static final String[] PAGES = {"beranda", "tes", "tampilan", "notifikasi",
            "lanjutan"};
    private static final int[] TAB_ICONS = {R.drawable.ui_home, R.drawable.ui_flask,
            R.drawable.ui_palette, R.drawable.ui_bell, R.drawable.ui_sliders};
    private static final int[] STEP_ICONS = {R.drawable.ui_access, R.drawable.ui_bell,
            R.drawable.ui_battery, R.drawable.ui_key, R.drawable.ui_term};
    /** Urutan "Tes berurutan"; angkanya lama menunggu sebelum tes berikutnya. */
    private static final Object[][] SEQUENCE = {{"panel", 6500}, {"pusat", 6500},
            {"volume", 4000}, {"popup", 7000}, {"kapsul", 8000}, {"cas", 8500},
            {"getar", 1200}, {"koneksi", 1500}};

    private Ui ui;
    private LinearLayout root, bottom;
    private ScrollView scroll;
    private String page = "beranda";
    /** Halaman tempat tombol Kembali pada halaman turunan menuju. */
    private String parent = "beranda";
    private int shownStep = -1;
    /** Benar saat berpindah halaman, sehingga kartunya muncul berurutan. */
    private boolean entering = true;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Object[]> queue = new ArrayDeque<>();

    private final Shizuku.OnRequestPermissionResultListener result = (code, grant) -> {
        if (grant == PackageManager.PERMISSION_GRANTED) directButtons();
        rebuild();
    };
    private final Shizuku.OnBinderReceivedListener binder = this::rebuild;

    /** Jawaban layanan setelah sebuah tes dijalankan. */
    private final BroadcastReceiver tested = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String what = i.getStringExtra("apa");
            boolean ok = i.getBooleanExtra("ok", false);
            mark(what, ok);
            String why = i.getStringExtra("pesan");
            if (!ok && why != null) toast(why);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            page = state.getString("page", page);
            parent = state.getString("parent", parent);
        }
        ui = new Ui(this);
        LinearLayout whole = ui.column();
        whole.setBackground(Ui.page(this));
        // Isi yang digulir tidak boleh tembus ke balik tab bawah.
        whole.setClipChildren(true);
        root = ui.column();
        root.setPadding(ui.dp(18), ui.dp(22), ui.dp(18), ui.dp(20));
        root.setClipToPadding(false);
        scroll = new ScrollView(this);
        // Halaman digulir tanpa garis gulir maupun efek di ujungnya.
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setFillViewport(true);
        scroll.addView(root);
        whole.addView(scroll, new LinearLayout.LayoutParams(Ui.FULL, 0, 1));
        bottom = ui.column();
        bottom.setPadding(ui.dp(14), ui.dp(4), ui.dp(14), ui.dp(12));
        whole.addView(bottom, new LinearLayout.LayoutParams(Ui.FULL, Ui.WRAP));
        setContentView(whole);
        getWindow().setStatusBarColor(0xFF1F3F7E);
        getWindow().setNavigationBarColor(0xFF10171F);
        IntentFilter results = new IntentFilter(OverlayService.TESTED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(tested, results, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(tested, results, OverlayService.OWN, null);
        }
        Shizuku.addRequestPermissionResultListener(result);
        Shizuku.addBinderReceivedListenerSticky(binder);
    }

    @Override protected void onResume() {
        super.onResume();
        if (Shell.ready()) directButtons();
        build();
    }

    @Override protected void onStop() {
        stopSequence();
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("page", page);
        out.putString("parent", parent);
    }

    @Override protected void onDestroy() {
        unregisterReceiver(tested);
        Shizuku.removeRequestPermissionResultListener(result);
        Shizuku.removeBinderReceivedListener(binder);
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (!Prefs.is(this, SETUP, false) || page.equals("beranda")) super.onBackPressed();
        else go(isTab(page) ? "beranda" : parent);
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        // Ditolak tetap: jendela izin tidak muncul lagi, jadi buka Info aplikasi.
        if (names.length > 0 && results.length > 0
                && results[0] != PackageManager.PERMISSION_GRANTED
                && !shouldShowRequestPermissionRationale(names[0])) {
            toast("Buka Izin, lalu izinkan dari sana");
            open(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true);
        }
        build();
    }

    private static boolean isTab(String name) {
        for (String p : PAGES) if (p.equals(name)) return true;
        return false;
    }

    private void go(String next) {
        if (next.equals(page)) {
            scroll.smoothScrollTo(0, 0);
            return;
        }
        if (!isTab(next)) parent = isTab(page) ? page : parent;
        page = next;
        entering = true;
        build();
        scroll.scrollTo(0, 0);
    }

    /** Membangun ulang tanpa memindahkan posisi gulir. */
    private void rebuild() {
        if (root == null) return;
        int y = scroll.getScrollY();
        build();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private void build() {
        if (root == null) return;
        ui = new Ui(this);
        Glass.load(this);
        root.removeAllViews();
        bottom.removeAllViews();
        if (!Prefs.is(this, SETUP, false)) {
            bottom.setVisibility(View.GONE);
            setup();
        } else {
            int tab = -1;
            for (int i = 0; i < PAGES.length; i++) if (PAGES[i].equals(page)) tab = i;
            bottom.setVisibility(tab < 0 ? View.GONE : View.VISIBLE);
            if (tab >= 0) {
                bottom.addView(ui.nav(TABS, TAB_ICONS, tab, i -> go(PAGES[i])));
            }
            switch (page) {
                case "tes": tests(); break;
                case "tampilan": looks(); break;
                case "notifikasi": notices(); break;
                case "lanjutan": advanced(); break;
                case "status": statusIcons(); break;
                case "kapsul": capsule(); break;
                case "izin": permissions(); break;
                case "riwayat": history(); break;
                default: home();
            }
        }
        if (!entering) return;
        entering = false;
        for (int i = 0; i < root.getChildCount() && i < 12; i++) {
            Motion.enter(root.getChildAt(i), i * 30L, ui.dp(22));
        }
    }

    // Potongan halaman.

    private void title(String value, String sub, boolean back) {
        if (back) {
            TextView t = ui.text("‹ Kembali", 14, Ui.LINK, true);
            t.setPadding(0, ui.dp(6), ui.dp(20), ui.dp(8));
            ui.click(t, () -> go(parent));
            root.addView(t, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
        }
        ui.add(root, ui.text(value, 27, Ui.WHITE, true), 0);
        if (sub != null) ui.add(root, ui.text(sub, 14, Ui.SOFT, false), 4);
    }

    private void head(String value) {
        TextView t = ui.add(root, ui.text(value, 14, Ui.SOFT, true), 14);
        t.setAccessibilityHeading(true);
    }

    private LinearLayout card(float gap) { return ui.add(root, ui.card(), gap); }

    private TextView note(LinearLayout into, String value, int color, float gap) {
        TextView t = ui.text(value, 12, color, false);
        t.setLineSpacing(ui.dp(2), 1);
        return ui.add(into, t, gap);
    }

    private void spacer() {
        root.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
    }

    private void toggle(LinearLayout card, int icon, String name, String sub, String key,
            boolean fallback) {
        ui.put(card, ui.switchRow(icon, name, sub, Prefs.is(this, key, fallback),
                on -> put(key, on)));
    }

    private static final int[] SLIDER_PALETTE = {0xFF2F8CFF, 0xFFFFB02E, 0xFF19C37D, 0xFFFF4F9A,
            0xFF8B5CF6, 0xFFE5394A, 0xFFFFFFFF};

    /** Satu baris pilihan warna penggeser: ikut tema, enam warna, dan jalur warna bebas. */
    private void sliderColors(String name, String key) {
        LinearLayout box = card(8);
        box.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(10));
        int now = Prefs.of(this).getInt(key, 0);
        box.addView(ui.text(name, 13, Ui.WHITE, true));
        LinearLayout row = ui.line();
        row.setPadding(0, ui.dp(6), 0, ui.dp(4));
        TextView theme = ui.text("Ikut tema", 12, now == 0 ? Ui.GREEN : Ui.WHITE, now == 0);
        theme.setGravity(Gravity.CENTER);
        ui.click(theme, () -> { put(key, 0); rebuild(); });
        row.addView(theme, new LinearLayout.LayoutParams(0, ui.dp(40), 1.6f));
        for (int color : SLIDER_PALETTE) {
            FrameLayout cell = new FrameLayout(this);
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(color);
            boolean on = now == color;
            d.setStroke(ui.dp(on ? 3 : 1), on ? Ui.GREEN : 0x99FFFFFF);
            dot.setBackground(d);
            cell.addView(dot, new FrameLayout.LayoutParams(ui.dp(26), ui.dp(26), Gravity.CENTER));
            cell.setContentDescription(name + " warna " + Integer.toHexString(color & 0xFFFFFF));
            ui.click(cell, () -> { put(key, color); rebuild(); });
            row.addView(cell, new LinearLayout.LayoutParams(0, ui.dp(40), 1));
        }
        box.addView(row);
        box.addView(new HueBar(this, now, c -> put(key, c)),
                new LinearLayout.LayoutParams(-1, ui.dp(30)));
    }

    /** Jalur warna bebas: geser untuk memilih, disimpan saat jari dilepas. */
    private static final class HueBar extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final java.util.function.IntConsumer save;
        private float at = -1;
        private int color;

        HueBar(Context c, int current, java.util.function.IntConsumer save) {
            super(c);
            this.save = save;
            this.color = current;
            if (current != 0 && !isPalette(current)) {
                float[] hsv = new float[3];
                android.graphics.Color.colorToHSV(current, hsv);
                at = hsv[0] / 360f;
            }
        }

        private static boolean isPalette(int c) {
            for (int p : SLIDER_PALETTE) if (p == c) return true;
            return false;
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float w = getWidth(), h = getHeight(), pad = h / 2;
            int[] hues = new int[7];
            for (int i = 0; i < 7; i++) {
                hues[i] = android.graphics.Color.HSVToColor(new float[]{i * 60f, 0.85f, 1f});
            }
            paint.setShader(new android.graphics.LinearGradient(pad, 0, w - pad, 0, hues, null,
                    android.graphics.Shader.TileMode.CLAMP));
            float t = h * 0.3f;
            c.drawRoundRect(new android.graphics.RectF(pad, h / 2 - t / 2, w - pad, h / 2 + t / 2),
                    t / 2, t / 2, paint);
            paint.setShader(null);
            if (at >= 0) {
                float x = pad + at * (w - 2 * pad);
                paint.setColor(0xFFFFFFFF);
                c.drawCircle(x, h / 2, h * 0.38f, paint);
                paint.setColor(android.graphics.Color.HSVToColor(new float[]{at * 360f, 0.85f, 1f}));
                c.drawCircle(x, h / 2, h * 0.28f, paint);
            }
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            float pad = getHeight() / 2f;
            at = Math.max(0, Math.min(1, (e.getX() - pad) / Math.max(1, getWidth() - 2 * pad)));
            getParent().requestDisallowInterceptTouchEvent(true);
            invalidate();
            if (e.getAction() == android.view.MotionEvent.ACTION_UP) {
                save.accept(android.graphics.Color.HSVToColor(new float[]{at * 360f, 0.85f, 1f}));
            }
            return true;
        }
    }

    private void link(LinearLayout card, int icon, String name, String sub, Runnable run) {
        LinearLayout r = ui.put(card, ui.row(icon, name, sub, ui.chevron()));
        ui.click(r, run);
    }

    private void choose(String name, String[] options, int[] icons, String key, int chosen,
            float gap) {
        ui.add(root, ui.segment(name, options, icons, chosen, i -> {
            put(key, i);
            rebuild();
        }), gap);
    }

    private void put(String key, boolean value) { edit(e -> e.putBoolean(key, value)); }

    private void put(String key, int value) { edit(e -> e.putInt(key, value)); }

    /**
     * Semua perubahan satu ketukan ditulis sekaligus, baru layanan diberi tahu. Menulis lagi
     * selagi proses layanan membaca ulang dapat membuat perubahan itu hilang.
     */
    private void edit(java.util.function.Consumer<SharedPreferences.Editor> change) {
        SharedPreferences.Editor e = Prefs.of(this).edit();
        change.accept(e);
        e.commit();
        refreshService();
    }

    /** Penggeser yang menyimpan pengaturan angka setelah dilepas. */
    private void slider(LinearLayout into, int icon, String name, String key, int max,
            int fallback, java.util.function.IntFunction<String> shown) {
        ui.add(into, new LiquidBar(this, icon, name, max,
                Prefs.of(this).getInt(key, fallback), ui.accents(), shown, null,
                v -> put(key, v)), 6);
    }

    private LinearLayout bars() {
        LinearLayout c = ui.card();
        c.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(10));
        return c;
    }

    private void footer() {
        LinearLayout c = ui.card();
        ui.put(c, ui.row(R.drawable.ui_info, DEVELOPER,
                "Developer S Center · versi " + version(), null));
        ui.add(root, c, 14);
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    // Penyiapan bertahap.

    private int step() {
        if (!Need.SERVICE.granted(this)) return 0;
        if (!Need.LISTENER.granted(this) || !Need.NOTIFY.granted(this)) return 1;
        if (!Need.BATTERY.granted(this) || !Need.LOCK.granted(this)) return 2;
        if (!Prefs.is(this, PERMS_DONE, false)) return 3;
        return 4;
    }

    private void setup() {
        int step = step();
        if (step != shownStep) {
            if (shownStep >= 0) {
                entering = true;
                scroll.post(() -> scroll.scrollTo(0, 0));
            }
            shownStep = step;
        }
        String[] subs = {"Urut dari atas. Selesai satu, lanjut sendiri.",
                "Tinggal 3 langkah wajib.", "Tinggal 2 langkah wajib.",
                "Langkah wajib terakhir.", "Langkah wajib selesai."};
        title(step == 4 ? "Hampir selesai" : "Siapkan dulu", subs[step], false);
        boolean[] done = {step > 0, step > 1, step > 2, step > 3, false};
        ui.add(root, ui.steps(STEP_ICONS, done, step), 12);
        String[] names = {"Nyalakan layanan", "Izinkan notifikasi", "Agar tetap hidup",
                "Izin tombol", "Buka kunci dengan Shizuku"};
        String[] why = {
                "Mesin utamanya: panel, kapsul, popup, status bar, dan kaca buram.",
                "Ada dua izin berbeda. Dua-duanya harus hijau.",
                "HP Xiaomi suka mematikan aplikasi di latar belakang.",
                "Tiap izin menghidupkan tombol tertentu.",
                "Kerjakan urut. Tanpa ini tombol koneksi hanya membuka menu HP."};
        LinearLayout box = ui.add(root, ui.card(0x24FFFFFF, 0x59FFFFFF, 16, 14), 10);
        LinearLayout top = ui.line();
        top.addView(ui.accentTile(STEP_ICONS[step], 52));
        LinearLayout words = ui.column();
        words.addView(ui.text("Langkah " + (step + 1) + " dari 5"
                + (step == 4 ? " (boleh dilewati)" : " (wajib)"), 12, Ui.LINK, true));
        words.addView(ui.text(names[step], 19, Ui.WHITE, true));
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(0, Ui.WRAP, 1);
        beside.leftMargin = ui.dp(12);
        top.addView(words, beside);
        box.addView(top);
        note(box, why[step], 0xFFDCE1F7, 10).setTextSize(13);
        LinearLayout list = ui.column();
        ui.add(box, list, 4);
        if (step == 0) stepService(box, list);
        else if (step == 1) stepNotices(box, list);
        else if (step == 2) stepAlive(box, list);
        else if (step == 3) stepButtons(box, list);
        else stepShizuku(box, list);
        spacer();
        TextView by = ui.text("Developer: " + DEVELOPER, 12, Ui.SOFT, false);
        by.setGravity(Gravity.CENTER);
        ui.add(root, by, 14);
    }

    private void stepService(LinearLayout box, LinearLayout list) {
        ui.put(list, ui.row(R.drawable.ui_panel, "Ketuk Buka pengaturan", "Pilih S Center",
                null));
        ui.put(list, ui.row(R.drawable.ui_check, "Geser saklar ke Nyala", "Lalu kembali ke sini",
                null));
        ui.add(box, ui.button("Buka pengaturan", true, 50,
                () -> open(Settings.ACTION_ACCESSIBILITY_SETTINGS, false)), 8);
        LinearLayout help = ui.add(root, ui.card(0x1FFFC857, 0x80FFC857, 14, 2), 10);
        ui.put(help, ui.row(R.drawable.ui_alert, "Saklar abu-abu / \"Setelan terbatas\"?",
                "Android membatasinya untuk aplikasi dari luar toko", null, Ui.AMBER));
        ui.put(help, ui.row(R.drawable.ui_info, "1. Buka Info aplikasi", null,
                ui.small("Buka", false,
                        () -> open(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true))));
        ui.put(help, ui.row(R.drawable.ui_sliders, "2. Ketuk titik tiga di pojok", null, null));
        ui.put(help, ui.row(R.drawable.ui_lock, "3. Izinkan setelan terbatas",
                "Lalu ulangi langkah ini", null));
    }

    private void stepNotices(LinearLayout box, LinearLayout list) {
        need(list, Need.LISTENER, "Izinkan", true);
        need(list, Need.NOTIFY, "Izinkan", Need.LISTENER.granted(this));
        note(box, "Kalau ditolak sebagai \"setelan terbatas\": buka Info aplikasi, ketuk titik "
                + "tiga, lalu Izinkan setelan terbatas.", Ui.SOFT, 6);
        ui.add(box, ui.button("Buka Info aplikasi", false, 44,
                () -> open(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true)), 8);
    }

    private void stepAlive(LinearLayout box, LinearLayout list) {
        need(list, Need.BATTERY, "Izinkan", true);
        ui.put(list, ui.row(Need.AUTOSTART.icon, Need.AUTOSTART.title,
                "Nyalakan untuk S Center",
                ui.small("Buka", true, () -> request(Need.AUTOSTART))));
        ui.put(list, ui.row(Need.BACKGROUND.icon, Need.BACKGROUND.title, "Pilih Izinkan",
                ui.small("Buka", false, () -> request(Need.BACKGROUND))));
        ui.put(list, ui.row(Need.LOCK.icon, Need.LOCK.title,
                "Tekan lama kartunya, ketuk gembok", null));
        ui.add(box, ui.button("Sudah saya kerjakan, lanjut", true, 50, this::confirmManual), 8);
        note(box, "Tiga yang terakhir tidak bisa dicek aplikasi. Sebelum lanjut, kamu diminta "
                + "mencentangnya.", Ui.SOFT, 8).setGravity(Gravity.CENTER);
    }

    private void confirmManual() {
        if (!Need.BATTERY.granted(this)) {
            toast("Izinkan dulu: bebas penghemat baterai");
            return;
        }
        String[] names = {Need.AUTOSTART.title, Need.BACKGROUND.title, Need.LOCK.title};
        boolean[] checked = new boolean[names.length];
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Centang yang sudah dikerjakan")
                .setMultiChoiceItems(names, checked, (d, i, on) -> checked[i] = on)
                .setPositiveButton("Lanjut", (d, w) -> {
                    if (checked[0] && checked[1] && checked[2]) {
                        put(Need.MANUAL_DONE, true);
                        build();
                    } else {
                        toast("Kerjakan dan centang ketiganya dulu");
                    }
                })
                .setNegativeButton("Nanti", null).show();
        dialog.getListView().setVerticalScrollBarEnabled(false);
    }

    private void stepButtons(LinearLayout box, LinearLayout list) {
        boolean ready = true, first = true;
        for (Need n : Need.values()) {
            if (n.step != 3 || !n.applies()) continue;
            boolean ok = n.granted(this), skipped = n.skipped(this);
            LinearLayout side = ui.column();
            side.setGravity(Gravity.CENTER_HORIZONTAL);
            if (ok) {
                side.addView(ui.check());
            } else {
                side.addView(ui.small("Beri", first && !skipped, () -> request(n)));
                TextView skip = ui.text(skipped ? "Dilewati" : "Lewati", 12,
                        skipped ? Ui.AMBER : Ui.LINK, true);
                skip.setPadding(ui.dp(10), ui.dp(5), ui.dp(10), ui.dp(3));
                skip.setContentDescription((skipped ? "Dilewati " : "Lewati ") + n.title);
                ui.click(skip, () -> {
                    put("skip_" + n.name(), !n.skipped(this));
                    rebuild();
                });
                side.addView(skip, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
                if (!skipped) {
                    ready = false;
                    first = false;
                }
            }
            ui.put(list, ui.row(n.icon, n.title, n.use, side, ok ? Ui.GREEN : Ui.WHITE));
        }
        boolean go = ready;
        TextView next = ui.button("Lanjut", go, 50, () -> {
            if (!go) {
                toast("Beri atau lewati tiap izin dulu");
                return;
            }
            put(PERMS_DONE, true);
            build();
        });
        next.setAlpha(go ? 1 : 0.55f);
        ui.add(box, next, 8);
        note(box, "\"Lanjut\" aktif setelah semua hijau atau dilewati.", Ui.SOFT, 8)
                .setGravity(Gravity.CENTER);
    }

    private void stepShizuku(LinearLayout box, LinearLayout list) {
        shizukuRows(list);
        head("Yang jadi langsung berfungsi");
        LinearLayout c = card(8);
        c.setPadding(ui.dp(8), ui.dp(12), ui.dp(8), ui.dp(12));
        LinearLayout grid = new LinearLayout(this);
        int[] icons = {R.drawable.ui_wifi, R.drawable.ui_bt, R.drawable.ui_plug,
                R.drawable.ui_moon};
        String[] names = {"Wi-Fi, data", "Bluetooth, NFC", "Hotspot, pesawat", "Gelap, lokasi"};
        for (int i = 0; i < icons.length; i++) {
            LinearLayout cell = ui.column();
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.addView(ui.tile(icons[i], 0x24FFFFFF, Ui.WHITE, 36));
            TextView t = ui.text(names[i], 11, Ui.WHITE, false);
            t.setGravity(Gravity.CENTER);
            cell.addView(t);
            grid.addView(cell, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        }
        c.addView(grid);
        note(root, "Setelah HP dimulai ulang, Shizuku perlu dijalankan lagi.", Ui.AMBER, 10);
        spacer();
        boolean all = Need.ALL.granted(this) && Need.SHIZUKU.granted(this);
        ui.add(root, ui.button(all ? "Selesai, ke Tes" : "Lewati, ke Tes", all, 50, () -> {
            Prefs.of(this).edit().putBoolean(SETUP, true).commit();
            page = "tes";
            entering = true;
            build();
            scroll.scrollTo(0, 0);
        }), 12);
    }

    private void shizukuRows(LinearLayout list) {
        boolean running = shizukuRunning(), ready = Shell.ready();
        ui.put(list, ui.row(R.drawable.ui_rocket, "Jalankan aplikasi Shizuku",
                "Lewat \"Debugging nirkabel\" di Opsi pengembang",
                running ? ui.check() : ui.small("Buka", true, this::openShizuku),
                running ? Ui.GREEN : Ui.WHITE));
        TextView allow = ui.small("Izinkan", running, this::shizuku);
        if (!running) allow.setAlpha(0.5f);
        ui.put(list, ui.row(Need.SHIZUKU.icon, "Izinkan S Center",
                running ? "Pilih izinkan selalu" : "Aktif setelah Shizuku berjalan",
                ready ? ui.check() : allow, ready ? Ui.GREEN : Ui.WHITE));
        ui.put(list, ui.switchRow(R.drawable.ui_bolt, "Tombol langsung (Mode B)",
                "Menyala sendiri setelah diizinkan", Prefs.is(this, "modeB", false),
                on -> put("modeB", on)));
        boolean all = Need.ALL.granted(this);
        TextView run = ui.small("Jalankan", ready, this::allowAll);
        if (!ready) run.setAlpha(0.5f);
        ui.put(list, ui.row(Need.ALL.icon, Need.ALL.title,
                "Ikon status bar, hemat baterai, sembunyi layar penuh, rekam tanpa tanya",
                all ? ui.check() : run, all ? Ui.GREEN : Ui.WHITE));
    }

    private void need(LinearLayout list, Need n, String action, boolean primary) {
        boolean ok = n.granted(this);
        ui.put(list, ui.row(n.icon, n.title, ok ? "Dicek otomatis: sudah" : n.use,
                ok ? ui.check() : ui.small(action, primary, () -> request(n)),
                ok ? Ui.GREEN : Ui.WHITE));
    }

    /** Membuka tempat izin itu diberikan. */
    private void request(Need n) {
        switch (n) {
            case SERVICE: open(Settings.ACTION_ACCESSIBILITY_SETTINGS, false); break;
            case LISTENER: open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, false); break;
            case NOTIFY:
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                        Manifest.permission.POST_NOTIFICATIONS) != 0) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 3);
                } else {
                    start(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                }
                break;
            case BATTERY:
                open(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, true); break;
            case AUTOSTART:
                miui(new Intent().setClassName("com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"));
                break;
            case BACKGROUND:
                miui(new Intent("miui.intent.action.APP_PERM_EDITOR")
                        .setClassName("com.miui.securitycenter",
                                "com.miui.permcenter.permissions.PermissionsEditorActivity")
                        .putExtra("extra_pkgname", getPackageName()));
                break;
            case LOCK:
                toast("Buka aplikasi terbaru, tekan lama kartu S Center, ketuk gembok");
                break;
            case WRITE: open(Settings.ACTION_MANAGE_WRITE_SETTINGS, true); break;
            case DND:
                open(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, false); break;
            case LOCATION:
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
                break;
            case PHONE:
                requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE}, 1);
                break;
            case BLUETOOTH:
                if (Build.VERSION.SDK_INT >= 31) {
                    requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
                }
                break;
            case MIC:
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); break;
            case OVERLAY: open(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, true); break;
            case SHIZUKU:
                if (shizukuRunning()) shizuku();
                else openShizuku();
                break;
            default: allowAll();
        }
    }

    private void miui(Intent special) {
        try {
            startActivity(special);
        } catch (Exception e) {
            open(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true);
        }
    }

    private static boolean shizukuRunning() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable e) {
            return false;
        }
    }

    private void openShizuku() {
        Intent app = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
        if (app != null) {
            start(app);
        } else {
            toast("Aplikasi Shizuku belum terpasang");
            start(new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")));
        }
    }

    /** Tombol langsung dinyalakan sekali begitu Shizuku diizinkan, kecuali pernah dipilih. */
    private void directButtons() {
        if (!Prefs.of(this).contains("modeB")) put("modeB", true);
    }

    // Beranda.

    /** Hal yang membuat fitur mati; yang pertama paling mengganggu. */
    private List<String[]> broken() {
        List<String[]> out = new ArrayList<>();
        if (!Need.SERVICE.granted(this)) {
            out.add(new String[]{"SERVICE", "Layanan mati", "Panel dan kapsul tidak tampil",
                    "Nyalakan lagi saklar S Center."});
        } else if (!running()) {
            out.add(new String[]{"SERVICE", "Layanan berhenti", "Panel dan kapsul tidak tampil",
                    "Matikan lalu nyalakan lagi saklar S Center."});
        }
        if (!Need.LISTENER.granted(this)) {
            out.add(new String[]{"LISTENER", "Akses notifikasi mati",
                    "Popup, musik, dan ikon notifikasi tidak tampil", "Izinkan lagi."});
        }
        if (!Need.NOTIFY.granted(this)) {
            out.add(new String[]{"NOTIFY", "Notifikasi aplikasi dimatikan",
                    "Layanan lebih mudah dimatikan sistem", "Izinkan lagi."});
        }
        if (!Need.BATTERY.granted(this)) {
            out.add(new String[]{"BATTERY", "Dibatasi penghemat baterai",
                    "Layanan bisa mati sendiri", "Bebaskan dari penghemat baterai."});
        }
        return out;
    }

    /** Hal yang kurang tetapi tidak menghentikan aplikasi. */
    private List<Object[]> waiting() {
        List<Object[]> out = new ArrayList<>();
        boolean icons = IconBar.on(this) && IconBar.level(this) != IconBar.wanted(this);
        if (!Shell.ready() && (Prefs.is(this, "modeB", false) || icons)) {
            out.add(new Object[]{Need.SHIZUKU, "Shizuku belum berjalan",
                    "Jalankan lagi setelah HP dimulai ulang"});
        }
        for (Need n : Need.values()) {
            if (n.step == 3 && n.applies() && !n.skipped(this) && !n.granted(this)) {
                out.add(new Object[]{n, "Izin kurang: " + n.title, n.use});
            }
        }
        return out;
    }

    private void home() {
        title("S Center", "oleh " + DEVELOPER, false);
        List<String[]> bad = broken();
        if (!bad.isEmpty()) {
            problem(bad);
        } else {
            LinearLayout ok = ui.add(root, ui.card(0x215CF29B, 0x805CF29B, 16, 16), 12);
            LinearLayout top = ui.line();
            top.addView(ui.tile(R.drawable.ui_check, Ui.GREEN, 0xFF0E2A1B, 48));
            LinearLayout words = ui.column();
            words.addView(ui.text("Aktif dan siap", 19, Ui.WHITE, true));
            words.addView(ui.text("Geser dari kanan atas untuk membuka", 13, 0xFFDCE1F7, false));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.WRAP, 1);
            p.leftMargin = ui.dp(14);
            top.addView(words, p);
            ok.addView(top);
            LinearLayout actions = new LinearLayout(this);
            actions.addView(ui.button("Coba panel", true, 48, () -> run("panel")),
                    new LinearLayout.LayoutParams(0, Ui.FULL, 1));
            LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, Ui.FULL, 1);
            q.leftMargin = ui.dp(10);
            actions.addView(ui.button("Halaman Tes", false, 48, () -> go("tes")), q);
            ui.add(ok, actions, 14);
            List<Object[]> rest = waiting();
            if (!rest.isEmpty()) waitingCard(rest);
        }
        head("Tema");
        choose("Tema", new String[]{"S Center", "iOS 26"}, null, Item.STYLE,
                Prefs.of(this).getInt(Item.STYLE, 0), 6);
        note(root, "iOS 26 mengubah tombol, ikon, dan kapsul musik mengikuti iPhone. Ukurannya "
                + "menyesuaikan lebar layar HP kamu.", Ui.SOFT, 6);
        head("Fitur");
        LinearLayout list = card(8);
        boolean bar = IconBar.on(this);
        feature(list, R.drawable.ui_status, "Ikon status bar",
                bar ? "Jam, notifikasi, sinyal, baterai" : "Mati", bar, "status",
                on -> statusBar(on));
        int mode = Island.mode(this);
        feature(list, R.drawable.ui_capsule, "Kapsul kamera",
                mode == Island.ALWAYS ? "Selalu tampil"
                        : mode == Island.HIDDEN ? "Sembunyi di kamera" : "Mati",
                mode != Island.OFF, "kapsul", on -> {
                    int next = on ? Prefs.of(this).getInt("capBefore", Island.HIDDEN)
                            : Island.OFF;
                    edit(e -> {
                        if (!on) e.putInt("capBefore", mode);
                        e.putInt(Island.MODE, next);
                    });
                    rebuild();
                });
        int notify = Island.notifyMode(this);
        feature(list, R.drawable.ui_popup, "Notifikasi masuk",
                notify == Island.NOTIFY_SYSTEM ? "Memakai bawaan HP"
                        : (notify == Island.NOTIFY_CAPSULE ? "Lewat kapsul, " : "Popup, ")
                        + Island.readMillis(this) / 1000 + " detik",
                notify != Island.NOTIFY_SYSTEM, "notifikasi", on -> {
                    int next = on ? Prefs.of(this).getInt("notifyBefore", Island.NOTIFY_POPUP)
                            : Island.NOTIFY_SYSTEM;
                    edit(e -> {
                        if (!on) e.putInt("notifyBefore", notify);
                        e.putInt(Island.NOTIFY, next);
                    });
                    rebuild();
                });
        ui.put(list, ui.switchRow(R.drawable.ui_speaker, "Popup volume",
                "Saat tombol volume ditekan", Prefs.is(this, "volumeHud", true),
                on -> put("volumeHud", on)));
        link(list, R.drawable.ui_palette, "Tema dan buram",
                PopupGlass.NAMES[PopupGlass.chosen(this)] + ", "
                        + Theme.NAMES[colorIndex()].toLowerCase(Locale.ROOT),
                () -> go("tampilan"));
        head("Kesehatan");
        LinearLayout health = card(8);
        int total = 0, good = 0;
        for (Need n : Need.values()) {
            if (!n.applies()) continue;
            total++;
            if (n.granted(this)) good++;
        }
        TextView see = ui.text("Lihat", 13, Ui.LINK, true);
        LinearLayout row = ui.put(health, ui.row(R.drawable.ui_key,
                good == total ? "Izin lengkap" : "Izin",
                good + " dari " + total + " hijau", see,
                good == total ? Ui.GREEN : Ui.AMBER));
        ui.click(row, () -> go("izin"));
        boolean shizuku = Shell.ready();
        LinearLayout state = ui.put(health, ui.row(R.drawable.ui_term,
                shizuku ? "Shizuku berjalan" : "Shizuku tidak berjalan",
                shizuku ? "Tombol koneksi bisa langsung" : "Opsional, ketuk untuk membuka",
                shizuku ? ui.check() : ui.chevron(), shizuku ? Ui.GREEN : Ui.WHITE));
        if (!shizuku) ui.click(state, () -> request(Need.SHIZUKU));
        footer();
    }

    private int colorIndex() {
        int i = Prefs.of(this).getInt("color", 0);
        return i >= 0 && i < Theme.COLORS.length ? i : 0;
    }

    /** Baris fitur: tulisannya membuka halaman, saklarnya menyalakan atau mematikan. */
    private void feature(LinearLayout list, int icon, String name, String sub, boolean on,
            String target, java.util.function.Consumer<Boolean> changed) {
        SwitchView s = ui.toggle(on);
        s.setContentDescription("Saklar " + name + (on ? ", nyala" : ", mati"));
        s.setOnClickListener(v -> {
            Haptic.click(this);
            s.setOn(!s.isOn());
            changed.accept(s.isOn());
        });
        LinearLayout r = ui.put(list, ui.row(icon, name + "  ›", sub, s));
        r.setContentDescription("Buka " + name);
        ui.click(r, () -> go(target));
    }

    private void problem(List<String[]> bad) {
        String[] first = bad.get(0);
        LinearLayout red = ui.add(root, ui.card(0x2EFF7060, 0xB3FF8C7D, 16, 16), 12);
        LinearLayout top = ui.line();
        top.addView(ui.tile(R.drawable.ui_alert, Ui.RED, 0xFF35100B, 48));
        LinearLayout words = ui.column();
        words.addView(ui.text(first[1], 19, Ui.WHITE, true));
        words.addView(ui.text(first[2], 13, 0xFFF2DDE3, false));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.WRAP, 1);
        p.leftMargin = ui.dp(14);
        top.addView(words, p);
        red.addView(top);
        ui.add(red, ui.text(first[3], 14, Ui.WHITE, false), 12);
        ui.add(red, ui.button("Perbaiki sekarang", true, 52,
                () -> request(Need.valueOf(first[0]))), 12);
        List<Object[]> rest = new ArrayList<>();
        for (int i = 1; i < bad.size(); i++) {
            rest.add(new Object[]{Need.valueOf(bad.get(i)[0]), bad.get(i)[1], bad.get(i)[2]});
        }
        rest.addAll(waiting());
        if (!rest.isEmpty()) waitingCard(rest);
    }

    private void waitingCard(List<Object[]> rest) {
        head("Menunggu diperbaiki");
        LinearLayout c = ui.add(root, ui.card(0x14FFC857, 0x66FFC857, 14, 2), 8);
        for (Object[] item : rest) {
            Need n = (Need) item[0];
            ui.put(c, ui.row(n.icon, (String) item[1], (String) item[2],
                    ui.small(n == Need.SHIZUKU ? "Buka" : "Beri", false, () -> request(n)),
                    Ui.AMBER));
        }
    }

    // Tes.

    /** Tanda hasil tes disimpan terpisah; hanya halaman ini yang memakainya. */
    private SharedPreferences marks() { return getSharedPreferences("tes", MODE_PRIVATE); }

    private boolean passed(String key) { return marks().getBoolean(key, false); }

    private void mark(String key, boolean ok) {
        marks().edit().putBoolean(key, ok).apply();
        Log.i("ControlCenter", "tes " + key + ": " + ok);
        if (page.equals("tes")) rebuild();
    }

    private void tests() {
        title("Tes", "Pastikan semua jalan. Yang kurang izin langsung diberi tahu.", false);
        String[] keys = {"panel", "pusat", "status", "volume", "getar", "popup", "kapsul",
                "cas", "musik", "koneksi", "rekam"};
        int done = 0;
        for (String k : keys) if (passed(k)) done++;
        LinearLayout summary = ui.add(root, ui.card(0x17FFFFFF, 0x38FFFFFF, 14, 14), 12);
        LinearLayout line = ui.line();
        LinearLayout left = ui.column();
        left.addView(ui.text(done + " dari " + keys.length + " sudah dites", 15, Ui.WHITE, true));
        FrameLayout track = new FrameLayout(this);
        track.setBackground(ui.shape(0x2EFFFFFF, 0, 3));
        LinearLayout fill = new LinearLayout(this);
        View part = new View(this);
        part.setBackground(ui.shape(Ui.GREEN, 0, 3));
        fill.setWeightSum(keys.length);
        fill.addView(part, new LinearLayout.LayoutParams(0, Ui.FULL, done));
        track.addView(fill, new FrameLayout.LayoutParams(Ui.FULL, ui.dp(6)));
        ui.add(left, track, 8);
        line.addView(left, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        TextView all = ui.small(queue.isEmpty() ? "Tes berurutan" : "Hentikan", true, () -> {
            if (queue.isEmpty()) startSequence();
            else stopSequence();
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
        p.leftMargin = ui.dp(12);
        line.addView(all, p);
        summary.addView(line);

        head("Tampilan");
        LinearLayout a = card(8);
        test(a, "panel", R.drawable.ui_panel, "Control center", "Panel terbuka 5 detik");
        test(a, "pusat", R.drawable.ui_center, "Pusat notifikasi", "Terbuka 5 detik");
        test(a, "status", R.drawable.ui_status, "Ikon status bar",
                "Cek posisi kiri dan kanan");
        test(a, "volume", R.drawable.ui_speaker, "Popup volume", "Tanpa menekan tombol");
        test(a, "getar", R.drawable.ui_vibrate, "Getar sentuh", "Terasa halus");
        head("Notifikasi dan kapsul");
        LinearLayout b = card(8);
        test(b, "popup", R.drawable.ui_popup, "Popup notifikasi", "Pesan contoh masuk");
        test(b, "kapsul", R.drawable.ui_capsule, "Kapsul kamera", "Membesar lalu sembunyi");
        test(b, "cas", R.drawable.ui_plug, "Animasi cas", "Tanpa mencolok kabel");
        test(b, "musik", R.drawable.ui_music, "Musik dan lirik", "Putar lagu dulu");
        head("Tombol dan rekam");
        LinearLayout c = card(8);
        test(c, "koneksi", R.drawable.ui_wifi, "Tombol koneksi",
                "Memeriksa sambungan Shizuku");
        test(c, "rekam", R.drawable.ui_record, "Rekam layar 3 detik",
                "Tersimpan di galeri");
    }

    /** Izin yang masih kurang untuk sebuah tes, atau null bila siap dicoba. */
    private Need lacking(String key) {
        if (key.equals("getar") || key.equals("rekam") || key.equals("status")) return null;
        if (key.equals("koneksi")) {
            return Shell.ready() && Prefs.is(this, "modeB", false) ? null : Need.SHIZUKU;
        }
        if (!Need.SERVICE.granted(this)) return Need.SERVICE;
        if ((key.equals("popup") || key.equals("musik")) && !Need.LISTENER.granted(this)) {
            return Need.LISTENER;
        }
        if (key.equals("popup") && !Need.NOTIFY.granted(this)) return Need.NOTIFY;
        return null;
    }

    private void test(LinearLayout list, String key, int icon, String name, String sub) {
        Need lack = lacking(key);
        boolean ok = lack == null && passed(key);
        View side;
        if (lack != null) {
            TextView give = ui.small("Beri izin", false, () -> {
                if (lack == Need.SHIZUKU && Shell.ready()) {
                    put("modeB", true);
                    rebuild();
                } else {
                    request(lack);
                }
            });
            give.setBackground(ui.shape(Ui.AMBER, 0, 20));
            give.setTextColor(Ui.DARK);
            give.setContentDescription("Beri izin untuk " + name);
            side = give;
        } else {
            TextView go = ui.small(ok ? "Ulang" : "Coba", !ok, () -> run(key));
            go.setContentDescription((ok ? "Ulang " : "Coba ") + name);
            if (ok) {
                LinearLayout both = ui.line();
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ui.dp(22),
                        ui.dp(22));
                p.rightMargin = ui.dp(10);
                both.addView(ui.check(), p);
                both.addView(go);
                side = both;
            } else {
                side = go;
            }
        }
        ui.put(list, ui.row(icon, name, sub, side,
                lack != null ? Ui.AMBER : ok ? Ui.GREEN : Ui.WHITE));
    }

    private void run(String key) {
        Log.i("ControlCenter", "tes mulai: " + key);
        switch (key) {
            case "getar":
                if (!Prefs.is(this, Haptic.KEY, true)) {
                    toast("Getar sentuh sedang dimatikan di Tampilan");
                    mark(key, false);
                } else {
                    Haptic.click(this);
                    mark(key, true);
                }
                break;
            case "popup":
                if (!postTest()) return;
                String before = Diag.read(this);
                main.postDelayed(() -> {
                    String now = Diag.read(this);
                    boolean ok = !now.equals(before) && !now.contains("tidak tampil");
                    mark(key, ok);
                    if (!ok) toast("Popup " + (now.equals(before)
                            ? "tidak diterima. Periksa akses notifikasi" : now.substring(9)));
                }, 2500);
                break;
            case "status":
                if (!IconBar.on(this)) {
                    toast("Nyalakan dulu ikon kita");
                    go("status");
                    return;
                }
                new AlertDialog.Builder(this).setTitle("Lihat bagian atas layar")
                        .setMessage("Jam dan notifikasi di kiri, sinyal dan baterai di kanan. "
                                + "Rapi, tidak dobel, dan tidak terpotong?")
                        .setPositiveButton("Sudah rapi", (d, w) -> mark(key, true))
                        .setNegativeButton("Atur posisi", (d, w) -> {
                            mark(key, false);
                            go("status");
                        }).show();
                break;
            case "koneksi":
                Shell.run(this, shell -> 0, ok -> {
                    mark(key, ok);
                    toast(ok ? "Sambungan Shizuku berfungsi"
                            : "Shizuku tidak menjawab. Jalankan lagi");
                });
                break;
            case "rekam":
                RecordActivity.test(this, Need.MIC.granted(this) ? Recorder.MICROPHONE
                        : Recorder.SILENT, 3);
                break;
            case "musik":
                if (!musicPlaying()) {
                    toast("Putar lagu dulu, lalu ketuk Coba lagi");
                    return;
                }
                ask(key, false);
                break;
            default:
                ask(key, false);
        }
    }

    /** Meminta layanan menampilkan sesuatu; jawabannya datang lewat {@link #tested}. */
    private void ask(String key, boolean stay) {
        if (!running()) {
            toast("Layanan belum berjalan. Matikan lalu nyalakan lagi");
            mark(key, false);
            return;
        }
        sendBroadcast(new Intent(OverlayService.TEST).setPackage(getPackageName())
                .putExtra("apa", key).putExtra("tetap", stay));
    }

    private boolean musicPlaying() {
        try {
            for (MediaController c : getSystemService(MediaSessionManager.class)
                    .getActiveSessions(new ComponentName(this, MusicListener.class))) {
                PlaybackState s = c.getPlaybackState();
                if (s != null && s.getState() == PlaybackState.STATE_PLAYING) return true;
            }
        } catch (SecurityException ignored) { }
        return false;
    }

    private final Runnable nextTest = new Runnable() {
        @Override public void run() {
            Object[] next = queue.poll();
            if (next == null) {
                rebuild();
                return;
            }
            String key = (String) next[0];
            int wait = 0;
            if (lacking(key) == null) {
                MainActivity.this.run(key);
                wait = (Integer) next[1];
            }
            if (queue.isEmpty()) main.postDelayed(MainActivity.this::rebuild, wait);
            else main.postDelayed(this, wait);
        }
    };

    private void startSequence() {
        for (Object[] s : SEQUENCE) queue.add(s);
        toast("Tes berurutan dimulai. Perhatikan layarnya.");
        main.post(nextTest);
        main.post(this::rebuild);
    }

    private void stopSequence() {
        if (queue.isEmpty()) return;
        queue.clear();
        main.removeCallbacks(nextTest);
        rebuild();
    }

    private boolean postTest() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled()) {
            toast("Izinkan notifikasi aplikasi ini dahulu");
            return false;
        }
        nm.createNotificationChannel(new NotificationChannel("tes", "Tes popup",
                NotificationManager.IMPORTANCE_DEFAULT));
        Bundle extra = new Bundle();
        extra.putBoolean("cc.tes", true);
        nm.notify((int) (System.currentTimeMillis() % 100000), new Notification.Builder(this, "tes")
                .setSmallIcon(R.drawable.ic_bell).setContentTitle("Tes popup")
                .setContentText("Popup S Center berfungsi").addExtras(extra).build());
        return true;
    }

    // Tampilan.

    private void looks() {
        title("Tampilan", null, false);
        GlassSample sample = new GlassSample(this);
        ui.add(root, sample, 10);
        int style = PopupGlass.chosen(this);
        boolean one = CapGlass.one(this);
        ui.add(root, ui.segment("Gaya kaca", new String[]{"Liquid Glass", "Glassmorphism"},
                new int[]{R.drawable.ui_drop, R.drawable.ui_frost}, style, i -> {
                    // Kapsul yang diatur sendiri tidak ikut berubah.
                    int capsule = Prefs.of(this).getInt(CapGlass.STYLE, CapGlass.LIQUID);
                    edit(e -> {
                        if (!one) e.putInt(CapGlass.STYLE, capsule);
                        e.putBoolean(CapGlass.ONE, one).putInt(PopupGlass.KEY, i);
                    });
                    rebuild();
                }), 10);
        LinearLayout together = card(8);
        ui.put(together, ui.switchRow(R.drawable.ui_layers, "Satu tema untuk semua",
                "Panel, notifikasi, popup, volume, kapsul", one, on -> {
                    edit(e -> {
                        if (!on) e.putInt(CapGlass.STYLE, style);
                        e.putBoolean(CapGlass.ONE, on);
                    });
                    rebuild();
                }));

        head("Buram panel dan popup");
        LinearLayout blur = card(8);
        ui.put(blur, ui.switchRow(R.drawable.ui_eye, "Buram asli layar", "Android 11 ke atas",
                Prefs.is(this, "frost", true), on -> {
                    put("frost", on);
                    sample.load();
                }));
        if (Build.VERSION.SDK_INT >= 31) {
            ui.put(blur, ui.switchRow(R.drawable.ui_drop, "Buram langsung (real-time)",
                    "Latar ikut bergerak tanpa potret. Mati otomatis bila perangkat melarang",
                    Prefs.is(this, "liveBlur", true), on -> put("liveBlur", on)));
        }
        int[] now = {PopupGlass.clearness(this),
                Prefs.of(this).getInt(Frost.STRENGTH, Frost.NORMAL)};
        ui.add(blur, new LiquidBar(this, R.drawable.ui_drop, "Kebeningan kaca", 100, now[0],
                ui.accents(), v -> v + "%", v -> sample.preview(now[0] = v, now[1]), v -> {
                    put(PopupGlass.CLEAR, v);
                    Glass.load(this);
                    sample.load();
                    root.getRootView().invalidate();
                }), 6);
        ui.add(blur, new LiquidBar(this, R.drawable.ui_blur, "Kekuatan buram", 100, now[1],
                ui.accents(), v -> String.valueOf(v),
                v -> sample.preview(now[0], now[1] = v), v -> {
                    put(Frost.STRENGTH, v);
                    sample.load();
                }), 6);
        ui.add(blur, new View(this), 8);
        choose("Latar buram Liquid Glass", new String[]{"Jernih", "Sedang", "Tebal"}, null,
                Frost.LIQUID_BLUR, Frost.liquidBlur(this), 8);
        note(root, "Layar dipotret sesaat hanya untuk latar kaca. Tidak disimpan atau dikirim.",
                Ui.SOFT, 6);

        head("Buram kapsul");
        if (!one) {
            choose("Gaya kapsul", new String[]{"Liquid Glass", "Glassmorphism"},
                    new int[]{R.drawable.ui_drop, R.drawable.ui_frost}, CapGlass.STYLE,
                    Prefs.of(this).getInt(CapGlass.STYLE, CapGlass.LIQUID), 8);
        }
        choose("Latar kapsul", new String[]{"Transparan", "Buram"},
                new int[]{R.drawable.ui_eye, R.drawable.ui_frost}, CapGlass.BACK,
                Prefs.of(this).getInt(CapGlass.BACK, CapGlass.CLEAR), 8);
        LinearLayout cap = card(8);
        ui.add(cap, new LiquidBar(this, R.drawable.ui_capsule, "Kekuatan buram kapsul", 100,
                Prefs.of(this).getInt(CapGlass.STRENGTH, 60), ui.accents(),
                v -> String.valueOf(v), null, v -> {
                    edit(e -> e.putInt(CapGlass.BACK, CapGlass.BLURRED)
                            .putInt(CapGlass.STRENGTH, v));
                    rebuild();
                }), 6);
        ui.add(cap, ui.switchRow(R.drawable.ui_behind, "Layar belakang ikut buram",
                "Saat kapsul dibesarkan", Prefs.is(this, CapGlass.BEHIND, false),
                on -> put(CapGlass.BEHIND, on)), 2);

        head("Gaya Control Center");
        choose("Gaya Control Center", new String[]{"S Center", "iOS 26"}, null, Item.STYLE,
                Prefs.of(this).getInt(Item.STYLE, 0), 8);
        note(root, "iOS 26: ikon dan warna tombol mengikuti iPhone terbaru. S Center tetap "
                + "tampilan asli aplikasi.", Ui.SOFT, 6);

        head("Warna tombol");
        LinearLayout dots = card(8);
        dots.setPadding(ui.dp(6), ui.dp(8), ui.dp(6), ui.dp(8));
        LinearLayout row = ui.line();
        int chosen = colorIndex();
        for (int i = 0; i < Theme.FIRST; i++) {
            int index = i;
            FrameLayout cell = new FrameLayout(this);
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(Theme.COLORS[i]);
            d.setStroke(ui.dp(i == chosen ? 3 : 1), i == chosen ? Ui.GREEN : 0x99FFFFFF);
            dot.setBackground(d);
            cell.addView(dot, new FrameLayout.LayoutParams(ui.dp(32), ui.dp(32),
                    Gravity.CENTER));
            cell.setContentDescription("Warna " + Theme.NAMES[i]
                    + (i == chosen ? ", dipakai" : ""));
            ui.click(cell, () -> {
                put("color", index);
                rebuild();
            });
            row.addView(cell, new LinearLayout.LayoutParams(0, ui.dp(44), 1));
        }
        dots.addView(row);

        head("Tema warna baru");
        LinearLayout themes = card(8);
        themes.setPadding(ui.dp(6), ui.dp(8), ui.dp(6), ui.dp(8));
        LinearLayout four = null;
        for (int i = Theme.FIRST; i < Theme.COLORS.length; i++) {
            int index = i;
            if ((i - Theme.FIRST) % 4 == 0) {
                four = ui.line();
                themes.addView(four);
            }
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            View dot = new View(this);
            int[] shades = Theme.gradient(i);
            // Pelangi diperlihatkan dengan beberapa warnanya sekaligus.
            GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    i == 14
                            ? new int[]{0xFFEF4444, 0xFFFB8C1A, 0xFF22A94F, 0xFF1E88F5,
                                    0xFF7C3AED}
                            : shades);
            d.setShape(GradientDrawable.OVAL);
            d.setStroke(ui.dp(i == chosen ? 3 : 1), i == chosen ? Ui.GREEN : 0x99FFFFFF);
            dot.setBackground(d);
            cell.addView(dot, new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)));
            TextView name = ui.text(Theme.NAMES[i], 11,
                    i == chosen ? Ui.GREEN : Ui.WHITE, i == chosen);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine(true);
            name.setPadding(0, ui.dp(4), 0, 0);
            cell.addView(name);
            cell.setContentDescription("Warna " + Theme.NAMES[i]
                    + (i == chosen ? ", dipakai" : ""));
            ui.click(cell, () -> {
                put("color", index);
                rebuild();
            });
            four.addView(cell, new LinearLayout.LayoutParams(0, ui.dp(66), 1));
        }

        head("Warna penggeser");
        sliderColors("Kecerahan", "sliderB");
        sliderColors("Volume", "sliderV");
        note(root, "Dipakai juga oleh panel volume di tepi layar. Pilih Ikut tema untuk kembali ke warna tema.",
                Ui.SOFT, 6);

        LinearLayout more = card(10);
        toggle(more, R.drawable.ui_fill, "Isian cairan pada penggeser", null, "liquid", true);
        toggle(more, R.drawable.ui_vibrate, "Getar halus saat disentuh", null, Haptic.KEY, true);
        link(more, R.drawable.ui_apps, "Susun dan ubah ukuran tombol",
                "Buka panel, lalu ketuk tombol +", () -> {
                    toast("Ketuk tombol + di panel untuk menyusun");
                    ask("panel", true);
                });
    }

    // Kapsul kamera.

    private void capsule() {
        title("Kapsul kamera", null, true);
        choose("Mode kapsul", new String[]{"Selalu tampil", "Sembunyi di kamera", "Mati"}, null,
                Island.MODE, Island.mode(this), 12);
        note(root, "Sembunyi di kamera: kapsul keluar hanya saat ada yang ditampilkan. Mati: "
                + "hanya muncul saat merekam layar.", Ui.SOFT, 6);
        head("Keluar sendiri saat");
        LinearLayout out = card(8);
        toggle(out, R.drawable.ui_music, "Musik diputar", null, Island.ON_MUSIC, true);
        toggle(out, R.drawable.ui_cam, "Musik memeluk kamera",
                "Mati: hanya sebentar tiap ganti lagu", Island.HUG_MUSIC, true);
        toggle(out, R.drawable.ui_clock, "Hitung mundur berjalan", null, Island.ON_TIMER, true);
        head("Saat dicas tampilkan");
        choose("Saat dicas", new String[]{"Kapsul", "Kartu penuh", "Keduanya", "Bawaan"}, null,
                Island.CHARGING, Island.chargeShow(this), 8);
        head("Lirik");
        LinearLayout lyric = card(8);
        toggle(lyric, R.drawable.ui_lyric, "Cari lirik dari internet",
                "Judul, penyanyi, album, dan panjang lagu dikirim ke lrclib.net", Lyrics.KEY,
                true);
        slider(lyric, R.drawable.ui_clock, "Waktu lirik", Lyrics.SHIFT, 20, 10, v -> v == 10
                ? "pas" : String.format(Locale.ROOT, "%+.1f dtk", (v - 10) * 0.5f));
        ui.add(lyric, new View(this), 8);
        head("Kecepatan animasi kapsul");
        choose("Kecepatan animasi", new String[]{"Halus", "Cepat"},
                new int[]{R.drawable.ui_drop, R.drawable.ui_bolt}, Island.SPEED,
                Prefs.of(this).getInt(Island.SPEED, 0), 8);
        head("Bentuk kapsul");
        choose("Bentuk kapsul", new String[]{"Bulat", "Kotak", "Membulat"}, null, Island.SHAPE,
                Prefs.of(this).getInt(Island.SHAPE, 0), 8);
        head("Piringan musik");
        choose("Piringan musik", new String[]{"Sampul lagu", "CD"}, null, Island.DISC,
                Prefs.of(this).getInt(Island.DISC, 0), 8);
        note(root, "Sampul lagu: piringan berputar memakai gambar dari pemutar musik. Tanpa "
                + "sampul, kembali ke CD.", Ui.SOFT, 6);
        head("Animasi notifikasi");
        int an = Island.anim(this);
        String[][] rows = {{"Signature", "Tetesan", "Pegas"}, {"Geser", "Zoom", "Kabut"},
                {"Aurora"}};
        for (int r = 0; r < rows.length; r++) {
            final int first = r * 3;
            int mine = an >= first && an < first + rows[r].length ? an - first : -1;
            ui.add(root, ui.segment("Animasi notifikasi " + (r + 1), rows[r], null, mine, i -> {
                put(Island.ANIM, first + i);
                rebuild();
            }), r == rows.length - 1 ? 8 : 6);
        }
        note(root, "Signature: tetesan air, kartu kaca, lalu cincin cahaya aurora dan satu kilau. "
                + "Aurora paling mencolok, Kabut paling tenang.", Ui.SOFT, 6);
        head("Paskan dengan kamera");
        LinearLayout fit = ui.add(root, bars(), 8);
        slider(fit, R.drawable.ui_height, "Jarak dari atas", Island.TOP, 60, 0,
                v -> String.valueOf(v));
        slider(fit, R.drawable.ui_width, "Lebar kapsul", Island.WIDTH, 100, 45,
                v -> String.valueOf(v));
        slider(fit, R.drawable.ui_height, "Tinggi kapsul", Island.HIGH, 40, 10,
                v -> String.valueOf(v));
        slider(fit, R.drawable.ui_width, "Lebar kapsul mendatar", Island.SIDE, 90, 46,
                v -> Math.max(30, v) + " dp");
        slider(fit, R.drawable.ui_height, "Tinggi kapsul mendatar", Island.SIDE_HIGH, 60, 32,
                v -> Math.max(10, v) + " dp");
        toggle(fit, R.drawable.ui_lock, "Animasi buka kunci",
                "Kapsul memindai di layar kunci, lalu centang hijau saat HP terbuka. "
                        + "Pemindaian wajahnya tetap oleh sistem HP", Unlock.ON, true);
        toggle(fit, R.drawable.ui_bolt, "Getar saat buka kunci", null, Unlock.HAPTIC, true);
        ui.add(root, ui.button("Coba kapsul", true, 50, () -> run("kapsul")), 14);
    }

    // Ikon status bar.

    private void statusIcons() {
        title("Ikon status bar", null, true);
        boolean on = IconBar.on(this);
        LinearLayout first = card(12);
        ui.put(first, ui.switchRow(R.drawable.ui_status, "Pakai ikon kita",
                "Mengganti ikon bawaan", on, this::statusBar));
        if (!on) {
            note(root, "Jam, notifikasi, sinyal, Wi-Fi, dan baterai diganti gaya control center.",
                    Ui.SOFT, 8);
            return;
        }
        boolean left = Prefs.is(this, IconBar.LEFT, true);
        ui.put(first, ui.switchRow(R.drawable.ui_clock, "Termasuk jam dan notifikasi",
                "Butuh akses notifikasi", left, next -> {
                    put(IconBar.LEFT, next);
                    if (!next) showNotificationIcons();
                    applied();
                }));
        boolean cover = Prefs.is(this, IconBar.COVER, false)
                || Prefs.is(this, IconBar.COVER_LEFT, false);
        ui.put(first, ui.switchRow(R.drawable.ui_cover, "Ikon dobel? Tutup bawaan",
                "Dipakai saat Shizuku tidak aktif", cover, next -> {
                    edit(e -> e.remove(COVER_AUTO).putBoolean(IconBar.COVER, next)
                            .putBoolean(IconBar.COVER_LEFT, next));
                }));
        if (left && !Need.LISTENER.granted(this)) {
            ui.add(root, ui.button("Beri akses notifikasi", true, 48,
                    () -> request(Need.LISTENER)), 10);
        }
        ui.put(first, ui.switchRow(R.drawable.ui_full, "Paksa tambalan",
                "Hanya bila ikon bawaan masih terlihat", Prefs.is(this, IconBar.FORCE, false),
                next -> put(IconBar.FORCE, next)));
        note(root, "Selama Shizuku aktif, ikon bawaan disembunyikan tanpa tambalan. Sesudah HP "
                + "dimulai ulang, jalankan Shizuku lagi. Matikan ikon kita sebelum menghapus "
                + "aplikasi.", Ui.SOFT, 8);
        head("Gaya baterai");
        choose("Gaya baterai", new String[]{"Angka di dalam", "Persen di luar"},
                new int[]{R.drawable.ui_battery, R.drawable.ui_percent}, IconBar.BATTERY,
                Prefs.of(this).getInt(IconBar.BATTERY, 0), 8);
        head("Warna ikon");
        choose("Warna ikon", new String[]{"Otomatis", "Putih", "Hitam"},
                new int[]{R.drawable.ui_wand, R.drawable.ui_sun, R.drawable.ui_moon},
                IconBar.COLOR, Prefs.of(this).getInt(IconBar.COLOR, IconBar.AUTO), 8);
        if (Build.VERSION.SDK_INT < 30) {
            note(root, "Otomatis memerlukan Android 11; pilih Putih atau Hitam.", Ui.AMBER, 6);
        }
        LinearLayout badge = card(10);
        toggle(badge, R.drawable.ui_badge, "Lencana berwarna", null, IconBar.BADGES, true);
        head("Paskan posisi");
        LinearLayout fit = ui.add(root, bars(), 8);
        slider(fit, R.drawable.ui_size, "Ukuran ikon", IconBar.SIZE, 80, 40,
                v -> (60 + v) + "%");
        if (left) {
            slider(fit, R.drawable.ui_left, "Geser sisi kiri", IconBar.LEFT_X, 60, 30,
                    v -> offset(v, 30));
        }
        slider(fit, R.drawable.ui_right, "Geser sisi kanan", IconBar.X, 60, 30,
                v -> offset(v, 30));
        slider(fit, R.drawable.ui_height, "Naik atau turun", IconBar.Y, 16, 8,
                v -> offset(v, 8));
    }

    private static String offset(int value, int middle) {
        return value == middle ? "bawaan" : (value > middle ? "+" : "") + (value - middle);
    }

    /** Layanan yang memunculkannya bila sedang berjalan, agar tidak diurus dua tempat. */
    private void showNotificationIcons() {
        if (IconBar.level(this) == IconBar.wanted(this)) return;
        if (!Shell.ready()) {
            toast("Ikon bawaan kembali setelah HP dimulai ulang atau saat "
                    + "Shizuku aktif");
        } else if (!running()) {
            IconBar.quiet(this, IconBar.wanted(this), ok -> { });
        }
    }

    /** Menyalakan atau mematikan penggantian ikon status bar. */
    private void statusBar(boolean on) {
        if (!on) {
            Prefs.of(this).edit().putBoolean(IconBar.ON, false).commit();
            if (!IconBar.restoreNative(this)) {
                toast("Izin hilang: ikon bawaan belum kembali. Jalankan Izinkan semua.");
            }
            showNotificationIcons();
            applied();
            return;
        }
        if (!running()) {
            toast("Nyalakan dulu layanan S Center");
            main.postDelayed(this::rebuild, 300);
            return;
        }
        if (IconBar.permitted(this)) {
            turnOnBar(false);
        } else if (Shell.ready()) {
            IconBar.grant(this, ok -> {
                if (!ok) toast(refused());
                turnOnBar(!ok);
            });
        } else {
            turnOnBar(true);
        }
    }

    private void turnOnBar(boolean cover) {
        boolean covered = Prefs.is(this, IconBar.COVER, false);
        boolean automatic = Prefs.is(this, COVER_AUTO, false);
        SharedPreferences.Editor e = Prefs.of(this).edit().putBoolean(IconBar.ON, true);
        if (cover && !covered) {
            e.putBoolean(IconBar.COVER, true).putBoolean(COVER_AUTO, true);
        } else if (!cover && automatic) {
            e.putBoolean(IconBar.COVER, false).remove(COVER_AUTO);
        }
        e.commit();
        if (cover) toast("Belum diizinkan lewat Shizuku: dipakai mode tutup");
        applied();
    }

    /** Mode tutup yang dinyalakan sendiri karena belum diizinkan, kini tidak diperlukan. */
    private void uncover() {
        if (!Prefs.is(this, COVER_AUTO, false)) return;
        Prefs.of(this).edit().putBoolean(IconBar.COVER, false).remove(COVER_AUTO).commit();
    }

    private void applied() {
        refreshService();
        main.post(this::rebuild);
        // Layanan menyembunyikan ikon bawaan sesaat kemudian; halaman ini menyusul.
        if (IconBar.level(this) != IconBar.wanted(this) && Shell.ready()) {
            main.postDelayed(this::rebuild, 1800);
        }
    }

    private static String refused() {
        return "Izin ditolak. Di Xiaomi, nyalakan \"Debugging USB (Setelan keamanan)\" "
                + "lalu coba lagi.";
    }

    // Notifikasi.

    private void notices() {
        title("Notifikasi", null, false);
        LinearLayout last = card(10);
        ui.put(last, ui.row(R.drawable.ui_history, "Popup terakhir", Diag.read(this), null));
        int where = Island.notifyMode(this);
        head("Tampil sebagai");
        choose("Tampil sebagai", new String[]{"Kapsul", "Popup", "Bawaan HP"},
                new int[]{R.drawable.ui_capsule, R.drawable.ui_popup, R.drawable.ui_bell},
                Island.NOTIFY, where, 8);
        note(root, where == Island.NOTIFY_CAPSULE
                ? "Turun dari kamera seperti tetesan air. Bila mode kapsul Mati, dipakai popup."
                : where == Island.NOTIFY_POPUP ? "Popup kaca meluncur dari atas."
                : "Aplikasi ini tidak menampilkan popup. Pusat notifikasi tetap bekerja.",
                Ui.SOFT, 6);
        LinearLayout how = card(10);
        if (where != Island.NOTIFY_SYSTEM) {
            ui.add(how, new LiquidBar(this, R.drawable.ui_clock, "Lama dibaca", 8,
                    (int) (Island.readMillis(this) / 1000) - 2, ui.accents(),
                    v -> (v + 2) + " detik", null, v -> put(Island.READ, v)), 8);
            toggle(how, R.drawable.ui_swipe, "Geser untuk menutup", null, Island.SWIPE, true);
        }
        link(how, R.drawable.ui_apps, "Aplikasi yang boleh muncul", "Pilih satu per satu",
                this::apps);
        head("Suara");
        LinearLayout sound = card(8);
        toggle(sound, R.drawable.ui_speaker, "Suara notifikasi",
                "Mengikuti volume dering", "sound", true);
        toggle(sound, R.drawable.ui_vibrate, "Getar", null, "vibrate", true);
        toggle(sound, R.drawable.ui_mute, "Bisukan suara bawaan", "Agar tidak dobel",
                "muteNative", true);
        head("Privasi dan permainan");
        LinearLayout privacy = card(8);
        toggle(privacy, R.drawable.ui_eyeoff, "Sembunyikan isi pesan", null, "hideContent",
                false);
        toggle(privacy, R.drawable.ui_full, "Sembunyikan popup saat layar penuh",
                "Juga kapsul dan animasi cas", "hideFullscreen", true);
        head("Popup bawaan HP");
        LinearLayout phone = card(8);
        toggle(phone, R.drawable.ui_popwin, "Ganti popup bawaan",
                "Notifikasi bawaan dihapus saat popup kita tampil", "removeNative", true);
        boolean heads = heads();
        ui.put(phone, ui.row(R.drawable.ui_term,
                heads ? "Matikan popup bawaan" : "Popup bawaan sedang mati",
                heads ? "Semua aplikasi, butuh Shizuku"
                        : "Nyalakan lagi sebelum menghapus aplikasi",
                ui.small(heads ? "Matikan" : "Nyalakan", false, () -> headsUp(!heads))));
        ui.add(root, ui.button("Coba notifikasi", true, 50, () -> {
            if (postTest()) main.postDelayed(this::rebuild, 1500);
        }), 14);
    }

    private boolean heads() {
        return Settings.Global.getInt(getContentResolver(),
                "heads_up_notifications_enabled", 1) == 1;
    }

    private void apps() {
        Map<String, String> apps = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : getPackageManager().queryIntentActivities(launcher, 0)) {
            String pkg = r.activityInfo.packageName;
            if (!pkg.equals(getPackageName())) {
                apps.put(r.loadLabel(getPackageManager()) + "\n" + pkg, pkg);
            }
        }
        String[] labels = apps.keySet().toArray(new String[0]);
        Set<String> blocked = Prefs.blocked(this);
        boolean[] checked = new boolean[labels.length];
        for (int i = 0; i < labels.length; i++) {
            checked[i] = !blocked.contains(apps.get(labels[i]));
        }
        String[] names = new String[labels.length];
        for (int i = 0; i < labels.length; i++) names[i] = labels[i].split("\n")[0];
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Popup dan suara untuk")
                .setMultiChoiceItems(names, checked, (d, i, on) -> {
                    if (on) blocked.remove(apps.get(labels[i]));
                    else blocked.add(apps.get(labels[i]));
                })
                .setPositiveButton("Simpan", (d, w) ->
                        Prefs.of(this).edit().putStringSet("blocked", blocked).commit())
                .setNegativeButton("Batal", null).show();
        dialog.getListView().setVerticalScrollBarEnabled(false);
    }

    // Lanjutan, izin, dan riwayat.

    private void advanced() {
        title("Lanjutan", null, false);
        head("Gerakan geser");
        LinearLayout swipe = card(8);
        toggle(swipe, R.drawable.ui_swipe, "Geser kiri atas", "Membuka pusat notifikasi",
                "leftSwipe", true);
        toggle(swipe, R.drawable.ui_game, "Matikan saat layar mendatar", "Untuk game",
                "noSwipeLand", false);
        head("Cara tombol koneksi bekerja");
        boolean direct = Prefs.is(this, "modeB", false);
        ui.add(root, ui.segment("Tombol koneksi",
                new String[]{"Buka menu HP", "Langsung (Shizuku)"},
                new int[]{R.drawable.ui_popwin, R.drawable.ui_bolt}, direct ? 1 : 0, i -> {
                    put("modeB", i == 1);
                    rebuild();
                }), 8);
        if (direct && !Shell.ready()) {
            LinearLayout wait = ui.add(root, ui.card(0x14FFC857, 0x66FFC857, 14, 2), 8);
            ui.put(wait, ui.row(R.drawable.ui_term, "Shizuku belum siap",
                    "Sementara tombol membuka menu HP",
                    ui.small("Buka", false, () -> request(Need.SHIZUKU)), Ui.AMBER));
        }
        head("Diatur di dalam panel");
        LinearLayout inside = card(8);
        ui.put(inside, ui.row(R.drawable.ui_moon, "Fokus dan jadwal tidur",
                "Tahan tombol Fokus", null));
        ui.put(inside, ui.row(R.drawable.ui_plug, "Nama dan sandi hotspot",
                "Tahan tombol Hotspot", null));
        ui.put(inside, ui.row(R.drawable.ui_mic, "Suara rekaman", "Tahan tombol Rekam", null));
        ui.put(inside, ui.row(R.drawable.ui_apps, "Susun dan ubah ukuran tombol",
                "Tombol + atau tahan area kosong", null));
        head("Izin dan perawatan");
        LinearLayout care = card(8);
        link(care, R.drawable.ui_key, "Semua izin", "Periksa dan perbaiki satu per satu",
                () -> go("izin"));
        link(care, R.drawable.ui_repeat, "Ulangi penyiapan", "Periksa lagi langkah demi langkah", () -> {
            SharedPreferences.Editor e = Prefs.of(this).edit()
                    .putBoolean(SETUP, false).putBoolean(PERMS_DONE, false)
                    .putBoolean(Need.MANUAL_DONE, false);
            for (Need n : Need.values()) e.remove("skip_" + n.name());
            e.commit();
            page = "beranda";
            shownStep = -1;
            entering = true;
            build();
            scroll.scrollTo(0, 0);
        });
        if (Build.VERSION.SDK_INT >= 30) {
            link(care, R.drawable.ui_history, "Riwayat layanan berhenti",
                    "Untuk mencari penyebab", () -> go("riwayat"));
        }
        ui.put(care, ui.row(R.drawable.ui_undo, "Pulihkan ikon dan popup bawaan",
                "Lakukan sebelum menghapus aplikasi",
                ui.small("Pulihkan", false, this::restoreAll)));
        head("Tentang");
        footer();
    }

    private void permissions() {
        title("Semua izin", "Urut sesuai langkah penyiapan.", true);
        String[] groups = {"1. Layanan", "2. Notifikasi", "3. Agar tetap hidup",
                "4. Izin tombol", "5. Shizuku (opsional)"};
        for (int step = 0; step < groups.length; step++) {
            head(groups[step]);
            LinearLayout list = card(8);
            for (Need n : Need.values()) {
                if (n.step != step || !n.applies()) continue;
                boolean ok = n.granted(this);
                View side;
                if (n.manual()) {
                    side = ui.small(ok ? "Periksa" : "Buka", !ok, () -> {
                        request(n);
                        if (!Need.LOCK.granted(this) && n == Need.LOCK) confirmManual();
                    });
                } else {
                    side = ok ? ui.check() : ui.small("Beri", true, () -> request(n));
                }
                ui.put(list, ui.row(n.icon, n.title, n.manual()
                        ? n.use + (ok ? " (kamu tandai sudah)" : " (belum ditandai)") : n.use,
                        side, ok ? Ui.GREEN : Ui.WHITE));
            }
            if (step == 2 && !Need.LOCK.granted(this)) {
                ui.add(root, ui.button("Tandai ketiganya sudah", false, 44,
                        this::confirmManual), 8);
            }
        }
        note(root, "Status jaringan, getar, alarm, sinkron, NFC, dan internet (hanya lirik) "
                + "diberikan otomatis saat dipasang.", Ui.SOFT, 12);
    }

    /** Catatan dari sistem tentang mengapa proses layanan terakhir dihentikan. */
    @android.annotation.TargetApi(30)
    private void history() {
        title("Riwayat berhenti", "Tiga catatan terakhir dari sistem.", true);
        LinearLayout list = card(12);
        for (ApplicationExitInfo e : getSystemService(ActivityManager.class)
                .getHistoricalProcessExitReasons(getPackageName(), 0, 30)) {
            if (!getPackageName().equals(e.getProcessName())) continue;
            String when = new SimpleDateFormat("d MMM HH:mm", new Locale("id"))
                    .format(new Date(e.getTimestamp()));
            ui.put(list, ui.row(R.drawable.ui_history,
                    when + ": " + reason(e.getReason()),
                    "Kode " + e.getReason()
                            + (e.getDescription() == null ? "" : ". " + e.getDescription()),
                    null));
            if (list.getChildCount() >= 5) break;
        }
        if (list.getChildCount() == 0) {
            ui.put(list, ui.row(R.drawable.ui_check, "Belum ada catatan", null, null, Ui.GREEN));
        }
    }

    @android.annotation.TargetApi(30)
    private String reason(int code) {
        switch (code) {
            case ApplicationExitInfo.REASON_USER_REQUESTED: return "Dihentikan pengguna/sistem";
            case ApplicationExitInfo.REASON_USER_STOPPED: return "Pengguna dihentikan";
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "Memori penuh";
            case ApplicationExitInfo.REASON_CRASH:
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "Aplikasi error";
            case ApplicationExitInfo.REASON_ANR: return "Aplikasi tidak merespons";
            case ApplicationExitInfo.REASON_SIGNALED: return "Dimatikan sistem";
            case ApplicationExitInfo.REASON_PERMISSION_CHANGE: return "Izin berubah";
            default: return "Lainnya";
        }
    }

    // Shizuku.

    private void headsUp(boolean on) {
        if (!shizuku()) return;
        Shell.run(this, shell -> shell.toggle("headsup", on), ok -> {
            if (!ok) toast("Tidak didukung di HP ini");
            main.postDelayed(this::rebuild, 400);
        });
    }

    private void recordConsent(boolean silent) {
        if (!shizuku()) return;
        Shell.run(this, shell -> shell.toggle("record_consent", silent), ok -> {
            boolean worked = ok && Need.recordsSilently(this) == silent;
            Log.i("ControlCenter", "izin rekam diam " + silent + ": " + worked);
            if (!worked) toast("Tidak didukung di HP ini");
            main.postDelayed(this::rebuild, 400);
        });
    }

    /** Memastikan Shizuku siap; bila belum, memintanya. */
    private boolean shizuku() {
        if (Shell.ready()) return true;
        toast("Jalankan dan izinkan Shizuku dahulu, lalu ketuk lagi");
        try {
            if (Shizuku.pingBinder()) Shizuku.requestPermission(2);
        } catch (Throwable ignored) { }
        return false;
    }

    private void allowAll() {
        if (!shizuku()) return;
        IconBar.grant(this, ok -> {
            Log.i("ControlCenter", "izin pengaturan sistem: " + ok);
            if (!ok) toast(refused());
            else uncover();
            if (!Need.recordsSilently(this)) recordConsent(true);
            applied();
        });
    }

    private void restoreAll() {
        Prefs.of(this).edit().putBoolean(IconBar.ON, false).commit();
        boolean icons = IconBar.restoreNative(this);
        Log.i("ControlCenter", "kembalikan semua: ikon " + icons);
        showNotificationIcons();
        if (!icons) toast("Ikon bawaan belum kembali. Izinkan lewat Shizuku lalu coba lagi.");
        boolean heads = heads();
        if (!Need.recordsSilently(this) && !IconBar.overlayAllowed(this) && heads) {
            if (icons) toast("Sudah dikembalikan");
        } else if (shizuku()) {
            Shell.run(this, shell -> {
                if (!heads) shell.toggle("headsup", true);
                shell.toggle("overlay", false);
                return shell.toggle("record_consent", false);
            }, ok -> {
                Log.i("ControlCenter", "izin tambahan dicabut: " + ok);
                if (ok && icons) toast("Sudah dikembalikan");
                main.postDelayed(this::applied, 400);
            });
        }
        applied();
    }

    // Bantuan.

    private void refreshService() {
        sendBroadcast(new Intent(OverlayService.REFRESH).setPackage(getPackageName()));
    }

    @SuppressWarnings("deprecation")
    private boolean running() {
        for (ActivityManager.RunningServiceInfo s : getSystemService(ActivityManager.class)
                .getRunningServices(50)) {
            if (OverlayService.class.getName().equals(s.service.getClassName())) return true;
        }
        return false;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void start(Intent i) {
        try {
            startActivity(i);
        } catch (Exception e) {
            toast("Menu tidak tersedia");
        }
    }

    private void open(String action, boolean forPackage) {
        Intent i = new Intent(action);
        if (forPackage) i.setData(Uri.parse("package:" + getPackageName()));
        start(i);
    }
}

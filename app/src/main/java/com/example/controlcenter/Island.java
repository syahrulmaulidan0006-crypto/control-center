package com.example.controlcenter;

import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.Surface;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Kapsul melayang di balik kamera: memutuskan kapan ia keluar, apa isinya (musik, notifikasi,
 * cas, hitung mundur, rekaman), dan kapan masuk lagi. Gambarnya ada di CapsuleView.
 */
class Island {
    static final String MODE = "capMode", TOP = "capTop", WIDTH = "capWidth",
            ON_MUSIC = "capMusic", HUG_MUSIC = "capHug", ON_TIMER = "capTimer",
            NOTIFY = "notifyMode", CHARGING = "chargeShow", TIMER_END = "timerEnd",
            READ = "noteRead", SPEED = "noteSpeed", SWIPE = "swipeClose",
            SHAPE = "capShape", SIDE = "capSide", DISC = "capDisc", ANIM = "noteAnim2",
            HIGH = "capHigh", SIDE_HIGH = "capSideHigh";

    /** Bentuk kapsul: 0 bulat penuh, 1 kotak, 2 kotak membulat. */
    static int shape(Context c) { return Prefs.of(c).getInt(SHAPE, 0); }

    static boolean square(Context c) { return shape(c) == 1; }

    /** Bulat penuh: ujung kapsul setengah lingkaran sempurna. */
    static boolean pill(Context c) { return shape(c) == 0; }

    /** Sudut kartu: bulat mengikuti desain, kotak bersudut halus, atau membulat sedang. */
    static float corner(Context c, float round) {
        int s = shape(c);
        return s == 1 ? Math.min(round * 0.22f, 8) : s == 2 ? Math.min(round * 0.6f, 22) : round;
    }

    /** Sudut kapsul kecil di kamera untuk bentuk selain bulat penuh. */
    static float hugEdge(Context c) { return shape(c) == 1 ? 4 : 11; }

    /** Piringan musik: sampul lagu (0) atau CD (1). */
    static boolean coverDisc(Context c) { return Prefs.of(c).getInt(DISC, 0) == 0; }

    /**
     * Pilihan animasi notifikasi: 0 Signature, 1 Tetesan, 2 Pegas, 3 Geser, 4 Zoom,
     * 5 Kabut, 6 Aurora.
     */
    static int anim(Context c) {
        return Math.max(0, Math.min(6, Prefs.of(c).getInt(ANIM, 0)));
    }

    /**
     * Nomor gaya yang dipakai penggambar: 0 tetesan, 1 pegas, 2 geser, 3 zoom, 4 kabut,
     * 5 aurora, 6 Signature (tetesan dengan cahaya aurora).
     */
    static int style(Context c) {
        int a = anim(c);
        return a == 0 ? 6 : a - 1;
    }

    /** Lama notifikasi dibaca sesudah terbuka penuh: 2 sampai 10 detik. */
    static long readMillis(Context c) {
        return (2 + Math.max(0, Math.min(8, Prefs.of(c).getInt(READ, 2)))) * 1000L;
    }
    /** Pilihan mode kapsul. */
    static final int ALWAYS = 0, HIDDEN = 1, OFF = 2;
    /** Pilihan tempat notifikasi. */
    static final int NOTIFY_CAPSULE = 0, NOTIFY_POPUP = 1, NOTIFY_SYSTEM = 2;
    /** Pilihan tampilan saat dicas. */
    static final int CHARGE_CAPSULE = 0, CHARGE_FULL = 1, CHARGE_BOTH = 2, CHARGE_SYSTEM = 3;
    /** Jenis isi kapsul. */
    static final int NONE = 0, TIMER = 1, MUSIC = 2, CHARGE = 3, RECORD = 4, NOTICE = 5,
            IDLE = 6;

    static int mode(Context c) {
        // Pengaturan dari versi lama: kapsul dimatikan.
        return Prefs.of(c).getInt(MODE, Prefs.is(c, "island", true) ? HIDDEN : OFF);
    }

    static int notifyMode(Context c) {
        return Prefs.of(c).getInt(NOTIFY, Prefs.is(c, "popup", true) ? NOTIFY_POPUP
                : NOTIFY_SYSTEM);
    }

    static int chargeShow(Context c) {
        return Prefs.of(c).getInt(CHARGING, Prefs.is(c, "chargeAnim", true) ? CHARGE_BOTH
                : CHARGE_SYSTEM);
    }

    private final OverlayService service;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private CapsuleView view;
    /** Latar buram seluruh layar, di belakang kapsul; null bila tidak dipakai. */
    private ImageView wall;
    private final ExecutorService painter = Executors.newSingleThreadExecutor();
    private WindowManager.LayoutParams params;
    private boolean running, typing, touching;
    private long chargeUntil, peekUntil;
    /** Kartu yang menunggu potret layar sebelum dibuka. */
    private int pending = NONE;
    private int attempt;
    /** Nomor potret saat jari menyentuh kapsul; -1 bila bukan dari sentuhan. */
    private int touchShot = -1;
    private Lyrics.Result words;
    private long wordsAt;
    private float downX, downY;
    private boolean dragging;
    private View.OnTouchListener swipe;

    // Isi yang sedang ditampilkan.
    private long timerEnd;
    private int level;
    private MediaController player;
    private PlaybackState state;
    private Bitmap cover;
    private String title = "", artist = "", album = "";
    private long duration;
    private boolean playing;

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            update();
            if (running) handler.postDelayed(this, 1000);
        }
    };
    private final Runnable autoClose = this::closeCard;
    private SideCapsule side;

    Island(OverlayService service) {
        this.service = service;
        wm = service.getSystemService(WindowManager.class);
    }

    void start() {
        running = true;
        refresh();
    }

    /** Periksa keadaan sekarang juga. */
    void refresh() {
        handler.removeCallbacks(poll);
        if (running) handler.post(poll);
    }

    /** Periksa lagi sesaat kemudian, setelah pemutar musik sempat berubah. */
    void soon() { handler.postDelayed(this::refresh, 250); }

    /** Ukuran layar atau huruf diubah: kapsul dipasang ulang dengan ukuran yang baru. */
    void resized() {
        if (view != null && Math.abs(view.u - unit()) > 0.01f) remove();
        if (side != null) removeSide();
        refresh();
    }

    /** Piksel per satuan desain: kartu selebar layar, kecuali di layar yang sangat lebar. */
    private float unit() {
        DisplayMetrics screen = new DisplayMetrics();
        service.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY)
                .getRealMetrics(screen);
        return Math.min(Math.min(screen.widthPixels, screen.heightPixels) / 390f,
                service.getResources().getDisplayMetrics().density * 1.15f);
    }

    /** Hapus tanpa animasi, misalnya karena posisinya diubah di pengaturan. */
    void reset() {
        remove();
        refresh();
    }

    void stop() {
        running = false;
        painter.shutdownNow();
        handler.removeCallbacksAndMessages(null);
        remove();
    }

    /** Dicas dan kapsul yang dipilih: mekar sebentar lalu memeluk kamera. */
    boolean charging() {
        chargeUntil = SystemClock.elapsedRealtime() + 9000;
        readBattery();
        if (mode(service) != OFF && usable(true) && !typing && card() != NOTICE) {
            open(CHARGE, null);
            return true;
        }
        refresh();
        return false;
    }

    /** Tes dari aplikasi: buka kartu cas atau musik. Mengembalikan alasan bila tidak bisa. */
    String demo(boolean music) {
        if (mode(service) == OFF) return "Kapsul kamera sedang Mati";
        if (!usable(true) || typing) return "Tutup panel atau popup, pakai layar tegak";
        if (music) {
            readMusic();
            if (player == null) return "Putar lagu dulu, lalu coba lagi";
            open(MUSIC, null);
        } else {
            charging();
        }
        return null;
    }

    /** Sesudah animasi cas selayar penuh: cukup memeluk kamera beberapa detik. */
    void chargingHug() {
        chargeUntil = SystemClock.elapsedRealtime() + 5000;
        refresh();
    }

    void unplugged() {
        chargeUntil = 0;
        if (card() == CHARGE) closeCard();
        refresh();
    }

    boolean typing() { return typing; }

    /** Tampilkan notifikasi lewat kapsul; false bila keadaannya tidak memungkinkan. */
    boolean notify(StatusBarNotification note) {
        if (mode(service) == OFF || !usable(false)) return false;
        readMusic();
        open(NOTICE, note);
        return true;
    }

    private int card() {
        return pending != NONE ? pending : side != null ? side.card()
                : view == null ? NONE : view.card();
    }

    private boolean portrait() {
        return service.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT;
    }

    private boolean locked() {
        return service.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    /** Layar bisa ditempati kapsul. Saat terkunci hanya untuk pengisian daya. */
    private boolean usable(boolean charge) {
        return !service.busy()
                && service.getSystemService(PowerManager.class).isInteractive()
                && (charge || !locked());
    }

    private void update() {
        boolean recording = RecordService.since > 0;
        if (!portrait()) {
            if (service.busy() || !service.getSystemService(PowerManager.class).isInteractive()) {
                remove();
                return;
            }
            sideUpdate(recording);
            return;
        }
        if (side != null) removeSide();
        if (service.busy() || !service.getSystemService(PowerManager.class).isInteractive()
                || !recording && !portrait()) {
            // Selagi jari masih menarik panel dari kapsul, jendelanya hanya disembunyikan.
            if (dragging && view != null) view.setAlpha(0);
            else remove();
            return;
        }
        if (view != null && !dragging) view.setAlpha(1);
        boolean locked = locked();
        readMusic();
        long end = MusicListener.countdown();
        if (end == 0) end = Prefs.of(service).getLong(TIMER_END, 0);
        long now = System.currentTimeMillis();
        timerEnd = end > now ? end : 0;
        boolean charge = SystemClock.elapsedRealtime() < chargeUntil;
        if (charge) readBattery();

        int open = card();
        if (open != NONE) {
            if (locked && open != CHARGE) { remove(); return; }
            if (open == MUSIC && player == null || open == TIMER && timerEnd == 0
                    || open == RECORD && !recording) closeCard();
            if (view != null) view.kick();
            return;
        }
        int mode = mode(service);
        // Musik didahulukan; rekaman tetap terlihat sebagai titik merah di piringan.
        boolean music = mode != OFF && playing && Prefs.is(service, ON_MUSIC, true)
                && (mode == ALWAYS || Prefs.is(service, HUG_MUSIC, true)
                || SystemClock.elapsedRealtime() < peekUntil);
        int kind = recording ? (music ? MUSIC : RECORD) : NONE;
        if (mode != OFF && kind == NONE) {
            if (charge) kind = CHARGE;
            else if (timerEnd > 0 && Prefs.is(service, ON_TIMER, true)) kind = TIMER;
            else if (playing && Prefs.is(service, ON_MUSIC, true) && (mode == ALWAYS
                    || Prefs.is(service, HUG_MUSIC, true)
                    || SystemClock.elapsedRealtime() < peekUntil)) kind = MUSIC;
            else if (mode == ALWAYS) kind = IDLE;
        }
        if (locked && kind != CHARGE) { remove(); return; }
        if (kind == NONE) {
            if (view != null) {
                CapsuleView old = view;
                old.leave(() -> { if (view == old && old.card() == NONE) remove(); });
            }
            return;
        }
        boolean fresh = view == null;
        if (fresh && !add()) return;
        if (view.hug() != kind) {
            Log.i("ControlCenter", "kapsul tampil: " + kind);
        }
        view.hug(kind, true);
        size(view.hugWidth(), view.hugHeight());
    }

    private void readBattery() {
        Intent battery = service.registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery != null) {
            level = Math.max(0, Math.min(100,
                    battery.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100
                            / Math.max(1, battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100))));
        }
    }

    private void readMusic() {
        MediaController found = null;
        playing = false;
        try {
            for (MediaController c : service.getSystemService(MediaSessionManager.class)
                    .getActiveSessions(new ComponentName(service, MusicListener.class))) {
                PlaybackState s = c.getPlaybackState();
                boolean on = s != null && s.getState() == PlaybackState.STATE_PLAYING;
                if (found == null || on) found = c;
                if (on) { playing = true; break; }
            }
        } catch (SecurityException ignored) {
            // Izin akses notifikasi belum diberikan.
        }
        player = found;
        state = found == null ? null : found.getPlaybackState();
        String before = title, singer = artist;
        long length = duration;
        cover = null;
        title = artist = album = "";
        duration = 0;
        MediaMetadata m = found == null ? null : found.getMetadata();
        if (m == null) return;
        title = string(m, MediaMetadata.METADATA_KEY_TITLE);
        artist = string(m, MediaMetadata.METADATA_KEY_ARTIST);
        album = string(m, MediaMetadata.METADATA_KEY_ALBUM);
        duration = Math.max(0, m.getLong(MediaMetadata.METADATA_KEY_DURATION));
        cover = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (cover == null) cover = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (cover == null) cover = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        if (!title.equals(before) || !artist.equals(singer) || duration != length) words = null;
        // Lagu baru: perlihatkan sebentar walau tidak diminta terus memeluk kamera.
        if (playing && !title.equals(before)) peekUntil = SystemClock.elapsedRealtime() + 5000;
    }

    private static String string(MediaMetadata m, String key) {
        CharSequence v = m.getText(key);
        return v == null ? "" : v.toString();
    }

    // Dibaca oleh gambar kapsul dan isi kartu.

    boolean playing() { return playing; }
    MediaController player() { return player; }
    Bitmap cover() { return cover; }
    String title() { return title; }
    String artist() { return artist; }
    long duration() { return duration; }
    int level() { return level; }

    /** Posisi lagu sekarang dalam milidetik. */
    long position() {
        if (state == null) return 0;
        long at = state.getPosition();
        if (playing && state.getLastPositionUpdateTime() > 0) {
            at += (long) ((SystemClock.elapsedRealtime() - state.getLastPositionUpdateTime())
                    * state.getPlaybackSpeed());
        }
        return Math.max(0, duration > 0 ? Math.min(duration, at) : at);
    }

    void seek(long millis) {
        if (player == null) return;
        player.getTransportControls().seekTo(millis);
        soon();
    }

    /** Dipanggil tiap bingkai kartu musik, jadi hasilnya disimpan sebentar. */
    Lyrics.Result lyrics() {
        long now = SystemClock.elapsedRealtime();
        if (words == null || now - wordsAt > 400) {
            wordsAt = now;
            words = Lyrics.of(service, title, artist, album, duration);
        }
        return words;
    }

    /** Tombol di bagian lirik: nyalakan, cari lagi, atau coba lagi. */
    void lyricsAction() {
        Lyrics.Result now = lyrics();
        if (now.state == Lyrics.OFF) {
            Prefs.of(service).edit().putBoolean(Lyrics.KEY, true).apply();
        } else {
            Lyrics.forget(title, artist, duration);
        }
        words = null;
        if (view != null) view.kick();
    }

    /** Kartu musik: gaya iOS 26 bila dipilih di Tema, selain itu kartu S Center. */
    private Face music(float unit) {
        return Prefs.of(service).getInt(Item.STYLE, 0) == 1 ? new IosMusicFace(service, unit, this)
                : new MusicFace(service, unit, this);
    }

    boolean liquid() { return view == null || view.skin() == null || view.skin().liquid; }

    /** Sisa waktu hitung mundur. */
    String clock() {
        return MusicFace.clock(Math.max(0, timerEnd - System.currentTimeMillis() + 999));
    }

    void openPlayer() {
        if (player == null || player.getSessionActivity() == null) return;
        if (Notes.send(service, player.getSessionActivity(), null)) closeCard();
    }

    void hideTimer() {
        // Hanya menyembunyikan kapsul; pengatur waktunya ada di aplikasi Jam.
        Prefs.of(service).edit().remove(TIMER_END).apply();
        MusicListener.hideCountdown();
        timerEnd = 0;
        closeCard();
    }

    // Jendela dan kartu.

    /** Letak kamera menurut sistem; bila tidak diketahui dianggap di tengah status bar. */
    private CapsuleView.Camera camera(float unit, int offset) {
        CapsuleView.Camera camera = new CapsuleView.Camera();
        Display display = service.getSystemService(DisplayManager.class)
                .getDisplay(Display.DEFAULT_DISPLAY);
        DisplayMetrics screen = new DisplayMetrics();
        display.getRealMetrics(screen);
        int id = service.getResources().getIdentifier("status_bar_height", "dimen", "android");
        float bar = id > 0 ? service.getResources().getDimensionPixelSize(id)
                : 28 * screen.density;
        camera.bottom = bar / unit;
        camera.top = Math.max(1, camera.bottom - 22);
        DisplayCutout cutout = display.getCutout();
        Rect hole = cutout == null ? null : cutout.getBoundingRectTop();
        // Lubang yang terlalu lebar bukan kamera di tengah; pakai perkiraan.
        if (hole != null && !hole.isEmpty() && hole.width() < screen.widthPixels * 0.7f) {
            camera.shift = (hole.exactCenterX() - screen.widthPixels / 2f) / unit;
            camera.width = hole.width() / unit;
            camera.bottom = hole.bottom / unit;
            camera.top = hole.top / unit;
        }
        camera.top = Math.max(0.5f, camera.top - offset / unit);
        camera.bottom = Math.max(20, Math.min(70, camera.bottom - offset / unit));
        camera.width = Math.max(30, Math.min(150, camera.width));
        camera.hug = 170 + Prefs.of(service).getInt(WIDTH, 45) * 1.3f;
        return camera;
    }

    private boolean add() {
        DisplayMetrics screen = service.getResources().getDisplayMetrics();
        float unit = unit();
        int offset = Math.round(Prefs.of(service).getInt(TOP, 0) * screen.density);
        Glass.load(service);
        CapsuleView made = new CapsuleView(service, this, camera(unit, offset), unit);
        params = service.params(made.hugWidth(), made.hugHeight(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.y = offset;
        // Dipasang lebih dulu agar berada di bawah kapsul.
        removeWall();
        addWall();
        try { wm.addView(made, params); }
        catch (RuntimeException e) {
            removeWall();
            return false;
        }
        view = made;
        return true;
    }

    private void size(int width, int height) {
        if (view == null || params.width == width && params.height == height) return;
        params.width = width;
        params.height = height;
        wm.updateViewLayout(view, params);
    }

    private void open(int kind, StatusBarNotification note) {
        if (!portrait()) {
            sideOpen(kind, note);
            return;
        }
        int shot = touchShot;
        touchShot = -1;
        if (view == null && !add()) return;
        handler.removeCallbacks(autoClose);
        releaseKeyboard();
        pending = kind;
        int mine = ++attempt;
        CapsuleView target = view;
        Runnable show = () -> {
            if (view != target || mine != attempt || pending != kind) return;
            pending = NONE;
            // Potret belum selesai diolah: kartunya memakai isian biasa.
            if (target.skin() == null) {
                Log.i("ControlCenter", "kaca kapsul tidak sempat");
                target.skin(new CapGlass(service), null);
            }
            Face face = kind == MUSIC ? music(target.u)
                    : kind == CHARGE ? new ChargeFace(service, target.u, this)
                    : kind == NOTICE ? new NoticeFace(service, target.u, this, note)
                    : new ActionFace(service, target.u, this, kind == RECORD);
            size(service.getResources().getDisplayMetrics().widthPixels, target.cardHeight(kind));
            target.open(kind, face);
            schedule(kind);
            Log.i("ControlCenter", "kartu kapsul: " + kind);
        };
        if (target.card() != NONE) {
            // Kartu lama masih di layar, jadi memotret sekarang akan ikut memuatnya.
            show.run();
            return;
        }
        // Kaca milik kartu sebelumnya tidak dipakai lagi.
        target.skin(null, null);
        // Sesudah potret siap, gambarnya diburamkan dulu di luar utas utama.
        int[] used = new int[1];
        Runnable paintThen = () -> {
            if (view != target || mine != attempt || pending != kind) return;
            CapGlass skin = new CapGlass(service);
            Bitmap half = Frost.half();
            if (Frost.generation() == used[0] || half == null) {
                target.skin(skin, null);
                show.run();
                return;
            }
            skin.screenWidth = Frost.screenWidth();
            skin.screenHeight = Frost.screenHeight();
            float unit = target.u;
            painter.execute(() -> {
                try { skin.prepare(half, unit); }
                catch (RuntimeException | OutOfMemoryError e) {
                    Log.w("ControlCenter", "kaca kapsul gagal diolah: " + e);
                }
                handler.post(() -> {
                    if (view != target || mine != attempt || pending != kind) return;
                    if (skin.card != null) Frost.enable(target);
                    target.skin(skin, behind(skin));
                    Log.i("ControlCenter", "kaca kapsul: " + (skin.card != null) + " gaya "
                            + (skin.liquid ? "cair" : "kaca") + (skin.blurred ? " buram"
                            : " bening"));
                    show.run();
                });
            });
        };
        if (shot >= 0) {
            // Layar sudah dipotret saat jari menyentuh; tunggu hasilnya saja, karena
            // sistem menolak dua potret yang terlalu rapat.
            long until = SystemClock.uptimeMillis() + 450;
            used[0] = shot;
            handler.post(new Runnable() {
                @Override public void run() {
                    if (Frost.generation() == shot && SystemClock.uptimeMillis() < until) {
                        handler.postDelayed(this, 30);
                        return;
                    }
                    paintThen.run();
                }
            });
        } else {
            // Kacanya memakai potret layar, sama seperti popup dan control center.
            Frost.disable(target);
            service.thaw();
            used[0] = Frost.generation();
            Frost.capture(service, paintThen);
        }
        // Di HP yang sedang sibuk (misalnya baru dicolok) potretnya bisa agak lama.
        handler.postDelayed(show, 1800);
    }

    /** Jendela latar buram yang tidak menerima sentuhan, tepat di bawah kapsul. */
    private View behind(CapGlass skin) {
        if (wall == null || skin.wall == null) return null;
        wall.setImageBitmap(skin.wall);
        return wall;
    }

    private void addWall() {
        if (!Prefs.is(service, CapGlass.BEHIND, false)) return;
        ImageView made = new ImageView(service);
        made.setScaleType(ImageView.ScaleType.FIT_XY);
        // Sedikit digelapkan.
        made.setColorFilter(0x2E000000, android.graphics.PorterDuff.Mode.SRC_ATOP);
        made.setVisibility(View.GONE);
        DisplayMetrics screen = new DisplayMetrics();
        service.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY)
                .getRealMetrics(screen);
        WindowManager.LayoutParams p = service.params(screen.widthPixels, screen.heightPixels,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.format = PixelFormat.TRANSLUCENT;
        try {
            wm.addView(made, p);
            wall = made;
        } catch (RuntimeException e) {
            Log.w("ControlCenter", "latar buram gagal dipasang: " + e);
        }
    }

    private void schedule(int kind) {
        handler.removeCallbacks(autoClose);
        long notice = (view == null ? 1800 : view.opening()) + readMillis(service);
        handler.postDelayed(autoClose, kind == NOTICE ? notice : kind == CHARGE ? 4800
                : kind == MUSIC ? 20000 : 7000);
    }

    void closeCard() {
        handler.removeCallbacks(autoClose);
        releaseKeyboard();
        if (side != null) {
            pending = NONE;
            SideCapsule target = side;
            target.close(() -> { if (side == target) refresh(); });
            return;
        }
        if (view == null) return;
        if (pending != NONE) {
            pending = NONE;
            if (view.card() == NONE) {
                refresh();
                return;
            }
        }
        CapsuleView target = view;
        int kind = target.card();
        if (kind == NONE) return;
        target.close(() -> closed(target, kind));
    }

    private void closed(CapsuleView target, int kind) {
        if (view != target) return;
        Frost.disable(target);
        size(target.hugWidth(), target.hugHeight());
        if (kind == CHARGE && SystemClock.elapsedRealtime() < chargeUntil + 3000) {
            // Bentuk akhirnya sama dengan bentuk kecil, jadi disambung tanpa gerak.
            chargeUntil = SystemClock.elapsedRealtime() + 3000;
            target.hug(CHARGE, false);
        }
        update();
        // Tidak ada yang perlu ditampilkan lagi.
        if (view == target && target.hug() == NONE && target.card() == NONE
                && pending == NONE) remove();
    }

    /** Notifikasi dilempar dengan jari: langsung hilang tanpa animasi air. */
    void thrown(CapsuleView target) {
        if (view != target || pending != NONE) return;
        handler.removeCallbacks(autoClose);
        releaseKeyboard();
        int kind = target.card();
        if (kind == NONE) return;
        Log.i("ControlCenter", "notifikasi kapsul dilempar");
        target.vanish();
        closed(target, kind);
    }

    /** Sentuhan di luar kartu. Notifikasi dibiarkan agar tidak hilang tanpa sengaja. */
    void outside() {
        if (side != null) return;
        int open = view == null ? NONE : view.card();
        if (open == NOTICE) view.hideBehind();
        else if (open != NONE) closeCard();
    }

    /** Selama disentuh kartunya jangan menutup sendiri. */
    void touched(int action) {
        if (card() == NONE) return;
        if (action == MotionEvent.ACTION_DOWN) {
            touching = true;
            handler.removeCallbacks(autoClose);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (typing) {
                // Dibiarkan terbuka semenit sejak sentuhan terakhir.
                handler.postDelayed(autoClose, 60000);
            } else if (touching) {
                schedule(card());
            }
            touching = false;
        }
    }

    /**
     * Kapsul kecil: ketuk untuk membesarkan, tarik ke bawah untuk membuka panel seperti di
     * status bar.
     */
    void hugTouch(CapsuleView target, MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            downX = e.getRawX();
            downY = e.getRawY();
            int width = service.getResources().getDisplayMetrics().widthPixels;
            touchShot = Frost.generation();
            swipe = service.swipe(downX < width / 2f);
            if (swipe == null) touchShot = -1;
            dragging = swipe != null;
        }
        if (swipe != null) swipe.onTouch(target, e);
        if (a != MotionEvent.ACTION_UP && a != MotionEvent.ACTION_CANCEL) return;
        dragging = false;
        swipe = null;
        float slop = 14 * service.getResources().getDisplayMetrics().density;
        if (a == MotionEvent.ACTION_UP && !service.busy()
                && Math.hypot(e.getRawX() - downX, e.getRawY() - downY) < slop) {
            int kind = target.hug();
            if (kind == IDLE) kind = player != null ? MUSIC : NONE;
            if (kind != NONE) {
                Haptic.click(service);
                open(kind, null);
                return;
            }
        }
        touchShot = -1;
        refresh();
    }

    /** Kolom balasan disentuh: jendela boleh menerima keyboard. */
    void keyboard() {
        if (side != null && !typing) {
            typing = true;
            handler.removeCallbacks(autoClose);
            handler.postDelayed(autoClose, 60000);
            side.focusable(true);
            return;
        }
        if (view == null || typing) return;
        typing = true;
        handler.removeCallbacks(autoClose);
        handler.postDelayed(autoClose, 60000);
        params.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        wm.updateViewLayout(view, params);
    }

    private void releaseKeyboard() {
        if (!typing) return;
        typing = false;
        if (side != null) {
            service.getSystemService(InputMethodManager.class)
                    .hideSoftInputFromWindow(side.getWindowToken(), 0);
            side.focusable(false);
            return;
        }
        if (view == null) return;
        service.getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(view.getWindowToken(), 0);
        params.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        params.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        wm.updateViewLayout(view, params);
    }

    /** Layar di belakang berganti atau akan dipotret lagi: kartu memakai isian biasa. */
    void thaw() {
        if (view != null && !typing && Frost.enabled(view)) {
            Frost.disable(view);
            view.hideBehind();
        }
    }

    private void remove() {
        handler.removeCallbacks(autoClose);
        releaseKeyboard();
        pending = NONE;
        dragging = false;
        swipe = null;
        CapsuleView old = view;
        view = null;
        OverlayService.detach(wm, old);
        removeWall();
        removeSide();
    }

    private void removeSide() {
        SideCapsule old = side;
        side = null;
        OverlayService.detach(wm, old);
    }

    /** Letak kamera pada layar mendatar: tepinya, jaraknya dari tepi, dan tengah tegaknya. */
    private SideCapsule.Spot spot() {
        SideCapsule.Spot spot = new SideCapsule.Spot();
        Display display = service.getSystemService(DisplayManager.class)
                .getDisplay(Display.DEFAULT_DISPLAY);
        DisplayMetrics screen = new DisplayMetrics();
        display.getRealMetrics(screen);
        float dp = service.getResources().getDisplayMetrics().density;
        // Layar diputar ke kiri: bagian atas HP ada di kiri.
        spot.left = display.getRotation() != Surface.ROTATION_270;
        spot.inset = 17 * dp;
        spot.centerY = screen.heightPixels / 2f;
        spot.diameter = 15 * dp;
        DisplayCutout cutout = display.getCutout();
        if (cutout != null) {
            Rect hole = spot.left ? cutout.getBoundingRectLeft() : cutout.getBoundingRectRight();
            if (hole != null && !hole.isEmpty() && hole.height() < screen.heightPixels * 0.7f) {
                spot.centerY = hole.exactCenterY();
                spot.diameter = Math.max(10 * dp, Math.min(hole.height(), hole.width()));
                spot.inset = spot.left ? hole.exactCenterX() : screen.widthPixels - hole.exactCenterX();
            }
        }
        spot.inset = Math.max(10 * dp, spot.inset);
        return spot;
    }

    private boolean sideAdd() {
        if (side != null) return true;
        if (view != null) {
            CapsuleView old = view;
            view = null;
            OverlayService.detach(wm, old);
            removeWall();
        }
        SideCapsule made = new SideCapsule(service, this, spot(), unit());
        if (!made.attach()) return false;
        side = made;
        return true;
    }

    private void sideUpdate(boolean recording) {
        if (card() != NONE) {
            int open = card();
            if (open == MUSIC && player == null || open == RECORD && !recording) closeCard();
            return;
        }
        readMusic();
        int mode = mode(service);
        boolean locked = locked();
        boolean music = mode != OFF && playing && Prefs.is(service, ON_MUSIC, true)
                && (mode == ALWAYS || Prefs.is(service, HUG_MUSIC, true)
                || SystemClock.elapsedRealtime() < peekUntil);
        int kind = music ? MUSIC : recording ? RECORD : NONE;
        if (locked) kind = NONE;
        if (kind == NONE) {
            if (side != null) {
                SideCapsule old = side;
                old.leave(() -> { if (side == old && old.card() == NONE) removeSide(); });
            }
            return;
        }
        if (!sideAdd()) return;
        if (side.hug() != kind) Log.i("ControlCenter", "kapsul samping tampil: " + kind);
        side.hug(kind, recording);
    }

    private void sideOpen(int kind, StatusBarNotification note) {
        if (!sideAdd()) return;
        handler.removeCallbacks(autoClose);
        releaseKeyboard();
        SideCapsule target = side;
        float unit = target.u();
        Face face = kind == MUSIC ? music(unit)
                : kind == CHARGE ? new ChargeFace(service, unit, this)
                : kind == NOTICE ? new NoticeFace(service, unit, this, note)
                : new ActionFace(service, unit, this, kind == RECORD);
        target.open(kind, face, kind == MUSIC || kind == RECORD || kind == TIMER);
        schedule(kind);
        Log.i("ControlCenter", "kartu kapsul samping: " + kind);
    }

    /** Kapsul samping diketuk: musik dan rekaman terbuka di tengah layar. */
    void sideTap(int kind) {
        if (service.busy()) return;
        Haptic.click(service);
        open(kind, null);
    }

    private void removeWall() {
        ImageView old = wall;
        wall = null;
        OverlayService.detach(wm, old);
    }
}

package com.example.controlcenter;

/** Daftar tombol panel. */
enum Item {
    AIRPLANE(R.drawable.ic_airplane, "Mode pesawat"),
    WIFI(R.drawable.ic_wifi, "Wi-Fi"),
    DATA(R.drawable.ic_data, "Data seluler"),
    BLUETOOTH(R.drawable.ic_bluetooth, "Bluetooth"),
    HOTSPOT(R.drawable.ic_hotspot, "Hotspot"),
    LOCATION(R.drawable.ic_location, "Lokasi"),

    ROTATION(R.drawable.ic_rotation, "Kunci rotasi"),
    DND(R.drawable.ic_moon, "Jangan ganggu"),
    TORCH(R.drawable.ic_flashlight, "Senter"),
    VIBRATE(R.drawable.ic_bell, "Mode getar"),

    CALCULATOR(R.drawable.ic_calculator, "Kalkulator"),
    CAMERA(R.drawable.ic_camera, "Kamera"),
    ALARM(R.drawable.ic_timer, "Alarm"),
    SCREENSHOT(R.drawable.ic_screenshot, "Tangkapan layar"),
    RECORD(R.drawable.ic_record, "Perekam layar"),
    QR(R.drawable.ic_qr, "Pemindai QR"),
    DARK(R.drawable.ic_dark, "Mode gelap"),
    AUTO_LIGHT(R.drawable.ic_autolight, "Kecerahan otomatis"),
    NFC(R.drawable.ic_nfc, "NFC"),
    SYNC(R.drawable.ic_sync, "Sinkronisasi"),
    BATTERY(R.drawable.ic_battery, "Penghemat baterai"),
    SETTINGS(R.drawable.ic_settings, "Pengaturan"),
    NOTIFICATIONS(R.drawable.ic_notifications, "Notifikasi"),
    RECENTS(R.drawable.ic_recents, "Aplikasi terbaru"),
    LOCK(R.drawable.ic_lock, "Kunci layar"),
    POWER(R.drawable.ic_power, "Menu daya"),

    // Tambahan: tersedia di layar atur tombol.
    AWAKE(R.drawable.ic_awake, "Layar menyala"),
    MUTE(R.drawable.ic_mute, "Bisukan media"),
    VOLUME(R.drawable.ic_mixer, "Atur volume"),
    TIMER(R.drawable.ic_hourglass, "Hitung mundur"),
    CALENDAR(R.drawable.ic_calendar, "Kalender"),
    GALLERY(R.drawable.ic_gallery, "Galeri"),
    MUSIC_APP(R.drawable.ic_music, "Musik"),
    BROWSER(R.drawable.ic_browser, "Peramban"),
    MESSAGES(R.drawable.ic_message, "Pesan"),
    PHONE(R.drawable.ic_phone, "Telepon"),
    CONTACTS(R.drawable.ic_contacts, "Kontak"),
    MAPS(R.drawable.ic_map, "Peta"),
    EMAIL(R.drawable.ic_mail, "Email"),
    FILES(R.drawable.ic_folder, "Berkas"),
    VOICE(R.drawable.ic_mic, "Perekam suara"),
    VIDEO(R.drawable.ic_video, "Rekam video"),
    SPLIT(R.drawable.ic_split, "Layar terbagi"),
    HOME(R.drawable.ic_home, "Layar utama"),
    CAST(R.drawable.ic_cast, "Transmisikan"),
    VPN(R.drawable.ic_vpn, "VPN"),
    USAGE(R.drawable.ic_usage, "Pemakaian data");

    final int icon;
    final String label;

    Item(int icon, String label) {
        this.icon = icon;
        this.label = label;
    }

    /** Gambar ikon sesuai gaya Control Center yang dipilih (S Center atau iOS 26). */
    int glyph(android.content.Context c) {
        if (Prefs.of(c).getInt(STYLE, 0) != 1) return icon;
        switch (this) {
            case WIFI: return R.drawable.ios_wifi;
            case DATA: return R.drawable.ios_data;
            case BLUETOOTH: return R.drawable.ios_bluetooth;
            case AIRPLANE: return R.drawable.ios_airplane;
            case ROTATION: return R.drawable.ios_rotation;
            case TORCH: return R.drawable.ios_flashlight;
            case ALARM: return R.drawable.ios_timer;
            case CALCULATOR: return R.drawable.ios_calculator;
            case CAMERA: return R.drawable.ios_camera;
            case DND: return R.drawable.ios_moon;
            default: return icon;
        }
    }

    /** Warna tombol menyala gaya iOS 26; 0 bila ikut tema. */
    int[] iosShades() {
        switch (this) {
            case WIFI: case DATA: case BLUETOOTH: return new int[]{0xFF3D9BFF, 0xFF0A6CF0};
            case AIRPLANE: return new int[]{0xFFFFAE33, 0xFFFF8A00};
            case DND: return new int[]{0xFF7B6CFF, 0xFF4B3FD6};
            default: return new int[]{0xFFFFFFFF, 0xFFE9E9F1};
        }
    }

    static final String STYLE = "ccStyle";

    /** Tombol yang berpindah dari panel (membuka aplikasi atau menu). */
    boolean leaves() {
        switch (this) {
            case AIRPLANE: case WIFI: case DATA: case BLUETOOTH: case LOCATION:
            case ROTATION: case DND: case TORCH: case VIBRATE: case DARK:
            case AUTO_LIGHT: case NFC: case SYNC: case AWAKE: case MUTE:
                return false;
            default:
                return true;
        }
    }

    /** Punya keadaan menyala atau mati yang bisa ditampilkan. */
    boolean stateful() { return !leaves() || this == HOTSPOT || this == BATTERY; }

    /** Boleh dipasang dan disingkirkan; empat tombol koneksi tetap di kotaknya. */
    boolean movable() { return ordinal() > BLUETOOTH.ordinal(); }

    /** Ukuran: 0 kecil (1x1), 1 lebar (2x1), 2 besar (2x2). */
    static final int[][] SPANS = {{1, 1}, {2, 1}, {2, 2}};

    static int size(android.content.Context c, Item item) {
        int size = Prefs.of(c).getInt("size_" + item.name(), 0);
        return size >= 0 && size < SPANS.length ? size : 0;
    }

    static void resize(android.content.Context c, Item item, int size) {
        Prefs.of(c).edit().putInt("size_" + item.name(), size).apply();
    }

    static java.util.List<Item> standard() {
        java.util.List<Item> list = new java.util.ArrayList<>();
        for (int i = ROTATION.ordinal(); i <= VIBRATE.ordinal(); i++) list.add(values()[i]);
        // Penghemat baterai di baris teratas agar langsung terlihat. Hotspot sudah ada
        // di kotak koneksi.
        list.add(BATTERY);
        for (int i = CALCULATOR.ordinal(); i <= POWER.ordinal(); i++) {
            if (values()[i] != BATTERY) list.add(values()[i]);
        }
        return list;
    }

    static java.util.List<Item> load(android.content.Context c) {
        String saved = Prefs.of(c).getString("tiles", null);
        if (saved == null) return standard();
        java.util.List<Item> list = new java.util.ArrayList<>();
        for (String name : saved.split(",")) {
            for (Item item : values()) {
                if (item.name().equals(name) && item.movable() && !list.contains(item)) {
                    list.add(item);
                }
            }
        }
        // Versi lalu menambahkan tombol hotspot kedua: disingkirkan sekali saja. Pengguna
        // tetap bisa memasangnya lagi lewat Atur tombol.
        if (!Prefs.is(c, "tilesSingle", false)) {
            list.remove(HOTSPOT);
            save(c, list);
        }
        return list;
    }

    static void save(android.content.Context c, java.util.List<Item> list) {
        StringBuilder out = new StringBuilder();
        for (Item item : list) out.append(item.name()).append(',');
        Prefs.of(c).edit().putString("tiles", out.toString())
                .putBoolean("tilesSingle", true).apply();
    }
}

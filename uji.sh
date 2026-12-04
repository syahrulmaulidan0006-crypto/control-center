P=com.example.controlcenter
# Dipasang seperti di HP pengguna: belum ada satu izin pun.
adb install app/build/outputs/apk/debug/app-debug.apk
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard
adb shell input keyevent KEYCODE_HOME
sudo apt-get -qq update >/dev/null; sudo apt-get -qq install -y ffmpeg imagemagick >/dev/null
sleep 15
adb logcat -G 16M; adb logcat -c
kirim() { adb shell am broadcast -n $P/.TestMusic "$@" >/dev/null; sleep 1; }
atur() { kirim --es atur $1 --ei nilai $2; sleep 1; }
saklar() { kirim --es atur $1 --ez nyala $2; sleep 1; }
tanda() { echo "UJI === $1"; adb shell log -t ControlCenter "UJI === $1"; }
cek() { echo "CEK $1: $(adb shell "$2" | tr -d '\r' | head -3 | tr '\n' ' ')"; }
gambar() { echo "GAMBAR-$1-AWAL"; base64 -w 200 $1.jpg; echo "GAMBAR-$1-AKHIR"; }
besar() { adb exec-out screencap -p > $1.png; convert $1.png -resize 540x -quality 65 $1.jpg; gambar $1; }
# Potongan status bar, diperbesar agar rinciannya terlihat.
atas() { adb exec-out screencap -p > $1.png; convert $1.png -crop 1080x90+0+0 -resize 900x -quality 85 $1.jpg; gambar $1; }
# Beberapa potret kecil disusun menjadi satu gambar.
deret() { n=$1; shift; convert "$@" -append -quality 80 $n.jpg; gambar $n; }
petik() { adb exec-out screencap -p > $1.png; convert $1.png -crop 1080x90+0+0 -resize 720x -bordercolor red -border 2 $1.png; }
rekam() { adb shell screenrecord --time-limit $2 --size 540x1140 /sdcard/$1.mp4 & REK=$!; sleep 1; }
film() { # nama mulai lama tinggi [fps]
  wait $REK; adb pull /sdcard/$1.mp4 . >/dev/null
  ffmpeg -v error -i $1.mp4 -vf "fps=${5:-12},trim=start=$2:duration=$3,crop=540:$4:0:0,scale=180:-1,tile=6x5:padding=3:color=red" -frames:v 1 $1.png
  convert $1.png -quality 60 $1.jpg; gambar $1
}
buka() { adb shell input swipe $((1080*$1/100)) 5 $((1080*$1/100)) 900 $2; sleep 2.5; }
tutup() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
rumah() { adb shell input keyevent KEYCODE_HOME; sleep 2; }
dinding() { adb shell am start -n $P/.TestWall -f 0x10008000 >/dev/null; sleep 3; }
app() { adb shell am start -n $P/.MainActivity -f 0x10008000 >/dev/null; sleep 4; }
terang() { adb shell cmd uimode night no >/dev/null; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 5; }
lepas() { adb shell dumpsys battery unplug; adb shell dumpsys battery set level 63; sleep 1.5; }
cat > cari.py <<'PY'
import re,sys
x=open('ui.xml').read()
for m in re.finditer(r'<node [^>]*>',x):
    n=m.group(0)
    t=re.search(r' text="([^"]*)"',n); d=re.search(r'content-desc="([^"]*)"',n)
    q=sys.argv[1].lower()
    # Awalan "=" berarti harus sama persis.
    hit=lambda v: v==q[1:] if q.startswith('=') else q in v
    if any(g and hit(g.group(1).lower()) for g in (t,d)):
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n).group(1))))
        if a[3]-a[1] < 30: continue
        print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
lihat() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; python3 -I $PWD/cari.py "$1"; }
JEDA=2
ketuk() { for n in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do XY=$(lihat "$1"); [ -n "$XY" ] && { sleep $JEDA; adb shell input tap $XY; echo "ketuk $1 di $XY"; sleep 3; return 0; }; adb shell input swipe $GX $GY1 $GX $GY2 500; sleep 1; done; echo "TIDAK KETEMU $1"; besar gagal_$RANDOM; return 1; }
naik() { for n in 1 2 3 4; do adb shell input swipe 540 600 540 1900 150; done; sleep 1; }
GX=540; GY1=1600; GY2=1000
geser() { adb shell input swipe $GX $GY1 $GX $((GY2-300)) 600; sleep 1.5; }
# Membuka aplikasi lalu sebuah tab.
tab() { rumah; app; ketuk "Tab $1"; }
# Beranda lalu halaman turunan.
turunan() { rumah; app; ketuk "Buka $1"; }
# Satu halaman penuh, digulir beberapa kali.
halaman() { n=$1; for i in $(seq 1 $2); do besar ${n}_$i; [ $i = $2 ] || geser; done; }
for S in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $S 1; done
adb shell cmd uimode night no
lepas
rumah
tanda penyiapan
app; besar s1_layanan
cek jendela-awal "dumpsys window windows | grep -cE 'Window #.*$P'"
geser; besar s1_bawah
adb shell settings put secure enabled_accessibility_services $P/$P.OverlayService
adb shell settings put secure accessibility_enabled 1
sleep 4; app; besar s2_notifikasi
adb shell cmd notification allow_listener $P/$P.MusicListener
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
sleep 3; app; besar s3_hidup
ketuk "Sudah saya kerjakan"; besar s3_belum_baterai
adb shell cmd deviceidle whitelist +$P >/dev/null; sleep 2; app; besar s3_baterai
ketuk "Sudah saya kerjakan"; besar s3_dialog
ketuk "=Mulai otomatis"; ketuk "=Pop-up di latar belakang"; ketuk "=Gembok di aplikasi terbaru"
besar s3_centang; ketuk "=Lanjut"; sleep 2; besar s4_izin
ketuk "Lewati Tampil di atas aplikasi"; besar s4_lewati
adb shell appops set $P WRITE_SETTINGS allow
adb shell cmd notification allow_dnd $P
for x in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION BLUETOOTH_CONNECT RECORD_AUDIO; do adb shell pm grant $P android.permission.$x; done
sleep 2; app; halaman s4_siap 2
ketuk "=Lanjut"; sleep 2; besar s5_shizuku

tanda shizuku
adb install -g shizuku.apk
adb shell monkey -p moe.shizuku.privileged.api -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 6
D=$(adb shell pm path moe.shizuku.privileged.api | head -1 | tr -d '\r' | sed 's/package://; s#base.apk##')
ABI=$(adb shell ls ${D}lib | tr -d '\r' | head -1)
shizuku() { adb unroot; sleep 5; adb shell ${D}lib/$ABI/libshizuku.so | tail -3; sleep 6; }
shizuku
rumah; app; besar s5_jalan
ketuk "=Izinkan"; sleep 2; ketuk "Allow all the time"; sleep 3
besar s5_izin
ketuk "=Jalankan"; sleep 6; besar s5_semua
cek izin "dumpsys package $P | grep WRITE_SECURE_SETTINGS"
halaman s5_selesai 2
ketuk "ke Tes"; sleep 2; halaman t0_tes 2

if [ ! -e CEPAT ]; then
tanda halaman-tes
JEDA=6
rumah; app; ketuk "Tab Tes"
ketuk "=Coba Control center"; besar t1_panel; sleep 6; besar t1_tutup
ketuk "=Coba Pusat notifikasi"; besar t2_pusat; sleep 6
ketuk "=Coba Popup volume"; sleep 0; besar t3_volume; sleep 4
ketuk "=Coba Getar sentuh"
ketuk "=Coba Popup notifikasi"; besar t4_popup; sleep 9
ketuk "=Coba Kapsul kamera"; besar t5_kapsul; sleep 9
ketuk "=Coba Animasi cas"; besar t6_cas; sleep 9
ketuk "=Coba Musik dan lirik"; besar t7_musik_kosong; sleep 3
ketuk "=Coba Tombol koneksi"; sleep 2
kirim; sleep 3; ketuk "Coba Musik dan lirik"; besar t7_musik; sleep 3; kirim --ei henti 1; sleep 20
ketuk "=Coba Rekam layar 3 detik"; sleep 3
sleep 6; besar t8_rekam
cek rekaman "ls -l /sdcard/Movies/ControlCenter"
rumah; app; ketuk "Tab Tes"; halaman t9_hasil 2
naik; ketuk "Tes berurutan"; sleep 12; besar t10_urut; sleep 40; besar t11_selesai_urut
JEDA=2

tanda semua-halaman
rumah; app; halaman p_beranda 2
tab Tampilan; halaman p_tampilan 4
tab Notifikasi; halaman p_notifikasi 3
tab Lanjutan; halaman p_lanjutan 3
turunan "Kapsul kamera"; halaman p_kapsul 3
tab Lanjutan; ketuk "Semua izin"; halaman p_izin 3
tab Lanjutan; ketuk "Riwayat layanan"; besar p_riwayat
adb shell input keyevent KEYCODE_BACK; sleep 2; besar p_kembali1
adb shell input keyevent KEYCODE_BACK; sleep 2; besar p_kembali2

tanda tampilan
tab Tampilan
XY=$(lihat "Kekuatan buram,"); set -- $XY; sleep 3; adb shell input swipe $1 $2 1000 $2 400; sleep 2; besar v1_buram_penuh
ketuk "Gaya kaca: Glassmorphism"; besar v2_glass
ketuk "Satu tema untuk semua"; geser; besar v3_kapsul_sendiri
ketuk "Warna Ungu"; sleep 2; besar v4_ungu
echo "CEK tampilan-pref: $(adb shell run-as $P cat shared_prefs/cc.xml | grep -E 'name=.(frostStrength|popupStyle|oneTheme|capStyle|color)' | tr -d '\r' | tr '\n' ' ')"
dinding; buka 85 250; besar v5_panel_ungu; tutup
tab Tampilan; ketuk "Satu tema untuk semua"; ketuk "Gaya kaca: Liquid Glass"; ketuk "Warna Biru"
atur frostStrength 50

penuh() { adb exec-out screencap -p > $1.png; convert $1.png -crop $(adb shell wm size | tail -1 | grep -oE '[0-9]+x' | tr -d x)x${2:-90}+0+0 -resize 900x -quality 85 $1.jpg; gambar $1; }
bendera() { echo "CEK $1-pref: $(adb shell run-as $P cat shared_prefs/cc.xml | grep -E 'name=.bar(On|Left|NoteBoot|Hidden|Quiet)' | tr -d '\r' | tr '\n' ' ')"; cek $1-daftar "settings get secure icon_blacklist"; cek $1-bendera "dumpsys statusbar | grep -iE 'mDisabled1|pkg=com.android.shell|what=0x'"; }
pos() { adb shell cmd notification post -S bigtext -t Judul tag$1 "Isi $1" >/dev/null; sleep 1; }

tanda awal
app; penuh k0_bawaan
bendera awal

tanda ikon-nyala
rumah; app; ketuk "Saklar Ikon status bar"; sleep 4; besar bar_beranda
turunan "Ikon status bar"; halaman p_status 3
bendera nyala
app; sleep 5; penuh k1_kosong
kirim --ei ikon 1; sleep 7; penuh k2_satu
kirim --ei ikon 3; sleep 7; penuh k3_tiga
kirim --ei ikon 5; pos 1; sleep 7; penuh k4_banyak
besar layar_app
dinding; sleep 1; app; sleep 4; penuh k5_app
terang; sleep 7; penuh k6_terang
adb shell cmd uimode night yes; sleep 8; penuh k7_gelap; adb shell cmd uimode night no; sleep 3
rumah; sleep 6; penuh k8_rumah
tanda layar-penuh
dinding; sleep 3; penuh k9_penuh
app; sleep 4; penuh k10_kembali
tanda panel
dinding; buka 85 250; besar panel; tutup
tanda tirai-bawaan
app; adb shell cmd statusbar expand-notifications; sleep 4; besar tirai; adb shell cmd statusbar collapse; sleep 4; penuh k11_sesudah_tirai
tanda kapsul
dinding; kirim --ei notif 1; sleep 2; besar kapsul; sleep 8; penuh k12_sesudah_kapsul
tanda hapus
kirim --ei ikon 0; adb shell cmd statusbar collapse; app; sleep 5; penuh k13_dihapus
kirim --ei ikon 3
tanda gaya
atur barSize 80; sleep 4; penuh g1
atur barSize 0; sleep 4; penuh g2
atur barSize 40; atur barLeftX 50; atur barX2 10; sleep 4; penuh g3
atur barLeftX 30; atur barX2 30; saklar barCoverLeft true; sleep 6; penuh g4
saklar barCoverLeft false; atur barColor 2; sleep 4; penuh g5
atur barColor 0; sleep 4; penuh g6

tanda beruntun
for i in 1 2 3 4 5 6; do adb shell am broadcast -n $P/.TestMusic --es atur barSize --ei nilai $((i*12)) >/dev/null & adb shell am broadcast -n $P/.TestMusic --es atur barSize --ei nilai 40 >/dev/null; done; wait; sleep 2; atur barSize 40; sleep 5; penuh u1
cek jendela "dumpsys window windows | grep -cE 'Window #.*$P'"
for i in 1 2 3; do atur barSize 60; atur barSize 40; done; sleep 5
cek jendela2 "dumpsys window windows | grep -cE 'Window #.*$P'"
tanda kiri-mati
turunan "Ikon status bar"; ketuk "Termasuk jam dan notifikasi"; sleep 5; bendera kirimati; app; sleep 4; penuh m1
turunan "Ikon status bar"; ketuk "Termasuk jam dan notifikasi"; sleep 5; bendera kirinyala; app; sleep 4; penuh m2

tanda semua-mati
rumah; app; ketuk "Saklar Ikon status bar"; sleep 5; bendera semuamati; app; sleep 4; penuh m3
rumah; app; ketuk "Saklar Ikon status bar"; sleep 5; bendera semuanyala; app; sleep 4; penuh m4

tanda layanan-dimatikan
adb shell settings put secure enabled_accessibility_services none; sleep 6; bendera mati; app; penuh l1
adb shell settings put secure enabled_accessibility_services $P/$P.OverlayService; sleep 8; bendera lagi; app; penuh l2

tanda tambahan
JEDA=6
rumah; app; ketuk "Tab Tes"; ketuk "=Coba Ikon status bar"; besar x1_dialog_bar; ketuk "=Sudah rapi"; besar x2_bar_lulus
rumah; app; ketuk "Coba panel"; sleep 1; besar x3_coba_panel; sleep 6
tab Tampilan; ketuk "Susun dan ubah ukuran"; sleep 8; besar x4_panel_tetap; tutup
JEDA=2
rumah; app; ketuk "Saklar Kapsul kamera"; ketuk "Saklar Notifikasi masuk"; ketuk "Popup volume, "; besar x5_saklar_mati
echo "CEK mati-fitur: $(adb shell run-as $P cat shared_prefs/cc.xml | grep -E 'name=.(capMode|notifyMode|volumeHud)' | tr -d '\r' | tr '\n' ' ')"
ketuk "Tab Tes"; ketuk "=Ulang Popup volume"; besar x6_volume_mati
ketuk "Tab Beranda"; ketuk "Saklar Kapsul kamera"; ketuk "Saklar Notifikasi masuk"; ketuk "Popup volume, "; besar x7_saklar_nyala
echo "CEK nyala-fitur: $(adb shell run-as $P cat shared_prefs/cc.xml | grep -E 'name=.(capMode|notifyMode|volumeHud)' | tr -d '\r' | tr '\n' ' ')"
tab Notifikasi; ketuk "Aplikasi yang boleh muncul"; besar x8_aplikasi; ketuk "=Batal"
ketuk "Coba notifikasi"; sleep 1; besar x9_coba_notif; sleep 6
adb shell cmd notification disallow_listener $P/$P.MusicListener; sleep 3; rumah; app; besar x10_listener_mati; ketuk "Tab Tes"; besar x11_tes_kurang
adb shell cmd notification allow_listener $P/$P.MusicListener; sleep 3
adb shell settings put secure enabled_accessibility_services none; sleep 5; rumah; app; besar x12_masalah; geser; besar x13_masalah2
adb shell settings put secure enabled_accessibility_services $P/$P.OverlayService; sleep 8
rumah; app; ketuk "Popup volume, "; XY=$(lihat "Popup volume, "); for i in 1 2 3 4 5 6 7 8 9; do adb shell input tap $XY; sleep 1; done; sleep 2
tab Tes; ketuk "=Ulang Getar sentuh"
cek berkas "run-as $P grep -cE 'name=' shared_prefs/cc.xml"
cek penyiapan "run-as $P grep -E 'setupDone|modeB' shared_prefs/cc.xml"
echo "=== LOG1 ==="
timeout 60 adb logcat -d | grep -E "ControlCenter: (tes|animasi cas|popup volume|panel dibuka|kartu kapsul|merekam|rekam|rekaman)"
echo "=== CRASH1 ==="
timeout 60 adb logcat -d -b crash | head -60
echo "=== AKHIR1 ==="

tanda mulai-ulang
adb reboot; sleep 20; adb wait-for-device
for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done
sleep 30; adb logcat -G 16M; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; lepas
kirim --ei ikon 3; app; sleep 8; penuh r1_tanpa_shizuku; bendera sesudahulang
rumah; app; halaman r_beranda 2
shizuku; sleep 12; app; sleep 6; penuh r2_shizuku_lagi; bendera shizukulagi

tanda hp-720
adb shell cmd overlay enable-exclusive --category com.android.internal.display.cutout.emulation.tall; sleep 3
adb shell wm size 720x1600; adb shell wm density 320; sleep 10
kirim --ei ikon 5; app; sleep 8; penuh h1 110; adb exec-out screencap -p > h.png; convert h.png -resize 540x -quality 70 hp.jpg; gambar hp
terang; sleep 7; penuh h2 110
rumah; sleep 6; penuh h3 110
atur barSize 80; sleep 4; penuh h4 110; atur barSize 40
GX=360; GY1=1200; GY2=800
rumah; app; halaman hp_beranda 3
tab Tes; halaman hp_tes 3
tab Tampilan; halaman hp_tampilan 5
tab Notifikasi; halaman hp_notif 4
tab Lanjutan; halaman hp_lanjutan 3
turunan "Kapsul kamera"; halaman hp_kapsul 4
turunan "Ikon status bar"; halaman hp_status 4
rumah; app; ketuk "Tab Lanjutan"; ketuk "Ulangi penyiapan"; halaman hp_setup 2
GX=540; GY1=1600; GY2=1000
saklar setupDone true
dinding; adb shell input swipe 612 5 612 700 250; sleep 2.5; adb exec-out screencap -p > h.png; convert h.png -resize 540x -quality 70 hp_panel.jpg; gambar hp_panel; tutup
adb shell wm size reset; adb shell wm density reset; sleep 8; app; sleep 4; penuh h5_balik

tanda versi-41
lebar() { adb exec-out screencap -p > $1.png; convert $1.png -resize 960x960 -quality 68 $1.jpg; gambar $1; }
cek versi "dumpsys package $P | grep -E 'versionName|versionCode'"
for i in 7 8 9 10 11 12 13 14; do atur color $i; dinding; buka 85 250; besar w$i; tutup; done
atur color 0
tab Tampilan; ketuk "Warna Samudra"; sleep 2; besar w_pilih
cek warna-pilih "run-as $P grep -E 'name=.color' shared_prefs/cc.xml"
ketuk "Warna Biru"; sleep 2

tanda koneksi
dinding; buka 85 250; adb shell input tap 298 440; sleep 2; besar n1_koneksi; tutup; tutup
adb shell svc wifi disable; adb shell svc data enable; sleep 10
app; sleep 4; penuh n2_data_nyala
dinding; buka 85 250; besar n2_panel; adb shell input tap 298 440; sleep 2; besar n2_koneksi; tutup; tutup
adb shell svc data disable; sleep 8; app; sleep 4; penuh n3_data_mati
dinding; buka 85 250; besar n3_panel; tutup
adb shell svc data enable; adb shell svc wifi enable; sleep 10; app; sleep 4; penuh n4_wifi_lagi

# Saat mendatar area geser kecil di pojok: letaknya dibaca dari daftar jendela.
cat > pojok.py <<'PY'
import re,sys
ours=False;out=[]
for l in sys.stdin:
    m=re.match(r'\s*Window #\d+ (.*)',l)
    if m: ours='controlcenter' in m[1]; continue
    f=re.search(r'\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]',l)
    if ours and f:
        a,b,c,d=map(int,f.groups())
        sys.stderr.write('jendela %d %d %d %d\n'%(a,b,c,d))
        if c-a<=130 and d-b<=24 and a>400: out.append((a+c)//2)
print(max(out) if out else 1130)
PY
geser_land() { X=$(adb shell dumpsys window windows | python3 -I $PWD/pojok.py); echo "CEK geser-mendatar: x=$X"; adb shell input swipe $X 3 $X 600 250; sleep 2.5; }
tanda rasio-169
adb shell wm size 720x1280; adb shell wm density 320; sleep 10
atur color 7; dinding; adb shell input swipe 612 3 612 600 250; sleep 2.5; besar q1_tegak
adb shell input tap 234 286; sleep 2; besar q2_tegak_koneksi; tutup; tutup
app; sleep 4; penuh q3_bar_tegak
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 8
app; sleep 5; lebar q4_app_mendatar; penuh q5_bar_mendatar 70
dinding; sleep 2; lebar q6_layar_penuh
terang; sleep 6; lebar q7_bar_di_setelan
dinding; geser_land; lebar q8_panel_mendatar_dinding; tutup
terang; geser_land; lebar q9_panel_mendatar; tutup
adb shell settings put system user_rotation 0; adb shell wm size reset; adb shell wm density reset; sleep 8
atur color 0; app; sleep 5; penuh q10_balik

tanda v42-latar-buram
for m in 1 2; do atur liquidBlur $m; dinding; buka 85 250; besar lb$m; tutup; done
atur color 12; atur liquidBlur 2; dinding; buka 85 250; besar lb_galaksi; tutup
atur color 8; atur liquidBlur 1; dinding; kirim --ei notif 1; sleep 2; besar lb_popup; sleep 8
atur color 0; atur liquidBlur 0

tanda v42-popup-ganti-layar
AP="adb shell am start -f 0x10008000"
$AP -n $P/.MainActivity >/dev/null; sleep 3; kirim --ei notif 3; besar pg3
$AP -a android.settings.SETTINGS >/dev/null; sleep 0.9; besar pg4; sleep 1.3; besar pg4b; sleep 5
$AP -a android.settings.SETTINGS >/dev/null; sleep 3; kirim --ei notif 4
$AP -n $P/.MainActivity >/dev/null; sleep 0.9; besar pg5; sleep 1.3; besar pg6; sleep 6
$AP -n $P/.MainActivity >/dev/null; sleep 2; atur liquidBlur 1; kirim --ei notif 5; sleep 1.5; besar pg7; sleep 6; atur liquidBlur 0

tanda v42-kapsul-musik-rekam
dinding; kirim; sleep 4; penuh kr1 110
atur capShape 2; kirim --ei notif 7; sleep 2.5; besar ks8; sleep 7; atur capShape 0
kirim --ei rekam 20; sleep 3; ketuk "=START NOW"; sleep 4; penuh kr2 110; besar kr2_layar; sleep 2
kirim --ei setop 1; sleep 3; penuh kr3 110
kirim --ei henti 1; sleep 2

fi
tanda v43-kapsul-samping
SZ=$(adb shell wm size | tail -1 | grep -oE '[0-9]+x[0-9]+'); SHORT=${SZ%x*}; LONG=${SZ#*x}
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 7
saklar hideFullscreen false; atur notifyMode 0; app; kirim; sleep 5; besar ks1
adb shell input tap 45 $((SHORT/2)); sleep 2.5; besar ks2
adb shell input tap $((LONG-60)) $((SHORT-60)); sleep 2; besar ks3
kirim --ei notif 7; sleep 2.5; besar ks4; sleep 7; besar ks5
atur capShape 2; kirim --ei notif 7; sleep 2.5; besar ks8; sleep 7; atur capShape 0
kirim --ei rekam 20; sleep 3; ketuk "=START NOW"; sleep 4; besar ks6
kirim --ei setop 1; sleep 3; besar ks7
kirim --ei henti 1; sleep 2
adb shell settings put system user_rotation 0; sleep 6

tanda v45-update44
adb shell settings put system user_rotation 0; sleep 6
saklar hideFullscreen false; atur notifyMode 0; atur capSide 46; atur capDisc 0; atur capShape 0
dinding
# Bentuk kapsul: bulat penuh, kotak, membulat; lalu tinggi dan lebar diubah.
atur capMode 0; sleep 3
for sh in 0 1 2; do atur capShape $sh; sleep 3; atas hs$sh; done
atur capShape 0; atur capHigh 30; sleep 3; atas hs_tinggi
atur capHigh 0; sleep 3; atas hs_rendah
atur capHigh 10; atur capWidth 5; sleep 3; atas hs_sempit
atur capWidth 45; sleep 2
# Tujuh animasi notifikasi.
for a in 0 1; do atur noteAnim2 $a; rekam fa$a 8; kirim --ei notif 7; film fa$a 0.9 5 330 6; sleep 4; done
for a in 2 3 4 5 6; do atur noteAnim2 $a; rekam fa$a 6; kirim --ei notif 7; film fa$a 0.9 2.5 330; sleep 4; done
atur capShape 1; atur noteAnim2 0; rekam fk1 8; kirim --ei notif 7; film fk1 0.9 5 330 6; sleep 4
atur capShape 2; rekam fk2 8; kirim --ei notif 7; film fk2 0.9 5 330 6; sleep 4
atur capShape 0; atur noteAnim2 0
tanda v46-kunci
adb shell settings put system user_rotation 0; sleep 4
saklar hideFullscreen false; saklar barOn true; saklar barLeft true; sleep 5
adb shell locksettings set-disabled false
besar kunci_sebelum
adb shell input keyevent 223; sleep 3
adb shell input keyevent 224; rekam fl 6; sleep 1.5; besar kunci_pindai; sleep 0.4
adb shell wm dismiss-keyguard; film fl 0.0 3.2 260 8; sleep 1.5
besar kunci_sesudah
adb shell input keyevent 223; sleep 3; adb shell input keyevent 224; sleep 6; besar kunci_diam
adb shell wm dismiss-keyguard; sleep 2
adb shell locksettings set-disabled true
cek log-kunci "logcat -d | grep -E 'ikon kiri|animasi buka kunci|buka kunci:' | head"
tanda v48-musik-ios
atur ccStyle 1; kirim; sleep 4; besar ios_ringkas; adb shell input tap 360 30; sleep 2.2; besar ios_musik; sleep 5; besar ios_musik2
kirim --ei henti 1; sleep 3
kirim --ei notif 7; sleep 3; besar ios_notif; sleep 4
atur ccStyle 0
tanda v47-ios
atur ccStyle 1; dinding; sleep 3; buka 85 250; sleep 2; besar ios_panel; tutup
atur ccStyle 0; dinding; sleep 3; buka 85 250; sleep 2; besar ios_semula; tutup
cek log-ios "logcat -d | grep -E 'FATAL|AndroidRuntime' | head -5"
tanda v44-kaca-tema
for k in 9 27 28 29 30 31 32; do atur color $k; atur liquidBlur 0; dinding; buka 85 250; besar kt$k; tutup; done
atur color 27; kirim --ei notif 7; sleep 2.5; besar kn27; sleep 6
atur color 0
tanda kembalikan
tab Lanjutan; ketuk "=Pulihkan"; sleep 8; besar sesudah_kembalikan; bendera kembali; app; sleep 4; penuh z1
cek berkas-akhir "run-as $P grep -cE 'name=' shared_prefs/cc.xml"
cek penyiapan-akhir "run-as $P grep -E 'setupDone|modeB' shared_prefs/cc.xml"
echo "=== LOG ==="
timeout 60 adb logcat -d | grep -E "ControlCenter" | grep -vE "kaca bening siap|ikon bar latar|status: pesawat" | tail -1500
echo "=== CRASH ==="
timeout 60 adb logcat -d | grep -E "AndroidRuntime|FATAL|ANR in|Exception.*controlcenter|at com.example.controlcenter" | grep -v "Using default boot image" | head -80
echo "=== SELESAI ==="
exit 0

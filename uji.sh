P=com.example.controlcenter
adb install -g app/build/outputs/apk/debug/app-debug.apk
adb shell appops set $P WRITE_SETTINGS allow
# Pemasangan uji memberi semua izin; yang ini dicabut agar sama dengan HP pengguna.
adb shell pm revoke $P android.permission.WRITE_SECURE_SETTINGS
adb shell cmd notification allow_listener $P/$P.MusicListener
adb shell settings put secure enabled_accessibility_services $P/$P.OverlayService
adb shell settings put secure accessibility_enabled 1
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
film() { # nama mulai lama tinggi
  wait $REK; adb pull /sdcard/$1.mp4 . >/dev/null
  ffmpeg -v error -i $1.mp4 -vf "fps=12,trim=start=$2:duration=$3,crop=540:$4:0:0,scale=180:-1,tile=6x5:padding=3:color=red" -frames:v 1 $1.png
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
    if any(g and sys.argv[1].lower() in g.group(1).lower() for g in (t,d)):
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n).group(1))))
        if a[3]-a[1] < 30: continue
        print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
lihat() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; python3 -I $PWD/cari.py "$1"; }
ketuk() { for n in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do XY=$(lihat "$1"); [ -n "$XY" ] && { sleep 2; adb shell input tap $XY; echo "ketuk $1 di $XY"; sleep 3; return 0; }; adb shell input swipe 540 1600 540 1000 500; sleep 1; done; echo "TIDAK KETEMU $1"; besar gagal_$RANDOM; return 1; }
naik() { for n in 1 2 3 4; do adb shell input swipe 540 600 540 1900 150; done; sleep 1; }
cepat() { rumah; app
  XY=$(lihat "Buka Atur Cepat"); [ -n "$XY" ] && { sleep 2; adb shell input tap $XY; sleep 3; }; }
for S in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $S 1; done
adb shell cmd uimode night no
lepas
rumah
tanda shizuku
adb install -g shizuku.apk
adb shell monkey -p moe.shizuku.privileged.api -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 6
D=$(adb shell pm path moe.shizuku.privileged.api | head -1 | tr -d '\r' | sed 's/package://; s#base.apk##')
ABI=$(adb shell ls ${D}lib | tr -d '\r' | head -1)
shizuku() { adb unroot; sleep 5; adb shell ${D}lib/$ABI/libshizuku.so | tail -3; sleep 6; }
shizuku
cepat; ketuk "Izinkan semua"; sleep 2
ketuk "Allow all the time"; sleep 3
cepat; ketuk "Izinkan semua"; sleep 6
cek izin "dumpsys package $P | grep WRITE_SECURE_SETTINGS"
penuh() { adb exec-out screencap -p > $1.png; convert $1.png -crop $(adb shell wm size | tail -1 | grep -oE '[0-9]+x' | tr -d x)x${2:-90}+0+0 -resize 900x -quality 85 $1.jpg; gambar $1; }
bendera() { echo "CEK $1-pref: $(adb shell run-as $P cat shared_prefs/cc.xml | grep -E 'name=.bar(On|Left|NoteBoot|Hidden)' | tr -d '\r' | tr '\n' ' ')"; cek $1-daftar "settings get secure icon_blacklist"; cek $1-bendera "dumpsys statusbar | grep -iE 'mDisabled1|pkg=com.android.shell|what=0x'"; }
pos() { adb shell cmd notification post -S bigtext -t Judul tag$1 "Isi $1" >/dev/null; sleep 1; }

tanda awal
app; penuh k0_bawaan
bendera awal

tanda ikon-nyala
cepat; ketuk "Ganti ikon status bar"; sleep 4; besar qc_nyala
adb shell input swipe 540 1700 540 800 600; sleep 1; besar qc_2
adb shell input swipe 540 1700 540 800 600; sleep 1; besar qc_3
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
cepat; ketuk "Ganti jam dan ikon"; sleep 5; bendera kirimati; app; sleep 4; penuh m1
cepat; ketuk "Ganti jam dan ikon"; sleep 5; bendera kirinyala; app; sleep 4; penuh m2

tanda semua-mati
cepat; ketuk "Ganti ikon status bar"; sleep 5; bendera semuamati; app; sleep 4; penuh m3
cepat; ketuk "Ganti ikon status bar"; sleep 5; bendera semuanyala; app; sleep 4; penuh m4

tanda layanan-dimatikan
adb shell settings put secure enabled_accessibility_services none; sleep 6; bendera mati; app; penuh l1
adb shell settings put secure enabled_accessibility_services $P/$P.OverlayService; sleep 8; bendera lagi; app; penuh l2

tanda mulai-ulang
adb reboot; sleep 20; adb wait-for-device
for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done
sleep 30; adb logcat -G 16M; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; lepas
kirim --ei ikon 3; app; sleep 8; penuh r1_tanpa_shizuku; bendera sesudahulang
cepat; adb shell input swipe 540 1700 540 800 600; sleep 1; besar qc_ulang
shizuku; sleep 12; app; sleep 6; penuh r2_shizuku_lagi; bendera shizukulagi

tanda hp-720
adb shell cmd overlay enable-exclusive --category com.android.internal.display.cutout.emulation.tall; sleep 3
adb shell wm size 720x1600; adb shell wm density 320; sleep 10
kirim --ei ikon 5; app; sleep 8; penuh h1 110; adb exec-out screencap -p > h.png; convert h.png -resize 540x -quality 70 hp.jpg; gambar hp
terang; sleep 7; penuh h2 110
rumah; sleep 6; penuh h3 110
atur barSize 80; sleep 4; penuh h4 110; atur barSize 40
dinding; adb shell input swipe 612 5 612 700 250; sleep 2.5; adb exec-out screencap -p > h.png; convert h.png -resize 540x -quality 70 hp_panel.jpg; gambar hp_panel; tutup
adb shell wm size reset; adb shell wm density reset; sleep 8; app; sleep 4; penuh h5_balik

tanda kembalikan
cepat; ketuk "Kembalikan semua"; sleep 8; besar sesudah_kembalikan; bendera kembali; app; sleep 4; penuh z1
echo "=== LOG ==="
timeout 60 adb logcat -d | grep -E "ControlCenter" | grep -vE "kaca bening siap|ikon bar latar|status: pesawat" | tail -1500
echo "=== CRASH ==="
timeout 60 adb logcat -d | grep -E "AndroidRuntime|FATAL|ANR in|Exception.*controlcenter|at com.example.controlcenter" | grep -v "Using default boot image" | head -80
echo "=== SELESAI ==="
exit 0

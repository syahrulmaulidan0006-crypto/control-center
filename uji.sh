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


foto() { adb exec-out screencap -p > $1.png; convert $1.png -resize 600x -quality 80 $1.jpg; gambar $1; }
bersih() { for k in $(adb shell cmd notification list | tr -d '\r'); do adb shell "cmd notification snooze --for 3600000 '$k'" >/dev/null 2>&1; done; sleep 2; }
lagu() { kirim --es judul "'Senja di Pantai'" --es penyanyi "'Contoh Lagu'" --ei posisi 42; sleep 3; }
adb shell dumpsys battery set level 87; sleep 1
# Ikon APK persis seperti yang tampil di HP.
rumah; adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:$P >/dev/null; sleep 6; adb exec-out screencap -p > info.png; convert info.png -quality 90 info.jpg; gambar info
adb shell input swipe 540 1900 540 400 150; rumah; adb shell input swipe 540 1800 540 300 300; sleep 3; adb exec-out screencap -p > laci.png; convert laci.png -quality 90 laci.jpg; gambar laci
JEDA=6
app; sleep 3; foto ss_beranda
tab Tampilan; foto ss_tampilan; for i in 1 2 3; do geser; foto ss_tampilan$i; done
bersih; lagu; dinding; sleep 12
buka 85 250; foto ss_panel; adb shell input tap 298 440; sleep 2.5; foto ss_koneksi; tutup; tutup
for i in 8 10 13 7; do atur color $i; dinding; buka 85 250; foto ss_warna$i; tutup; done; atur color 0
rumah; app; ketuk "Tab Tes"; ketuk "=Coba Musik dan lirik"; sleep 1; foto ss_musik; tutup
kirim --ei henti 1; sleep 4; bersih
dinding; kirim --ei notif 1; sleep 1.5; foto ss_popup; sleep 9
buka 15 250; sleep 1; foto ss_notif; tutup
lagu; dinding; sleep 4; foto ss_kapsul; kirim --ei henti 1; sleep 3
dinding; adb shell input keyevent KEYCODE_VOLUME_UP; sleep 0.8; foto ss_volume; sleep 5
rumah; app; ketuk "Tab Tes"; ketuk "=Coba Animasi cas"; sleep 1; foto ss_cas; sleep 8
rumah; app; ketuk "Saklar Ikon status bar"; sleep 4; foto ss_bar
echo "UJI selesai"

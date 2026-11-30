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
ketuk() { for n in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do XY=$(lihat "$1"); [ -n "$XY" ] && { sleep 2; adb shell input tap $XY; echo "ketuk $1 di $XY"; sleep 3; return 0; }; adb shell input swipe 540 1600 540 1000 500; sleep 1; done; echo "TIDAK KETEMU $1"; return 1; }
naik() { for n in 1 2 3 4; do adb shell input swipe 540 600 540 1900 150; done; sleep 1; }
cepat() { rumah; app
  XY=$(lihat "Buka Atur Cepat"); [ -n "$XY" ] && { sleep 2; adb shell input tap $XY; sleep 3; }; }
for S in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $S 1; done
adb shell cmd uimode night no
lepas
rumah
tanda awal-mati
cek daftar "settings get secure icon_blacklist"
app; atas a_awal
tanda beranda
rumah; adb shell am start -n $P/.MainActivity >/dev/null; sleep 5; besar beranda
tanda atur-cepat-tanpa-izin
cepat; besar qc_awal
ketuk "Ganti ikon status bar"; sleep 3; besar qc_tutup
cek daftar "settings get secure icon_blacklist"
app; sleep 6; atas c_app
terang; sleep 6; atas c_terang
adb shell cmd uimode night yes; sleep 8; atas c_gelap; adb shell cmd uimode night no; sleep 3
cepat; ketuk "Ganti ikon status bar"; sleep 2; app; atas c_mati

tanda shizuku
adb install -g shizuku.apk
adb shell monkey -p moe.shizuku.privileged.api -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 6
D=$(adb shell pm path moe.shizuku.privileged.api | head -1 | tr -d '\r' | sed 's/package://; s#base.apk##')
ABI=$(adb shell ls ${D}lib | tr -d '\r' | head -1)
shizuku() { adb unroot; sleep 5; adb shell ${D}lib/$ABI/libshizuku.so | tail -3; sleep 6; }
shizuku
cepat; ketuk "Izinkan semua"; sleep 2; besar minta
ketuk "Allow all the time"; sleep 3
cepat; ketuk "Izinkan semua"; sleep 6; besar sesudah_izin
cek izin "dumpsys package $P | grep WRITE_SECURE_SETTINGS"
cek rekam "appops get $P PROJECT_MEDIA"

tanda ikon-nyala
cepat; ketuk "Ganti ikon status bar"; sleep 3; besar qc_nyala
cek daftar "settings get secure icon_blacklist"
adb shell input swipe 540 1700 540 700 600; sleep 1; besar qc_2
adb shell input swipe 540 1700 540 700 600; sleep 1; besar qc_3
adb shell input swipe 540 1700 540 500 300; sleep 1; besar qc_4
tutup; besar qc_kembali
app; sleep 5; besar i_app; atas i_app_a
terang; sleep 6; atas i_terang
adb shell cmd uimode night yes; sleep 8; atas i_gelap; adb shell cmd uimode night no; sleep 3
rumah; sleep 5; atas i_rumah

adb root; sleep 6
tanda lencana
app
rekam r_pesawat 6; adb shell cmd connectivity airplane-mode enable; film r_pesawat 1 2.4 60; petik s1
adb shell cmd connectivity airplane-mode disable; sleep 6; petik s2
adb shell cmd bluetooth_manager enable; sleep 5; petik s3
adb shell cmd wifi start-softap UjiAP wpa2 sandi12345; sleep 5; petik s4
rekam r_hemat 6; adb shell cmd power set-mode 1; film r_hemat 1 2.4 60; sleep 3; petik s5
adb shell cmd notification set_dnd priority; adb shell cmd connectivity airplane-mode enable; sleep 3; adb shell cmd bluetooth_manager enable; adb shell cmd wifi start-softap UjiAP wpa2 sandi12345; sleep 5; petik s6
adb shell cmd notification set_dnd off
deret lencana s1.png s2.png s3.png s4.png s5.png s6.png
atur barBattery 1; sleep 3; petik g1
atur barSize 80; sleep 3; petik g2
atur barSize 0; sleep 3; petik g3
atur barSize 40; atur barBattery 0; saklar barBadges false; sleep 3; petik g4
saklar barBadges true; atur barColor 2; sleep 3; petik g5
atur barColor 1; sleep 3; petik g6
atur barColor 0; atur barX2 10; atur barY 14; sleep 3; petik g7
atur barX2 30; atur barY 8; sleep 3; petik g8
deret gaya g1.png g2.png g3.png g4.png g5.png g6.png g7.png g8.png
dinding; buka 85 250; besar panel_semua; tutup
adb shell cmd connectivity airplane-mode disable; adb shell cmd wifi stop-softap; adb shell cmd bluetooth_manager disable; adb shell cmd power set-mode 0; sleep 4
tanda baterai
terang; sleep 5; petik b1
adb shell dumpsys battery set ac 1; sleep 6; petik b2
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 12; sleep 3; petik b3
adb shell dumpsys battery set level 100; sleep 3; petik b4
atur barBattery 1; sleep 3; petik b5
adb shell dumpsys battery set level 8; adb shell cmd power set-mode 1; sleep 5; petik b6
adb shell cmd power set-mode 0; atur barBattery 0; lepas
deret baterai b1.png b2.png b3.png b4.png b5.png b6.png

tanda layar-penuh
cek overlay "appops get $P SYSTEM_ALERT_WINDOW"
app; sleep 3; tanda masuk-penuh; dinding; atas penuh_a; sleep 4; atas penuh_b
tanda keluar-penuh; app; atas penuh_kembali
# Layar penuh cara imersif, seperti game tegak.
tanda imersif
adb shell am start -n $P/.TestWall -f 0x10008000 --ez imersif true >/dev/null; sleep 5; atas imersif
rumah; sleep 2; atas imersif_keluar
# Tanpa izin layar penuh: hanya layar mendatar yang menyembunyikan.
tanda penuh-selesai
adb shell settings put system accelerometer_rotation 0; app; adb shell settings put system user_rotation 1; sleep 5; besar mendatar; adb shell settings put system user_rotation 0; sleep 4; atas tegak

tanda hemat-ketuk
kirim --es daftar "BATTERY,HOTSPOT,CALCULATOR,CAMERA,ALARM,SCREENSHOT,RECORD,QR,"; sleep 4
lepas; dinding; buka 85 250; besar migrasi
cek hemat0 "settings get global low_power"
adb shell input tap 165 1162; sleep 5; besar hemat_nyala
cek hemat1 "settings get global low_power"
adb shell input tap 165 1162; sleep 5; besar hemat_mati
cek hemat2 "settings get global low_power"
tutup
adb shell dumpsys battery set ac 1; sleep 9; rumah; dinding; buka 85 250; adb shell input tap 165 1162; sleep 1.2; besar hemat_cas; sleep 3
cek hemat3 "settings get global low_power"
tutup; lepas

tanda layanan-dimatikan
cek sebelum "settings get secure icon_blacklist"
adb shell settings put secure enabled_accessibility_services none; sleep 4
cek mati "settings get secure icon_blacklist"
app; atas layanan_mati
adb shell settings put secure enabled_accessibility_services $P/$P.OverlayService; sleep 6
cek lagi "settings get secure icon_blacklist"
atas layanan_lagi

jumlah() { adb shell dumpsys notification --noredact | grep -cE "NotificationRecord.*$P.*id=7 "; }
pesan() { kirim --ei notif $1; }
kartu() { adb exec-out screencap -p > $1.png; convert $1.png -crop 1080x620+0+0 -resize 360x -bordercolor red -border 2 $1.png; }
for MODE in 0 1; do
  tanda notif-mode-$MODE
  atur notifyMode $MODE; atur noteRead 2; atur noteSpeed 0; saklar swipeClose true
  [ $MODE = 0 ] && Y=300 || Y=220
  dinding
  # Lempar ke kiri setelah terbuka penuh.
  pesan 1; sleep 2.5; kartu m1
  rekam r_kiri$MODE 5; adb shell input swipe 700 $Y 150 $Y 180; film r_kiri$MODE 0.9 2.4 330; sleep 1; kartu m2
  cek tersimpan-kiri "dumpsys notification --noredact | grep -cE 'NotificationRecord.*$P'"
  pesan 2; sleep 2.5; adb shell input swipe 380 $Y 950 $Y 180; sleep 0.8; kartu m3
  rekam r_atas$MODE 5; sleep 0; pesan 3; sleep 1.8; adb shell input swipe 540 $Y 540 20 160; film r_atas$MODE 1 2.5 330; sleep 1; kartu m4
  # Saat animasi buka masih berjalan.
  kirim --ei notif 4; adb shell input swipe 700 $Y 120 $Y 150; sleep 0.8; kartu m5
  sleep 6
  # Setengah geser: harus kembali.
  pesan 5; sleep 3; adb shell input swipe 540 $Y 660 $Y 900; sleep 0.8; kartu m6
  rekam r_setengah$MODE 5; adb shell input swipe 540 $Y 640 $Y 700; film r_setengah$MODE 1.2 2.4 330
  sleep 7; kartu m7
  deret geser$MODE m1.png m2.png m3.png m4.png m5.png m6.png m7.png
  tanda lama-2-detik-$MODE
  atur noteRead 0; dinding; pesan 6; sleep 1.5; kartu d1; sleep 7; kartu d2
  tanda lama-10-detik-$MODE
  atur noteRead 8; dinding; pesan 7; sleep 9; kartu d3; sleep 8; kartu d4
  tanda geser-mati-$MODE
  atur noteRead 2; saklar swipeClose false; dinding; pesan 8; sleep 2.5; adb shell input swipe 700 $Y 150 $Y 180; sleep 0.8; kartu d5; sleep 8
  saklar swipeClose true
  deret lama$MODE d1.png d2.png d3.png d4.png d5.png
done
tanda cepat
atur notifyMode 0; atur noteSpeed 1; dinding; rekam r_cepat 8; pesan 9; film r_cepat 1 2.5 330; sleep 6
atur noteSpeed 0; dinding; rekam r_halus 8; pesan 10; film r_halus 1 2.5 330; sleep 6
tanda geser-ke-dua-kali
dinding; for i in 1 2 3 4 5; do kirim --ei notif $i; adb shell input swipe 700 300 100 300 120; sleep 0.4; done; sleep 4; kartu x1; kirim --ei notif 11; sleep 3; kartu x2; deret ulang x1.png x2.png; sleep 8

tanda kembalikan
shizuku
cepat; besar qc_akhir
ketuk "Kembalikan semua"; sleep 6; besar sesudah_kembalikan
cek daftar "settings get secure icon_blacklist"
cek rekam "appops get $P PROJECT_MEDIA"
cek overlay "appops get $P SYSTEM_ALERT_WINDOW"
app; atas akhir
tanda tab-lain
rumah; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; ketuk "Tab Notifikasi"; besar tab_notif; ketuk "Tab Lanjut"; besar tab_lanjut
echo "=== LOG ==="
timeout 60 adb logcat -d | grep -E "ControlCenter" | grep -vE "kaca bening siap|ikon bar latar|status: pesawat|ikon notifikasi" | tail -900
echo "=== CRASH ==="
timeout 60 adb logcat -d | grep -E "AndroidRuntime|FATAL|ANR in|Exception.*controlcenter|at com.example.controlcenter" | head -80
echo "=== SELESAI ==="
exit 0

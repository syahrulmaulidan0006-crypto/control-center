P=com.example.controlcenter
adb install -g app/build/outputs/apk/debug/app-debug.apk
adb shell appops set $P WRITE_SETTINGS allow
adb shell cmd notification allow_listener $P/$P.MusicListener
adb shell settings put secure enabled_accessibility_services $P/$P.OverlayService
adb shell settings put secure accessibility_enabled 1
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard
adb shell input keyevent KEYCODE_HOME
sleep 20
shot() {
  adb exec-out screencap -p > $1.png
  python3 -c "import sys" 
  sudo apt-get -qq install -y imagemagick >/dev/null 2>&1
  convert $1.png -resize 360x -quality 55 $1.jpg
  echo "GAMBAR-$1-AWAL"; base64 -w 200 $1.jpg; echo "GAMBAR-$1-AKHIR"
}
sudo apt-get -qq update >/dev/null; sudo apt-get -qq install -y ffmpeg imagemagick >/dev/null
adb logcat -c
adb logcat -G 16M
buka() { adb shell input swipe $((1080*$1/100)) 5 $((1080*$1/100)) 900 $2; sleep 2; }
tutup() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
pesan() { adb shell cmd notification post -S bigtext -t "'$2'" $1 "'$3'"; }
bening() { adb shell am broadcast -n $P/.TestMusic --ei bening $1; sleep 1; }
kirim() { adb shell am broadcast -n $P/.TestMusic "$@" >/dev/null; sleep 1; }
dinding() { adb shell am start -n $P/.TestWall >/dev/null; sleep 2.5; }
rekam() { adb shell screenrecord --time-limit $2 --size 540x1140 /sdcard/$1.mp4 & REK=$!; sleep 1; }
cetak() {
  wait $REK; adb pull /sdcard/$1.mp4 . >/dev/null
  ffmpeg -v error -reinit_filter 0 -i $1.mp4 -vf "mpdecimate,scale=180:380,tile=8x4" -vsync vfr -frames:v 1 $1.png
  convert $1.png -quality 55 $1.jpg
  echo "GAMBAR-$1-AWAL"; base64 -w 200 $1.jpg; echo "GAMBAR-$1-AKHIR"
}
besar() { adb exec-out screencap -p > $1.png; convert $1.png -resize 720x -quality 70 $1.jpg; echo "GAMBAR-$1-AWAL"; base64 -w 200 $1.jpg; echo "GAMBAR-$1-AKHIR"; }
bening 80; kirim --ei henti 0
adb shell input keyevent KEYCODE_HOME; sleep 5
buka 85 250; shot awal1; tutup
atur() { kirim --es atur $1 --ei nilai $2; sleep 1; }
saklar() { kirim --es atur $1 --ez nyala $2; sleep 1; }
tap() { adb shell input tap $1 $2; }
KAPSUL="540 45"; LUAR="540 1600"
lepas() { adb shell dumpsys battery unplug; adb shell dumpsys battery set level 63; sleep 1.5; }
colok() { adb shell dumpsys battery set ac 1; }
tanda() { adb shell log -t ControlCenter "UJI === $1"; }
lagu() { kirim --es judul "'$1'" --es penyanyi "'$2'" --ei panjang $3 --ei posisi $4; }
for S in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $S 1; done
lepas; kirim --ei gaya 0; atur notifyMode 0

buku() {
  wait $REK; adb pull /sdcard/$1.mp4 . >/dev/null
  ffmpeg -v error -i $1.mp4 -vf "fps=16,trim=start=0.8:duration=2.5,crop=540:420:0:0,scale=180:140,tile=8x5" -frames:v 1 $1.png
  convert $1.png -quality 60 $1.jpg
  echo "GAMBAR-$1-AWAL"; base64 -w 200 $1.jpg; echo "GAMBAR-$1-AKHIR"
}
potong() {
  adb exec-out screencap -p > $1.png; convert $1.png -crop 1080x150+0+80 -resize 720x -quality 80 $1.jpg
  echo "GAMBAR-$1-AWAL"; base64 -w 200 $1.jpg; echo "GAMBAR-$1-AKHIR"
}
baris() {
  wait $REK; adb pull /sdcard/$1.mp4 . >/dev/null
  ffmpeg -v error -i $1.mp4 -vf "fps=14,trim=start=$2:duration=2.15,crop=540:75:0:40,tile=2x15:padding=3:color=red" -frames:v 1 $1.png
  convert $1.png -quality 65 $1.jpg
  echo "GAMBAR-$1-AWAL"; base64 -w 200 $1.jpg; echo "GAMBAR-$1-AKHIR"
}
panel() { dinding; buka 85 250; }
semua() { # enable|disable
  [ $1 = enable ] && n=1 || n=0
  adb shell cmd connectivity airplane-mode $1; sleep 3
  adb shell svc bluetooth $1; adb shell cmd bluetooth_manager $1; sleep 3
  adb shell cmd power set-mode $n
  if [ $n = 1 ]; then adb shell cmd wifi start-softap UjiAP wpa2 sandi12345; else adb shell cmd wifi stop-softap; fi
  sleep 4
}
adb root; sleep 5
tanda status-awal
lepas; adb shell pm grant $P android.permission.BLUETOOTH_CONNECT
semua disable; panel; sleep 1; besar panel_mati; potong s_mati
rekam r_pesawat 5; adb shell cmd connectivity airplane-mode enable; baris r_pesawat 0.9; potong s_pesawat; besar panel_pesawat
adb shell cmd connectivity airplane-mode disable; sleep 4; potong s_pesawat_lepas
rekam r_bt 6; adb shell cmd bluetooth_manager enable; baris r_bt 1.2; sleep 2; potong s_bt
rekam r_hotspot 6; adb shell cmd wifi start-softap UjiAP wpa2 sandi12345; baris r_hotspot 1.5; sleep 3; potong s_hotspot
adb shell dumpsys wifi | grep -iE "SoftApState|mSoftApState|Wi-Fi AP|SoftApManager" | head -5
rekam r_hemat 5; adb shell cmd power set-mode 1; baris r_hemat 0.9; sleep 2; potong s_hemat; besar panel_semua
adb shell settings put system accelerometer_rotation 0; adb shell cmd location set-location-enabled true; sleep 2; potong s_penuh
tutup; sleep 1; dinding; rekam r_buka 5; buka 85 250; baris r_buka 1.0; sleep 1
input_lama() { adb shell input swipe $1 $2 $1 $2 900; }
tanda kotak-koneksi
input_lama 291 466; sleep 1.5; besar kotak; tutup; sleep 1
tanda cas-dan-hemat
adb shell cmd power set-mode 0; colok; sleep 3; potong s_cas; adb shell dumpsys battery unplug; adb shell dumpsys battery set level 12; sleep 2; potong s_lemah; adb shell cmd power set-mode 1; sleep 2; potong s_lemah_hemat; adb shell dumpsys battery set level 100; sleep 2; potong s_seratus
tanda matikan
rekam r_mati 8; adb shell cmd wifi stop-softap; adb shell cmd bluetooth_manager disable; adb shell cmd power set-mode 0; baris r_mati 1.0; sleep 3; potong s_selesai
adb shell cmd connectivity airplane-mode enable; sleep 2; adb shell cmd bluetooth_manager enable; sleep 3; adb shell cmd wifi start-softap UjiAP wpa2 sandi12345; adb shell cmd power set-mode 1; sleep 4; potong s_pesawat_semua; tutup
tanda layar-seperti-hp
adb shell wm size 720x1650; adb shell wm density 320; sleep 8; adb shell input keyevent KEYCODE_HOME; sleep 3; dinding; adb shell input swipe 610 4 610 700 250; sleep 3; besar hp_pesawat
adb shell cmd connectivity airplane-mode disable; adb shell cmd bluetooth_manager enable; sleep 5; adb shell cmd wifi start-softap UjiAP wpa2 sandi12345; sleep 4; besar hp_semua
adb shell wm size 720x1560; adb shell wm density 360; sleep 8; adb shell input keyevent KEYCODE_HOME; sleep 3; dinding; adb shell input swipe 610 4 610 700 250; sleep 3; besar hp_sempit; tutup
adb shell wm size reset; adb shell wm density reset; sleep 8; adb shell input keyevent KEYCODE_HOME; sleep 2
semua disable; adb shell settings put system accelerometer_rotation 1
tanda tombol-ditekan
panel; sleep 1
for i in 1 2; do rekam r_tekan$i 4; [ $i = 1 ] && tap 165 1338 || tap 410 1338; wait $REK; adb pull /sdcard/r_tekan$i.mp4 . >/dev/null; ffmpeg -v error -i r_tekan$i.mp4 -vf "fps=14,trim=start=0.9:duration=1.5,crop=270:150:0:594,tile=5x4:padding=3:color=red" -frames:v 1 t$i.png; convert t$i.png -quality 65 t$i.jpg; echo "GAMBAR-t$i-AWAL"; base64 -w 200 t$i.jpg; echo "GAMBAR-t$i-AKHIR"; sleep 2; adb shell input keyevent KEYCODE_HOME; sleep 1; panel; done
tutup
tanda pengaturan-lama
kirim --es daftar "ROTATION,DND,TORCH,VIBRATE,CALCULATOR,CAMERA,"; sleep 3; panel; sleep 1; besar lama; tutup
for i in 1 2 3 4 5 6; do dinding; buka 85 200; adb shell input keyevent KEYCODE_BACK; done; sleep 2
tanda rekam-izin
rekam_mulai() { adb shell am broadcast -n $P/.TestMusic --ei rekam 0 >/dev/null; }
adb shell input keyevent KEYCODE_HOME; sleep 2; rekam_mulai; sleep 3; besar izin_bawaan; adb shell input keyevent KEYCODE_BACK; sleep 2
adb install -g shizuku.apk
adb shell monkey -p moe.shizuku.privileged.api -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 6
D=$(adb shell pm path moe.shizuku.privileged.api | head -1 | tr -d '\r' | sed 's/package://; s#base.apk##')
ABI=$(adb shell ls ${D}lib | tr -d '\r' | head -1); adb unroot; sleep 5; adb shell ${D}lib/$ABI/libshizuku.so; sleep 6
cat > cari.py <<'PY'
import re,sys
x=open('ui.xml').read()
for m in re.finditer(r'<node [^>]*>',x):
    n=m.group(0)
    t=re.search(r' text="([^"]*)"',n); d=re.search(r'content-desc="([^"]*)"',n)
    if any(g and sys.argv[1].lower() in g.group(1).lower() for g in (t,d)):
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n).group(1))))
        print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
lihat() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; python3 -I $PWD/cari.py "$1"; }
ketuk() { for n in 1 2 3 4 5 6; do XY=$(lihat "$1"); [ -n "$XY" ] && { adb shell input tap $XY; echo "ketuk $1 di $XY"; sleep 2; return 0; }; adb shell input swipe 540 1700 540 900 400; sleep 1; done; echo "TIDAK KETEMU $1"; return 1; }
adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; ketuk "Tab Lanjut" || besar tabgagal
ketuk "Hilangkan jendela izin"; sleep 2; besar minta_shizuku
ketuk "Allow all the time"; sleep 2
adb shell am start -n $P/.MainActivity >/dev/null; sleep 3
ketuk "Hilangkan jendela izin"; sleep 6; besar sesudah_hilang
adb shell appops get $P PROJECT_MEDIA
adb shell input keyevent KEYCODE_HOME; sleep 3; rekam_mulai; sleep 5; besar rekam_diam; adb shell dumpsys activity services $P | grep -E "ServiceRecord|isForeground" | head; sleep 3
adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; ketuk "Tampilkan lagi jendela"; sleep 5; besar sesudah_kembali; adb shell appops get $P PROJECT_MEDIA
adb shell ls /sdcard/Movies/ControlCenter
echo "=== LOG ==="
timeout 60 adb logcat -d | grep -E "ControlCenter" | grep -vE "kaca bening siap" | tail -500
echo "=== CRASH ==="
timeout 60 adb logcat -d | grep -E "AndroidRuntime|FATAL|ANR in|Exception.*controlcenter|at com.example.controlcenter" | head -80
echo "=== SELESAI ==="
exit 0

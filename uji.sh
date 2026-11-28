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
# === Kapsul kamera ===
atur() { kirim --es atur $1 --ei nilai $2; sleep 1; }
saklar() { kirim --es atur $1 --ez nyala $2; sleep 1; }
tap() { adb shell input tap $1 $2; }
KAPSUL="540 45"
lepas() { adb shell dumpsys battery unplug; adb shell dumpsys battery set level 63; sleep 1.5; }
colok() { adb shell dumpsys battery set ac 1; }
tanda() { adb shell log -t ControlCenter "UJI === $1"; }
for S in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $S 1; done
lepas; kirim --ei gaya 0; saklar lyrics true; atur notifyMode 0

kirim --ei henti 0
tanda cas
atur chargeShow 2; dinding; lepas; rekam recterang 9; colok; sleep 8; cetak recterang
dinding; lepas; adb shell log -t ControlCenter "UJI colok"; colok; sleep 3; adb shell log -t ControlCenter "UJI foto"; adb exec-out screencap -p > mentah.png; adb shell log -t ControlCenter "UJI sesudah-foto"; convert mentah.png -resize 720x -quality 70 penuhterang.jpg; echo "GAMBAR-penuhterang-AWAL"; base64 -w 200 penuhterang.jpg; echo "GAMBAR-penuhterang-AKHIR"; sleep 8; shot penuhakhir
adb shell dumpsys battery unplug
tanda setelan
adb shell am start -n $P/.MainActivity >/dev/null; sleep 3; tap 422 2015; sleep 1.5
for i in 1 2 3 4 5 6 7 8; do adb shell input swipe 540 1700 540 500 250; sleep 0.4; done; sleep 1; besar bawah
adb shell input swipe 540 600 540 1500 600; sleep 1; besar bawah2
tap 664 2015; sleep 1.5; tap 540 487; sleep 1.5; besar pilihpopup; kirim --ei notif 40; sleep 2.5; besar hasilpopup; sleep 8
tap 180 487; sleep 1.5; besar pilihkapsul; kirim --ei notif 41; sleep 3; besar hasilkapsul; sleep 8
echo "=== LOG ==="
adb logcat -d | grep -E "ControlCenter" | grep -vE "kaca bening siap" | tail -400
echo "=== CRASH ==="
adb logcat -d | grep -E "AndroidRuntime|FATAL|ANR in|Exception.*controlcenter|at com.example.controlcenter" | head -80
echo "=== SELESAI ==="
exit 0

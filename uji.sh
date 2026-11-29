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
tanda buka
lagu Yellow Coldplay 269 40; sleep 2
dinding; sleep 1; rekam bukamusik 4; tap $KAPSUL; buku bukamusik; sleep 1; besar sesudah; tap $LUAR; sleep 2.5
dinding; sleep 1; rekam bukamusik2 4; tap $KAPSUL; buku bukamusik2; tap $LUAR; sleep 2.5
kirim --ei henti 0; adb shell input keyevent KEYCODE_HOME; sleep 4
dinding; sleep 1; rekam bukanotif 4; adb shell cmd notification post -S bigtext -t Budi n1 Halo; buku bukanotif; sleep 8
dinding; sleep 1; lepas; rekam bukacas 4; colok; buku bukacas; sleep 8; adb shell dumpsys battery unplug
echo "=== LOG ==="
timeout 60 adb logcat -d | grep -E "ControlCenter" | grep -vE "kaca bening siap" | tail -500
echo "=== CRASH ==="
timeout 60 adb logcat -d | grep -E "AndroidRuntime|FATAL|ANR in|Exception.*controlcenter|at com.example.controlcenter" | head -80
echo "=== SELESAI ==="
exit 0

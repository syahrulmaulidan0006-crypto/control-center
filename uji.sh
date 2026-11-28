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
adb shell wm 2>&1 | grep -i blur; adb shell getprop ro.surface_flinger.supports_background_blur
# Pembukaan pertama setelah layanan hidup diperiksa tersendiri.
buka 85 250; shot awal1; sleep 2; shot awal1b; tutup
buka 85 250; shot awal2; tutup
setelan() { adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 2.5; }
for G in 0; do
  kirim --ei gaya $G
  adb shell input keyevent KEYCODE_HOME; sleep 2; buka 85 250; besar rumah$G; tutup
  dinding; buka 85 250; besar panel$G; tutup
  setelan; buka 85 250; shot terang$G; tutup; tutup
  # Popup memakai kaca yang sama; saat layar berganti ia harus jadi tembus.
  dinding; pesan a$G Rina "Sampai ketemu nanti sore"; sleep 1.5; besar popup$G
  adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 1.5; besar popupganti$G; sleep 7
  dinding; pesan b$G Budi "Jadi berangkat jam berapa"; sleep 1; pesan c$G Sari "Oke siap"; sleep 1.5; shot popupdua$G; sleep 7
  buka 15 250; besar pusat$G; tutup; tutup
done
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

tanda musik
dinding; rekam rechug 4; kirim --es judul Yellow --es penyanyi Coldplay --ei panjang 269 --ei posisi 40; cetak rechug
sleep 3; besar hugmusik
rekam recbuka 4; tap $KAPSUL; sleep 0.25; shot buka1; cetak recbuka; sleep 2; besar kartumusik
sleep 4; besar kartumusik2
tap 540 1600; sleep 2; tap $KAPSUL; sleep 2.5; tap 540 775; sleep 1; besar jeda
tap 540 775; sleep 1; tap 760 584; sleep 1.2; besar geser
tap 540 1600; sleep 2; tap $KAPSUL; sleep 2.5; tap 789 775; sleep 0.8; tap 291 775; sleep 0.8; tap 233 338; sleep 1
rekam rectutup 4; tap 540 1600; cetak rectutup; besar tutup1
# Geser ke atas juga menutup; kartu menutup sendiri bila didiamkan.
tap $KAPSUL; sleep 2.5; adb shell input swipe 540 600 540 150 200; sleep 2; shot geseratas
tap $KAPSUL; sleep 24; shot tutupsendiri
saklar lyrics false; tap $KAPSUL; sleep 2.5; besar tanpalirik; tap 540 1600; sleep 2; saklar lyrics true
# Tarik ke bawah dari kapsul membuka panel.
adb shell input swipe 700 45 700 900 350; sleep 2; shot tarikkanan; tutup; sleep 1
adb shell input swipe 380 45 380 900 350; sleep 2; shot tarikkiri; tutup; sleep 2

tanda notifikasi-di-atas-musik
dinding; rekam recnotif 11; kirim --ei notif 1; sleep 0.3; shot jatuh; sleep 0.5; shot sebar; sleep 2; besar notif; cetak recnotif; sleep 2; besar notifhilang
tanda balas
kirim --ei notif 2; sleep 3; tap 540 487; sleep 1.5; besar ketik; adb shell input text Oke%ssiap; sleep 1; besar ketik2
# Keyboard menggeser layar atau tidak, tombol kirim ada di keyboard.
adb shell input keyevent KEYCODE_ENTER; sleep 3; besar terkirim
tanda balas-tombol
kirim --ei notif 30; sleep 3; tap 540 487; sleep 1.5; adb shell input text Dua; sleep 0.5; tap 914 487; tap 914 487; sleep 2.5
tanda dibaca
kirim --ei notif 3; sleep 3; tap 166 487; sleep 2.5; shot dibaca
tanda ketuk-kartu
kirim --ei notif 4; sleep 3; adb shell input swipe 540 330 540 80 200; sleep 2.5; shot notifgeser
tanda beruntun
for i in 5 6 7 8; do kirim --ei notif $i; done; sleep 2.5; besar beruntun; sleep 8; shot beruntun2

tanda notifikasi-tanpa-musik
kirim --ei henti 0; sleep 3; shot musikhilang
dinding; kirim --ei notif 9; sleep 0.35; shot jatuhsembunyi; sleep 2.5; besar notifsembunyi; sleep 8; shot sembunyilagi

tanda timer
kirim --ei timer 125; sleep 2; besar hugtimer; tap $KAPSUL; sleep 2.5; besar kartutimer; besar kartutimer2; tap 763 440; sleep 2.5; shot timersembunyi
kirim --ei timer 6; sleep 1.5; tap $KAPSUL; sleep 8; shot timerhabis

tanda cas-kapsul
atur chargeShow 0; dinding; lepas; rekam reckapsul 9; colok; sleep 0.5; shot caskap1; sleep 2; besar caskap2; cetak reckapsul; besar caskap3; sleep 6; shot caskap4
lepas; colok; sleep 2; adb shell dumpsys battery unplug; sleep 2; shot caskapcabut
tanda cas-keduanya
atur chargeShow 2; dinding; lepas; rekam recpenuh 9; colok; sleep 0.9; shot penuh1; sleep 2; besar penuh2; cetak recpenuh; sleep 0.5; besar penuh3; sleep 7; shot penuh4
tanda cas-penuh
atur chargeShow 1; lepas; colok; sleep 3; tap 540 1100; sleep 0.9; besar penuhketuk; sleep 3; shot penuhsesudah
lepas; colok; sleep 2; adb shell dumpsys battery unplug; sleep 1.5; shot penuhcabut
tanda cas-bawaan
atur chargeShow 3; lepas; colok; sleep 2; shot casbawaan
tanda cas-saat-musik
atur chargeShow 0; kirim --es judul Lagu --es penyanyi Uji; sleep 2; lepas; colok; sleep 2.5; shot casmusik1; sleep 12; shot casmusik2
kirim --ei henti 0
tanda cas-terkunci
adb shell locksettings set-disabled false
for M in 0 2; do
  atur chargeShow $M; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 1; lepas
  adb shell input keyevent KEYCODE_SLEEP; sleep 2; colok; sleep 2; adb shell input keyevent KEYCODE_WAKEUP; sleep 2.2; besar kunci$M; sleep 7; shot kunci${M}b
done
# Notifikasi saat terkunci dibiarkan memakai bawaan.
kirim --ei notif 10; sleep 2; shot kuncinotif
adb shell wm dismiss-keyguard; sleep 1; adb shell dumpsys battery unplug; atur chargeShow 2

tanda mode-selalu
atur capMode 0; dinding; sleep 1.5; besar selalu; tap $KAPSUL; sleep 1.5; shot selaluketuk
tanda mode-mati
atur capMode 2; kirim --es judul Lagu --es penyanyi Uji; sleep 2; shot mati; kirim --ei notif 11; sleep 2.5; besar matinotif; sleep 8; kirim --ei henti 0
atur capMode 1
tanda tanpa-peluk
saklar capHug false; kirim --es judul Baru --es penyanyi Uji; sleep 1.5; shot intip1; sleep 7; shot intip2; saklar capHug true
tanda rekam
kirim --ei henti 0; adb shell appops set $P PROJECT_MEDIA allow; kirim --ei rekam 0; sleep 6; besar hugrekam
tap $KAPSUL; sleep 2.5; besar kartu_rekam; tap 540 440; sleep 3; shot rekamberhenti
tanda lubang-kamera
adb shell cmd overlay enable com.android.internal.display.cutout.emulation.tall; sleep 6; adb shell input keyevent KEYCODE_HOME; atur capTop 0
kirim --es judul Yellow --es penyanyi Coldplay --ei panjang 269 --ei posisi 40; sleep 2; dinding; sleep 1; besar lubanghug; tap 540 70; sleep 3; besar lubangmusik; tap 540 1800; sleep 2
kirim --ei notif 12; sleep 3; besar lubangnotif; sleep 8
atur capWidth 100; atur capTop 10; besar lubanglebar; atur capWidth 45; atur capTop 0
adb shell cmd overlay disable com.android.internal.display.cutout.emulation.tall; sleep 5
tanda mendatar
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; dinding; sleep 2; shot mendatar; kirim --ei notif 13; sleep 2; shot mendatarnotif
adb shell settings put system user_rotation 0; sleep 3; kirim --ei henti 0
tanda popup-kaca
atur notifyMode 1; dinding; kirim --ei notif 14; sleep 2; besar popupkaca; sleep 8
tanda bawaan
atur notifyMode 2; kirim --ei notif 15; sleep 2; shot bawaan; sleep 4
atur notifyMode 0
tanda acak
kirim --es judul Lagu --es penyanyi Uji
for i in 1 2 3 4 5 6; do tap $KAPSUL; sleep 0.15; tap 540 1700; sleep 0.1; kirim --ei notif $((20+i)); tap $KAPSUL; adb shell input swipe 700 45 700 900 100; adb shell input keyevent KEYCODE_BACK; lepas; atur chargeShow $((i%3)); colok; sleep 0.4; adb shell dumpsys battery unplug; done
sleep 12; shot acak; adb shell dumpsys battery reset; kirim --ei henti 0
tanda setelan
adb shell dumpsys battery unplug; adb shell am start -n $P/.MainActivity >/dev/null; sleep 3; shot app1; tap 422 2015; sleep 1.5; besar app2
adb shell input swipe 540 1700 540 500 400; sleep 1; besar app3
adb shell input swipe 540 1700 540 500 400; sleep 1; besar app4
adb shell input swipe 540 1700 540 500 400; sleep 1; besar app5
tap 664 2015; sleep 1.5; besar app6
tap 905 2015; sleep 1.5; besar app7
adb shell input keyevent KEYCODE_HOME
adb root >/dev/null; adb wait-for-device; sleep 3
DEV=/dev/input/event1
naik() { adb shell "sendevent $DEV 1 115 1; sendevent $DEV 0 0 0; sleep 0.08; sendevent $DEV 1 115 0; sendevent $DEV 0 0 0"; }
for G in 0; do
  kirim --ei gaya $G; dinding; rekam rekvol$G 4; naik; sleep 0.5; naik; sleep 0.4; besar popvol$G; cetak rekvol$G; sleep 2.5
done
adb shell dumpsys battery reset
echo "=== LOG ==="
adb logcat -d | grep -E "ControlCenter" | grep -vE "kaca bening siap" | tail -400
echo "=== CRASH ==="
adb logcat -d | grep -E "AndroidRuntime|FATAL|ANR in|Exception.*controlcenter|at com.example.controlcenter" | head -80
echo "=== SELESAI ==="
exit 0

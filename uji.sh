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
waktu() {
  wait $REK; adb pull /sdcard/$1.mp4 . >/dev/null
  ffmpeg -v error -i $1.mp4 -vf "fps=8,crop=540:75:0:40,drawtext=text='%{pts}':x=180:y=55:fontsize=16:fontcolor=yellow:box=1:boxcolor=black,tile=2x24:padding=3:color=red" -frames:v 1 $1.png
  convert $1.png -quality 60 $1.jpg
  echo "GAMBAR-$1-AWAL"; base64 -w 200 $1.jpg; echo "GAMBAR-$1-AKHIR"
}
adb root; sleep 5
lepas; adb shell pm grant $P android.permission.BLUETOOTH_CONNECT
tanda ikon-nyala-mati
adb shell svc bluetooth enable; adb shell cmd bluetooth_manager enable; adb shell cmd power set-mode 1; sleep 4
dinding; buka 85 250; sleep 3; potong a_nyala
rekam r_mati 8; sleep 1; tanda mati-bt; adb shell cmd bluetooth_manager disable; sleep 1.5; tanda mati-hemat; adb shell cmd power set-mode 0; waktu r_mati; potong a_mati
rekam r_ganti 8; sleep 1; tanda pesawat-nyala; adb shell cmd connectivity airplane-mode enable; sleep 2; tanda pesawat-mati; adb shell cmd connectivity airplane-mode disable; waktu r_ganti; sleep 3; potong a_akhir
tutup
tanda rekam-izin
rekam_mulai() { adb shell am broadcast -n $P/.TestMusic --ei rekam 0 >/dev/null; }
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
lanjutan() { adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4; ketuk "Tab Lanjut"; }
lanjutan; ketuk "Hilangkan jendela izin"; sleep 2; ketuk "Allow all the time"; sleep 2
lanjutan; ketuk "Hilangkan jendela izin"; sleep 6; besar sesudah_hilang
adb shell appops get $P PROJECT_MEDIA
tanda rekam-tanpa-jendela
adb shell input keyevent KEYCODE_HOME; sleep 3; rekam_mulai; sleep 7; besar rekam_diam
adb shell dumpsys media_projection; kirim --ei setop 1; sleep 5; adb shell ls -l /sdcard/Movies /sdcard/Movies/*
tanda rekam-kedua
adb shell input keyevent KEYCODE_HOME; sleep 2; rekam_mulai; sleep 6; besar rekam_diam2; kirim --ei setop 1; sleep 4
tanda kembalikan
lanjutan; ketuk "Tampilkan lagi jendela"; sleep 5; besar sesudah_kembali; adb shell appops get $P PROJECT_MEDIA
adb shell input keyevent KEYCODE_HOME; sleep 3; rekam_mulai; sleep 4; besar jendela_kembali; adb shell input keyevent KEYCODE_BACK
echo "=== LOG ==="
timeout 60 adb logcat -d | grep -E "ControlCenter" | grep -vE "kaca bening siap" | tail -500
echo "=== CRASH ==="
timeout 60 adb logcat -d | grep -E "AndroidRuntime|FATAL|ANR in|Exception.*controlcenter|at com.example.controlcenter" | head -80
echo "=== SELESAI ==="
exit 0

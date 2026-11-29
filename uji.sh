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
ketuk() { for n in 1 2 3 4 5 6 7 8 9 10 11 12 13 14; do XY=$(lihat "$1"); [ -n "$XY" ] && { sleep 2; adb shell input tap $XY; echo "ketuk $1 di $XY"; sleep 3; return 0; }; adb shell input swipe 540 1600 540 1000 500; sleep 1; done; echo "TIDAK KETEMU $1"; return 1; }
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
cepat; ketuk "Izinkan semua"; sleep 2; besar minta
ketuk "Allow all the time"; sleep 3
cepat; ketuk "Izinkan semua"; sleep 6; besar sesudah_izin
cek izin "dumpsys package $P | grep WRITE_SECURE_SETTINGS"
cek rekam "appops get $P PROJECT_MEDIA"

tanda ikon-nyala
cepat; ketuk "Ganti ikon status bar"; sleep 3
app; sleep 4; atas i_app
dinding; sleep 3; atas penuh_a
app; sleep 3; atas penuh_kembali
cepat; ketuk "Kembalikan semua"; sleep 6; besar sesudah_kembalikan
cek daftar "settings get secure icon_blacklist"
cek overlay "appops get $P SYSTEM_ALERT_WINDOW"
cek rekam "appops get $P PROJECT_MEDIA"
cepat; ketuk "Izinkan semua"; sleep 6; besar izin_lagi
cek overlay "appops get $P SYSTEM_ALERT_WINDOW"
cepat; ketuk "Ganti ikon status bar"; sleep 3; dinding; sleep 3; atas penuh_lagi; app; sleep 3; atas kembali_lagi
echo "=== LOG ==="
timeout 60 adb logcat -d | grep -E "ControlCenter" | grep -vE "kaca bening siap" | tail -600
echo "=== CRASH ==="
timeout 60 adb logcat -d | grep -E "AndroidRuntime|FATAL|ANR in|Exception.*controlcenter|at com.example.controlcenter" | head -80
echo "=== SELESAI ==="
exit 0

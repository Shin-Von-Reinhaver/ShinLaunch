#!/usr/bin/env bash
# Dijalankan di dalam emulator (GitHub Actions). Mengambil screenshot dan mencatat status UI untuk diagnosis.
set -u
OUT=/tmp/shots; mkdir -p "$OUT"
PKG=id.shinlaunch
APK=$(ls app/build/outputs/apk/debug/*.apk | head -1)
NOTES="$OUT/notes.txt"; : > "$NOTES"
log() { echo "$*" | tee -a "$NOTES"; }

size=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${size%x*}; H=${size#*x}
log "screen ${W}x${H}"

shot() { adb exec-out screencap -p > "$OUT/$1.png"; }

dumpui() {
  for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1 && return 0
    sleep 1
  done
  return 1
}
has_text() { dumpui && python3 - "$1" <<'PY'
import sys,xml.etree.ElementTree as ET
t=sys.argv[1].lower()
ok=any(t in (n.get('text','')+' '+n.get('content-desc','')).lower() for n in ET.parse('/tmp/ui.xml').iter('node'))
print('yes' if ok else 'no')
PY
}
tap_text() { dumpui && python3 - "$1" <<'PY'
import sys,re,subprocess,xml.etree.ElementTree as ET
t=sys.argv[1].lower()
for n in ET.parse('/tmp/ui.xml').iter('node'):
    if t in (n.get('text','')+' '+n.get('content-desc','')).lower():
        m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds'))
        x=(int(m[1])+int(m[3]))//2; y=(int(m[2])+int(m[4]))//2
        subprocess.run(['adb','shell','input','tap',str(x),str(y)]); print('tapped',t,x,y); break
else: print('NOT FOUND',t)
PY
}
focus() { adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" | head -1 | sed 's/^ *//'; }
dismiss_anr() { for i in 1 2 3; do r=$(has_text "isn't responding"); [ "$r" = "yes" ] && tap_text "Wait" || break; sleep 1; done; }
swipe() { adb shell input swipe "$1" "$2" "$3" "$4" "${5:-300}"; }

# Matikan launcher bawaan emulator agar tidak ANR dan tidak menutupi layar.
for p in com.google.android.apps.nexuslauncher com.android.launcher3 com.google.android.apps.pixel.launcher; do
  adb shell pm disable-user --user 0 $p >/dev/null 2>&1
done
adb install -r "$APK" >/dev/null 2>&1 && log "installed"
adb shell pm grant $PKG android.permission.READ_CALENDAR 2>/dev/null
adb shell appops set $PKG GET_USAGE_STATS allow 2>/dev/null
adb shell cmd package set-home-activity $PKG/$PKG.MainActivity 2>&1 | tee -a "$NOTES"
adb logcat -c
adb shell input keyevent KEYCODE_HOME; sleep 20; dismiss_anr; sleep 3
log "01 focus: $(focus)"; shot 01_first_launch

log "dialog akses tampil: $(has_text 'Aktifkan fitur tambahan')"
tap_text "Selesai"; sleep 2
shot 02_home

# --- seret ke atas pelan dengan motionevent: gambar di tengah gerakan (drawer harus mengikuti jari) ---
X=$((W/2)); Y0=$((H*85/100))
adb shell input motionevent DOWN $X $Y0
for i in 1 2 3 4 5 6 7 8; do adb shell input motionevent MOVE $X $((Y0 - i*H*5/100)); done
sleep 0.3; shot 02b_mid_drag
for i in 9 10 11 12; do adb shell input motionevent MOVE $X $((Y0 - i*H*5/100)); done
adb shell input motionevent UP $X $((Y0 - 12*H*5/100)); sleep 2.5
log "02c setelah seret pelan | drawer tampil: $(has_text 'Tutup daftar aplikasi')"; shot 02c_after_slow_drag

# --- tarik ke bawah dari paling atas daftar: lembar ikut turun lalu menutup ---
Y1=$((H*25/100))
adb shell input motionevent DOWN $X $Y1
for i in 1 2 3 4 5 6; do adb shell input motionevent MOVE $X $((Y1 + i*H*6/100)); done
sleep 0.3; shot 02d_pull_mid
for i in 7 8 9 10; do adb shell input motionevent MOVE $X $((Y1 + i*H*6/100)); done
adb shell input motionevent UP $X $((Y1 + 10*H*6/100)); sleep 2.5
log "02e setelah tarik turun | drawer masih tampil: $(has_text 'Tutup daftar aplikasi')"; shot 02e_after_pull_down

# --- swipe ke atas (membuka drawer?) ---
swipe $((W/2)) $((H*70/100)) $((W/2)) $((H*30/100)) 250; sleep 2
log "03 setelah swipe atas | drawer tampil: $(has_text 'Tutup daftar aplikasi') | focus: $(focus)"; shot 03_after_swipe_up

# --- scroll isi drawer ke atas lagi ---
swipe $((W/2)) $((H*75/100)) $((W/2)) $((H*35/100)) 250; sleep 1
log "04 scroll drawer | drawer tampil: $(has_text 'Tutup daftar aplikasi')"; shot 04_drawer_scrolled
swipe $((W/2)) $((H*35/100)) $((W/2)) $((H*75/100)) 250; sleep 1
shot 05_drawer_scroll_back

# --- coba keluar: swipe turun ---
swipe $((W/2)) $((H*30/100)) $((W/2)) $((H*80/100)) 250; sleep 2
log "06 setelah swipe turun | drawer masih tampil: $(has_text 'Tutup daftar aplikasi') | focus: $(focus)"; shot 06_after_swipe_down
# --- coba keluar: tombol back ---
adb shell input keyevent KEYCODE_BACK; sleep 2
log "07 setelah BACK | drawer masih tampil: $(has_text 'Tutup daftar aplikasi') | focus: $(focus)"; shot 07_after_back
# --- coba keluar: HOME ---
adb shell input keyevent KEYCODE_HOME; sleep 2
log "08 setelah HOME | drawer masih tampil: $(has_text 'Tutup daftar aplikasi') | focus: $(focus)"; shot 08_after_home

# --- panel (geser kiri ke kanan) ---
swipe $((W*15/100)) $((H/2)) $((W*85/100)) $((H/2)) 250; sleep 2
shot 09_panel
swipe $((W/2)) $((H*75/100)) $((W/2)) $((H*30/100)) 300; sleep 1; shot 10_panel_scrolled
swipe $((W/2)) $((H*75/100)) $((W/2)) $((H*30/100)) 300; sleep 1; shot 11_panel_scrolled2
swipe $((W/2)) $((H*30/100)) $((W/2)) $((H*85/100)) 300; sleep 1
swipe $((W/2)) $((H*30/100)) $((W/2)) $((H*85/100)) 300; sleep 1; shot 12_panel_top

# --- kembali ke Home, tekan lama area kosong ---
swipe $((W*85/100)) $((H/2)) $((W*15/100)) $((H/2)) 250; sleep 2
shot 13_home_again
adb shell input swipe $((W/2)) $((H*68/100)) $((W/2)) $((H*68/100)) 900; sleep 1; shot 14_home_longpress
log "menu latar tampil: $(has_text 'Pengaturan ShinLaunch')"
tap_text "Pengaturan ShinLaunch"; sleep 2; shot 15_settings
tap_text "Grid, ikon"; sleep 2; shot 16_settings_grid
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
tap_text "Profil"; sleep 2; shot 17_profile

# --- crash / error log ---
adb logcat -d -t 800 > "$OUT/logcat_full.txt" 2>&1
grep -E "FATAL EXCEPTION|AndroidRuntime|id.shinlaunch" "$OUT/logcat_full.txt" | grep -vE "AppsFilter|ActivityManager|WindowManager|chatty|uiautomator" | tail -80 > "$OUT/logcat_app.txt"
log "selesai"

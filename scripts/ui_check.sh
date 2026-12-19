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
adb shell input keyevent KEYCODE_BACK; sleep 1.5
tap_text "Profil dan akun"; sleep 2; shot 17_profile
adb shell input keyevent KEYCODE_BACK; sleep 1.5
tap_text "Tema"; sleep 2; shot 18_theme
adb shell input keyevent KEYCODE_BACK; sleep 1.5
tap_text "Izin dan akses"; sleep 2; shot 19_permissions

# --- ubah nama aplikasi (Home): tekan lama > Ubah nama > ketik > Simpan ---
longpress_text() { dumpui && python3 - "$1" <<'PYX'
import sys,re,subprocess,xml.etree.ElementTree as ET
t=sys.argv[1].lower()
for n in ET.parse('/tmp/ui.xml').iter('node'):
    if t == (n.get('text','')+n.get('content-desc','')).lower().strip():
        m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds'))
        x=(int(m[1])+int(m[3]))//2; y=(int(m[2])+int(m[4]))//2
        subprocess.run(['adb','shell','input','swipe',str(x),str(y),str(x),str(y),'900']); print('longpress',t,x,y); break
else: print('NOT FOUND',t)
PYX
}
adb shell input keyevent KEYCODE_HOME; sleep 2
longpress_text "Maps"; sleep 1.5
log "rename: menu app tampil 'Ubah nama': $(has_text 'Ubah nama')"; shot 20_app_menu
tap_text "Ubah nama"; sleep 1.5
log "rename: dialog tampil: $(has_text 'Ubah nama aplikasi')"; shot 21_rename_dialog
adb shell input keyevent KEYCODE_MOVE_END
adb shell input keyevent 67 67 67 67 67 67 67 67 67 67 67 67
adb shell input text PetaKu; sleep 1
shot 22_rename_typed
tap_text "Simpan"; sleep 2
log "rename: nama baru tampil di Home: $(has_text 'PetaKu')"; shot 23_home_renamed

# --- crash / error log ---
adb logcat -d -t 800 > "$OUT/logcat_full.txt" 2>&1
grep -E "FATAL EXCEPTION|AndroidRuntime|id.shinlaunch" "$OUT/logcat_full.txt" | grep -vE "AppsFilter|ActivityManager|WindowManager|chatty|uiautomator" | tail -80 > "$OUT/logcat_app.txt"
log "selesai"

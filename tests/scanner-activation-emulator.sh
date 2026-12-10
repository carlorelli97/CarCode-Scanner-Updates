#!/usr/bin/env bash
set -euo pipefail
export ANDROID_AVD_HOME="$RUNNER_TEMP/carcode-avd"
mkdir -p "$ANDROID_AVD_HOME"
sdkmanager 'emulator' 'system-images;android-34;google_apis;x86_64'
echo no | avdmanager create avd --force --name carcode-ui --package 'system-images;android-34;google_apis;x86_64'
"$ANDROID_HOME/emulator/emulator" -avd carcode-ui -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect -memory 2048 > "$RUNNER_TEMP/carcode-emulator.log" 2>&1 &
emu=$!
trap 'kill "$emu" 2>/dev/null || true' EXIT
timeout 140 adb wait-for-device
booted=
for _ in $(seq 1 50); do
  if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]]; then booted=1;break;fi
  if ! kill -0 "$emu" 2>/dev/null; then tail -80 "$RUNNER_TEMP/carcode-emulator.log"; exit 1;fi
  sleep 2
done
test "$booted" = 1
adb shell wm size 720x1280
adb shell wm density 280
adb shell input keyevent 82
mkdir -p visual-proof
base=https://github.com/carlorelli97/CarCode-Scanner-Updates/releases/download/v3.0.5
curl -fsSL --max-time 25 "$base/CarCode-Scanner-3.0.5.apk" -o "$RUNNER_TEMP/Scanner-baseline.apk"
run_screen() {
   adb shell am start -W -n it.carcode.scanner/.MainActivity >/dev/null
   adb shell uiautomator dump /sdcard/carcode-ui.xml >/dev/null
   adb pull /sdcard/carcode-ui.xml "$1" >/dev/null
}
adb install -g "$RUNNER_TEMP/Scanner-baseline.apk" >/dev/null
run_screen "$RUNNER_TEMP/old-scanner-ui.xml"
adb install -r -g CarCode-Scanner-3.0.6.apk >/dev/null
run_screen "$RUNNER_TEMP/new-scanner-ui.xml"
python - "$RUNNER_TEMP/old-scanner-ui.xml" "$RUNNER_TEMP/new-scanner-ui.xml" <<'PY'
from xml.etree import ElementTree as ET
import re,sys
def terms(path):
    return [v for node in ET.parse(path).iter('node') for v in (node.get('text',''),node.get('content-desc','')) if v]
old,new=map(terms,sys.argv[1:])
def ids(t):return set(re.findall(r'(?<![A-F0-9])[A-F0-9]{32}(?![A-F0-9])',' '.join(t)))
assert ids(old) and ids(old)==ids(new),'Upgrade did not retain the same device identity'
text=' '.join(new).casefold()
for label in ['3.0.6','carcode','nome del palmare','associa palmare']:
    assert label in text, f'Missing visible activation control: {label}'
assert 'nuova associazione' not in text,'Reset must not be offered before association'
print('PASS: schermata abbinamento leggibile e ID invariato da Scanner 3.0.5')
PY
target=$(python - "$RUNNER_TEMP/new-scanner-ui.xml" <<'PY2'
from xml.etree import ElementTree as ET
import re,sys
for x in ET.parse(sys.argv[1]).iter('node'):
    if x.get('text')=='Modifica' and x.get('clickable')=='true':
        x0,y0,x1,y1=map(int,re.findall(r'\d+',x.get('bounds','')))
        print((x0+x1)//2,(y0+y1)//2)
        break
else:raise SystemExit('Pulsante Modifica non trovato')
PY2
)
read -r x y <<<"$target"
adb shell input tap "$x" "$y"
adb shell input text Carlo
adb shell input keyevent 4
adb shell uiautomator dump /sdcard/carcode-ui.xml >/dev/null
adb pull /sdcard/carcode-ui.xml "$RUNNER_TEMP/edit-scanner-ui.xml" >/dev/null
save=$(python - "$RUNNER_TEMP/edit-scanner-ui.xml" <<'PY2'
from xml.etree import ElementTree as ET
import re,sys
for x in ET.parse(sys.argv[1]).iter('node'):
    if x.get('text')=='Salva nome' and x.get('clickable')=='true':
        x0,y0,x1,y1=map(int,re.findall(r'\d+',x.get('bounds','')))
        print((x0+x1)//2,(y0+y1)//2)
        break
else:raise SystemExit('Pulsante Salva nome non trovato')
PY2
)
read -r x y <<<"$save"
adb shell input tap "$x" "$y"
adb shell uiautomator dump /sdcard/carcode-ui.xml >/dev/null
adb shell am force-stop it.carcode.scanner
run_screen "$RUNNER_TEMP/named-scanner-ui.xml"
python - "$RUNNER_TEMP/named-scanner-ui.xml" <<'PY2'
from xml.etree import ElementTree as ET
import sys
assert any(n.get('text')=='Carlo' for n in ET.parse(sys.argv[1]).iter('node')),'Nome non conservato dopo il riavvio'
print('PASS: nome del palmare salvato e visibile dopo aver riaperto Scanner')
PY2
adb exec-out screencap -p > visual-proof/scanner-pairing-portrait.png
test -s visual-proof/scanner-pairing-portrait.png

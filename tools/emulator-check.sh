#!/bin/bash
# Drives the real app on an emulator against the real station and keeps pictures and facts.
P=com.kybercypher.radio; O=check; mkdir -p $O
shot() { adb exec-out screencap -p > "$O/$1.png"; }
say() { echo "== $*" | tee -a $O/facts.txt; }
state() { adb shell dumpsys media_session | grep -A14 "package=$P" | grep -m1 -oE 'PlaybackState \{state=[A-Z_]+' ; }
# How many of the app's connections have carried real sound (over 60 KB), and how much each has carried.
streams() { adb shell ss -tineH 2>/dev/null | tr -d '\r' | awk -v u="uid:$UIDN" '/^[A-Z]/{mine=index($0,u)>0} mine&&match($0,/bytes_received:[0-9]+/){b=substr($0,RSTART+15,RLENGTH-15); if(b>60000){n++; s=s" "int(b/1024)"KB"}} END{print n+0 " with sound:" s}'; }
adb root >/dev/null; sleep 2; adb wait-for-device
adb shell settings put global window_animation_scale 0; adb shell settings put system screen_off_timeout 600000
adb shell settings put secure immersive_mode_confirmations confirmed
# The emulator's own setup apps sometimes hang, and their "isn't responding" box covers everything.
adb shell settings put global hide_error_dialogs 1; adb shell settings put secure anr_show_background 0
adb install -r "$1"
UIDN=$(adb shell dumpsys package $P | grep -m1 -oE '(uid|userId|appId)=[0-9]+' | cut -d= -f2)
say "station answers: $(curl -s -m 15 -o /tmp/np.json -w '%{http_code}' https://radio.kybercypher.com/api/public/nowplaying) $(head -c 300 /tmp/np.json)"
say "stream answers: $(curl -s -m 6 -o /tmp/s.mp3 -w '%{http_code} %{content_type}' https://radio.kybercypher.com/radio.mp3) $(stat -c %s /tmp/s.mp3) bytes in 6 s"
for i in $(seq 1 18); do [ "$(adb shell cut -d. -f1 /proc/loadavg | tr -d '\r')" -lt 4 ] && break; sleep 5; done; say "emulator settled: $(adb shell cat /proc/loadavg)"
[ "$2" = looks ] && { adb shell wm size 540x1200; adb shell wm density 210; }
adb logcat -G 16M; adb logcat -c
adb shell am start -W -n $P/.MainActivity | grep -E "TotalTime|Status" | tee -a $O/facts.txt
sleep 7; shot 1-home
read W H < <(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | tr x ' ')
look() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml > /tmp/u.xml; }
find() { python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/u.xml').read()
m=re.search(r'(?:text|content-desc)="'+re.escape(sys.argv[1])+r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2) if m else print("none")
PY
}
key() { # finds a control by its words, waving away "isn't responding" boxes from the emulator's own apps first
  local at=none
  for t in 1 2 3 4 5 6; do
    look; if grep -q "responding" /tmp/u.xml; then echo "box in the way: $(grep -oE "text=\"[^\"]*responding\"" /tmp/u.xml)" >> $O/boxes.txt; adb shell input tap $(find "Wait"); sleep 5; continue; fi
    at=$(find "$1"); [ "$at" != none ] && break; sleep 3
  done; echo "$at"
}
K=$(key "Listen live"); say "Listen live at $K"; [ "$K" = none ] && K="$((W/2)) $((H*70/100))"
SND=$(key "Sound"); SLP=$(key "Sleep timer"); WAV=$(key "Music waveform"); say "sound $SND sleep $SLP wave $WAV"
if [ "$2" = soak ]; then # locked and playing until the 15 minute sleep timer ends it
adb shell input tap $K; sleep 15; say "playing: $(state)"
adb shell input tap $SLP; sleep 2; shot 11-sleep; Q=$(key "15 min"); [ "$Q" = none ] && { adb shell input tap $SLP; sleep 4; Q=$(key "15 min"); }; say "15 min at $Q"; adb shell input tap $Q; sleep 1; shot 11-sleep-set; adb shell input keyevent BACK
adb shell input keyevent HOME; sleep 1; adb shell input keyevent POWER
for m in 3 6 9 12 14; do sleep $((m==14?115:178)); say "locked, minute $m: $(state), connections $(streams)"; adb shell ss -tine | grep -A1 "uid:$UIDN" > $O/ss-$m.txt; done
sleep 100; say "after the 15 minute sleep timer: $(state)"
say "memory: $(adb shell dumpsys meminfo $P | grep -m1 'TOTAL PSS')"
adb logcat -d | grep -E "FATAL|ANR in" | head > $O/problems.txt
adb logcat -d | grep onSessionPlaybackStateChanged | grep "$P" | sed -E 's/^(\S+ \S+).*state=([A-Z_]+).*/\1 \2/' | awk '$3!=p{print; p=$3}' > $O/states.txt
adb logcat -d | grep -iE "exoplayer|MediaCodec.*error|AudioTrack|HttpDataSource|underrun" | tail -80 > $O/player.txt
say "times it had to refill: $(grep -c BUFFERING $O/states.txt)"
exit 0; fi
if [ "$2" = looks ]; then # every look, by slow swipes: a software-drawn emulator loses quick ones
adb shell input tap $K; sleep 8; adb shell input tap $WAV; sleep 5
for n in 1 2 3 4 5 6 7; do sleep 6; shot look$n-a; adb shell input tap $((W/2)) $((H/3)); sleep 1; shot look$n; adb shell input swipe $((W*85/100)) $((H/2)) $((W*15/100)) $((H/2)) 2500; done
say "still playing: $(state)"; adb logcat -d | grep -E "KyberVisual|FATAL|ANR in" | head > $O/problems.txt; exit 0; fi
adb shell input tap $K; sleep 2; shot 2-connecting; sleep 12; shot 3-playing
say "after play: $(state), connections $(streams)"
say "lock screen words: $(adb shell dumpsys media_session | grep -A40 "$P" | grep -m1 'description=')"
sleep 8; say "8 s later: $(state)"
adb shell input tap $WAV; sleep 5
sleep 6; shot 4-visuals; say "visuals open: $(state)"
adb shell input keyevent BACK; sleep 2; shot 5-back
say "network off"; adb shell svc wifi disable; adb shell svc data disable; sleep 32; shot 6-dropped; say "while off: $(state)"
adb shell svc wifi enable; adb shell svc data enable; sleep 25; shot 7-recovered; say "network back: $(state)"
adb shell cmd media_session dispatch pause; sleep 2; say "lock screen stop: $(state)"; shot 8-stopped
adb shell cmd media_session dispatch play; sleep 8; say "lock screen play: $(state)"
adb shell input keyevent HOME; sleep 6; say "in background: $(state)"
adb shell input keyevent POWER; sleep 6; adb shell input keyevent WAKEUP; sleep 2; shot 9-lock; adb shell cmd statusbar expand-notifications; sleep 3; shot 9-shade; adb shell cmd statusbar collapse; say "locked: $(state)"
adb shell wm dismiss-keyguard; adb shell am start -n $P/.MainActivity >/dev/null; sleep 3
adb emu gsm call 5551234 >/dev/null; sleep 9; say "phone ringing: $(state)"; adb emu gsm cancel 5551234 >/dev/null; sleep 6; say "call over: $(state)"
adb shell input tap $SND; sleep 2; shot 10-sound; B=$(key "Bass"); say "bass at $B"; adb shell input tap $B; sleep 5; shot 10-sound-bass; say "bass boost on: $(state)"; adb shell input keyevent BACK; sleep 2; shot 12-home-bass
adb shell input tap $SLP; sleep 2; shot 11-sleep; adb shell input keyevent BACK
say "memory: $(adb shell dumpsys meminfo $P | grep -m1 'TOTAL PSS')"
adb logcat -d | grep -E "KyberVisual|FATAL|AndroidRuntime|ANR in" | grep -v ' D AndroidRuntime\| I AndroidRuntime' | head -60 | tee $O/problems.txt
adb logcat -d | grep -iE "exoplayer|media3" | tail -120 > $O/player.txt
exit 0

#!/bin/bash
# Screenshots the widget on an emulator with sample meetings: light, after marking the top
# meeting done with the widget's own checkmark, and dark. Run from android/ after assembleDebug.
set -euo pipefail

PACKAGE=com.sidd.upnext
OUT=build/previews
mkdir -p "$OUT"

# On failure, keep what was on screen and show what the app and Glance logged.
on_exit() {
    if [ "$1" -ne 0 ]; then
        adb exec-out screencap -p > "$OUT/failure.png" || true
        adb logcat -d | grep -iE "upnext|glance|AndroidRuntime|WM-|AppWidget|ANR" | tail -200
    fi
}
trap 'on_exit $?' EXIT

# The screen's accessibility tree, which includes the hosted widgets' text. The first dumps
# after an activity starts sometimes come back empty, so this retries.
screen_text() {
    for _ in 1 2 3 4 5; do
        if adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; then
            adb shell cat /sdcard/ui.xml
            return
        fi
        sleep 2
    done
}

wait_for() {
    for _ in $(seq 1 20); do
        if screen_text | grep -q "$1"; then
            return
        fi
        sleep 3
    done
    echo "::error::The widget never showed $1"
    return 1
}

wait_for_no() {
    for _ in $(seq 1 20); do
        if ! screen_text | grep -q "$1"; then
            return
        fi
        sleep 3
    done
    echo "::error::The widget still shows $1"
    return 1
}

shot() {
    # Lets the screen catch up with the widgets' last update.
    sleep 3
    adb exec-out screencap -p > "$OUT/$1.png"
    echo "Saved $OUT/$1.png"
}

# No crash or "not responding" dialogs from other apps over the widgets.
adb shell settings put global hide_error_dialogs 1
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb shell appwidget grantbind --package "$PACKAGE" --user 0
adb shell cmd uimode night no

adb shell am start -W -n "$PACKAGE/.PreviewActivity" --ez seed true
wait_for 'text="Design review"'
shot light

# Hiring sync, on now alongside Design review, is in the list with a checkmark of its own.
# The lists can fill in a moment after the rest, so this waits for them.
checkmarks() {
    screen_text | grep -o 'content-desc="Mark as done"' | wc -l
}
for _ in $(seq 1 10); do
    [ "$(checkmarks)" -ge 5 ] && break
    sleep 3
done
if [ "$(checkmarks)" -lt 5 ]; then
    echo "::error::Expected checkmarks on the top cards and on Hiring sync in the lists"
    exit 1
fi

# The first checkmark is the small widget's. Tapping it should move every widget on to Hiring sync.
bounds=$(screen_text | grep -o 'content-desc="Mark as done"[^>]*bounds="[^"]*"' | head -1 | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]')
read -r x1 y1 x2 y2 <<< "$(echo "$bounds" | tr -c '0-9' ' ')"
adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
wait_for_no 'text="Design review"'
shot done

# Start over, so the dark shot has the same meetings as the light one.
adb shell cmd uimode night yes
adb shell am start -W -S -n "$PACKAGE/.PreviewActivity" --ez seed true
wait_for 'text="Design review"'
shot dark

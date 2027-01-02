set -euxo pipefail
app=com.adam.catat
f=/data/data/$app/files/notes.json
screen() { adb shell uiautomator dump /sdcard/u.xml > /dev/null; adb shell cat /sdcard/u.xml; }
start() { adb shell am start -W -n $app/.MainActivity; sleep 8; }

adb root; sleep 3; adb wait-for-device
# The version on the phone today, with a note in it
adb install t/current.apk
start; adb shell am force-stop $app
now=$(date +%s)000
echo '{"version":1,"notes":[{"id":1,"kind":"TEXT","title":"Survivor","body":"still here","updated":'$now',"items":[],"color":0,"labels":[],"pinned":true,"deleted":false}],"deleted":[],"dirty":[1]}' > n.json
owner=$(adb shell stat -c %U /data/data/$app | tr -d '\r')
adb push n.json /data/local/tmp/n.json
adb shell "mkdir -p /data/data/$app/files && cp /data/local/tmp/n.json $f && chown -R $owner:$owner /data/data/$app/files && restorecon -R /data/data/$app"
start; screen | grep -q Survivor
adb shell am force-stop $app
before=$(adb shell sha256sum $f)

# -d only because test builds have a low version number. It doesn't relax the key check.
adb install -r -d t/new.apk
[ "$before" = "$(adb shell sha256sum $f)" ]
start; screen | grep -q Survivor

# The old public key can't update the app any more, even by handing itself over to another key
for bad in oldkey stranger; do
  if out=$(adb install -r -d t/$bad.apk 2>&1); then echo "$bad was accepted"; exit 1; fi
  echo "$out" | grep -q INSTALL_FAILED_UPDATE_INCOMPATIBLE
done
adb install -r -d t/new.apk
start; screen | grep -q Survivor
echo "KEY SWITCH WORKS"

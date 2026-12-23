#!/usr/bin/env bash
# Waits until a freshly booted emulator has finished setting itself up. Used by .github/workflows/android.yml.
#
# A new emulator reports that it has booted, and then goes on for a minute or more: it scans media, updates its apps
# and applies its resource overlays. A new overlay rebuilds the activity in front, and a tap that lands at that moment
# is lost, which made the first flow test fail now and then. The tests start once the broadcasts have drained and the
# configuration and overlays have stayed the same for QUIET seconds, or after LIMIT seconds whatever happens.
set -uo pipefail

QUIET=30
LIMIT=240

state() {
  adb shell 'dumpsys activity processes | grep -o "mGlobalConfiguration.*" | head -1; cmd overlay list' | cksum
}

timeout "$LIMIT" adb shell am wait-for-broadcast-idle > /dev/null || echo "Broadcasts still running after ${SECONDS}s"
echo "Broadcasts idle after ${SECONDS}s"

last=$(state)
since=$SECONDS
while (( SECONDS - since < QUIET && SECONDS < LIMIT )); do
  sleep 2
  now=$(state)
  if [[ "$now" != "$last" ]]; then
    echo "Configuration or overlays changed at ${SECONDS}s"
    last=$now
    since=$SECONDS
  fi
done
echo "Starting the tests after ${SECONDS}s"

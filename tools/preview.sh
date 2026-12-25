#!/bin/bash
# Draws the screens without a device: tools/preview.sh <folder for the pictures>
# (the previews are in app/src/debug/.../ui/Previews.kt; needs the Android CLI, `android`)
set -e
cd "$(dirname "$0")/.."
out="${1:?where to put the pictures}"; mkdir -p "$out"
P=com.jeiel85.teuri.ui.PreviewsKt
android preview render --output "$(cygpath -w "$out" 2>/dev/null || echo "$out")" \
  --fqn $P.Bare --fqn $P.Some --fqn $P.Lit --fqn $P.BareLit --fqn $P.Full --fqn $P.Clear --fqn $P.Rules --fqn $P.Wide --fqn $P.Small :app

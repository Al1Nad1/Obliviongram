#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [ -d "/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home" ]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
  export PATH="$JAVA_HOME/bin:/opt/homebrew/bin:$PATH"
fi
echo "Launching Obliviongram Desktop Client..."
mvn -pl obliviongram-client javafx:run

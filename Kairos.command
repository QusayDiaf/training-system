#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ -d Kairos.app ]]; then exec open Kairos.app; fi
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
JAVA_HOME="$(/usr/libexec/java_home -v '21+' 2>/dev/null)" || { echo 'يلزم تثبيت JDK 21 أو أحدث.' >&2; exit 1; }
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"
if [[ -f pom.xml ]]; then
    if [[ ! -f target/Kairos.jar || -n "$(find src/main database/schema.sql pom.xml -newer target/Kairos.jar -print -quit)" ]]; then
        mvn -q -DskipTests package
    fi
    cd target
fi
exec java -Xdock:name=كايروس -jar Kairos.jar

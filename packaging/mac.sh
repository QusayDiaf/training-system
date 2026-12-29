#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export PATH="$JAVA_HOME/bin:$PATH"
[[ -f target/Kairos.jar ]] || mvn -q package
mkdir -p target/desktop-input
cp target/Kairos.jar target/desktop-input/
jpackage --type app-image --name Kairos --app-version 1.0.0 \
    --input target/desktop-input --main-jar Kairos.jar --main-class desktop.DesktopMain \
    --mac-package-identifier ly.kairos.training --icon packaging/Kairos.icns \
    --add-modules java.base,java.desktop,java.management,java.naming,java.security.sasl,java.sql,java.net.http,java.security.jgss,jdk.crypto.ec,jdk.localedata,jdk.unsupported,jdk.charsets \
    --java-options "-Dfile.encoding=UTF-8" --dest "${1:-target}"

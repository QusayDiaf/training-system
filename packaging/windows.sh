#!/bin/bash
# Build the Windows application image with a Windows Temurin 21 JDK's jmods.
set -euo pipefail
jdk="${1:?Pass the absolute path of an extracted Windows JDK 21}"
cd "$(dirname "$0")/.."
[[ -f target/Kairos.jar ]] || mvn -q package
dst=target/windows/Kairos
mkdir -p "$dst/app"
jlink --module-path "$jdk/jmods" --add-modules java.base,java.desktop,java.management,java.naming,java.security.sasl,java.sql,java.net.http,java.security.jgss,jdk.crypto.ec,jdk.localedata,jdk.unsupported,jdk.charsets \
    --strip-debug --no-header-files --no-man-pages --compress=2 --output "$dst/runtime"
jmod extract --dir target/windows/tools "$jdk/jmods/jdk.jpackage.jmod"
cp target/windows/tools/classes/jdk/jpackage/internal/resources/jpackageapplauncherw.exe "$dst/Kairos.exe"
cp target/Kairos.jar "$dst/app/"
cat >"$dst/app/Kairos.cfg" <<'CFG'
[Application]
app.classpath=$APPDIR\Kairos.jar
app.mainclass=desktop.DesktopMain

[JavaOptions]
java-options=-Djpackage.app-version=1.0.0
java-options=-Dfile.encoding=UTF-8
CFG
test -f "$dst/runtime/bin/jli.dll" && test -f "$dst/runtime/bin/server/jvm.dll" || exit 1
file "$dst/Kairos.exe" "$dst/runtime/bin/jli.dll" "$dst/runtime/bin/server/jvm.dll"
(cd target/windows && zip -qr ../Kairos-Windows-x64.zip Kairos)

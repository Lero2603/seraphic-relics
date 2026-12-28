#!/bin/bash
# sync.sh <project>: lies next to the test copy "new", copies the sources of the project there and compiles them
cd "$(dirname "$0")"; P="${1:?path of the project}"
cp -r "$P"/src/main/java/seraphicrelics/{sky,structure,citadel} new/src/main/java/seraphicrelics/
rm -rf new/src/main/resources/data; cp -r "$P/src/main/resources/data" new/src/main/resources/
cp "$P/tools/sky_test/SkyProbe.java" new/src/main/java/seraphicrelics/sky/
cd new; ./gradlew printRun --offline -q --no-configuration-cache > g.log 2>&1; echo build $?; grep -A3 'error:' g.log | head -20
[ -f cp.txt ] && printf -- '-cp "%s"\n' "$(tr '\\' '/' < cp.txt)" > cp.arg

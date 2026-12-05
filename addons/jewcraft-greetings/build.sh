#!/bin/sh
# Builds the JewCraft Greetings jar on the server PC, against the live server's own libraries (read only).
# Usage (Git Bash):  sh addons/jewcraft-greetings/build.sh   -> addons/jewcraft-greetings/build/jewcraft-greetings-<version>.jar
set -e
HERE=$(cd "$(dirname "$0")" && pwd)
LIB="${SERVER_LIBS:-C:/crafty/servers/630d8a7c-6085-48bc-94cd-9bffb212663b/libraries}"
JDK="${JDK_BIN:-C:/Program Files/Eclipse Adoptium/jdk-21.0.12.101-hotspot/bin}"
VERSION=$(grep -m1 '^version' "$HERE/src/main/resources/META-INF/neoforge.mods.toml" | sed 's/.*"\(.*\)".*/\1/')
OUT="$HERE/build"
rm -rf "$OUT/classes"; mkdir -p "$OUT/classes"
# Everything in libraries except the obfuscated/duplicate Minecraft jars and the old gson.
CP=$(find "$LIB" -name '*.jar' | grep -v -E 'server-1\.21\.1\.jar|-extra\.jar|-slim\.jar|-unpacked\.jar|gson-2\.8\.9' | tr '\n' ';')
"$JDK/javac" --release 21 -nowarn -encoding UTF-8 -cp "$CP" -d "$OUT/classes" $(find "$HERE/src/main/java" -name '*.java')
cp -r "$HERE/src/main/resources/." "$OUT/classes/"
printf 'Automatic-Module-Name: jewcraftgreetings\nImplementation-Version: %s\n' "$VERSION" > "$OUT/manifest.txt"
rm -f "$OUT/jewcraft-greetings-$VERSION.jar"
(cd "$OUT/classes" && "$JDK/jar" --create --file "../jewcraft-greetings-$VERSION.jar" --manifest ../manifest.txt .)
echo "built $OUT/jewcraft-greetings-$VERSION.jar"

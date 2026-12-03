#!/usr/bin/env sh
# Build release/PixelGarden.jar + .jad. Needs Java 8+ (only to run the ecj compiler and jar).
set -e
cd "$(dirname "$0")"
LIB=lib
M=https://repo1.maven.org/maven2
mkdir -p $LIB
get() { [ -f "$LIB/$2" ] || curl -fsSL "$M/$1/$2" -o "$LIB/$2"; }
get org/eclipse/jdt/ecj/3.26.0            ecj-3.26.0.jar
get org/microemu/cldcapi11/2.0.4          cldcapi11-2.0.4.jar
get org/microemu/midpapi20/2.0.4          midpapi20-2.0.4.jar
get org/microemu/microemu-jsr-75/2.0.4    microemu-jsr-75-2.0.4.jar
rm -rf build && mkdir -p build/classes release
# -target cldc1.1 makes ecj emit preverified (StackMap) class files, so no separate preverify step is needed
java -jar $LIB/ecj-3.26.0.jar -source 1.3 -target cldc1.1 -nowarn \
  -bootclasspath $LIB/cldcapi11-2.0.4.jar:$LIB/midpapi20-2.0.4.jar:$LIB/microemu-jsr-75-2.0.4.jar \
  -d build/classes app/src/*.java
cp app/pix.bin app/icon.png build/classes/
jar cfm release/PixelGarden.jar app/MANIFEST.MF -C build/classes .
SIZE=$(wc -c < release/PixelGarden.jar | tr -d ' ')
{ cat app/MANIFEST.MF; echo "MIDlet-Jar-URL: PixelGarden.jar"; echo "MIDlet-Jar-Size: $SIZE"; } > release/PixelGarden.jad
echo "Built release/PixelGarden.jar ($SIZE bytes)"

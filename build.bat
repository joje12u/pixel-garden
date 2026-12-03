@echo off
rem Build release\PixelGarden.jar + .jad on Windows. Needs Java 8+ and curl (built into Windows 10/11).
setlocal
cd /d "%~dp0"
set M=https://repo1.maven.org/maven2
if not exist lib mkdir lib
if not exist lib\ecj-3.26.0.jar curl -fsSL %M%/org/eclipse/jdt/ecj/3.26.0/ecj-3.26.0.jar -o lib\ecj-3.26.0.jar
if not exist lib\cldcapi11-2.0.4.jar curl -fsSL %M%/org/microemu/cldcapi11/2.0.4/cldcapi11-2.0.4.jar -o lib\cldcapi11-2.0.4.jar
if not exist lib\midpapi20-2.0.4.jar curl -fsSL %M%/org/microemu/midpapi20/2.0.4/midpapi20-2.0.4.jar -o lib\midpapi20-2.0.4.jar
if not exist lib\microemu-jsr-75-2.0.4.jar curl -fsSL %M%/org/microemu/microemu-jsr-75/2.0.4/microemu-jsr-75-2.0.4.jar -o lib\microemu-jsr-75-2.0.4.jar
if exist build rmdir /s /q build
mkdir build\classes
if not exist release mkdir release
java -jar lib\ecj-3.26.0.jar -source 1.3 -target cldc1.1 -nowarn -bootclasspath lib\cldcapi11-2.0.4.jar;lib\midpapi20-2.0.4.jar;lib\microemu-jsr-75-2.0.4.jar -d build\classes app\src\PixAI.java app\src\PixCanvas.java app\src\PixMidlet.java app\src\Png.java || exit /b 1
copy /y app\pix.bin build\classes\ >nul
copy /y app\icon.png build\classes\ >nul
jar cfm release\PixelGarden.jar app\MANIFEST.MF -C build\classes . || exit /b 1
for %%A in (release\PixelGarden.jar) do set SIZE=%%~zA
copy /y app\MANIFEST.MF release\PixelGarden.jad >nul
>>release\PixelGarden.jad echo MIDlet-Jar-URL: PixelGarden.jar
>>release\PixelGarden.jad echo MIDlet-Jar-Size: %SIZE%
echo Built release\PixelGarden.jar (%SIZE% bytes)

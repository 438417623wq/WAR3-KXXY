@echo off
REM Usage: shot.bat <output.png>
setlocal
set ADB=C:\Users\Administrator\AppData\Local\Android\Sdk\platform-tools\adb.exe
if exist "%~1" del "%~1"
"%ADB%" -s 2d77a485 exec-out screencap -p > "%~1"
echo captured %~1
endlocal

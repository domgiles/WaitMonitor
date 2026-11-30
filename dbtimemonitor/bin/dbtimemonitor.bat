@echo off
setlocal
pushd "%~dp0" || exit /b 1
java -jar "..\lib\waitmonitor.jar" %*
set "WAITMONITOR_EXIT=%ERRORLEVEL%"
popd
exit /b %WAITMONITOR_EXIT%

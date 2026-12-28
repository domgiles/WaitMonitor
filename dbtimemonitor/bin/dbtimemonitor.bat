@echo off
setlocal
pushd "%~dp0" || exit /b 1
rem Load every JAR in lib, so a different Oracle driver can be dropped in whatever its file name.
java -cp "..\lib\*" com.dom.waitmonitor.WaitMonitorMain %*
set "WAITMONITOR_EXIT=%ERRORLEVEL%"
popd
exit /b %WAITMONITOR_EXIT%

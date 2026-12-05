@echo off
setlocal
call "%~dp0Start-Mori-DSH.cmd" --sdk %*
exit /b %ERRORLEVEL%

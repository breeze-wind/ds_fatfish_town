@echo off
setlocal
cd /d "%~dp0"
set "PYTHONUTF8=1"
python -u scripts/run_mori_local.py %*
pause

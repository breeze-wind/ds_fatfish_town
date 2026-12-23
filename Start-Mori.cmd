@echo off
setlocal
cd /d "%~dp0"
set "PYTHONPATH=src"
set "PYTHONUTF8=1"
set "HABITAT_HOST=127.0.0.1"
set "HABITAT_PORT=8765"
echo Open http://127.0.0.1:8765/ in Edge or Chrome after the server starts.
echo Keep this window open while using Mori.
python -u -m cyber_habitat --db data/world.sqlite3 serve
pause

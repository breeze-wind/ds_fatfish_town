@echo off
cd /d "%~dp0"
if not exist "work\slack-lib\slack_sdk\__init__.py" (
  python -m pip install --target work\slack-lib slack_sdk==3.39.0
  if errorlevel 1 goto done
)
python -X utf8 scripts\slack_codex.py --setup %1
:done
pause

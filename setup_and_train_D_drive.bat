@echo off
setlocal
cd /d "%~dp0"
set "PROJECT_DIR=%CD%"
set "TEMP=%PROJECT_DIR%\_temp"
set "TMP=%PROJECT_DIR%\_temp"
set "PIP_CACHE_DIR=%PROJECT_DIR%\_pip_cache"
if not exist "%TEMP%" mkdir "%TEMP%"
where py >nul 2>nul
if %errorlevel%==0 (set "PYTHON=py -3.11") else (
  where python >nul 2>nul
  if errorlevel 1 (
    echo Python 3.11 was not found. Install it and enable Add Python to PATH.
    pause
    exit /b 1
  )
  set "PYTHON=python"
)
if not exist ".venv\Scripts\python.exe" (
  %PYTHON% -m venv .venv
  if errorlevel 1 goto failed
)
".venv\Scripts\python.exe" -m pip install --upgrade pip
if errorlevel 1 goto failed
".venv\Scripts\python.exe" -m pip install -r "ai_model\requirements.txt"
if errorlevel 1 goto failed
".venv\Scripts\python.exe" "ai_model\train_model.py"
if errorlevel 1 goto failed
echo Training complete. Check ai_model for the .tflite file and metrics.
pause
exit /b 0
:failed
echo Setup or training failed. See the error above.
pause
exit /b 1

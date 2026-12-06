@echo off
setlocal
cd /d "%~dp0"
where pyinstaller >nul 2>nul
if errorlevel 1 (
  echo [!] PyInstaller nu e instalat: pip install pyinstaller
  exit /b 1
)
echo Construiesc SMEGMapBuilder.exe ...
pyinstaller --noconfirm --clean --onefile --windowed --name SMEGMapBuilder ^
  --add-data "tools_py;tools_py" ^
  --add-data "smegmap_pkg\data;smegmap_pkg\data" ^
  --collect-all osmium ^
  smegmap_main.py
echo.
echo Rezultat: dist\SMEGMapBuilder.exe
pause

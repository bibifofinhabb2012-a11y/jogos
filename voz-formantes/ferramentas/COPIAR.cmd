@echo off
chcp 65001 >nul
if "%~1"=="" (echo Arraste um arquivo WAV para cima deste COPIAR.cmd. & pause & exit /b 1)
set "LOG=%TEMP%\copia-voz.txt"
py -c "import parselmouth, numpy" >nul 2>&1 || py -m pip install -q praat-parselmouth numpy >"%LOG%" 2>&1
py "%~dp0copia_voz.py" "%~1" >"%LOG%" 2>&1
if errorlevel 1 (echo Se o Python não estiver instalado, instale em python.org.>>"%LOG%" & powershell -c "[console]::beep(300,600)" & start notepad "%LOG%" & exit /b 1)
powershell -c "[console]::beep(880,300)"
start "" "%~dpn1-faisca.wav"

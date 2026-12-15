@echo off
setlocal
set "DEST=%LOCALAPPDATA%\DiagnosticoPC"
if not exist "%~dp0diagnostico-pc.ps1" (
  echo Nao achei o arquivo diagnostico-pc.ps1 na mesma pasta. Extraia o zip inteiro e rode de novo.
  pause
  exit /b 1
)
mkdir "%DEST%" 2>nul
copy /y "%~dp0diagnostico-pc.ps1" "%DEST%\" >nul
copy /y "%~dp0abrir-diagnostico.cmd" "%DEST%\" >nul
powershell -NoProfile -ExecutionPolicy Bypass -Command "$w=New-Object -ComObject WScript.Shell; $alvo='%DEST%\abrir-diagnostico.cmd'; foreach($p in @('Desktop','Programs')){ $l=$w.CreateShortcut((Join-Path ([Environment]::GetFolderPath($p)) 'Diagnostico do PC.lnk')); $l.TargetPath=$alvo; $l.WorkingDirectory='%DEST%'; $l.WindowStyle=7; if($p -eq 'Desktop'){$l.Hotkey='CTRL+ALT+D'}; $l.Save() }"
echo.
echo Pronto. Instalado em %DEST%.
echo Para abrir: tecle Ctrl mais Alt mais D, ou procure Diagnostico do PC no menu Iniciar ou na area de trabalho.
pause

@echo off
rem Rodar o que esta copiado: instala o atalho Ctrl+Alt+R. Pode rodar de novo sem estragar nada.
set "RC_ORIGEM=%~f0"
powershell -NoProfile -ExecutionPolicy Bypass -STA -Command "$t=[IO.File]::ReadAllText($env:RC_ORIGEM,[Text.Encoding]::UTF8); $d='D:\RodarCopiado'; New-Item -ItemType Directory -Force $d | Out-Null; $s=Join-Path $d 'rodar.ps1'; [IO.File]::WriteAllText($s,$t.Substring($t.IndexOf('#:'+'PS')),(New-Object Text.UTF8Encoding $true)); & $s -Instalar"
exit /b
#:PS
param([switch]$Instalar)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms
$Pasta = $PSScriptRoot
$voz = New-Object -ComObject SAPI.SpVoice
function Falar($t) { [void]$voz.Speak($t, 1) }
function Perguntar($t) {
    $dono = New-Object Windows.Forms.Form -Property @{ TopMost = $true }
    [Windows.Forms.MessageBox]::Show($dono, $t, 'Rodar o copiado', 'YesNo', 'Question', 'Button2') -eq 'Yes'
}
function Avisar($t) {
    $dono = New-Object Windows.Forms.Form -Property @{ TopMost = $true }
    [void][Windows.Forms.MessageBox]::Show($dono, $t, 'Rodar o copiado')
}
try {
    if ($Instalar) {
        $atalho = (New-Object -ComObject WScript.Shell).CreateShortcut((Join-Path ([Environment]::GetFolderPath('Desktop')) 'Rodar o copiado.lnk'))
        $atalho.TargetPath = 'powershell.exe'
        $atalho.Arguments = "-NoProfile -ExecutionPolicy Bypass -STA -WindowStyle Hidden -File `"$Pasta\rodar.ps1`""
        $atalho.Hotkey = 'CTRL+ALT+R'
        $atalho.WindowStyle = 7
        $atalho.Save()
        Avisar 'Pronto. Copie um comando e aperte Ctrl+Alt+R.'
        return
    }
    # Segunda vez com um comando ainda rodando: oferece parar.
    $marca = "$Pasta\rodando.txt"
    if (Test-Path $marca) {
        $p = Get-Process -Id ([int](Get-Content $marca)) -ErrorAction SilentlyContinue
        if ($p -and $p.ProcessName -eq 'powershell') {
            if (Perguntar 'Ainda tem um comando rodando. Parar esse comando?') { & taskkill.exe /T /F /PID $p.Id | Out-Null; Falar 'Parado' }
            return
        }
    }
    $comando = "$([Windows.Forms.Clipboard]::GetText())" -replace '(?m)^\s*```.*$', ''
    $comando = $comando.Trim()
    if (-not $comando) { Avisar 'Não há texto copiado.'; return }
    $ultimo = "$(Get-Content "$Pasta\resultado.txt" -Raw -Encoding UTF8 -ErrorAction SilentlyContinue)"
    if ($ultimo -and ($comando -replace '\r', '').Trim() -eq ($ultimo -replace '\r', '').Trim()) { Avisar 'O que está copiado é o resultado do último comando, não um comando. Cole na conversa.'; return }
    $previa = if ($comando.Length -gt 400) { $comando.Substring(0, 400) + '...' } else { $comando }
    if (-not (Perguntar "Rodar este comando? Só aceite se você sabe de onde ele veio.`n`n$previa")) { return }
    $arq = "$Pasta\comando.ps1"; $saida = "$Pasta\saida.txt"; $envoltorio = "$Pasta\envoltorio.ps1"
    $utf8 = New-Object Text.UTF8Encoding $true
    [IO.File]::WriteAllText($arq, $comando, $utf8)
    [IO.File]::WriteAllText($envoltorio, @'
$ProgressPreference = 'SilentlyContinue'
$Error.Clear()
try { & "$PSScriptRoot\comando.ps1" *>&1 | Out-File "$PSScriptRoot\saida.txt" -Encoding utf8 -Width 300 }
catch { "ERRO: $($_.Exception.Message)" | Out-File "$PSScriptRoot\saida.txt" -Append -Encoding utf8 }
$(if ($Error.Count) { "`r`nErros: $($Error.Count)"; $Error | ForEach-Object { "$_" } }) | Out-File "$PSScriptRoot\saida.txt" -Append -Encoding utf8
'@, $utf8)
    Remove-Item $saida -ErrorAction SilentlyContinue
    Falar 'Começando'
    # -NonInteractive: pergunta escondida vira erro, em vez de travar sem ninguém ver.
    $p = Start-Process powershell.exe "-NoProfile -NonInteractive -ExecutionPolicy Bypass -STA -File `"$envoltorio`"" -WindowStyle Hidden -PassThru
    Set-Content $marca $p.Id
    $inicio = Get-Date; $proximo = 30
    while (-not $p.WaitForExit(1000)) {
        $s = [int]((Get-Date) - $inicio).TotalSeconds
        if ($s -ge $proximo) {
            Falar $(if ($s -lt 120) { "Ainda trabalhando, $s segundos" } else { "Ainda trabalhando, $([int][math]::Floor($s / 60)) minutos" })
            $proximo += $(if ($s -lt 120) { 30 } else { 60 })
        }
    }
    Remove-Item $marca -ErrorAction SilentlyContinue
    $texto = "$(Get-Content $saida -Raw -Encoding UTF8 -ErrorAction SilentlyContinue)".Trim()
    # Se o próprio comando copiou um resultado, ele é que vale.
    $agora = "$([Windows.Forms.Clipboard]::GetText())"
    if ($agora -and ($agora -replace '(?m)^\s*```.*$', '').Trim() -ne $comando) { $texto = "$agora`r`n`r`n$texto".Trim() }
    if (-not $texto) { $texto = 'Terminou sem mostrar nada e sem erro.' }
    [IO.File]::WriteAllText("$Pasta\resultado.txt", $texto, $utf8)
    [Windows.Forms.Clipboard]::SetText($texto)
    Start-Process notepad.exe "`"$Pasta\resultado.txt`""
    Falar 'Terminou. O resultado está copiado.'
    Start-Sleep 4
}
catch { Avisar "Não deu certo: $($_.Exception.Message)" }

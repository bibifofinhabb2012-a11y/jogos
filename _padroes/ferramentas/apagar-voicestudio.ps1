# Tira o VoiceStudio do PC: programa, dados, vozes, modelos e variáveis.
# Sem perguntas: pode rodar pelo Andrew (Ctrl+Alt+R).
#   sem nada : só mostra o que seria apagado
#   -Apagar  : apaga de verdade, sem volta (as vozes clonadas vão junto)
param([switch]$Apagar)
$ErrorActionPreference = 'Continue'

$pastas = @(
    "$env:APPDATA\VoiceStudio", "$env:APPDATA\OmniVoice", "$env:LOCALAPPDATA\OmniVoice",
    "$env:LOCALAPPDATA\VoiceStudio", "$env:LOCALAPPDATA\voicestudio-updater",
    'D:\VoiceStudio-runtime', 'D:\VoiceStudio-modelos'
) | Where-Object { Test-Path -LiteralPath $_ }

function Programas {
    Get-ItemProperty 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*',
        'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*',
        'HKLM:\Software\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall\*' -ErrorAction SilentlyContinue |
        Where-Object { "$($_.DisplayName)" -match '^(VoiceStudio|OmniVoice)' }
}
function Tamanho($p) {
    $m = Get-ChildItem -LiteralPath $p -Recurse -File -Force -ErrorAction SilentlyContinue | Measure-Object Length -Sum
    "$([math]::Round([long]$m.Sum / 1GB, 1)) GB"
}

$programas = @(Programas)
if (-not $programas -and -not $pastas) { 'Não achei nada do VoiceStudio. Nada a fazer.'; return }

if (-not $Apagar) {
    'Seria apagado (ainda não apaguei nada):'
    foreach ($p in $programas) { "Programa: $($p.DisplayName), em $($p.InstallLocation)" }
    foreach ($p in $pastas) { "Pasta: $p, $(Tamanho $p)" }
    'Vão junto as vozes clonadas e os áudios gerados. Não dá para desfazer.'
    return
}

$abertos = @(Get-Process | Where-Object { $_.Id -ne $PID -and ($_.Name -match 'VoiceStudio|OmniVoice' -or "$($_.Path)" -match '\\(VoiceStudio|OmniVoice)[^\\]*\\') })
if ($abertos.Count) {
    "Feche o VoiceStudio antes (veja perto do relógio). Ainda aberto: $(($abertos.Name | Sort-Object -Unique) -join ', '). Não apaguei nada."
    return
}

foreach ($p in $programas) {
    $linha = if ($p.QuietUninstallString) { $p.QuietUninstallString }
        elseif ($p.UninstallString -match 'msiexec') { "msiexec.exe /x $($p.PSChildName) /qn" }
        else { "$($p.UninstallString) /S" }
    "Desinstalando $($p.DisplayName)..."
    cmd.exe /c $linha | Out-Null
}
# O desinstalador continua trabalhando um pouco depois de devolver o comando.
foreach ($vez in 1..30) { if (-not @(Programas)) { break }; Start-Sleep -Seconds 2 }

# rmdir do cmd apaga atalho de pasta sem seguir para dentro dele.
foreach ($p in $pastas) {
    if (Test-Path -LiteralPath $p) { cmd.exe /c rmdir /s /q "$p" 2>$null | Out-Null }
    if (Test-Path -LiteralPath $p) { "Sobrou coisa em $p (arquivo em uso: reinicie e rode de novo)." } else { "Apagado: $p" }
}
Get-ChildItem -LiteralPath $env:TEMP -Filter 'omnivoice*' -Force -ErrorAction SilentlyContinue |
    ForEach-Object { Remove-Item -LiteralPath $_.FullName -Recurse -Force -ErrorAction SilentlyContinue }

foreach ($v in 'OMNIVOICE_CACHE_DIR', 'HF_HUB_CACHE') {
    if ([Environment]::GetEnvironmentVariable($v, 'User') -eq 'D:\VoiceStudio-modelos') {
        [Environment]::SetEnvironmentVariable($v, $null, 'User')
        "Variável $v removida."
    }
}
if (@(Programas)) { 'O programa ainda aparece instalado. Rode de novo marcando "Rodar como administrador" no Andrew.' }
else { 'Programa desinstalado. Reinicie o PC.' }
$global:LASTEXITCODE = 0

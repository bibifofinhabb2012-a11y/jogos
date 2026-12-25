# Leva o motor do VoiceStudio (runtime) do C para o D e deixa um atalho de pasta no lugar.
# Sem perguntas: pode rodar pelo Ctrl+Alt+R. O original fica guardado até rodar com -Apagar.
#   sem nada  : move (ou diz que já está movido)
#   -Apagar   : apaga a cópia antiga do C, depois de o VoiceStudio abrir e funcionar
#   -Desfazer : volta a usar a pasta antiga do C
param([switch]$Apagar, [switch]$Desfazer)
$ErrorActionPreference = 'Stop'
$origem = "$env:APPDATA\VoiceStudio\runtime"
$antigo = "$origem.antigo"
$destino = 'D:\VoiceStudio-runtime'

function Medir($p) {
    $m = Get-ChildItem -LiteralPath $p -Recurse -File -Force -ErrorAction SilentlyContinue | Measure-Object Length -Sum
    @{ arquivos = $m.Count; bytes = [long]$m.Sum }
}
function Ligado { (Test-Path -LiteralPath $origem) -and ((Get-Item -LiteralPath $origem -Force).LinkType -eq 'Junction') }

# Pega também o python do VoiceStudio que roda de fora da pasta, mas com ela na linha de comando.
function Presos {
    @(Get-Process | Where-Object { $_.Id -ne $PID -and ($_.Name -match 'VoiceStudio|OmniVoice' -or "$($_.Path)" -like "$origem\*" -or "$($_.Path)" -like "$destino\*") } | ForEach-Object { "$($_.Name) (número $($_.Id))" }) +
    @(Get-CimInstance Win32_Process -ErrorAction SilentlyContinue | Where-Object { $_.ProcessId -ne $PID -and "$($_.CommandLine)" -match 'VoiceStudio[\\/]runtime|VoiceStudio-runtime' } | ForEach-Object { "$($_.Name -replace '\.exe$') (número $($_.ProcessId))" }) |
        Sort-Object -Unique
}
$abertos = @(Presos)
if ($abertos.Count) {
    "Feche o VoiceStudio antes (veja também perto do relógio) e rode de novo. Ainda aberto: $($abertos -join ', ')."
    return
}

if ($Apagar) {
    if (-not (Ligado)) { 'O runtime ainda não está no D. Não apaguei nada.'; return }
    if (-not (Test-Path -LiteralPath $antigo)) { 'Não há cópia antiga no C. Nada a fazer.'; return }
    # rmdir do cmd não segue atalho de pasta que exista dentro dela.
    cmd.exe /c rmdir /s /q "$antigo"
    'Cópia antiga apagada do C.'
    return
}
if ($Desfazer) {
    if (-not (Test-Path -LiteralPath $antigo)) { 'Não há cópia antiga no C para voltar. Não mexi em nada.'; return }
    if (Ligado) { [IO.Directory]::Delete($origem) }
    elseif (Test-Path -LiteralPath $origem) { 'Existe uma pasta runtime de verdade no C. Não mexi em nada.'; return }
    Rename-Item -LiteralPath $antigo 'runtime'
    "Voltou a usar a pasta do C. A cópia no D ficou em $destino."
    return
}

if (Ligado) { "O runtime já está no D, em $destino."; return }
if (-not (Test-Path -LiteralPath $origem)) { "Não achei $origem. Não mexi em nada."; return }
if (Test-Path -LiteralPath $antigo) { "Já existe $antigo de uma tentativa anterior. Não mexi em nada; me mande esta mensagem."; return }
$antes = Medir $origem
$livre = (Get-PSDrive D).Free
if ($livre -lt $antes.bytes + 1GB) { "Falta espaço no D. Precisa de $([math]::Round($antes.bytes / 1GB, 1)) GB mais 1 de folga."; return }
& robocopy.exe $origem $destino /E /R:1 /W:1 /NFL /NDL /NJH /NJS /NP | Out-Null
if ($LASTEXITCODE -ge 8) { "A cópia falhou (robocopy $LASTEXITCODE). O C continua como estava."; return }
$depois = Medir $destino
if ($depois.arquivos -lt $antes.arquivos -or $depois.bytes -lt $antes.bytes) { "A cópia no D ficou menor que a original. O C continua como estava."; return }
# Antivírus costuma segurar a pasta por alguns segundos depois da cópia: tenta de novo.
foreach ($vez in 1..10) {
    try { Rename-Item -LiteralPath $origem 'runtime.antigo'; break }
    catch {
        if ($vez -lt 10) { Start-Sleep -Seconds 3; continue }
        $quem = @(Presos) -join ', '
        if (-not $quem) { $quem = 'não consegui ver quem. Reinicie o PC e rode de novo antes de abrir qualquer coisa' }
        "Não movi: a pasta está em uso. Quem: $quem."
        'O C continua como estava. A cópia no D já está feita, então a próxima vez é rápida.'
        return
    }
}
try { New-Item -ItemType Junction -Path $origem -Target $destino | Out-Null }
catch { Rename-Item -LiteralPath $antigo 'runtime'; throw }
$global:LASTEXITCODE = 0
"Pronto. Runtime no D: $($depois.arquivos) arquivos, $([math]::Round($depois.bytes / 1GB, 1)) GB."
'Abra o VoiceStudio e teste. A cópia antiga ainda ocupa o C até você mandar apagar.'

# Instala as vozes Faísca no NVDA. Pode rodar quantas vezes quiser.
param([string]$Variantes)
$aqui = Split-Path -Parent $MyInvocation.MyCommand.Path

if ($Variantes) {
    # Parte que precisa de administrador: copia as variantes do eSpeak.
    try { Copy-Item (Join-Path $aqui 'espeak\*') $Variantes -Force -ErrorAction Stop; exit 0 } catch { exit 1 }
}

$linhas = @()
$pasta = @("$env:ProgramFiles\NVDA", "${env:ProgramFiles(x86)}\NVDA") |
    ForEach-Object { Join-Path $_ 'synthDrivers\espeak-ng-data\voices\!v' } |
    Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1

if (-not $pasta) {
    $linhas += 'Vozes do eSpeak: NÃO instaladas. Motivo: não achei o NVDA instalado em Arquivos de Programas (NVDA portátil não é atendido).'
} else {
    try {
        $p = Start-Process powershell -Verb RunAs -Wait -PassThru -ErrorAction Stop -ArgumentList "-NoProfile -ExecutionPolicy Bypass -File `"$($MyInvocation.MyCommand.Path)`" -Variantes `"$pasta`""
        if ($p.ExitCode -eq 0) { $linhas += 'Vozes do eSpeak: instaladas (variantes Faisca, Faisca_grave, Faisca_aguda).' }
        else { $linhas += 'Vozes do eSpeak: NÃO instaladas. Motivo: falha ao copiar para a pasta do NVDA.' }
    } catch {
        $linhas += 'Vozes do eSpeak: NÃO instaladas. Motivo: a permissão de administrador foi negada.'
    }
}

try {
    Start-Process (Join-Path $aqui 'faisca.nvda-addon') -ErrorAction Stop
    $linhas += 'Voz Klatt: o NVDA vai perguntar se instala o complemento. Responda Sim e aceite reiniciar.'
} catch {
    $linhas += "Voz Klatt: não consegui abrir o complemento. Motivo: $($_.Exception.Message)"
}

$linhas += ''
$linhas += 'Depois que o NVDA reiniciar, aperte NVDA+Control+S e escolha:'
$linhas += '1. eSpeak NG, e nas opções de voz escolha a variante Faisca.'
$linhas += '2. Faísca (formantes, português).'
$linhas += 'Para desfazer: troque o sintetizador e remova o complemento Faísca na Loja de Complementos.'

$relatorio = Join-Path $env:TEMP 'faisca-instalacao.txt'
$linhas | Set-Content -Path $relatorio -Encoding UTF8
[console]::beep(880, 200)
Start-Process notepad $relatorio

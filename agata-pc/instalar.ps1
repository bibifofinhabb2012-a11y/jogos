# Instalador da Ágata para PC (etapa 1).
# Pode rodar de novo sem estragar nada: o que já está pronto é pulado.
# Tudo vai para a pasta base (padrão D:\agata-pc). Nunca usa o C:.
# Uso:  powershell -ExecutionPolicy Bypass -File instalar.ps1
#       (opcional) -ApagarModelosAntigos  apaga os modelos do C: depois de conferir a cópia.

param(
    [string]$Base = "D:\agata-pc",
    [switch]$ApagarModelosAntigos,
    [switch]$SemAtualizar
)

$ErrorActionPreference = "Continue"
$ProgressPreference = "SilentlyContinue"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

# ---------- atalho de dois cliques e autoatualização do instalador ----------
try {
    New-Item -ItemType Directory -Force -Path $Base | Out-Null
    Set-Content -Path (Join-Path $Base "atualizar-agata.cmd") -Encoding ASCII -Value ("@echo off`r`npowershell -NoProfile -ExecutionPolicy Bypass -File `"%~dp0instalar.ps1`"")
} catch { }
if ((-not $SemAtualizar) -and $PSCommandPath) {
    try {
        New-Item -ItemType Directory -Force -Path (Join-Path $Base "tmp") | Out-Null
        $novo = Join-Path $Base "tmp\instalar-novo.ps1"
        Invoke-WebRequest ("https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/main/agata-pc/instalar.ps1?v=" + (Get-Random)) -OutFile $novo -UseBasicParsing -Headers @{ "Cache-Control" = "no-cache" }
        if (((Get-Item $novo).Length -gt 5000) -and ((Get-FileHash $novo).Hash -ne (Get-FileHash $PSCommandPath).Hash)) {
            Write-Host "Achei um instalador mais novo. Rodando a versão nova."
            $outros = @("-NoProfile", "-ExecutionPolicy", "Bypass", "-File", $novo, "-SemAtualizar", "-Base", $Base)
            if ($ApagarModelosAntigos) { $outros += "-ApagarModelosAntigos" }
            & powershell @outros
            $codigoFilho = $LASTEXITCODE
            try { Copy-Item $novo $PSCommandPath -Force } catch { }
            exit $codigoFilho
        }
    } catch {
        Write-Host "Não consegui checar se há instalador mais novo. Seguindo com este."
    }
}

$script:avisos = 0
$resultados = New-Object System.Collections.ArrayList

# ---------- voz e mensagens ----------
# O NVDA já lê o que aparece na tela. A voz do Windows só fala o começo, o fim e o que precisa de você,
# para não falar duas vezes a mesma coisa.
$voz = $null
try {
    Add-Type -AssemblyName System.Speech
    $voz = New-Object System.Speech.Synthesis.SpeechSynthesizer
    foreach ($v in $voz.GetInstalledVoices()) {
        if ($v.VoiceInfo.Culture.Name -eq "pt-BR") { $voz.SelectVoice($v.VoiceInfo.Name); break }
    }
} catch { $voz = $null }

function Diz([string]$texto) { Write-Host $texto }

function FalaAlto([string]$texto) {
    Write-Host $texto
    if ($script:voz) { try { [void]$script:voz.Speak($texto) } catch { } }
}

function Registra([string]$etapa, [string]$estado, [string]$detalhe) {
    [void]$resultados.Add([pscustomobject]@{ Etapa = $etapa; Estado = $estado; Detalhe = $detalhe })
    Diz ("{0}: {1}. {2}" -f $etapa, $estado, $detalhe)
    if ($estado -ne "ok") { $script:avisos++ }
}

# ---------- pasta, log e disco ----------
$unidade = (Split-Path -Qualifier $Base).TrimEnd(":")
if ($unidade -eq "C") {
    FalaAlto "Parei. A pasta escolhida está no disco C, que está com defeito. Use o disco D."
    exit 1
}
if (-not (Test-Path "${unidade}:\")) {
    FalaAlto "Parei. O disco $unidade não existe neste computador."
    exit 1
}
foreach ($p in @($Base, "$Base\log", "$Base\tmp", "$Base\cache\pip", "$Base\cache\hf", "$Base\ferramentas", "$Base\vozes\piper", "$Base\vozes\minha-voz", "$Base\whisper")) {
    New-Item -ItemType Directory -Force -Path $p | Out-Null
}
$logCmd = Join-Path $Base ("log\comandos-" + (Get-Date -Format "yyyyMMdd-HHmmss") + ".txt")
New-Item -ItemType File -Force -Path $logCmd | Out-Null

# Nada de arquivo temporário nem cache no C: durante esta instalação.
$env:TEMP = "$Base\tmp"; $env:TMP = "$Base\tmp"
$env:PIP_CACHE_DIR = "$Base\cache\pip"
$env:HF_HOME = "$Base\cache\hf"

$livreGB = [math]::Round((Get-PSDrive -Name $unidade).Free / 1GB, 1)
if ($livreGB -lt 6) {
    FalaAlto "Parei. O disco $unidade tem só $livreGB gigas livres. Preciso de pelo menos 6. Libere espaço e rode de novo."
    exit 1
}
FalaAlto "Começando a preparar a Ágata. O disco $unidade tem $livreGB gigas livres. Vai demorar. Eu aviso quando terminar."

function Roda([string]$exe, [string[]]$argumentos) {
    Add-Content -Path $logCmd -Value ("> " + $exe + " " + ($argumentos -join " "))
    $saida = & $exe @argumentos 2>&1 | Out-String
    $codigo = $LASTEXITCODE
    Add-Content -Path $logCmd -Value $saida
    $script:ultimaSaida = $saida
    return $codigo
}

function FimDaSaida([int]$n) {
    $l = @(($script:ultimaSaida -split "`r?`n") | Where-Object { $_.Trim() -ne "" })
    if ($l.Count -eq 0) { return "sem mensagem" }
    $ini = [math]::Max(0, $l.Count - $n)
    return (($l[$ini..($l.Count - 1)]) -join " / ")
}

function TamanhoBytes([string]$pasta) {
    if (-not (Test-Path $pasta)) { return 0 }
    $s = (Get-ChildItem $pasta -Recurse -File -ErrorAction SilentlyContinue | Measure-Object Length -Sum).Sum
    if ($null -eq $s) { return 0 }
    return [int64]$s
}

# ====================================================================
# ETAPA 1: Ollama (motor de texto) com os modelos no disco D
# ====================================================================
Diz "Etapa 1 de 6: Ollama e modelos."
$ollamaExe = $null
$cmd = Get-Command ollama -ErrorAction SilentlyContinue
if ($cmd) { $ollamaExe = $cmd.Source }
elseif (Test-Path "$env:LOCALAPPDATA\Programs\Ollama\ollama.exe") { $ollamaExe = "$env:LOCALAPPDATA\Programs\Ollama\ollama.exe" }

$modelos = @()
$verificado = $false
$origem = Join-Path $env:USERPROFILE ".ollama\models"
$destino = Join-Path $Base "modelos"

if (-not $ollamaExe) {
    Registra "Ollama" "falhou" "Não achei o Ollama instalado. Instale em ollama.com e rode de novo."
} else {
    Get-Process | Where-Object { $_.ProcessName -like "ollama*" } | Stop-Process -Force -ErrorAction SilentlyContinue
    Start-Sleep -Seconds 3
    New-Item -ItemType Directory -Force -Path $destino | Out-Null

    if (Test-Path $origem) {
        $cod = Roda "robocopy" @($origem, $destino, "/E", "/R:1", "/W:1", "/NFL", "/NDL", "/NJH", "/NJS", "/NP")
        if ($cod -ge 8) {
            Registra "Cópia dos modelos" "falhou" "O robocopy deu erro $cod. Veja o log em $logCmd."
        } else {
            $tOrig = TamanhoBytes $origem
            $tDest = TamanhoBytes $destino
            if ($tOrig -gt 0 -and $tDest -ge ($tOrig * 0.99)) {
                $verificado = $true
                Registra "Cópia dos modelos" "ok" ("{0:N1} GB conferidos no disco {1}." -f ($tDest / 1GB), $unidade)
            } else {
                Registra "Cópia dos modelos" "falhou" "O tamanho copiado não bate com o original. Não vou apagar nada do C."
            }
        }
    } else {
        $verificado = $true
        Registra "Cópia dos modelos" "ok" "Não havia modelos no C para copiar."
    }

    [Environment]::SetEnvironmentVariable("OLLAMA_MODELS", $destino, "User")
    $env:OLLAMA_MODELS = $destino

    $appExe = Join-Path (Split-Path $ollamaExe) "ollama app.exe"
    if (Test-Path $appExe) { Start-Process $appExe } else { Start-Process $ollamaExe -ArgumentList "serve" -WindowStyle Hidden }

    $no_ar = $false
    for ($i = 0; $i -lt 40; $i++) {
        try { Invoke-RestMethod "http://127.0.0.1:11434/api/tags" -TimeoutSec 3 | Out-Null; $no_ar = $true; break } catch { Start-Sleep -Seconds 2 }
    }
    if (-not $no_ar) {
        Registra "Ollama" "falhou" "O Ollama não respondeu em 80 segundos."
    } else {
        $tags = Invoke-RestMethod "http://127.0.0.1:11434/api/tags"
        $modelos = @($tags.models | ForEach-Object { $_.name })
        if ($modelos.Count -eq 0) {
            Registra "Ollama" "falhou" "O Ollama abriu, mas não achou modelos na pasta nova."
        } else {
            Registra "Ollama" "ok" ("Modelos vistos na pasta nova: " + ($modelos -join ", "))

            # Teste real de resposta, sem tela interativa.
            try {
                $corpo = @{ model = $modelos[0]; prompt = "Responda em uma frase curta: qual é a capital do Brasil?"; stream = $false; options = @{ num_predict = 40 } } | ConvertTo-Json -Depth 4
                $bytes = [System.Text.Encoding]::UTF8.GetBytes($corpo)
                $r = Invoke-RestMethod "http://127.0.0.1:11434/api/generate" -Method Post -Body $bytes -ContentType "application/json; charset=utf-8" -TimeoutSec 600
                $tps = 0
                if ($r.eval_duration -gt 0) { $tps = [math]::Round($r.eval_count / ($r.eval_duration / 1e9), 1) }
                Registra "Teste do modelo" "ok" ("Respondeu: " + $r.response.Trim() + " Velocidade: $tps palavras-pedaço por segundo.")
            } catch {
                Registra "Teste do modelo" "falhou" ("Não respondeu: " + $_.Exception.Message)
            }

            if ($ApagarModelosAntigos) {
                if ($verificado -and (Test-Path $origem) -and $origem -ne $destino) {
                    Remove-Item $origem -Recurse -Force -ErrorAction SilentlyContinue
                    Registra "Limpeza do C" "ok" "Modelos antigos apagados do C."
                } else {
                    Registra "Limpeza do C" "pulada" "A cópia não foi conferida, então não apaguei nada."
                }
            }
        }
    }
}

# ====================================================================
# ETAPA 2: Python de verdade
# ====================================================================
Diz "Etapa 2 de 6: Python."
function AchaPython {
    $lista = New-Object System.Collections.ArrayList
    foreach ($c in @("D:\Python312\python.exe", "$env:LOCALAPPDATA\Programs\Python\Python312\python.exe", "$env:LOCALAPPDATA\Programs\Python\Python311\python.exe", "$env:LOCALAPPDATA\Programs\Python\Python310\python.exe")) { [void]$lista.Add($c) }
    foreach ($n in @("python", "py")) {
        $g = Get-Command $n -ErrorAction SilentlyContinue
        if ($g -and $g.Source -notlike "*WindowsApps*") { [void]$lista.Add($g.Source) }
    }
    foreach ($c in $lista) {
        if (-not (Test-Path $c)) { continue }
        $v = & $c --version 2>&1 | Out-String
        if ($v -match "Python 3\.1[0-2]\.") { return $c }
    }
    return $null
}

$py = AchaPython
if (-not $py) {
    Diz "Instalando o Python 3.12 pelo winget, no disco $unidade."
    $cod = Roda "winget" @("install", "-e", "--id", "Python.Python.3.12", "--silent", "--accept-package-agreements", "--accept-source-agreements", "--location", "${unidade}:\Python312")
    $env:Path = [Environment]::GetEnvironmentVariable("Path", "Machine") + ";" + [Environment]::GetEnvironmentVariable("Path", "User")
    $py = AchaPython
}
if ($py) { Registra "Python" "ok" $py } else { Registra "Python" "falhou" "Não consegui instalar o Python 3.12." }

# ====================================================================
# ETAPA 3: ambiente isolado e pacotes
# ====================================================================
Diz "Etapa 3 de 6: ambiente e pacotes."
$vpy = Join-Path $Base "venv\Scripts\python.exe"
if ($py) {
    if (-not (Test-Path $vpy)) { [void](Roda $py @("-m", "venv", (Join-Path $Base "venv"))) }
    if (Test-Path $vpy) {
        [void](Roda $vpy @("-m", "pip", "install", "--upgrade", "pip"))
        foreach ($pacote in @("numpy", "requests", "sounddevice", "faster-whisper", "piper-tts", "kokoro-onnx", "soundfile", "wxPython")) {
            $cod = Roda $vpy @("-m", "pip", "install", $pacote)
            if ($cod -eq 0) { Registra "Pacote $pacote" "ok" "" } else { Registra "Pacote $pacote" "falhou" (FimDaSaida 2) }
        }
    } else {
        Registra "Ambiente" "falhou" "Não consegui criar o ambiente isolado."
    }
} else {
    Registra "Ambiente" "pulado" "Sem Python."
}

# ====================================================================
# ETAPA 4: modelo de reconhecimento de voz (Whisper)
# ====================================================================
Diz "Etapa 4 de 6: reconhecimento de voz."
if (Test-Path $vpy) {
    # Baixa os arquivos direto, sem a biblioteca do Hugging Face (ela usa atalhos de arquivo que o Windows nega sem privilégio).
    $wDir = Join-Path $Base "whisper\small"
    New-Item -ItemType Directory -Force -Path $wDir | Out-Null
    $wUrl = "https://huggingface.co/Systran/faster-whisper-small/resolve/main/"
    $falhouDown = ""
    foreach ($f in @("config.json", "model.bin", "tokenizer.json", "vocabulary.txt")) {
        $alvo = Join-Path $wDir $f
        if ((Test-Path $alvo) -and ((Get-Item $alvo).Length -gt 0)) { continue }
        try { Invoke-WebRequest ($wUrl + $f) -OutFile $alvo -UseBasicParsing }
        catch { $falhouDown = "$f : " + $_.Exception.Message; if (Test-Path $alvo) { Remove-Item $alvo -Force }; break }
    }
    if ($falhouDown -ne "") {
        Registra "Whisper small" "falhou" ("Download: " + $falhouDown)
    } else {
        $scriptW = Join-Path $Base "ferramentas\testar_whisper.py"
        Set-Content -Path $scriptW -Encoding UTF8 -Value @"
import sys
from faster_whisper import WhisperModel
WhisperModel(sys.argv[1], device="cpu", compute_type="int8")
print("ok")
"@
        $cod = Roda $vpy @($scriptW, $wDir)
        if ($cod -eq 0) { Registra "Whisper small" "ok" "Modelo baixado e carregado." } else { Registra "Whisper small" "falhou" ("Baixou, mas não carregou: " + (FimDaSaida 3)) }
    }
} else {
    Registra "Whisper small" "pulado" "Sem ambiente."
}

# ====================================================================
# ETAPA 5: voz offline em português (Piper) e teste
# ====================================================================
Diz "Etapa 5 de 6: voz da Ágata."
$vozDir = Join-Path $Base "vozes\piper"
$onnx = Join-Path $vozDir "pt_BR-faber-medium.onnx"
$json = $onnx + ".json"
$baseUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/pt/pt_BR/faber/medium/"
try {
    if (-not (Test-Path $onnx)) { Invoke-WebRequest ($baseUrl + "pt_BR-faber-medium.onnx") -OutFile $onnx -UseBasicParsing }
    if (-not (Test-Path $json)) { Invoke-WebRequest ($baseUrl + "pt_BR-faber-medium.onnx.json") -OutFile $json -UseBasicParsing }
    Registra "Voz Piper" "ok" "Arquivos da voz baixados."
} catch {
    Registra "Voz Piper" "falhou" ("Download falhou: " + $_.Exception.Message)
}

if ((Test-Path $vpy) -and (Test-Path $onnx) -and (Test-Path $json)) {
    $wav = Join-Path $Base "tmp\teste-voz.wav"
    if (Test-Path $wav) { Remove-Item $wav -Force }
    # Texto sem acento de propósito: o terminal do Windows estraga acentos ao passar para o programa.
    "Teste de voz. A Agata esta quase pronta." | & $vpy -m piper -m $onnx -f $wav 2>&1 | Out-Null
    if ((Test-Path $wav) -and ((Get-Item $wav).Length -gt 2000)) {
        Registra "Teste da voz" "ok" "Vou tocar a voz agora."
        try { (New-Object System.Media.SoundPlayer $wav).PlaySync() } catch { }
    } else {
        Registra "Teste da voz" "falhou" "O Piper não gerou áudio. A voz comum do Windows continua como reserva."
    }
}

# ---------- voz feminina Dora (Kokoro) ----------
$kDir = Join-Path $Base "vozes\kokoro"
New-Item -ItemType Directory -Force -Path $kDir | Out-Null
$kBase = "https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0/"
try {
    foreach ($f in @("kokoro-v1.0.onnx", "voices-v1.0.bin")) {
        $alvo = Join-Path $kDir $f
        if ((Test-Path $alvo) -and ((Get-Item $alvo).Length -gt 1MB)) { continue }
        Invoke-WebRequest ($kBase + $f) -OutFile ($alvo + ".parte") -UseBasicParsing
        Move-Item ($alvo + ".parte") $alvo -Force
    }
    $testeK = Join-Path $Base "ferramentas\testar_kokoro.py"
    Set-Content -Path $testeK -Encoding UTF8 -Value @"
import sys, os, soundfile as sf
from kokoro_onnx import Kokoro
d = sys.argv[1]
k = Kokoro(os.path.join(d, "kokoro-v1.0.onnx"), os.path.join(d, "voices-v1.0.bin"))
a, sr = k.create("Olá, eu sou a Ágata. Esta é a minha voz nova.", voice="pf_dora", speed=1.0, lang="pt-br")
sf.write(sys.argv[2], a, sr)
print("ok")
"@
    $wavK = Join-Path $Base "tmp\teste-kokoro.wav"
    if (Test-Path $wavK) { Remove-Item $wavK -Force }
    $cod = Roda $vpy @($testeK, $kDir, $wavK)
    if (($cod -eq 0) -and (Test-Path $wavK)) {
        Registra "Voz Dora (Kokoro)" "ok" "Vou tocar a voz feminina agora."
        try { (New-Object System.Media.SoundPlayer $wavK).PlaySync() } catch { }
    } else {
        Registra "Voz Dora (Kokoro)" "falhou" ("Não gerou áudio: " + (FimDaSaida 3))
    }
} catch {
    Registra "Voz Dora (Kokoro)" "falhou" ("Download falhou: " + $_.Exception.Message)
}

# ---------- Phonon: copia a biblioteca e o modelo do Orfeu para o disco D ----------
$orfDll = "C:\Program Files\Orfeu\resources\ptts_ffi.dll"
$orfModelo = Join-Path $env:APPDATA "Orfeu\modelos\phonon40pt"
$pDir = Join-Path $Base "phonon"
if ((Test-Path $orfDll) -and (Test-Path (Join-Path $orfModelo "config.json"))) {
    New-Item -ItemType Directory -Force -Path $pDir | Out-Null
    Copy-Item $orfDll (Join-Path $pDir "ptts_ffi.dll") -Force
    $cod = Roda "robocopy" @($orfModelo, (Join-Path $pDir "modelo"), "/E", "/R:1", "/W:1", "/NFL", "/NDL", "/NJH", "/NJS", "/NP")
    # A do Orfeu fecha com "instrução ilegal" em processadores sem AVX-512 (Ryzen 5 2600). A nossa é compilada para processador comum.
    try {
        Invoke-WebRequest ("https://github.com/bibifofinhabb2012-a11y/jogos/releases/download/agata-pc/ptts_ffi.dll") -OutFile (Join-Path $pDir "ptts_ffi.novo") -UseBasicParsing
        Move-Item (Join-Path $pDir "ptts_ffi.novo") (Join-Path $pDir "ptts_ffi.dll") -Force
        Diz "Biblioteca do Phonon própria da Ágata baixada."
    } catch {
        Diz "Biblioteca própria ainda não publicada. Usando a do Orfeu."
    }
    if ($cod -lt 8) { Registra "Phonon" "ok" "Biblioteca e modelo prontos no disco D." }
    else { Registra "Phonon" "falhou" "A cópia deu erro. Veja o log." }
} else {
    Registra "Phonon" "pulado" "O Orfeu com o Phonon português não está instalado. A Ágata usa as outras vozes."
}

# ====================================================================
# ETAPA 6: o programa da Ágata e o atalho para abrir
# ====================================================================
Diz "Etapa 6 de 6: programa da Ágata."
$fonte = "https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/claude/eloquent-brahmagupta-fyl7ou/agata-pc/"
try {
    Invoke-WebRequest ($fonte + "agata.py?v=" + (Get-Random)) -OutFile (Join-Path $Base "agata.py") -UseBasicParsing
    Set-Content -Path (Join-Path $Base "iniciar-agata.cmd") -Encoding ASCII -Value "@echo off`r`n`"%~dp0venv\Scripts\pythonw.exe`" `"%~dp0agata.py`""
    Registra "Programa da Ágata" "ok" "Para abrir, execute D:\agata-pc\iniciar-agata.cmd."
} catch {
    Registra "Programa da Ágata" "falhou" ("Download falhou: " + $_.Exception.Message)
}

# ---------- resumo ----------
$relatorio = Join-Path $Base "log\relatorio.txt"
$linhas = @("Relatório da instalação da Ágata, " + (Get-Date -Format "dd/MM/yyyy HH:mm"), "")
foreach ($r in $resultados) { $linhas += ("{0} | {1} | {2}" -f $r.Etapa, $r.Estado, $r.Detalhe) }
$linhas += ""
$linhas += "Log completo dos comandos: $logCmd"
$linhas | Set-Content -Path $relatorio -Encoding UTF8
try { $linhas | Out-String | Set-Clipboard } catch { }
try { Start-Process notepad.exe -ArgumentList ("`"" + $relatorio + "`"") } catch { }

try { [Console]::Beep(660, 200); [Console]::Beep(880, 200); [Console]::Beep(1100, 300) } catch { }
if ($script:avisos -eq 0) {
    FalaAlto "Tudo pronto. A Ágata está preparada. O relatório foi copiado. Cole na conversa com Control V."
} else {
    FalaAlto ("Terminei, mas com {0} avisos. O relatório foi copiado. Cole na conversa com Control V." -f $script:avisos)
}

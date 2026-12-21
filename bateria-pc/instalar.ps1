# Instalador do estúdio de bateria (Reaper + OSARA + SWS) para PC com NVDA.
# Pode rodar de novo sem estragar nada: o que já está pronto é pulado.
# Tudo grande vai para o segundo disco (nunca o C:). O Reaper fica em <Base>\reaper.
# Uso:  powershell -ExecutionPolicy Bypass -File instalar.ps1
#       (opcional) -SemKits   não baixa os kits de bateria (uns 2,2 GB).
#       (opcional) -Base "E:\bateria-pc"   escolhe a pasta; sem isso usa o disco D (ou, se não existir, o de mais espaço que não seja o C:).

param(
    [string]$Base = "",
    [switch]$SemKits
)

$ErrorActionPreference = "Continue"
$ProgressPreference = "SilentlyContinue"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$resultados = New-Object System.Collections.ArrayList
$script:avisos = 0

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

# ---------- escolhe o disco ----------
if ($Base -eq "") {
    if (Test-Path "D:\") {
        $Base = "D:\bateria-pc"
    } else {
        $melhor = Get-PSDrive -PSProvider FileSystem |
            Where-Object { $_.Name -ne "C" -and $_.Name.Length -eq 1 -and $_.Free -gt 0 } |
            Sort-Object Free -Descending | Select-Object -First 1
        if (-not $melhor) {
            FalaAlto "Parei. Não achei o disco D nem outro além do C. Conecte o segundo SSD e rode de novo."
            exit 1
        }
        $Base = "$($melhor.Name):\bateria-pc"
    }
}
$unidade = (Split-Path -Qualifier $Base).TrimEnd(":")
if ($unidade -eq "C") {
    FalaAlto "Parei. A pasta escolhida está no disco C. Use o segundo SSD."
    exit 1
}
if (-not (Test-Path "${unidade}:\")) {
    FalaAlto "Parei. O disco $unidade não existe neste computador."
    exit 1
}
foreach ($p in @($Base, "$Base\tmp", "$Base\log", "$Base\musicas", "$Base\gravacoes", "$Base\samples", "$Base\kits", "$Base\scripts")) {
    New-Item -ItemType Directory -Force -Path $p | Out-Null
}
$env:TEMP = "$Base\tmp"; $env:TMP = "$Base\tmp"
$livreGB = [math]::Round((Get-PSDrive -Name $unidade).Free / 1GB, 1)
if ($livreGB -lt 2) {
    FalaAlto "Parei. O disco $unidade tem só $livreGB gigas livres. Preciso de pelo menos 2."
    exit 1
}
FalaAlto "Começando a preparar o estúdio de bateria em $Base. O disco tem $livreGB gigas livres. Eu aviso quando terminar."

function Baixa([string]$url, [string]$destino) {
    for ($i = 1; $i -le 3; $i++) {
        try {
            Invoke-WebRequest $url -OutFile $destino -UseBasicParsing
            if ((Test-Path $destino) -and ((Get-Item $destino).Length -gt 100000)) { return $true }
        } catch { Start-Sleep -Seconds (2 * $i) }
    }
    return $false
}
function AchaLink([string]$pagina, [string]$padrao) {
    try {
        $html = (Invoke-WebRequest $pagina -UseBasicParsing).Content
        $m = [regex]::Matches($html, $padrao)
        if ($m.Count -gt 0) { return $m[0].Value }
    } catch { }
    return $null
}

$recursos = Join-Path $env:APPDATA "REAPER"
$destinoConfig = "$Base\reaper-config"
New-Item -ItemType Directory -Force -Path $destinoConfig | Out-Null
# O Reaper e as extensões gravam a configuração em %APPDATA%\REAPER (no C:).
# Aqui essa pasta vira um atalho (junção) para o disco escolhido, e nada fica no C:.
try {
    $item = Get-Item $recursos -Force -ErrorAction SilentlyContinue
    if ($item -and -not ($item.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
        Copy-Item "$recursos\*" $destinoConfig -Recurse -Force -ErrorAction SilentlyContinue
        Remove-Item $recursos -Recurse -Force
        $item = $null
    }
    if (-not $item) {
        New-Item -ItemType Directory -Force -Path (Split-Path $recursos) | Out-Null
        New-Item -ItemType Junction -Path $recursos -Target $destinoConfig | Out-Null
    }
    Registra "Configuração" "ok" "a pasta do Reaper no C: aponta para $destinoConfig."
} catch {
    Registra "Configuração" "aviso" "não consegui redirecionar a configuração para o disco $unidade ($($_.Exception.Message)). Ela ficará no C:, poucos megas."
}
New-Item -ItemType Directory -Force -Path (Join-Path $recursos "UserPlugins") | Out-Null

# ---------- Reaper ----------
$reaperExe = "$Base\reaper\reaper.exe"
if (Test-Path $reaperExe) {
    Registra "Reaper" "ok" "já estava instalado em $Base\reaper."
} else {
    $rel = AchaLink "https://www.reaper.fm/download.php" 'files/\d+\.x/reaper\d+_x64-install\.exe'
    if (-not $rel) {
        Registra "Reaper" "falhou" "não achei o link na página reaper.fm/download.php (o site pode ter mudado ou estar fora do ar)."
    } else {
        $arq = "$Base\tmp\reaper-install.exe"
        if (-not (Baixa ("https://www.reaper.fm/" + $rel) $arq)) {
            Registra "Reaper" "falhou" "o download de $rel não completou. Cheque a internet e rode de novo."
        } else {
            Start-Process -FilePath $arq -ArgumentList "/S", "/D=$Base\reaper" -Wait
            if (Test-Path $reaperExe) { Registra "Reaper" "ok" "instalado em $Base\reaper." }
            else { Registra "Reaper" "falhou" "o instalador rodou mas o reaper.exe não apareceu em $Base\reaper." }
        }
    }
}

# ---------- OSARA (deixa o Reaper acessível para o NVDA) ----------
$osaraDll = Join-Path $recursos "UserPlugins\reaper_osara64.dll"
if (Test-Path $osaraDll) {
    Registra "OSARA" "ok" "já estava instalado."
} else {
    $link = AchaLink "https://osara.reaperaccessibility.com/snapshots/" 'https://github\.com/jcsteh/osara/releases/download/snapshots/osara_[0-9.]+\.[0-9a-f]+\.exe'
    if (-not $link) {
        Registra "OSARA" "falhou" "não achei o link na página de snapshots do OSARA."
    } else {
        $arq = "$Base\tmp\osara-install.exe"
        if (-not (Baixa $link $arq)) {
            Registra "OSARA" "falhou" "o download não completou."
        } else {
            Start-Process -FilePath $arq -ArgumentList "/S" -Wait
            if (Test-Path $osaraDll) { Registra "OSARA" "ok" "instalado." }
            else {
                Registra "OSARA" "falhou" "o instalador silencioso não colocou o OSARA no Reaper. Vou abrir o instalador normal: escolha instalar para a pasta do Reaper em $Base\reaper."
                Start-Process -FilePath $arq -Wait
            }
        }
    }
}

# ---------- SWS (comandos extras que o script de bateria usa) ----------
$swsDll = Join-Path $recursos "UserPlugins\reaper_sws-x64.dll"
if (Test-Path $swsDll) {
    Registra "SWS" "ok" "já estava instalado."
} else {
    $rel = AchaLink "https://www.sws-extension.org/" 'download/featured/sws-[0-9.]+-Windows-x64\.exe'
    if (-not $rel) {
        Registra "SWS" "falhou" "não achei o link no site sws-extension.org."
    } else {
        $arq = "$Base\tmp\sws-install.exe"
        if (-not (Baixa ("https://www.sws-extension.org/" + $rel) $arq)) {
            Registra "SWS" "falhou" "o download não completou."
        } else {
            Start-Process -FilePath $arq -ArgumentList "/S" -Wait
            if (Test-Path $swsDll) { Registra "SWS" "ok" "instalado." }
            else {
                Registra "SWS" "falhou" "o instalador silencioso não colocou o SWS no Reaper. Vou abrir o instalador normal."
                Start-Process -FilePath $arq -Wait
            }
        }
    }
}

# ---------- ASIO (driver de áudio de baixa latência) ----------
$asioOk = (Test-Path "$env:WINDIR\ASIO4ALL v2") -or (Test-Path "${env:ProgramFiles(x86)}\ASIO4ALL v2")
if ($asioOk) {
    Registra "ASIO4ALL" "ok" "já estava instalado."
} elseif (Get-Command winget -ErrorAction SilentlyContinue) {
    & winget install -e --id ASIO4ALL.ASIO4ALL --silent --accept-package-agreements --accept-source-agreements 2>&1 | Out-Null
    $asioOk = (Test-Path "$env:WINDIR\ASIO4ALL v2") -or (Test-Path "${env:ProgramFiles(x86)}\ASIO4ALL v2")
    if ($asioOk) { Registra "ASIO4ALL" "ok" "instalado pelo winget." }
    else { Registra "ASIO4ALL" "aviso" "o winget não instalou. Só precisa se o driver oficial da M-Audio Fast Track Pro não funcionar. Dá para baixar em asio4all.org." }
} else {
    Registra "ASIO4ALL" "aviso" "sem winget neste Windows. Só precisa se o driver oficial da M-Audio não funcionar. Baixe em asio4all.org."
}

# ---------- kits de bateria (SFZ, licença CC0 = domínio público) ----------
# Karoryfer Samples: Big Rusty Drums, Unruly Drums e Swirly Drums. Cada um vira uma pasta em <Base>\kits.
$listaKits = @(
    @{ Nome = "Big Rusty Drums"; Pasta = "big-rusty-drums"; Url = "https://github.com/sfzinstruments/karoryfer.big-rusty-drums/releases/download/v1.100/Big_Rusty_Drums_1100.zip" },
    @{ Nome = "Unruly Drums"; Pasta = "unruly-drums"; Url = "https://github.com/sfzinstruments/karoryfer.unruly-drums/releases/download/v1.100/Unruly_Drums_1100.zip" },
    @{ Nome = "Swirly Drums"; Pasta = "swirly-drums"; Url = "https://github.com/sfzinstruments/karoryfer.swirly-drums/releases/download/v1.104/Swirly.Drums_1104.zip" }
)
if ($SemKits) {
    Registra "Kits" "ok" "pulados por -SemKits."
} else {
    New-Item -ItemType Directory -Force -Path "$Base\kits" | Out-Null
    foreach ($k in $listaKits) {
        $dest = "$Base\kits\$($k.Pasta)"
        if ((Test-Path $dest) -and (Get-ChildItem $dest -Recurse -Filter *.sfz -ErrorAction SilentlyContinue | Select-Object -First 1)) {
            Registra ("Kit " + $k.Nome) "ok" "já estava em $dest."
            continue
        }
        $zip = "$Base\tmp\$($k.Pasta).zip"
        FalaAlto ("Baixando o kit " + $k.Nome + ". Cada kit tem entre 600 e 900 megas.")
        if (-not (Baixa $k.Url $zip)) {
            Registra ("Kit " + $k.Nome) "falhou" "o download não completou. Rode de novo para tentar outra vez."
            continue
        }
        try {
            Remove-Item $dest -Recurse -Force -ErrorAction SilentlyContinue
            Expand-Archive -Path $zip -DestinationPath $dest -Force
            Remove-Item $zip -Force -ErrorAction SilentlyContinue
            $qtd = @(Get-ChildItem $dest -Recurse -Filter *.sfz).Count
            if ($qtd -gt 0) { Registra ("Kit " + $k.Nome) "ok" "pronto em $dest com $qtd arquivos .sfz." }
            else { Registra ("Kit " + $k.Nome) "falhou" "descompactou mas não achei arquivo .sfz dentro." }
        } catch {
            Registra ("Kit " + $k.Nome) "falhou" ("não consegui descompactar: " + $_.Exception.Message)
        }
    }
}

# ---------- scripts de bateria dentro do Reaper ----------
# Baixados da branch do projeto, copiados para <config do Reaper>\Scripts\bateria e registrados na lista de ações.
$urlScripts = "https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/claude/friendly-tesla-cr3340/bateria-pc/reaper/"
$scriptsReaper = @(
    @{ Arq = "aprender-pads.lua"; Nome = "Bateria: aprender pads do módulo" }
)
$pastaScripts = Join-Path $recursos "Scripts\bateria"
New-Item -ItemType Directory -Force -Path $pastaScripts | Out-Null
$kb = Join-Path $recursos "reaper-kb.ini"
foreach ($sc in $scriptsReaper) {
    $destino = Join-Path $pastaScripts $sc.Arq
    try {
        Invoke-WebRequest ($urlScripts + $sc.Arq + "?v=" + (Get-Random)) -OutFile $destino -UseBasicParsing -Headers @{ "Cache-Control" = "no-cache" }
        $sha = [System.Security.Cryptography.SHA1]::Create()
        $id = "RS" + (([BitConverter]::ToString($sha.ComputeHash([Text.Encoding]::UTF8.GetBytes($sc.Arq))) -replace "-", "").ToLower())
        $jaTem = (Test-Path $kb) -and (Select-String -Path $kb -SimpleMatch $id -Quiet)
        if (-not $jaTem) {
            $linha = 'SCR 4 0 ' + $id + ' "' + $sc.Nome + '" "' + $destino + '"' + "`r`n"
            [IO.File]::AppendAllText($kb, $linha, (New-Object Text.UTF8Encoding($false)))
        }
        Registra ("Script " + $sc.Arq) "ok" "copiado para $pastaScripts e registrado como ação: $($sc.Nome)."
    } catch {
        Registra ("Script " + $sc.Arq) "falhou" ("não consegui baixar ou registrar: " + $_.Exception.Message)
    }
}

# ---------- atalhos de dois cliques ----------
try {
    Set-Content -Path "$Base\abrir-reaper.cmd" -Encoding ASCII -Value ("@echo off`r`nstart `"`" `"$Base\reaper\reaper.exe`"")
    Set-Content -Path "$Base\atualizar-bateria.cmd" -Encoding ASCII -Value ("@echo off`r`npowershell -NoProfile -ExecutionPolicy Bypass -File `"%~dp0instalar.ps1`" -Base `"$Base`"")
    if ($PSCommandPath) { Copy-Item $PSCommandPath "$Base\instalar.ps1" -Force -ErrorAction SilentlyContinue }
} catch { }

# ---------- relatório ----------
$linhas = @("Estúdio de bateria. Pasta: $Base. Disco $unidade com $livreGB GB livres antes de instalar.")
foreach ($r in $resultados) { $linhas += ("{0}: {1}. {2}" -f $r.Etapa, $r.Estado, $r.Detalhe) }
$linhas += "Falta o driver da M-Audio Fast Track Pro (baixar no site da M-Audio, não dá para automatizar)."
$relatorio = $linhas -join "`r`n"
Set-Content -Path "$Base\log\relatorio.txt" -Value $relatorio -Encoding UTF8
try { Set-Clipboard -Value $relatorio } catch { }
try { [console]::Beep(880, 200); [console]::Beep(1175, 300) } catch { }
if ($script:avisos -eq 0) {
    FalaAlto "Terminei, tudo certo. O relatório está na área de transferência. Para abrir o Reaper, use o atalho abrir-reaper na pasta $Base."
} else {
    FalaAlto "Terminei, mas com $($script:avisos) aviso ou falha. O relatório com o motivo de cada um está na área de transferência."
}

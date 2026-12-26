@echo off
rem Poco Wifi: instala o programa nesta conta do Windows. Pode rodar de novo sem estragar nada.
set "POCO_ORIGEM=%~f0"
powershell -NoProfile -ExecutionPolicy Bypass -STA -Command "$t=[IO.File]::ReadAllText($env:POCO_ORIGEM,[Text.Encoding]::UTF8); if (-not (Test-Path 'D:\')) { Write-Host 'Nao achei o disco D.'; exit 1 }; $d='D:\PocoWifi'; New-Item -ItemType Directory -Force $d | Out-Null; $s=Join-Path $d 'poco.ps1'; [IO.File]::WriteAllText($s,$t.Substring($t.IndexOf('#:'+'PS')),(New-Object Text.UTF8Encoding $true)); & $s -Instalar"
if errorlevel 1 pause
exit /b
#:PS
# Poco Wifi: manda arquivos e instala apps no celular pela rede, usando o adb.
param(
    [switch]$Instalar,
    [switch]$Vigia,
    [string]$Acao,
    [Parameter(ValueFromRemainingArguments = $true)][string[]]$Arquivos
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$Base = 'D:\PocoWifi'
$Adb = "$Base\platform-tools\adb.exe"
$Guardado = "$Base\endereco.txt"
$Repo = 'bibifofinhabb2012-a11y/jogos'
$Cru = "https://raw.githubusercontent.com/$Repo/main"
$Destino = '/sdcard/Download/'

# ---------- Lógica (testada em testar.ps1) ----------

function Ler-Mdns([string]$texto, [string]$tipo) {
    $r = @()
    foreach ($linha in ($texto -split "`n")) {
        if ($linha -match "_adb-tls-$tipo\._tcp\.?\s+(\d{1,3}(?:\.\d{1,3}){3}:\d+)") { $r += $Matches[1] }
    }
    return , @($r | Select-Object -Unique)
}

# Escolhe o aparelho: primeiro um ligado pela rede, senão o que estiver no cabo.
function Escolher-Aparelho([string]$texto) {
    $todos = @()
    foreach ($linha in ($texto -split "`n")) {
        if ($linha -match '^(\S+)\s+device\b' -and $Matches[1] -notlike 'emulator-*') { $todos += $Matches[1] }
    }
    $rede = @($todos | Where-Object { $_ -match ':\d+$' -or $_ -like '*_adb-tls-connect*' })
    if ($rede.Count) { return $rede[0] }
    if ($todos.Count) { return $todos[0] }
    return $null
}

function Ler-Versao([string]$dumpsys) {
    if ($dumpsys -match 'versionCode=(\d+)') { return [int64]$Matches[1] }
    return $null
}

function Ler-Pacote([string]$gradle) {
    if ($gradle -match "applicationId\s*=?\s*['""]([\w\.]+)['""]") { return $Matches[1] }
    return $null
}

function Explicar([string]$saida) {
    if ($saida -match 'INSTALL_FAILED_USER_RESTRICTED') { return 'O celular recusou. Ligue "Instalar via USB" nas opções do desenvolvedor.' }
    if ($saida -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE|signatures do not match') { return 'A assinatura é diferente da do app instalado. Desinstale o app no celular (isso apaga os dados dele) e tente de novo.' }
    if ($saida -match 'INSTALL_FAILED_VERSION_DOWNGRADE') { return 'O celular já tem uma versão mais nova que esta.' }
    if ($saida -match 'INSTALL_FAILED_INSUFFICIENT_STORAGE|No space left') { return 'Falta espaço no celular.' }
    if ($saida -match 'offline|not found|no devices|closed') { return 'A conexão com o celular caiu. Confira a depuração por Wi-Fi e tente de novo.' }
    return $saida.Trim()
}

# Saída de: stat -c '%s|%n'
function Ler-Arquivos([string]$texto) {
    foreach ($linha in ($texto -split "`n")) {
        if ($linha.TrimEnd("`r") -match '^(\d+)\|(/sdcard/.+)$') { [pscustomobject]@{ Tamanho = [int64]$Matches[1]; Caminho = $Matches[2] } }
    }
}

# Caminho no PC, trocando o que o Windows não aceita em nome de arquivo.
function Caminho-Local([string]$remoto, [string]$raiz) {
    $partes = foreach ($p in (($remoto -replace '^/sdcard/', '') -split '/')) {
        if ($p -eq '' -or $p -eq '.' -or $p -eq '..') { continue }
        ($p -replace '[<>:"\\|?*\x00-\x1f]', '_').TrimEnd(' ', '.')
    }
    return $raiz + '\' + ($partes -join '\')
}

function Aspas([string]$s) { return "'" + $s.Replace("'", "'\''") + "'" }

# O comando vai codificado: aspas e acentos chegam inteiros ao celular.
function Comando-Codificado([string]$comando) {
    $b = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($comando))
    return "echo $b | base64 -d | sh"
}

function Comando-Texto([string]$texto) {
    if ($texto -match '^(https?://|www\.)\S+$') {
        if ($texto -like 'www.*') { $texto = "https://$texto" }
        return "am start -a android.intent.action.VIEW -d $(Aspas $texto)"
    }
    return "am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT $(Aspas $texto)"
}

function Resumo-Erro([string]$log) {
    $apps = [regex]::Matches($log, 'Process: ([\w\.:]+)')
    if (-not $apps.Count) { return $null }
    $ultimo = $apps[$apps.Count - 1]
    $resto = $log.Substring($ultimo.Index)
    $motivo = [regex]::Match($resto, '([\w\.$]+(?:Exception|Error)\b[^\r\n]*)').Groups[1].Value
    return "$($ultimo.Groups[1].Value): $motivo"
}

# Tira o ruído do sistema: ficam só as linhas de travamento.
function Filtrar-Log([string]$log) {
    $uteis = @($log -split "`r?`n" | Where-Object { $_ -match '\s[EF]\s+(AndroidRuntime|DEBUG|libc)\s*:' })
    if ($uteis.Count) { return $uteis -join "`n" }
    return $log
}

# Quantas vezes cada app travou.
function Contar-Erros([string]$log) {
    [regex]::Matches($log, 'Process: ([\w\.:]+)') | ForEach-Object { $_.Groups[1].Value } | Group-Object |
        ForEach-Object { "$($_.Name): $($_.Count)" }
}

# Data do último travamento. O logcat não traz o ano.
function Quando-Travou([string]$log, [datetime]$agora) {
    $m = [regex]::Matches($log, '(?m)^(\d\d)-(\d\d) (\d\d):(\d\d):(\d\d)\.\d+ .*Process: ')
    if (-not $m.Count) { return $null }
    $g = $m[$m.Count - 1].Groups
    $d = New-Object DateTime($agora.Year, [int]$g[1].Value, [int]$g[2].Value, [int]$g[3].Value, [int]$g[4].Value, [int]$g[5].Value)
    if ($d -gt $agora.AddDays(2)) { $d = $d.AddYears(-1) }
    return $d
}

# Saída de: dumpsys activity activities
function Ler-App-Aberto([string]$texto) {
    if ($texto -match '(?:topResumedActivity|mResumedActivity|ResumedActivity)[=:]\s*ActivityRecord\{\S+ \S+ ([\w\.]+)/') { return $Matches[1] }
    return $null
}

# Saída de: scrcpy --list-apps (nome do app, espaços, pacote).
function Ler-Nomes([string]$texto) {
    $mapa = @{}
    foreach ($linha in ($texto -split "`n")) {
        if ($linha.TrimEnd() -match '^\s*[\*\-] (.+?)\s+([A-Za-z]\w*(?:\.\w+)+)$') { $mapa[$Matches[2]] = $Matches[1] }
    }
    return $mapa
}

# Permissões que dá para conceder ou barrar, da saída de: dumpsys package <pacote>
function Ler-Permissoes([string]$dumpsys) {
    $mapa = [ordered]@{}
    $dentro = $false
    foreach ($linha in ($dumpsys -split "`n")) {
        if ($linha -match '^\s*runtime permissions:') { $dentro = $true; continue }
        if (-not $dentro) { continue }
        if ($linha -match '^\s+([\w\.]+): granted=(true|false)') {
            if (-not $mapa.Contains($Matches[1])) { $mapa[$Matches[1]] = ($Matches[2] -eq 'true') }
        }
        else { $dentro = $false }
    }
    return $mapa
}

function Nome-Permissao([string]$p) {
    $nomes = @{
        CAMERA = 'Câmera'; RECORD_AUDIO = 'Microfone'
        ACCESS_FINE_LOCATION = 'Localização exata'; ACCESS_COARSE_LOCATION = 'Localização aproximada'
        ACCESS_BACKGROUND_LOCATION = 'Localização em segundo plano'
        READ_CONTACTS = 'Ler contatos'; WRITE_CONTACTS = 'Alterar contatos'; GET_ACCOUNTS = 'Ver contas'
        READ_SMS = 'Ler SMS'; SEND_SMS = 'Enviar SMS'; RECEIVE_SMS = 'Receber SMS'
        CALL_PHONE = 'Fazer ligações'; READ_PHONE_STATE = 'Estado do telefone'; READ_CALL_LOG = 'Histórico de ligações'
        READ_CALENDAR = 'Ler agenda'; WRITE_CALENDAR = 'Alterar agenda'
        POST_NOTIFICATIONS = 'Notificações'
        READ_MEDIA_IMAGES = 'Fotos'; READ_MEDIA_VIDEO = 'Vídeos'; READ_MEDIA_AUDIO = 'Músicas e áudios'
        READ_EXTERNAL_STORAGE = 'Ler arquivos'; WRITE_EXTERNAL_STORAGE = 'Gravar arquivos'
        BLUETOOTH_CONNECT = 'Bluetooth'; NEARBY_WIFI_DEVICES = 'Aparelhos próximos'
        ACTIVITY_RECOGNITION = 'Atividade física'; BODY_SENSORS = 'Sensores do corpo'
    }
    $curto = ($p -split '\.')[-1]
    if ($nomes.ContainsKey($curto)) { return $nomes[$curto] }
    return $curto
}

# Último uso de cada app, da saída de: dumpsys usagestats
function Ler-Uso([string]$texto) {
    $mapa = @{}
    foreach ($m in [regex]::Matches($texto, 'package=([\w\.]+) .*?lastTimeUsed="(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d)"')) {
        $d = [datetime]$m.Groups[2].Value
        $p = $m.Groups[1].Value
        if ($d.Year -gt 2000 -and (-not $mapa.ContainsKey($p) -or $d -gt $mapa[$p])) { $mapa[$p] = $d }
    }
    return $mapa
}

# Pacotes que não podem ser parados nem tirados: leitor de tela, voz, teclado e tela inicial em uso.
function Ler-Protegidos([string]$texto) {
    return , @([regex]::Matches($texto, '(?m)(?:^|:)([a-z]\w*(?:\.\w+)+)(?=/|\s*$)') | ForEach-Object { $_.Groups[1].Value } | Select-Object -Unique)
}

# Versão no nome do arquivo de uma release: Kendra-1.1.apk
function Versao-Do-Nome([string]$nome) {
    if ($nome -match '-(\d+(?:\.\d+)+)\.apk$') { return [version]$Matches[1] }
    return $null
}

function Tamanho-Legivel([int64]$bytes) {
    if ($bytes -ge 1GB) { return '{0:N1} GB' -f ($bytes / 1GB) }
    if ($bytes -ge 1MB) { return '{0:N0} MB' -f ($bytes / 1MB) }
    return '{0:N0} KB' -f [math]::Ceiling($bytes / 1KB)
}

# Saída de: dumpsys diskstats
function Ler-Tamanhos([string]$texto, [string[]]$rotulos = @('App Sizes', 'App Data Sizes', 'Cache Sizes')) {
    $mapa = @{}
    if ($texto -notmatch 'Package Names: \[([^\]]*)\]') { return $mapa }
    $nomes = @($Matches[1] -split ',' | ForEach-Object { $_.Trim().Trim('"') })
    foreach ($rotulo in $rotulos) {
        if ($texto -notmatch "(?m)^\s*${rotulo}: \[([^\]]*)\]") { continue }
        $v = @($Matches[1] -split ',')
        for ($i = 0; $i -lt $nomes.Count -and $i -lt $v.Count; $i++) { $mapa[$nomes[$i]] += [int64]$v[$i] }
    }
    return $mapa
}

# ---------- adb ----------

function Rodar([string[]]$argumentos) {
    $antes = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        try { [Console]::OutputEncoding = [Text.Encoding]::UTF8 } catch { }
        $saida = (& $Adb @argumentos 2>&1 | ForEach-Object { "$_" }) -join "`n"
        return [pscustomobject]@{ Ok = ($LASTEXITCODE -eq 0); Texto = $saida }
    }
    finally { $ErrorActionPreference = $antes }
}

function Baixar-Adb {
    if (Test-Path $Adb) { return }
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $zip = Join-Path $Base 'platform-tools.zip'
    Invoke-WebRequest 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' -OutFile $zip -UseBasicParsing
    Expand-Archive $zip -DestinationPath $Base -Force
    Remove-Item $zip
}

function Ligar-Servidor {
    # Sem redirecionar a saída: o servidor do adb herdaria o canal e o PowerShell ficaria esperando.
    $p = Start-Process $Adb 'start-server' -WindowStyle Hidden -PassThru
    [void]$p.WaitForExit(30000)
}

function Achar-Aparelho {
    $texto = (Rodar @('devices')).Texto
    $pref = "$Base\preferido.txt"
    if (Test-Path -LiteralPath $pref) {
        $serie = (Get-Content -LiteralPath $pref -TotalCount 1).Trim()
        foreach ($linha in ($texto -split "`n")) {
            if ($linha -match '^(\S+)\s+device\b') {
                $d = $Matches[1]
                if ((Rodar @('-s', $d, 'shell', 'getprop ro.serialno')).Texto.Trim() -eq $serie) { return $d }
            }
        }
    }
    return Escolher-Aparelho $texto
}

function Conectar([int]$tentativas = 6) {
    Baixar-Adb
    Ligar-Servidor
    $a = Achar-Aparelho
    if ($a) { return $a }
    for ($i = 0; $i -lt $tentativas; $i++) {
        $lista = Ler-Mdns (Rodar @('mdns', 'services')).Texto 'connect'
        if (Test-Path $Guardado) { $lista += (Get-Content $Guardado -TotalCount 1) }
        foreach ($end in $lista) {
            [void](Rodar @('connect', $end))
            $a = Achar-Aparelho
            if ($a) {
                if ($a -match ':\d+$') { Set-Content $Guardado $a }
                return $a
            }
        }
        Start-Sleep -Seconds 1
    }
    return $null
}

$SemCelular = "Não achei o celular.`n`nConfira: celular e computador na mesma rede, e Depuração por Wi-Fi ligada nas opções do desenvolvedor. Se for a primeira vez, use o botão Parear."

# ---------- Voz e sons ----------

$NvdaZip = 'https://download.nvaccess.org/releases/stable/nvda_2026.3.3_controllerClient.zip'

# Biblioteca oficial do NVDA para programas falarem por ele. Fica no D.
function Ligar-Nvda {
    if ($null -ne $script:Nvda) { return $script:Nvda }
    $script:Nvda = $false
    if ($env:POCO_TESTE) { return $false }
    try {
        $dll = "$Base\nvdaControllerClient.dll"
        if (-not (Test-Path -LiteralPath $dll)) {
            [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
            Invoke-WebRequest $NvdaZip -OutFile "$Base\nvda.zip" -UseBasicParsing
            Expand-Archive "$Base\nvda.zip" -DestinationPath "$Base\nvda" -Force
            $arq = if ([IntPtr]::Size -eq 8) { 'x64' } else { 'x86' }
            Copy-Item "$Base\nvda\$arq\nvdaControllerClient.dll" $dll -Force
            Remove-Item "$Base\nvda.zip", "$Base\nvda" -Recurse -Force
        }
        Add-Type -Namespace PocoWifi -Name Nvda -MemberDefinition @"
[System.Runtime.InteropServices.DllImport(@"$dll", CharSet = System.Runtime.InteropServices.CharSet.Unicode)]
public static extern int nvdaController_testIfRunning();
[System.Runtime.InteropServices.DllImport(@"$dll", CharSet = System.Runtime.InteropServices.CharSet.Unicode)]
public static extern int nvdaController_speakText(string text);
"@
        $script:Nvda = $true
    }
    catch { }
    return $script:Nvda
}

# Fala pelo NVDA; sem ele, pela voz do Windows.
function Falar([string]$texto) {
    if ($env:POCO_TESTE) { return }
    try {
        if ((Ligar-Nvda) -and [PocoWifi.Nvda]::nvdaController_testIfRunning() -eq 0) {
            [void][PocoWifi.Nvda]::nvdaController_speakText($texto)
            return
        }
        Add-Type -AssemblyName System.Speech
        $v = New-Object System.Speech.Synthesis.SpeechSynthesizer
        $v.Speak($texto)
        $v.Dispose()
    }
    catch { }
}

# Um WAV curto e suave, com uma nota por frequência.
function Bytes-Do-Som([int[]]$notas, [int]$ms) {
    $taxa = 22050
    $porNota = [int]($taxa * $ms / 1000)
    $dados = $porNota * $notas.Count * 2
    $m = New-Object IO.MemoryStream
    $w = New-Object IO.BinaryWriter $m
    $w.Write([Text.Encoding]::ASCII.GetBytes('RIFF')); $w.Write([int](36 + $dados))
    $w.Write([Text.Encoding]::ASCII.GetBytes('WAVEfmt ')); $w.Write([int]16); $w.Write([int16]1); $w.Write([int16]1)
    $w.Write([int]$taxa); $w.Write([int]($taxa * 2)); $w.Write([int16]2); $w.Write([int16]16)
    $w.Write([Text.Encoding]::ASCII.GetBytes('data')); $w.Write([int]$dados)
    foreach ($f in $notas) {
        for ($i = 0; $i -lt $porNota; $i++) {
            $volume = 4500 * [math]::Sin([math]::PI * $i / $porNota)
            $w.Write([int16]($volume * [math]::Sin(2 * [math]::PI * $f * $i / $taxa)))
        }
    }
    $w.Flush()
    return , $m.ToArray()
}

function Tocar([int[]]$notas, [int]$ms = 80) {
    if ($env:POCO_TESTE) { return }
    try {
        if ((Ler-Ajustes).SemSom) { return }
        $p = New-Object Media.SoundPlayer (New-Object IO.MemoryStream (, (Bytes-Do-Som $notas $ms)))
        $p.Play()
    }
    catch { }
}

# Bipe que sobe conforme a cópia anda, no máximo um por segundo.
function Bipar-Progresso([double]$fracao) {
    if ($script:UltimoBipe -and ([datetime]::Now - $script:UltimoBipe).TotalMilliseconds -lt 1200) { return }
    $script:UltimoBipe = [datetime]::Now
    Tocar @([int](350 + 700 * [math]::Max(0, [math]::Min(1, $fracao)))) 50
}

# ---------- Janelas e avisos ----------

function Avisar([string]$texto, [string]$icone = 'Information') {
    # Resultado curto é falado, sem janela. Erro e texto longo ficam na tela.
    if ($icone -eq 'Information' -and $texto.Length -le 300 -and ($texto -split "`n").Count -le 4) {
        if ($script:Status) { $script:Status.Text = $texto }
        Tocar @(660, 990) 90
        Falar $texto
        return
    }
    if ($icone -ne 'Information') { Tocar @(330, 247) 140 }
    [void][Windows.Forms.MessageBox]::Show($texto, 'Poco Wifi', 'OK', 'None')
}

function Perguntar([string]$texto) {
    return [Microsoft.VisualBasic.Interaction]::InputBox($texto, 'Poco Wifi', '').Trim()
}

function Enviar([string[]]$caminhos) {
    $a = Conectar
    if (-not $a) {
        if (-not (Confirmar "Não achei o celular. Guardar na fila e mandar sozinho quando ele voltar?")) { return }
        Guardar-Na-Fila $caminhos
        Ligar-Avisos
        Avisar "Na fila. Vai sozinho quando o celular aparecer, com o computador ligado."
        return
    }
    $foram = 0
    $falhas = @()
    foreach ($c in $caminhos) {
        $nome = Split-Path $c -Leaf
        if (-not (Test-Path -LiteralPath $c)) { $falhas += "${nome}: o arquivo não existe."; continue }
        if ($caminhos.Count -gt 3) { Bipar-Progresso (($foram + $falhas.Count) / $caminhos.Count) }
        $r = Rodar @('-s', $a, 'push', $c, $Destino)
        if ($r.Ok) { $foram++ } else { $falhas += "${nome}: $(Explicar $r.Texto)" }
    }
    $t = "Enviados: $foram de $($caminhos.Count). Estão na pasta Download do celular."
    if ($falhas.Count) { Avisar ($t + "`n`n" + ($falhas -join "`n")) 'Warning' } else { Avisar $t }
}

function Instalar-Arquivo([string]$aparelho, [string]$apk) {
    $r = Rodar @('-s', $aparelho, 'install', '-r', $apk)
    if ($r.Ok -and $r.Texto -match 'Success') { return $null }
    if ($r.Texto -notmatch 'INSTALL_FAILED_USER_RESTRICTED') { return (Explicar $r.Texto) }
    # O HyperOS recusa se ninguém confirmar o aviso a tempo, e às vezes mesmo com a opção ligada:
    # o APK vai para a pasta Download e a instalação é feita no próprio celular.
    $nome = [IO.Path]::GetFileName($apk) -replace '[^\w\.\-]', '_'
    $c = Rodar @('-s', $aparelho, 'push', $apk, "/sdcard/Download/$nome")
    if (-not $c.Ok) { return (Explicar $r.Texto) }
    [void](Rodar @('-s', $aparelho, 'shell', 'am start -a android.intent.action.VIEW_DOWNLOADS'))
    return "O celular recusou a instalação direta. Copiei $nome para a pasta Download do celular: abra esse arquivo lá e toque em Instalar."
}

# Apps do repositório: cada downloads/<nome>.json com o pacote lido do build.gradle do app.
function Listar-Apps {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $itens = Invoke-RestMethod "https://api.github.com/repos/$Repo/contents/downloads?ref=main" -Headers @{ 'User-Agent' = 'poco-wifi' }
    foreach ($i in $itens) {
        if ($i.name -notlike '*.json') { continue }
        $nome = $i.name -replace '\.json$', ''
        try {
            $info = Invoke-RestMethod "$Cru/downloads/$($i.name)"
            $pacote = Ler-Pacote (Invoke-RestMethod "$Cru/$nome/app/build.gradle")
        }
        catch { continue }
        if ($pacote -and $info.versionCode) { [pscustomobject]@{ Nome = $nome; Pacote = $pacote; Info = $info; Release = $false } }
    }
    Listar-Releases
}

# Apps publicados como release (Kendra, Orfeu com Phonon): vale o APK de versão mais alta.
function Listar-Releases {
    $pacotes = @{ 'kendra-apk' = 'app.kendra.voz' }
    try { $releases = Invoke-RestMethod "https://api.github.com/repos/$Repo/releases?per_page=30" -Headers @{ 'User-Agent' = 'poco-wifi' } }
    catch { return }
    foreach ($r in $releases) {
        $apks = @($r.assets | Where-Object { $_.name -like '*.apk' } | Sort-Object { Versao-Do-Nome $_.name })
        if (-not $apks.Count) { continue }
        $apk = $apks[-1]
        $versao = Versao-Do-Nome $apk.name
        $hash = if ($apk.digest -like 'sha256:*') { $apk.digest.Substring(7) } else { $null }
        [pscustomobject]@{
            Nome = if ($r.tag_name -eq 'orfeu-apk') { 'orfeu com Phonon' } else { $r.tag_name -replace '-apk$', '' }
            Pacote = $pacotes[$r.tag_name]
            Release = $true
            Info = [pscustomobject]@{ apk = $apk.browser_download_url; sha256 = $hash; versionName = $(if ($versao) { "$versao" } else { 'da release' }); versionCode = 0 }
        }
    }
}

function Baixar-E-Instalar([string]$aparelho, $app) {
    $apk = Join-Path $Base "$($app.Nome).apk"
    try {
        $url = if ($app.Info.apk) { $app.Info.apk } else { "$Cru/downloads/$($app.Nome).apk?v=$($app.Info.versionCode)" }
        Invoke-WebRequest $url -OutFile $apk -UseBasicParsing
        if ($app.Info.sha256 -and (Get-FileHash $apk -Algorithm SHA256).Hash -ne $app.Info.sha256) { return 'O download veio corrompido. Tente de novo.' }
        return (Instalar-Arquivo $aparelho $apk)
    }
    catch { return $_.Exception.Message }
    finally { Remove-Item $apk -ErrorAction SilentlyContinue }
}

function Versao-No-Celular([string]$aparelho, [string]$pacote) {
    return Ler-Versao (Rodar @('-s', $aparelho, 'shell', 'dumpsys', 'package', $pacote)).Texto
}

function Precisa-Atualizar([string]$a, $app) {
    if (-not $app.Pacote) { return $false }
    if ($app.Release) {
        $d = (Rodar @('-s', $a, 'shell', "dumpsys package $($app.Pacote) | grep versionName")).Texto
        return ($d -match 'versionName=(\d+(\.\d+)+)' -and [version]$Matches[1] -lt [version]$app.Info.versionName)
    }
    $atual = Versao-No-Celular $a $app.Pacote
    return ($null -ne $atual -and $atual -lt [int64]$app.Info.versionCode)
}

function Atualizar-Apps {
    $a = Conectar
    if (-not $a) { Avisar $SemCelular 'Warning'; return }
    $linhas = @()
    $falhou = $false
    $apps = @(Listar-Apps)
    if (-not $apps.Count) { Avisar 'Não consegui ler a lista de apps no GitHub.' 'Warning'; return }
    foreach ($app in $apps) {
        [Windows.Forms.Application]::DoEvents()
        if (-not (Precisa-Atualizar $a $app)) { continue }
        $erro = Baixar-E-Instalar $a $app
        if ($erro) { $linhas += "$($app.Nome): $erro"; $falhou = $true }
        else { $linhas += "$($app.Nome): atualizado para $($app.Info.versionName)." }
    }
    if (-not $linhas.Count) { Avisar 'Os apps instalados já estão em dia.' }
    elseif ($falhou) { Avisar ($linhas -join "`n") 'Warning' }
    else { Avisar ($linhas -join "`n") }
}

function Instalar-Do-Repo {
    $a = Conectar
    if (-not $a) { Avisar $SemCelular 'Warning'; return }
    $apps = @(Listar-Apps)
    if (-not $apps.Count) { Avisar 'Não consegui ler a lista de apps no GitHub.' 'Warning'; return }
    $j = Nova-Janela 'Escolha o app'
    $lista = New-Object Windows.Forms.ListBox
    $lista.AccessibleName = 'Apps'
    $lista.Width = 420
    $lista.Height = 260
    foreach ($app in $apps) { [void]$lista.Items.Add("$($app.Nome), versão $($app.Info.versionName)") }
    $lista.SelectedIndex = 0
    $ok = Novo-Botao 'Instalar'
    $ok.DialogResult = 'OK'
    $j.AcceptButton = $ok
    $j.Controls[0].Controls.AddRange(@($lista, $ok))
    if ($j.ShowDialog() -ne 'OK') { return }
    $app = $apps[$lista.SelectedIndex]
    $erro = Baixar-E-Instalar $a $app
    if ($erro) { Avisar "$($app.Nome): $erro" 'Warning' } else { Avisar "$($app.Nome) instalado." }
}

function Parear {
    Baixar-Adb
    Ligar-Servidor
    Avisar "No celular: opções do desenvolvedor, Depuração por Wi-Fi, Parear com código.`n`nDeixe essa tela aberta e depois aperte OK aqui."
    $enderecos = Ler-Mdns (Rodar @('mdns', 'services')).Texto 'pairing'
    $end = if ($enderecos.Count -eq 1) { $enderecos[0] } else { Perguntar 'Digite o endereço IP e a porta que aparecem na tela de pareamento. Exemplo: 192.168.0.10:37123' }
    if (-not $end) { return }
    $codigo = Perguntar 'Digite o código de pareamento de 6 números.'
    if (-not $codigo) { return }
    $r = Rodar @('pair', $end, $codigo)
    if ($r.Texto -notmatch 'Successfully paired') { Avisar "Não pareou. $($r.Texto)" 'Warning'; return }
    if (Conectar) { Avisar 'Pareado e conectado.' }
    else { Avisar 'Pareado, mas ainda não conectou. Volte uma tela no celular, confira se a depuração por Wi-Fi está ligada e tente Atualizar.' 'Warning' }
}

function Escolher-Arquivos([string]$titulo, [string]$filtro) {
    $d = New-Object Windows.Forms.OpenFileDialog
    $d.Title = $titulo
    $d.Filter = $filtro
    $d.Multiselect = $true
    if ($d.ShowDialog() -eq 'OK') { return $d.FileNames }
    return @()
}

function Aparelho-Ou-Aviso {
    $a = Conectar
    if (-not $a) { Avisar $SemCelular 'Warning' }
    return $a
}

function Confirmar([string]$texto) {
    # O botão "Não" já vem escolhido.
    return [Windows.Forms.MessageBox]::Show($texto, 'Poco Wifi', 'YesNo', 'None', 'Button2') -eq 'Yes'
}

# O progresso vai no título da janela (NVDA+T lê).
function Titulo([string]$texto) {
    if ($script:Principal) { $script:Principal.Text = $texto; [Windows.Forms.Application]::DoEvents() }
}

$Pastas = @(
    @('Fotos e vídeos da câmera', @('/sdcard/DCIM')),
    @('Imagens e capturas de tela', @('/sdcard/Pictures')),
    @('Downloads', @('/sdcard/Download')),
    @('Músicas e gravações', @('/sdcard/Music', '/sdcard/Recordings')),
    @('Documentos', @('/sdcard/Documents')),
    @('Fotos, áudios e arquivos do WhatsApp', @('/sdcard/Android/media/com.whatsapp/WhatsApp/Media'))
)

function Relatorio-De-Erro {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $log = (Rodar @('-s', $a, 'logcat', '-b', 'crash', '-d', '-t', '300')).Texto
    if (-not (Resumo-Erro $log)) {
        $log = (Rodar @('-s', $a, 'shell', 'dumpsys dropbox --print data_app_crash data_app_anr | tail -n 300')).Texto
    }
    $resumo = Resumo-Erro $log
    if (-not $resumo) { Avisar 'Não achei nenhum travamento registrado no celular.'; return }
    $pacote = ($resumo -split ':')[0]
    $dados = (Rodar @('-s', $a, 'shell', "dumpsys package $pacote | grep -E 'versionName|lastUpdateTime'")).Texto
    $versao = if ($dados -match 'versionName=(\S+)') { "Versão instalada agora: $($Matches[1])" } else { 'O app não está mais instalado.' }
    $quando = Quando-Travou $log (Get-Date)
    if ($quando) {
        $resumo += " Foi em $($quando.ToString('dd/MM, HH:mm'))."
        if ($dados -match 'lastUpdateTime=([\d\-]+ [\d:]+)' -and $quando -lt [datetime]$Matches[1]) {
            $resumo += ' É antigo: aconteceu antes da versão instalada agora.'
        }
    }
    $contagem = @(Contar-Erros $log) -join "`n"
    $relatorio = "Último travamento: $resumo`n$versao`n`nTravamentos por app:`n$contagem`n`n$(Filtrar-Log $log)"
    $pasta = 'D:\Poco\erros'
    [void][IO.Directory]::CreateDirectory($pasta)
    $arquivo = "$pasta\erro-$(Get-Date -Format 'yyyy-MM-dd-HHmmss').txt"
    [IO.File]::WriteAllText($arquivo, $relatorio, [Text.Encoding]::UTF8)
    [Windows.Forms.Clipboard]::SetText($relatorio)
    Avisar "Copiado para a área de transferência e salvo em $arquivo.`n`nÚltimo travamento: $resumo`n`nTravamentos por app:`n$contagem"
}

function Baixar-Scrcpy {
    $exe = Get-ChildItem "$Base\scrcpy" -Recurse -Filter scrcpy.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($exe) { return $exe.FullName }
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $v = Invoke-RestMethod 'https://api.github.com/repos/Genymobile/scrcpy/releases/latest' -Headers @{ 'User-Agent' = 'poco-wifi' }
    $pacote = @($v.assets | Where-Object { $_.name -like 'scrcpy-win64-*.zip' })[0]
    if (-not $pacote) { throw 'Não achei o download do scrcpy.' }
    $zip = "$Base\scrcpy.zip"
    Invoke-WebRequest $pacote.browser_download_url -OutFile $zip -UseBasicParsing
    if ($pacote.digest -like 'sha256:*' -and (Get-FileHash $zip -Algorithm SHA256).Hash -ne $pacote.digest.Substring(7)) {
        Remove-Item $zip
        throw 'O scrcpy veio corrompido. Tente de novo.'
    }
    Expand-Archive $zip -DestinationPath "$Base\scrcpy" -Force
    Remove-Item $zip
    return (Get-ChildItem "$Base\scrcpy" -Recurse -Filter scrcpy.exe | Select-Object -First 1).FullName
}

function Controlar {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $exe = Baixar-Scrcpy
    Avisar "Vai abrir a janela Poco. Com ela em foco, o teclado do computador digita no celular, e o som do celular sai no computador.`n`nAtalhos com o Alt da esquerda: Alt+H tela inicial, Alt+B voltar, Alt+S apps abertos, Alt+N notificações, Alt+P botão de ligar.`n`nTela bloqueada: aperte Enter, digite o PIN e Enter.`n`nPara sair do controle, feche a janela com Alt+F4."
    $env:ADB = $Adb
    $erros = "$Base\scrcpy-erro.txt"
    $p = Start-Process $exe @('-s', $a, '--keyboard=uhid', '--window-title=Poco') -PassThru -NoNewWindow -RedirectStandardError $erros -RedirectStandardOutput "$Base\scrcpy-saida.txt"
    if ($p.WaitForExit(6000)) {
        $motivo = (Get-Content $erros -Raw -ErrorAction SilentlyContinue)
        if ($motivo -match 'ERROR') { Avisar "O controle não abriu.`n`n$motivo" 'Warning' }
    }
}

# Os nomes ficam guardados; consulta o celular uma vez por abertura, se faltar algum.
function Nomes-Dos-Apps([string]$aparelho, [string[]]$pacotes) {
    $guardados = "$Base\nomes.txt"
    $mapa = Ler-Nomes (Get-Content $guardados -Raw -Encoding UTF8 -ErrorAction SilentlyContinue)
    $faltam = @($pacotes | Where-Object { -not $mapa.ContainsKey($_) })
    if ($faltam.Count -and -not $script:NomesBuscados) {
        $script:NomesBuscados = $true
        $antes = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        try {
            $exe = Baixar-Scrcpy
            $env:ADB = $Adb
            $saida = (& $exe '-s' $aparelho '--list-apps' 2>&1 | ForEach-Object { "$_" }) -join "`n"
            $novos = Ler-Nomes $saida
            foreach ($k in $novos.Keys) { $mapa[$k] = $novos[$k] }
            [IO.File]::WriteAllLines($guardados, [string[]]@($mapa.Keys | ForEach-Object { " - $($mapa[$_])  $_" }), [Text.Encoding]::UTF8)
        }
        catch { }
        finally { $ErrorActionPreference = $antes }
    }
    foreach ($p in $pacotes) { if (-not $mapa.ContainsKey($p)) { $mapa[$p] = $p } }
    return $mapa
}

function Nome-Do-App([string]$aparelho, [string]$pacote) {
    if ($pacote -eq 'com.miui.home') { return 'tela inicial' }
    return (Nomes-Dos-Apps $aparelho @($pacote))[$pacote]
}

function Aberto-Agora {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $pacote = Ler-App-Aberto (Rodar @('-s', $a, 'shell', 'dumpsys activity activities | grep ResumedActivity')).Texto
    if (-not $pacote) { Avisar 'Não consegui ver qual app está aberto.' 'Warning'; return }
    $nome = Nome-Do-App $a $pacote
    $apagada = (Rodar @('-s', $a, 'shell', 'dumpsys power | grep mWakefulness=')).Texto -match 'Asleep|Dozing'
    if ($apagada) { Avisar "A tela está apagada. O último app aberto foi: $nome." }
    else { Avisar "Aberto agora: $nome." }
}

function Mandar-Texto {

    $copiado = [Windows.Forms.Clipboard]::GetText().Trim()
    $texto = [Microsoft.VisualBasic.Interaction]::InputBox('Texto ou link para mandar. Já vem com o que está copiado.', 'Poco Wifi', $copiado).Trim()
    if (-not $texto) { return }
    if ($texto.Length -gt 3000) { Avisar 'Texto grande demais. Salve num arquivo e use Enviar arquivos.' 'Warning'; return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $r = Rodar @('-s', $a, 'shell', (Comando-Codificado (Comando-Texto $texto)))
    if (-not $r.Ok -or $r.Texto -match '(?m)^Error') { Avisar "Não foi: $(Explicar $r.Texto)" 'Warning'; return }
    Avisar 'Mandado. Desbloqueie o celular: link abre no navegador, texto abre a lista de compartilhar.'
}

function Shell-Do([string]$comando) {
    return (Rodar @('-s', $script:Ap.Aparelho, 'shell', $comando)).Texto
}

function Situacao([string]$aparelho) {
    $bat = (Rodar @('-s', $aparelho, 'shell', 'dumpsys battery')).Texto
    $df = (Rodar @('-s', $aparelho, 'shell', 'df -k /sdcard')).Texto
    $s = [ordered]@{ Bateria = 'desconhecida'; Temperatura = 'desconhecida'; Saude = 'desconhecida'; Livre = 'desconhecido'; LivreBytes = [int64]0 }
    if ($bat -match '(?m)^\s*level: (\d+)') { $s.Bateria = "$($Matches[1])%" }
    if ($bat -match '(?m)^\s*temperature: (\d+)') { $s.Temperatura = '{0:N1} graus' -f ([int]$Matches[1] / 10) }
    if ($bat -match '(?m)^\s*health: (\d+)') { $s.Saude = @{ '2' = 'boa'; '3' = 'superaquecida'; '4' = 'gasta'; '5' = 'com tensão alta'; '7' = 'fria' }[$Matches[1]] }
    if ($df -match '(?m)\s(\d+)\s+(\d+)\s+(\d+)\s+\d+%') { $s.LivreBytes = [int64]$Matches[3] * 1024; $s.Livre = Tamanho-Legivel $s.LivreBytes }
    return $s
}

function App-Escolhido {
    $i = $script:Ap.Lista.SelectedIndex
    if ($i -lt 0) { Avisar 'Escolha um app na lista primeiro.'; return $null }
    return $script:Ap.Visiveis[$i]
}

function Pode-Mexer($app) {
    if ($script:Ap.Protegidos -contains $app.Pacote) {
        Avisar "$($app.Nome) está em uso como leitor de tela, voz, teclado ou tela inicial. Não mexo nele, para o celular não ficar mudo ou sem controle." 'Warning'
        return $false
    }
    return $true
}

function Mostrar-Lista {
    $ap = $script:Ap
    $ordenados = switch ($ap.Ordem.SelectedIndex) {
        1 { $ap.Apps | Sort-Object Nome }
        2 { $ap.Apps | Sort-Object @{ Expression = { if ($_.Uso) { $_.Uso } else { [datetime]::MinValue } } } }
        default { $ap.Apps | Sort-Object Tamanho -Descending }
    }
    $ap.Visiveis = @($ordenados)
    $antes = $ap.Lista.SelectedIndex
    $ap.Lista.Items.Clear()
    foreach ($x in $ap.Visiveis) {
        $peso = if ($x.Tamanho) { Tamanho-Legivel $x.Tamanho } else { 'tamanho desconhecido' }
        $uso = if ($x.Uso) { "usado em $($x.Uso.ToString('dd/MM'))" } else { 'sem uso registrado' }
        $extra = if ($x.Desativado) { ', desativado' } else { '' }
        [void]$ap.Lista.Items.Add("$($x.Nome), $peso, $uso$extra")
    }
    if ($ap.Lista.Items.Count) { $ap.Lista.SelectedIndex = [Math]::Max(0, [Math]::Min($antes, $ap.Lista.Items.Count - 1)) }
}

function Resultado($r, [string]$certo) {
    if ($r -match 'SecurityException|not allowed|Operation not permitted') {
        Avisar "O HyperOS bloqueou. Nas opções do desenvolvedor, ligue 'Depuração USB (Configurações de segurança)' e tente de novo." 'Warning'
    }
    elseif ($r -match 'Exception|Failure|(?m)^Error') { Avisar "Não deu: $(Explicar $r)" 'Warning' }
    else { Avisar $certo }
}

function Detalhes-App {
    $x = App-Escolhido
    if (-not $x) { return }
    $d = Shell-Do "dumpsys package $($x.Pacote)"
    $campo = { param($n) if ($d -match "$n=([^\r\n]+?)(?:\s\w+=|\r?\n|$)") { $Matches[1] } else { 'desconhecido' } }
    $parte = { param($r) Tamanho-Legivel ([int64](Ler-Tamanhos $script:Ap.Diskstats @($r))[$x.Pacote]) }
    $concedidas = @((Ler-Permissoes $d).GetEnumerator() | Where-Object { $_.Value } | ForEach-Object { Nome-Permissao $_.Key })
    $lista = if ($concedidas.Count) { $concedidas -join ', ' } else { 'nenhuma' }
    $texto = (@(
            $x.Nome,
            "Pacote: $($x.Pacote)",
            "Versão: $(& $campo 'versionName')",
            "Instalado em: $(& $campo 'firstInstallTime')",
            "Atualizado em: $(& $campo 'lastUpdateTime')",
            "Instalado por: $(& $campo 'installerPackageName')",
            "App: $(& $parte 'App Sizes'). Dados: $(& $parte 'App Data Sizes'). Cache: $(& $parte 'Cache Sizes').",
            "Permissões concedidas: $lista."
        ) -join "`n")
    Copiar-Relatorio $texto
    Avisar $texto
}

function Permissoes-App {
    $x = App-Escolhido
    if (-not $x) { return }
    $perms = Ler-Permissoes (Shell-Do "dumpsys package $($x.Pacote)")
    if (-not $perms.Count) { Avisar "$($x.Nome) não tem permissões que dê para conceder ou barrar."; return }
    $j = Nova-Janela "Permissões: $($x.Nome)"
    $caixa = New-Object Windows.Forms.FlowLayoutPanel
    $caixa.FlowDirection = 'TopDown'
    $caixa.WrapContents = $false
    $caixa.AutoScroll = $true
    $caixa.Width = 440
    $caixa.Height = 340
    $marcas = foreach ($k in $perms.Keys) {
        $c = New-Object Windows.Forms.CheckBox
        $c.Text = Nome-Permissao $k
        $c.Tag = $k
        $c.Width = 400
        $c.Height = 30
        $c.Checked = $perms[$k]
        $caixa.Controls.Add($c)
        $c
    }
    $ok = Novo-Botao 'Aplicar. Marcado é permitido'
    $ok.DialogResult = 'OK'
    $j.Controls[0].Controls.AddRange(@($caixa, $ok))
    if ($j.ShowDialog() -ne 'OK') { return }
    $saidas = @()
    $mudou = 0
    foreach ($c in $marcas) {
        if ($c.Checked -eq $perms[$c.Tag]) { continue }
        if (-not $c.Checked -and -not (Pode-Mexer $x)) { return }
        $verbo = if ($c.Checked) { 'grant' } else { 'revoke' }
        $saidas += Shell-Do "pm $verbo $($x.Pacote) $($c.Tag)"
        $volta = if ($c.Checked) { 'revoke' } else { 'grant' }
        Anotar-Desfazer $script:Ap.Aparelho "$($x.Nome): $verbo $($c.Text)" "pm $volta $($x.Pacote) $($c.Tag)"
        $mudou++
    }
    if (-not $mudou) { Avisar 'Nada mudou.'; return }
    Resultado ($saidas -join "`n") "Permissões de $($x.Nome) alteradas: $mudou."
}

function Abrir-App {
    $x = App-Escolhido
    if (-not $x) { return }
    Resultado (Shell-Do "monkey -p $($x.Pacote) -c android.intent.category.LAUNCHER 1") "$($x.Nome) aberto no celular."
}

function Parar-App {
    $x = App-Escolhido
    if (-not $x -or -not (Pode-Mexer $x)) { return }
    Resultado (Shell-Do "am force-stop $($x.Pacote)") "$($x.Nome) foi parado."
}

function Segundo-Plano-App {
    $x = App-Escolhido
    if (-not $x -or -not (Pode-Mexer $x)) { return }
    $bloqueado = (Shell-Do "cmd appops get $($x.Pacote) RUN_ANY_IN_BACKGROUND") -match 'ignore|deny'
    if ($bloqueado) { $modo = 'allow'; $pergunta = 'está barrado em segundo plano. Liberar?' }
    else { $modo = 'ignore'; $pergunta = 'pode rodar em segundo plano. Barrar? Ele pode deixar de avisar mensagens.' }
    if (-not (Confirmar "$($x.Nome) $pergunta")) { return }
    $volta = if ($modo -eq 'allow') { 'ignore' } else { 'allow' }
    Anotar-Desfazer $script:Ap.Aparelho "$($x.Nome): segundo plano $modo" "cmd appops set $($x.Pacote) RUN_ANY_IN_BACKGROUND $volta"
    Resultado (Shell-Do "cmd appops set $($x.Pacote) RUN_ANY_IN_BACKGROUND $modo") 'Feito.'
}

function Desativar-App {
    $x = App-Escolhido
    if (-not $x) { return }
    if ($x.Desativado) {
        $r = Shell-Do "pm enable $($x.Pacote)"
        if ($r -match 'new state: enabled') { $x.Desativado = $false; Mostrar-Lista }
        Resultado $r "$($x.Nome) reativado."
        return
    }
    if (-not (Pode-Mexer $x)) { return }
    if (-not (Confirmar "Desativar $($x.Nome)? Ele some do celular até você reativar aqui. Os dados ficam.")) { return }
    $r = Shell-Do "pm disable-user --user 0 $($x.Pacote)"
    if ($r -match 'new state: disabled') { $x.Desativado = $true; Mostrar-Lista }
    if ($x.Desativado) { Anotar-Desfazer $script:Ap.Aparelho "$($x.Nome) desativado" "pm enable $($x.Pacote)" }
    Resultado $r "$($x.Nome) desativado."
}

function Apagar-Dados-App {
    $x = App-Escolhido
    if (-not $x -or -not (Pode-Mexer $x)) { return }
    if (-not (Confirmar "Apagar TODOS os dados de $($x.Nome)? Contas, conversas e arquivos dentro dele se perdem, sem volta.")) { return }
    Resultado (Shell-Do "pm clear $($x.Pacote)") "Dados de $($x.Nome) apagados."
}

function Desinstalar-App {
    $x = App-Escolhido
    if (-not $x -or -not (Pode-Mexer $x)) { return }
    if (-not (Confirmar "Desinstalar $($x.Nome)? Os dados dele no celular são apagados.")) { return }
    $r = Shell-Do "pm uninstall $($x.Pacote)"
    if ($r -match 'Success') { $script:Ap.Apps = @($script:Ap.Apps | Where-Object { $_.Pacote -ne $x.Pacote }); Mostrar-Lista }
    Resultado $r "$($x.Nome) desinstalado."
}

function Faxina {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $script:Ap = @{ Aparelho = $a }
    $pacotes = @((Shell-Do 'pm list packages -3') -split "`n" | ForEach-Object { if ($_ -match '^package:([\w\.]+)') { $Matches[1] } })
    if (-not $pacotes.Count) { Avisar 'Não consegui ler a lista de apps.' 'Warning'; return }
    $desativados = @((Shell-Do 'pm list packages -3 -d') -split "`n" | ForEach-Object { if ($_ -match '^package:([\w\.]+)') { $Matches[1] } })
    $script:Ap.Diskstats = Shell-Do 'dumpsys diskstats'
    $tamanhos = Ler-Tamanhos $script:Ap.Diskstats
    $uso = Ler-Uso (Shell-Do 'dumpsys usagestats | grep lastTimeUsed=')
    $nomes = Nomes-Dos-Apps $a $pacotes
    $script:Ap.Protegidos = Ler-Protegidos (Shell-Do 'settings get secure enabled_accessibility_services; settings get secure tts_default_synth; settings get secure default_input_method; cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME')
    $script:Ap.Apps = @($pacotes | ForEach-Object {
            [pscustomobject]@{ Pacote = $_; Nome = $nomes[$_]; Tamanho = [int64]$tamanhos[$_]; Uso = $uso[$_]; Desativado = ($desativados -contains $_) }
        })

    $s = Situacao $a
    $j = Nova-Janela 'Apps, permissões e faxina'
    $info = New-Object Windows.Forms.TextBox
    $info.ReadOnly = $true
    $info.Width = 440
    $info.AccessibleName = 'Situação do celular'
    $info.Text = "$($pacotes.Count) apps. Espaço livre: $($s.Livre). Bateria: $($s.Bateria)."
    $ordem = New-Object Windows.Forms.ComboBox
    $ordem.DropDownStyle = 'DropDownList'
    $ordem.Width = 440
    $ordem.AccessibleName = 'Ordenar por'
    [void]$ordem.Items.AddRange(@('Maiores primeiro', 'Nome', 'Parados há mais tempo'))
    $ordem.SelectedIndex = 0
    $lista = New-Object Windows.Forms.ListBox
    $lista.Width = 440
    $lista.Height = 260
    $lista.AccessibleName = 'Apps instalados por você'
    $script:Ap.Ordem = $ordem
    $script:Ap.Lista = $lista
    $grade = New-Object Windows.Forms.FlowLayoutPanel
    $grade.Width = 450
    $grade.AutoSize = $true
    $grade.MaximumSize = New-Object Drawing.Size(450, 0)
    foreach ($par in @(
            @('Deta&lhes', { Detalhes-App }), @('&Permissões', { Permissoes-App }),
            @('A&brir no celular', { Abrir-App }), @('&Forçar parar', { Parar-App }),
            @('&Segundo plano', { Segundo-Plano-App }), @('Desa&tivar ou reativar', { Desativar-App }),
            @('Apagar d&ados', { Apagar-Dados-App }), @('&Desinstalar', { Desinstalar-App }))) {
        $b = Novo-Botao $par[0]
        $b.Width = 216
        $b.Margin = '0,0,8,8'
        $b.Tag = $par[1]
        $b.Add_Click({ Fazer $this.FindForm() $this.Tag })
        $grade.Controls.Add($b)
    }
    $j.Controls[0].Controls.AddRange(@($info, $ordem, $lista, $grade))
    Mostrar-Lista
    $ordem.Add_SelectedIndexChanged({ Mostrar-Lista })
    [void]$j.ShowDialog()
}

function Limpar-Cache {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    if (-not (Confirmar 'Limpar o cache de todos os apps? Não apaga contas nem arquivos seus; os apps refazem o cache com o uso.')) { return }
    $antes = (Situacao $a).LivreBytes
    $r = Rodar @('-s', $a, 'shell', 'pm trim-caches 999999999999999')
    if (-not $r.Ok -or $r.Texto -match 'Exception') { Avisar "Não deu: $(Explicar $r.Texto)" 'Warning'; return }
    Start-Sleep -Seconds 3
    $s = Situacao $a
    Avisar "Cache limpo. Liberou $(Tamanho-Legivel ([Math]::Max(0, $s.LivreBytes - $antes))). Livre agora: $($s.Livre)."
}

function Diagnostico {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $script:Ap = @{ Aparelho = $a }
    $s = Situacao $a
    $mem = Shell-Do 'cat /proc/meminfo'
    $ram = 'desconhecida'
    if ($mem -match 'MemTotal:\s+(\d+)') {
        $total = [int64]$Matches[1] * 1024
        if ($mem -match 'MemAvailable:\s+(\d+)') { $ram = "$(Tamanho-Legivel ([int64]$Matches[1] * 1024)) livres de $(Tamanho-Legivel $total)" }
    }
    $disk = Shell-Do 'dumpsys diskstats'
    $tamanhos = Ler-Tamanhos $disk
    $cache = [int64]((Ler-Tamanhos $disk @('Cache Sizes')).Values | Measure-Object -Sum).Sum
    $blocos = (Shell-Do 'for p in $(pm list packages -3 | cut -d: -f2); do echo @@$p; dumpsys package $p | grep granted=true; done') -split '@@'
    $pacotes = @($blocos | ForEach-Object { ($_ -split "`n")[0].Trim() } | Where-Object { $_ })
    $nomes = Nomes-Dos-Apps $a $pacotes
    $sensiveis = foreach ($tipo in @(@('Câmera', 'CAMERA'), @('Microfone', 'RECORD_AUDIO'), @('Localização', 'ACCESS_FINE_LOCATION'), @('SMS', 'READ_SMS'), @('Contatos', 'READ_CONTACTS'))) {
        $quem = @($blocos | Where-Object { $_ -match "permission\.$($tipo[1]): granted=true" } | ForEach-Object { $nomes[($_ -split "`n")[0].Trim()] } | Sort-Object)
        "$($tipo[0]) ($($quem.Count)): $($quem -join ', ')"
    }
    $maiores = $tamanhos.GetEnumerator() | Where-Object { $pacotes -contains $_.Key } | Sort-Object Value -Descending | Select-Object -First 10 |
        ForEach-Object { "$($nomes[$_.Key]): $(Tamanho-Legivel $_.Value)" }
    $erros = @(Contar-Erros (Shell-Do 'logcat -b crash -d -t 500'))
    if (-not $erros.Count) { $erros = @('Nenhum registrado.') }
    $linhas = @(
        "Diagnóstico de $(Get-Date -Format 'dd/MM/yyyy HH:mm')", '',
        "Modelo: $((Shell-Do 'getprop ro.product.model').Trim()). Android $((Shell-Do 'getprop ro.build.version.release').Trim()).",
        "Ligado há: $((Shell-Do 'uptime') -replace '.*up\s+', '' -replace ',\s+\d+ users?.*', '')",
        "Bateria: $($s.Bateria), saúde $($s.Saude), $($s.Temperatura).",
        "Memória: $ram.",
        "Armazenamento livre: $($s.Livre). Cache somado: $(Tamanho-Legivel $cache).", '',
        'Dez maiores apps:') + $maiores + @('', 'Quem tem permissão sensível:') + $sensiveis +
        @('', 'Serviços de acessibilidade ligados (confira se conhece todos):', ((Shell-Do 'settings get secure enabled_accessibility_services').Trim() -replace '^(null)?$', 'Nenhum ligado agora.').Replace(':', "`n"),
        '', 'Travamentos registrados por app:') + $erros
    $pasta = 'D:\Poco'
    [void][IO.Directory]::CreateDirectory($pasta)
    $arquivo = "$pasta\diagnostico-$(Get-Date -Format 'yyyy-MM-dd-HHmm').txt"
    [IO.File]::WriteAllLines($arquivo, [string[]]$linhas, (New-Object Text.UTF8Encoding $true))
    Abrir-Relatorio $arquivo
}

# ---------- Ajustes, desfazer e peças comuns ----------

$Raiz = 'D:\Poco'
$TalkBack = 'com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService'
$Opcoes = [ordered]@{
    BackupAuto     = 'Copiar fotos e vídeos novos para o D sozinho'
    CaixaAuto      = 'Mandar sozinho o que cair na caixa de entrada'
    SincronizarAuto = 'Sincronizar sozinho a pasta Sincronizar'
    InstalarAuto   = 'Instalar sozinho versões novas dos meus apps'
    AvisoBateria   = 'Avisar no PC bateria fraca ou carregada'
    AlertaApps     = 'Avisar app novo ou permissão nova no celular'
    HistoricoSaude = 'Guardar histórico de bateria, espaço e temperatura'
    ResumoAoAbrir  = 'Falar um resumo do celular ao abrir'
    AvisarConexao  = 'Falar quando o celular conectar, com a bateria'
    AlertaArmazenamento = 'Avisar no PC quando o celular estiver quase cheio'
    Atalhos        = 'Teclas do Windows: Ctrl+Alt+T TalkBack, Ctrl+Alt+A achar celular, Ctrl+Alt+O app aberto'
    DuploCliqueApk = 'Duplo clique num APK do PC instala no celular'
    FalarAvisos    = 'Falar no PC as notificações do celular, com o texto em voz alta'
    SemSom         = 'Desligar os sons do programa'
}

function Ler-Json([string]$arquivo) {
    if (-not (Test-Path -LiteralPath $arquivo)) { return $null }
    try { return (Get-Content -LiteralPath $arquivo -Raw -Encoding UTF8 | ConvertFrom-Json) } catch { return $null }
}

# Tudo começa desligado.
function Ler-Ajustes {
    $salvo = Ler-Json "$Base\ajustes.json"
    $a = [ordered]@{}
    foreach ($k in $Opcoes.Keys) { $a[$k] = [bool]($salvo -and $salvo.$k) }
    return $a
}

function Anotar-Desfazer([string]$aparelho, [string]$descricao, [string]$comando) {
    $linha = @{ quando = (Get-Date -Format 'dd/MM HH:mm'); descricao = $descricao; comando = $comando } | ConvertTo-Json -Compress
    Add-Content -LiteralPath "$Base\desfazer.txt" $linha -Encoding UTF8
}

function Sh([string]$a, [string]$comando) { return (Rodar @('-s', $a, 'shell', $comando)).Texto }

function Bloqueado([string]$r) { return $r -match 'SecurityException|not allowed|Operation not permitted|Permission denial' }

$MsgBloqueio = "O HyperOS bloqueou. Nas opções do desenvolvedor, ligue 'Depuração USB (Configurações de segurança)' e tente de novo."

# Muda uma configuração guardando o valor de antes. Devolve o erro, ou nada.
function Definir-Config([string]$a, [string]$espaco, [string]$chave, [string]$valor, [string]$descricao) {
    $antes = (Sh $a "settings get $espaco $chave").Trim()
    if ($antes -eq $valor) { return }
    $cmd = if ($valor -eq '' -or $valor -eq 'null') { "settings delete $espaco $chave" } else { "settings put $espaco $chave $(Aspas $valor)" }
    $r = Sh $a $cmd
    if (Bloqueado $r) { return $MsgBloqueio }
    $volta = if ($antes -eq '' -or $antes -eq 'null') { "settings delete $espaco $chave" } else { "settings put $espaco $chave $(Aspas $antes)" }
    if ($descricao) { Anotar-Desfazer $a $descricao $volta }
}

# Lista de serviços de acessibilidade com o TalkBack posto ou tirado.
function Servicos-Com([string]$atual, [bool]$ligar, [string]$talkback) {
    $lista = @($atual.Trim() -split ':' | Where-Object { $_ -and $_ -ne 'null' -and $_ -notmatch 'talkback' })
    if ($ligar) { $lista = @($talkback) + $lista }
    return $lista -join ':'
}

function Talkback-Ligado([string]$a) { return (Sh $a 'settings get secure enabled_accessibility_services') -match 'talkback' }

function Definir-Talkback([string]$a, [bool]$ligar) {
    $atual = (Sh $a 'settings get secure enabled_accessibility_services').Trim()
    $guardado = "$Base\talkback.txt"
    if ($atual -match '(^|:)([^:]*talkback[^:]*)') { Set-Content -LiteralPath $guardado $Matches[2] }
    $componente = if (Test-Path -LiteralPath $guardado) { (Get-Content -LiteralPath $guardado -TotalCount 1).Trim() } else { $TalkBack }
    $erro = Definir-Config $a 'secure' 'enabled_accessibility_services' (Servicos-Com $atual $ligar $componente) ''
    if ($erro) { return $erro }
    if ($ligar) { [void](Sh $a 'settings put secure accessibility_enabled 1') }
    Start-Sleep -Milliseconds 800
    if ((Talkback-Ligado $a) -ne $ligar) { return 'O celular não aceitou a mudança no TalkBack.' }
}

function Definir-Anuncios([string]$a, [bool]$bloquear) {
    $guardado = "$Base\dns.txt"
    if ($bloquear) {
        $modo = (Sh $a 'settings get global private_dns_mode').Trim()
        $nome = (Sh $a 'settings get global private_dns_specifier').Trim()
        if ($nome -ne 'dns.adguard-dns.com') { Set-Content -LiteralPath $guardado @($modo, $nome) }
        $e = Definir-Config $a 'global' 'private_dns_specifier' 'dns.adguard-dns.com' ''
        if (-not $e) { $e = Definir-Config $a 'global' 'private_dns_mode' 'hostname' '' }
        return $e
    }
    $v = @('opportunistic', 'null')
    if (Test-Path -LiteralPath $guardado) { $v = @(Get-Content -LiteralPath $guardado) }
    $e = Definir-Config $a 'global' 'private_dns_specifier' $v[1] ''
    if (-not $e) { $e = Definir-Config $a 'global' 'private_dns_mode' $(if ($v[0] -eq 'null') { 'opportunistic' } else { $v[0] }) '' }
    return $e
}

function Ler-Volume([string]$texto) {
    if ($texto -match 'volume is (\d+) in range \[(\d+)\.\.(\d+)\]') { return @([int]$Matches[1], [int]$Matches[3]) }
    return $null
}

function Ler-Notificacoes([string]$texto) {
    $vistas = @{}
    foreach ($bloco in ($texto -split 'NotificationRecord\(' | Select-Object -Skip 1)) {
        if ($bloco -notmatch 'pkg=([\w\.]+)') { continue }
        $pacote = $Matches[1]
        $titulo = if ($bloco -match '(?m)android\.title=\w+ \((.*)\)\s*$') { $Matches[1] } else { '' }
        $corpo = if ($bloco -match '(?m)android\.text=\w+ \((.*)\)\s*$') { $Matches[1] } else { '' }
        if (-not $titulo -and -not $corpo) { continue }
        $chave = "$pacote|$titulo|$corpo"
        if ($vistas[$chave]) { continue }
        $vistas[$chave] = $true
        [pscustomobject]@{ Pacote = $pacote; Titulo = $titulo; Texto = $corpo }
    }
}

# Minutos de uso de hoje, da saída de: dumpsys usagestats
function Ler-TempoDeTela([string]$texto) {
    $mapa = @{}
    $i = $texto.IndexOf('In-memory daily stats')
    if ($i -lt 0) { return $mapa }
    $f = $texto.IndexOf('In-memory weekly stats', $i)
    $parte = if ($f -gt $i) { $texto.Substring($i, $f - $i) } else { $texto.Substring($i) }
    foreach ($m in [regex]::Matches($parte, 'package=([\w\.]+) totalTime(?:Used|InForeground)="?([\d:]+)')) {
        $n = @($m.Groups[2].Value -split ':' | ForEach-Object { [int]$_ })
        $seg = 0
        foreach ($x in $n) { $seg = $seg * 60 + $x }
        if ($seg -ge 60 -and $seg -gt $mapa[$m.Groups[1].Value] * 60) { $mapa[$m.Groups[1].Value] = [int][Math]::Floor($seg / 60) }
    }
    return $mapa
}

function Pacotes-Do-Usuario([string]$a) {
    return @((Sh $a 'pm list packages -3') -split "`n" | ForEach-Object { if ($_ -match '^package:([\w\.]+)') { $Matches[1] } })
}

# ---------- Arquivos ----------

function Listar-Novos([string]$a, [string[]]$remotas, [string]$filtro = '') {
    $onde = ($remotas | ForEach-Object { Aspas $_ }) -join ' '
    $lista = Sh $a "find $onde -type f ! -path '*/.*' $filtro -exec stat -c '%s|%n' {} + 2>/dev/null"
    return @(Ler-Arquivos $lista)
}

function Falta-No-PC($f) {
    $l = Caminho-Local $f.Caminho $Raiz
    return -not (Test-Path -LiteralPath $l) -or (Get-Item -LiteralPath $l -Force).Length -ne $f.Tamanho
}

function Puxar-Um([string]$a, $f, [string]$l) {
    if ($f.Tamanho -lt 50MB -or $env:POCO_TESTE) { return (Rodar @('-s', $a, 'pull', '-a', $f.Caminho, $l)).Ok }
    $p = Start-Process $Adb "-s $a pull -a `"$($f.Caminho)`" `"$l`"" -WindowStyle Hidden -PassThru
    while (-not $p.HasExited) {
        if (Test-Path -LiteralPath $l) { Bipar-Progresso ((Get-Item -LiteralPath $l -Force).Length / $f.Tamanho) }
        [Windows.Forms.Application]::DoEvents()
        Start-Sleep -Milliseconds 200
    }
    return (Test-Path -LiteralPath $l) -and (Get-Item -LiteralPath $l -Force).Length -eq $f.Tamanho
}

function Puxar([string]$a, $itens) {
    $n = 0; $ok = 0
    foreach ($f in $itens) {
        $n++
        Titulo "Trazendo $n de $(@($itens).Count)"
        if (@($itens).Count -gt 3) { Bipar-Progresso ($n / @($itens).Count) }
        $l = Caminho-Local $f.Caminho $Raiz
        try {
            [void][IO.Directory]::CreateDirectory((Split-Path $l))
            if (Puxar-Um $a $f $l) { $ok++ }
        }
        catch { }
    }
    Titulo 'Poco Wifi'
    return $ok
}

# O que ocupa o armazenamento, num texto pronto para colar para o assistente.
function Relatorio-Do-Armazenamento {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    Titulo 'Lendo o armazenamento, pode demorar um pouco'
    $arquivos = @(foreach ($l in ((Sh $a "find /sdcard -type f -exec stat -c '%s|%Y|%n' {} + 2>/dev/null") -split "`n")) {
        if ($l.TrimEnd("`r") -match '^(\d+)\|(\d+)\|/sdcard/(.+)$') {
            [pscustomobject]@{ Tamanho = [int64]$Matches[1]; Dia = ([DateTime]'1970-01-01').AddSeconds([int64]$Matches[2]).ToString('dd/MM/yyyy'); Caminho = $Matches[3] }
        }
    })
    if (-not $arquivos.Count) { Titulo 'Poco Wifi'; Avisar 'Não consegui ler os arquivos do celular.' 'Warning'; return }
    $linha = { "$(Tamanho-Legivel $_.Tamanho), $($_.Dia): $($_.Caminho)" }
    $pastas = @($arquivos | Group-Object { if ($_.Caminho -match '^((Android/(data|media|obb)/)?[^/]+)/') { $Matches[1] } else { '(solto na raiz)' } } |
        ForEach-Object { [pscustomobject]@{ Nome = $_.Name; Quantos = $_.Count; Tamanho = [int64]($_.Group | Measure-Object Tamanho -Sum).Sum } } |
        Sort-Object Tamanho -Descending | Select-Object -First 20 | ForEach-Object { "$($_.Nome): $(Tamanho-Legivel $_.Tamanho), $($_.Quantos) arquivos" })
    $apks = @($arquivos | Where-Object { $_.Caminho -match '\.(apk|apks|apkm|xapk)$' } | Sort-Object Tamanho -Descending)
    $maiores = @($arquivos | Sort-Object Tamanho -Descending | Select-Object -First 30 | ForEach-Object $linha)
    $caches = Ler-Tamanhos (Sh $a 'dumpsys diskstats') @('Cache Sizes')
    $comCache = @($caches.GetEnumerator() | Sort-Object Value -Descending | Select-Object -First 15 | ForEach-Object { "$($_.Key): $(Tamanho-Legivel $_.Value)" })
    $texto = @(
        "Armazenamento do celular em $(Get-Date -Format 'dd/MM/yyyy HH:mm')",
        "Livre: $((Situacao $a).Livre). Arquivos: $($arquivos.Count), $(Tamanho-Legivel ([int64]($arquivos | Measure-Object Tamanho -Sum).Sum)).",
        "Cache somado dos apps: $(Tamanho-Legivel ([int64]($caches.Values | Measure-Object -Sum).Sum)).", '',
        'Maiores pastas:') + $pastas + @('', "APKs guardados ($($apks.Count), $(Tamanho-Legivel ([int64]($apks | Measure-Object Tamanho -Sum).Sum))):") +
        @($apks | Select-Object -First 100 | ForEach-Object $linha) + @('', 'Trinta maiores arquivos:') + $maiores + @('', 'Apps com mais cache:') + $comCache
    Titulo 'Poco Wifi'
    $pasta = 'D:\Poco'
    [void][IO.Directory]::CreateDirectory($pasta)
    $arquivo = "$pasta\armazenamento-$(Get-Date -Format 'yyyy-MM-dd-HHmm').txt"
    [IO.File]::WriteAllLines($arquivo, [string[]]$texto, (New-Object Text.UTF8Encoding $true))
    Abrir-Relatorio $arquivo
    Avisar 'Relatório copiado. É só colar na conversa. Ele tem nomes de arquivos: apague o que não quiser mostrar.'
}

# Cada parte: título, comando do celular e máximo de linhas. Só leitura, nada muda no aparelho.
$PartesDoRaioX = @(
    @('Aparelho e versões', 'getprop', 1500),
    @('Há quanto tempo ligado', 'uptime; cat /proc/meminfo; df -h', 120),
    @('Bateria agora', 'dumpsys battery', 80),
    @('Gasto de bateria desde a carga', 'dumpsys batterystats --charged', 25000),
    @('Internet por app', 'dumpsys netstats detail --uid', 60000),
    @('Economia de energia', 'dumpsys deviceidle', 300),
    @('Quem segura o celular acordado', 'dumpsys power', 400),
    @('Alarmes que acordam', 'dumpsys alarm', 900),
    @('Tarefas agendadas', 'dumpsys jobscheduler', 900),
    @('Processador', 'dumpsys cpuinfo; top -b -n 1 -m 30', 150),
    @('Temperatura', 'dumpsys thermalservice', 150),
    @('Memória RAM', 'dumpsys meminfo', 600),
    @('Processos', 'ps -A -o PID,USER,RSS,TIME,NAME', 900),
    @('Armazenamento', 'dumpsys diskstats', 60),
    @('Apps instalados', 'pm list packages -f -U -i', 900),
    @('Apps desligados', 'pm list packages -d', 200),
    @('Uso dos apps', 'dumpsys usagestats', 1500),
    @('Rede', 'dumpsys connectivity', 300),
    @('Wi-Fi', 'dumpsys wifi', 250),
    @('Sinal do chip', 'dumpsys telephony.registry', 150),
    @('Acessibilidade', 'dumpsys accessibility', 250),
    @('Ajustes globais', 'settings list global', 500),
    @('Ajustes seguros', 'settings list secure', 500),
    @('Ajustes do sistema', 'settings list system', 500),
    @('Travamentos', 'logcat -b crash -d -t 600', 600),
    @('Erros recentes', "logcat -d -t 4000 '*:E'", 4000),
    @('Registro de falhas do Android', 'dumpsys dropbox', 300))

function Raio-X {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    if (-not (Confirmar 'Gerar o raio X do celular? Leva alguns minutos. O arquivo tem dados pessoais, como nomes de apps, redes Wi-Fi e números de identificação.')) { return }
    $completo = Confirmar 'Incluir também o relatório de bugs do Android? É o mais completo que existe, mas demora, fica grande e traz ainda mais dados pessoais.'
    $pasta = "D:\Poco\raiox\$(Get-Date -Format 'yyyy-MM-dd-HHmm')"
    [void][IO.Directory]::CreateDirectory($pasta)
    $linhas = New-Object Collections.Generic.List[string]
    $linhas.Add("Raio X do celular em $(Get-Date -Format 'dd/MM/yyyy HH:mm')")
    $n = 0
    foreach ($parte in $PartesDoRaioX) {
        $n++
        Titulo "Raio X: parte $n de $($PartesDoRaioX.Count), $($parte[0])"
        $linhas.Add(''); $linhas.Add("===== $($parte[0]) ($($parte[1])) =====")
        $linhas.Add((Sh $a "{ $($parte[1]); } 2>&1 | head -n $($parte[2])"))
    }
    $texto = "$pasta\raio-x.txt"
    [IO.File]::WriteAllLines($texto, $linhas, (New-Object Text.UTF8Encoding $true))
    if ($completo) {
        Titulo 'Raio X: relatório de bugs, pode levar vários minutos'
        if (-not (Rodar @('-s', $a, 'bugreport', "$pasta\relatorio-de-bugs.zip")).Ok) { Falar 'O relatório de bugs falhou. O resto está pronto.' }
    }
    $zip = "$pasta\raio-x.zip"
    Compress-Archive -LiteralPath $texto -DestinationPath $zip -Force
    # O arquivo fica copiado: é só colar na conversa.
    $copiados = New-Object Collections.Specialized.StringCollection
    [void]$copiados.Add($zip)
    [Windows.Forms.Clipboard]::SetFileDropList($copiados)
    Titulo 'Poco Wifi'
    Start-Process explorer.exe "/select,`"$zip`""
    Falar 'Raio X pronto e copiado. Cole na conversa.'
}

function Liberar-Espaco {
    $dias = Perguntar 'Passar para o D as fotos e vídeos com mais de quantos dias? Digite o número, por exemplo 90.'
    if ($dias -notmatch '^\d+$' -or [int]$dias -lt 1) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $velhos = Listar-Novos $a @('/sdcard/DCIM') "-mtime +$dias"
    if (-not $velhos.Count) { Avisar "Não há fotos ou vídeos com mais de $dias dias."; return }
    $total = [int64]($velhos | Measure-Object Tamanho -Sum).Sum
    if (-not (Confirmar "$($velhos.Count) arquivos, $(Tamanho-Legivel $total). Copiar para $Raiz e conferir cada um? Nada é apagado ainda.")) { return }
    [void](Puxar $a @($velhos | Where-Object { Falta-No-PC $_ }))
    $conferidos = @()
    $n = 0
    foreach ($f in $velhos) {
        $n++
        Titulo "Conferindo $n de $($velhos.Count)"
        $l = Caminho-Local $f.Caminho $Raiz
        if (-not (Test-Path -LiteralPath $l)) { continue }
        $la = (Sh $a "md5sum $(Aspas $f.Caminho)") -split '\s+' | Select-Object -First 1
        if ($la -and (Get-FileHash -LiteralPath $l -Algorithm MD5).Hash -eq $la) { $conferidos += $f }
    }
    Titulo 'Poco Wifi'
    if (-not $conferidos.Count) { Avisar 'Nenhuma cópia passou na conferência. Nada foi apagado.' 'Warning'; return }
    if (-not (Confirmar "$($conferidos.Count) de $($velhos.Count) cópias conferidas. Apagar essas do celular? Elas continuam em $Raiz.")) { return }
    foreach ($f in $conferidos) { [void](Sh $a "rm $(Aspas $f.Caminho)") }
    Avisar "Apagados do celular: $($conferidos.Count)."
}

function Caixa-De-Entrada {
    $p = "$Raiz\CaixaDeEntrada"
    [void][IO.Directory]::CreateDirectory($p)
    if (-not (Ler-Ajustes).CaixaAuto) { Avisar 'Coloque arquivos nesta pasta. Para irem sozinhos, ligue a opção nos Ajustes.' }
    Start-Process explorer.exe $p
}

function Mandar-Caixa([string]$a) {
    $p = "$Raiz\CaixaDeEntrada"
    if (-not (Test-Path -LiteralPath $p)) { return 0 }
    $itens = @(Get-ChildItem -LiteralPath $p | Where-Object { $_.Name -ne 'Enviados' })
    $n = 0
    foreach ($i in $itens) {
        if (-not (Rodar @('-s', $a, 'push', $i.FullName, $Destino)).Ok) { continue }
        [void][IO.Directory]::CreateDirectory("$p\Enviados")
        Move-Item -LiteralPath $i.FullName -Destination "$p\Enviados" -Force
        $n++
    }
    return $n
}

function Mandar-Toque {
    $f = @(Escolher-Arquivos 'Áudio para virar toque ou alarme' 'Áudio|*.mp3;*.ogg;*.wav;*.m4a')
    if (-not $f.Count) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    foreach ($x in $f) {
        [void](Rodar @('-s', $a, 'push', $x, '/sdcard/Ringtones/'))
        [void](Rodar @('-s', $a, 'push', $x, '/sdcard/Alarms/'))
    }
    [void](Sh $a 'am start -a android.settings.SOUND_SETTINGS')
    Avisar 'Enviado. No celular abri os ajustes de som: escolha o novo toque ali.'
}

# ---------- Guardar e devolver apps ----------

function Guardar-Apk([string]$a, [string]$pacote) {
    $caminhos = @((Sh $a "pm path $pacote") -split "`n" | ForEach-Object { if ($_ -match '^package:(.+?)\s*$') { $Matches[1] } })
    if (-not $caminhos.Count) { return $false }
    $v = if ((Sh $a "dumpsys package $pacote | grep versionName") -match 'versionName=([\w\.\-]+)') { $Matches[1] } else { 'sem-versao' }
    $pasta = "$Raiz\apks\$pacote\$v"
    [void][IO.Directory]::CreateDirectory($pasta)
    $ok = $true
    foreach ($c in $caminhos) { if (-not (Rodar @('-s', $a, 'pull', $c, "$pasta\$(($c -split '/')[-1])")).Ok) { $ok = $false } }
    return $ok
}

function Guardar-Apks([string]$a, [string[]]$pacotes) {
    $n = 0; $ok = 0
    foreach ($p in $pacotes) {
        $n++
        Titulo "Guardando app $n de $($pacotes.Count)"
        if (Guardar-Apk $a $p) { $ok++ }
    }
    Titulo 'Poco Wifi'
    return $ok
}

function Guardar-Meus-Apks {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $todos = Pacotes-Do-Usuario $a
    $meus = @($todos | Where-Object { $_ -like 'br.*' -or $_ -like 'app.kendra*' })
    if (Confirmar "Guardar os APKs de TODOS os $($todos.Count) apps? Em Não, guardo só os $($meus.Count) apps br e Kendra.") { $meus = $todos }
    Avisar "Guardados: $(Guardar-Apks $a $meus) em $Raiz\apks."
}

function Instalar-Guardado([string]$a, [string]$pasta) {
    $apks = @(Get-ChildItem -LiteralPath $pasta -Filter *.apk | ForEach-Object { $_.FullName })
    if (-not $apks.Count) { return 'A pasta não tem APK.' }
    $verbo = if ($apks.Count -gt 1) { 'install-multiple' } else { 'install' }
    $r = Rodar (@('-s', $a, $verbo, '-r') + $apks)
    if ($r.Texto -notmatch 'Success') { return (Explicar $r.Texto) }
}

# Todo relatório na tela já sai copiado, pronto para colar.
function Copiar-Relatorio([string]$texto) {
    if (-not $texto) { return }
    try { [Windows.Forms.Clipboard]::SetText($texto) } catch { Falar 'Não consegui copiar.' }
}

function Abrir-Relatorio([string]$arquivo) {
    Copiar-Relatorio ([IO.File]::ReadAllText($arquivo, [Text.Encoding]::UTF8))
    Start-Process notepad.exe "`"$arquivo`""
}

# Escolha numa lista; devolve o índice, ou -1. Lista só de leitura (botão Fechar) é copiada.
function Escolher-Item([string]$titulo, [string[]]$itens, [string]$botao = 'OK', [string]$copia = '') {
    if ($botao -eq 'Fechar') {
        if (-not $copia) { $copia = (@($titulo) + $itens) -join "`r`n" }
        Copiar-Relatorio $copia
        $titulo = "$titulo. Copiado"
    }
    $j = Nova-Janela $titulo
    $lista = New-Object Windows.Forms.ListBox
    $lista.AccessibleName = $titulo
    $lista.Width = 460
    $lista.Height = 300
    $lista.HorizontalScrollbar = $true
    foreach ($i in $itens) { [void]$lista.Items.Add($i) }
    if ($itens.Count) { $lista.SelectedIndex = 0 }
    $ok = Novo-Botao $botao
    $ok.DialogResult = 'OK'
    $j.AcceptButton = $ok
    $j.Controls[0].Controls.AddRange(@($lista, $ok))
    if ($j.ShowDialog() -ne 'OK') { return -1 }
    return $lista.SelectedIndex
}

function Instalar-Versao-Guardada {
    $pastas = @(Get-ChildItem "$Raiz\apks\*\*" -Directory -ErrorAction SilentlyContinue)
    if (-not $pastas.Count) { Avisar 'Ainda não há APKs guardados.'; return }
    $i = Escolher-Item 'Qual versão instalar' @($pastas | ForEach-Object { "$($_.Parent.Name), versão $($_.Name)" }) 'Instalar'
    if ($i -lt 0) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $e = Instalar-Guardado $a $pastas[$i].FullName
    if ($e) { Avisar $e 'Warning' } else { Avisar 'Instalado.' }
}

function Salvar-Tudo {
    if (-not (Confirmar "Salvar em $Raiz as fotos, vídeos, downloads, músicas, documentos, WhatsApp, os APKs e a ficha do aparelho? Pode demorar bastante.")) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $remotas = @($Pastas | ForEach-Object { $_[1] })
    $novos = @(Listar-Novos $a $remotas | Where-Object { Falta-No-PC $_ })
    $f = Puxar $a $novos
    $k = Guardar-Apks $a (Pacotes-Do-Usuario $a)
    [void](Gravar-Ficha $a)
    Avisar "Pronto. Arquivos novos: $f de $($novos.Count). Apps guardados: $k. Contas, conversas internas e configurações de app não saem por aqui: faça também o backup do próprio app e da conta."
}

function Devolver-Tudo {
    if (-not (Confirmar "Mandar para este celular os arquivos de $Raiz e instalar os APKs guardados que faltam nele?")) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $n = 0
    foreach ($d in 'DCIM', 'Pictures', 'Download', 'Music', 'Recordings', 'Documents') {
        if (Test-Path -LiteralPath "$Raiz\$d") { Titulo "Mandando $d"; if ((Rodar @('-s', $a, 'push', "$Raiz\$d", '/sdcard/')).Ok) { $n++ } }
    }
    $tem = Pacotes-Do-Usuario $a
    $k = 0
    foreach ($p in @(Get-ChildItem "$Raiz\apks" -Directory -ErrorAction SilentlyContinue)) {
        if ($tem -contains $p.Name) { continue }
        $v = Get-ChildItem -LiteralPath $p.FullName -Directory | Sort-Object LastWriteTime | Select-Object -Last 1
        Titulo "Instalando $($p.Name)"
        if ($v -and -not (Instalar-Guardado $a $v.FullName)) { $k++ }
    }
    Titulo 'Poco Wifi'
    Avisar "Pastas enviadas: $n. Apps instalados: $k."
}

function Testar-App {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $meus = @(Pacotes-Do-Usuario $a | Where-Object { $_ -like 'br.*' -or $_ -like 'app.kendra*' })
    if (-not $meus.Count) { Avisar 'Não achei apps br no celular.'; return }
    $nomes = Nomes-Dos-Apps $a $meus
    $i = Escolher-Item 'Qual app testar' @($meus | ForEach-Object { $nomes[$_] }) 'Testar'
    if ($i -lt 0) { return }
    $p = $meus[$i]
    $inicio = (Sh $a "date '+%m-%d %H:%M:%S.000'").Trim()
    [void](Sh $a "am force-stop $p")
    [void](Sh $a "monkey -p $p -c android.intent.category.LAUNCHER 1")
    Start-Sleep -Seconds 12
    $log = Sh $a "logcat -b crash -d -T $(Aspas $inicio)"
    if ($log -match [regex]::Escape("Process: $p")) {
        $t = Filtrar-Log $log
        [Windows.Forms.Clipboard]::SetText($t)
        Avisar "$($nomes[$p]) TRAVOU ao abrir: $(Resumo-Erro $log)`n`nO motivo completo está na área de transferência." 'Warning'
    }
    elseif ((Sh $a "pidof $p").Trim()) { Avisar "$($nomes[$p]) abriu e continua rodando depois de 12 segundos." }
    else { Avisar "$($nomes[$p]) fechou sozinho, sem registro de travamento." 'Warning' }
}

# ---------- Celular ----------

function Alternar-Talkback {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $ligar = -not (Talkback-Ligado $a)
    if (-not $ligar -and -not (Confirmar 'DESLIGAR o TalkBack do celular? Para religar, use este mesmo botão no computador.')) { return }
    $e = Definir-Talkback $a $ligar
    if ($e) { Avisar $e 'Warning' } else { Avisar "TalkBack $(if ($ligar) { 'ligado' } else { 'desligado' })." }
}

function Alternar-Anuncios {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $bloqueando = (Sh $a 'settings get global private_dns_specifier') -match 'adguard' -and (Sh $a 'settings get global private_dns_mode') -match 'hostname'
    if (-not $bloqueando -and -not (Confirmar 'Bloquear anúncios? O celular passa a consultar endereços no serviço AdGuard, que vê quais sites são procurados.')) { return }
    $e = Definir-Anuncios $a (-not $bloqueando)
    if ($e) { Avisar $e 'Warning' } else { Avisar $(if ($bloqueando) { 'Bloqueio de anúncios desligado.' } else { 'Bloqueio de anúncios ligado.' }) }
}

function Ver-Notificacoes {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $n = @(Ler-Notificacoes (Sh $a 'dumpsys notification --noredact'))
    if (-not $n.Count) { Avisar 'Nenhuma notificação com texto.'; return }
    $nomes = Nomes-Dos-Apps $a @($n | ForEach-Object { $_.Pacote } | Select-Object -Unique)
    $i = Escolher-Item "Notificações: $($n.Count). Enter copia" @($n | ForEach-Object { "$($nomes[$_.Pacote]). $($_.Titulo). $($_.Texto)" }) 'Copiar'
    if ($i -lt 0) { return }
    [Windows.Forms.Clipboard]::SetText("$($n[$i].Titulo)`n$($n[$i].Texto)".Trim())
    Avisar 'Notificação copiada.'
}

function Achar-Celular {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    [void](Sh $a 'cmd media_session volume --stream 4 --set 15')
    $r = Sh $a "am start -a android.intent.action.SET_TIMER --ei android.intent.extra.alarm.LENGTH 1 --ez android.intent.extra.alarm.SKIP_UI true --es android.intent.extra.alarm.MESSAGE 'Achar o celular'"
    if ($r -match 'Error') { Avisar "Não deu: $r" 'Warning' } else { Avisar 'O celular vai tocar o alarme do temporizador. Pare no próprio aparelho.' }
}

function Criar-Alarme {
    $h = Perguntar 'Alarme: digite a hora, por exemplo 7:30.'
    if ($h -notmatch '^([01]?\d|2[0-3])[:h]([0-5]\d)$') { if ($h) { Avisar 'Escreva assim: 7:30.' }; return }
    $hora = [int]$Matches[1]; $min = [int]$Matches[2]
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    [void](Sh $a "am start -a android.intent.action.SET_ALARM --ei android.intent.extra.alarm.HOUR $hora --ei android.intent.extra.alarm.MINUTES $min --ez android.intent.extra.alarm.SKIP_UI true")
    Avisar ('Alarme pedido para {0}:{1:00}.' -f $hora, $min)
}

function Criar-Timer {
    $m = Perguntar 'Temporizador: quantos minutos?'
    if ($m -notmatch '^\d{1,3}$' -or [int]$m -lt 1) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    [void](Sh $a "am start -a android.intent.action.SET_TIMER --ei android.intent.extra.alarm.LENGTH $([int]$m * 60) --ez android.intent.extra.alarm.SKIP_UI true")
    Avisar "Temporizador de $m minutos ligado."
}

function Hora-De-Parar {
    $m = Perguntar 'Em quantos minutos o tempo de jogo acaba?'
    if ($m -notmatch '^\d{1,3}$' -or [int]$m -lt 1) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $s = [int]$m * 60
    [void](Sh $a "am start -a android.intent.action.SET_TIMER --ei android.intent.extra.alarm.LENGTH $s --ez android.intent.extra.alarm.SKIP_UI true --es android.intent.extra.alarm.MESSAGE 'Hora de parar'")
    # O apagar da tela fica agendado no próprio celular.
    [void](Sh $a (Comando-Codificado "nohup sh -c 'sleep $($s + 30); input keyevent 223' >/dev/null 2>&1 &"))
    Avisar "Combinado: em $m minutos o alarme toca, e 30 segundos depois a tela apaga. Reiniciar o celular cancela o apagar."
}

# Numa janela só: o número e o que fazer com ele.
function Ligar-Ou-Conversar {
    $j = Nova-Janela 'Enviar número para o celular'
    $rotulo = New-Object Windows.Forms.Label
    $rotulo.Text = 'Número com DDD. Ele abre no celular; a ligação ou a mensagem você faz lá.'
    $rotulo.AutoSize = $true
    $rotulo.MaximumSize = New-Object Drawing.Size(420, 0)
    $campo = New-Object Windows.Forms.TextBox
    $campo.Width = 420
    $campo.AccessibleName = $rotulo.Text
    $campo.Text = Numero-Copiado ([Windows.Forms.Clipboard]::GetText())
    $lista = New-Object Windows.Forms.ListBox
    $lista.AccessibleName = 'Contatos favoritos'
    $lista.Width = 420
    $lista.Height = 130
    $contatos = @(Ler-Lista "$Base\contatos.json")
    foreach ($c in $contatos) { [void]$lista.Items.Add("$($c.Nome), $($c.Numero)") }
    $lista.Tag = @{ Campo = $campo; Contatos = $contatos }
    $lista.Add_SelectedIndexChanged({ if ($this.SelectedIndex -ge 0) { $this.Tag.Campo.Text = $this.Tag.Contatos[$this.SelectedIndex].Numero } })
    $zap = Novo-Botao 'Conversar no &WhatsApp'
    $zap.DialogResult = 'Yes'
    $disc = Novo-Botao 'Abrir no &discador'
    $disc.DialogResult = 'No'
    $guarda = Novo-Botao '&Guardar como favorito'
    $guarda.DialogResult = 'Retry'
    $tira = Novo-Botao '&Remover o favorito escolhido'
    $tira.DialogResult = 'Abort'
    $nao = Novo-Botao '&Cancelar'
    $nao.DialogResult = 'Cancel'
    $j.CancelButton = $nao
    $j.Controls[0].Controls.AddRange(@($rotulo, $campo, $zap, $disc, $lista, $guarda, $tira, $nao))
    $j.ActiveControl = $campo
    $escolha = "$($j.ShowDialog())"
    if ($escolha -eq 'Abort') {
        $i = $lista.SelectedIndex
        if ($i -lt 0) { Avisar 'Escolha um favorito na lista primeiro.'; return }
        Guardar-Lista "$Base\contatos.json" @($contatos | Where-Object { $_ -ne $contatos[$i] })
        Avisar 'Favorito removido.'
        return
    }
    if ($escolha -notin 'Yes', 'No', 'Retry') { return }
    $n = $campo.Text -replace '\D', ''
    if ($n.Length -lt 8) { Avisar 'O número ficou curto. Digite com o DDD.' 'Warning'; return }
    if ($escolha -eq 'Retry') {
        $nome = Perguntar 'Nome desse contato'
        if (-not $nome) { return }
        Guardar-Lista "$Base\contatos.json" @(@($contatos | Where-Object { $_.Nome -ne $nome }) + [pscustomobject]@{ Nome = $nome; Numero = $n })
        Avisar "$nome guardado nos favoritos."
        return
    }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    [void](Sh $a (Comando-Numero $n ($escolha -eq 'Yes')))
    Avisar 'Aberto no celular.'
}

function Comando-Numero([string]$n, [bool]$zap) {
    if (-not $zap) { return "am start -a android.intent.action.DIAL -d tel:$n" }
    if ($n.Length -le 11) { $n = "55$n" }
    return "am start -a android.intent.action.VIEW -d https://wa.me/$n"
}

function Musica {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $script:Alvo = $a
    Abrir-Grupo 'Música' @(
        @('&Tocar ou pausar', { [void](Sh $script:Alvo 'input keyevent 85') }),
        @('&Próxima', { [void](Sh $script:Alvo 'input keyevent 87') }),
        @('&Anterior', { [void](Sh $script:Alvo 'input keyevent 88') }),
        @('Au&mentar volume', { [void](Sh $script:Alvo 'input keyevent 24') }),
        @('Ba&ixar volume', { [void](Sh $script:Alvo 'input keyevent 25') }))
}

function Ajustes-Rapidos {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $vol = Ler-Volume (Sh $a 'cmd media_session volume --stream 3 --get')
    $vel = (Sh $a 'settings get secure tts_default_rate').Trim()
    $tempo = (Sh $a 'settings get system screen_off_timeout').Trim()
    $j = Nova-Janela 'Ajustes rápidos'
    $campos = @{}
    foreach ($c in @(
            @('vol', "Volume de mídia, de 0 a $(if ($vol) { $vol[1] } else { 15 })", $(if ($vol) { "$($vol[0])" } else { '' })),
            @('brilho', 'Brilho de 1 a 100 (vazio não muda)', ''),
            @('tela', 'Minutos até a tela apagar', $(if ($tempo -match '^\d+$') { "$([int]([int64]$tempo / 60000))" } else { '' })),
            @('voz', 'Velocidade da voz em porcentagem, 100 é normal', $(if ($vel -match '^\d+$') { $vel } else { '100' })))) {
        $r = New-Object Windows.Forms.Label
        $r.Text = $c[1]; $r.AutoSize = $true
        $t = New-Object Windows.Forms.TextBox
        $t.Width = 420; $t.Text = $c[2]; $t.AccessibleName = $c[1]; $t.Tag = $c[2]
        $campos[$c[0]] = $t
        $j.Controls[0].Controls.AddRange(@($r, $t))
    }
    $marcas = @{}
    foreach ($c in @(
            @('dnd', 'Não perturbe', ((Sh $a 'settings get global zen_mode').Trim() -notin '0', 'null')),
            @('escuro', 'Modo escuro', ((Sh $a 'cmd uimode night') -match 'yes')),
            @('anima', 'Animações desligadas (celular mais ágil)', ((Sh $a 'settings get global window_animation_scale').Trim() -match '^0(\.0)?$')))) {
        $m = New-Object Windows.Forms.CheckBox
        $m.Text = $c[1]; $m.Width = 420; $m.Height = 30; $m.Checked = [bool]$c[2]; $m.Tag = [bool]$c[2]
        $marcas[$c[0]] = $m
        $j.Controls[0].Controls.Add($m)
    }
    $ok = Novo-Botao 'Aplicar'
    $ok.DialogResult = 'OK'
    $j.AcceptButton = $ok
    $j.Controls[0].Controls.Add($ok)
    if ($j.ShowDialog() -ne 'OK') { return }
    $erros = @()
    $mudou = { param($k) $campos[$k].Text -ne $campos[$k].Tag -and $campos[$k].Text -match '^\d+$' }
    if (& $mudou 'vol') { [void](Sh $a "cmd media_session volume --stream 3 --set $([int]$campos.vol.Text)") }
    if (& $mudou 'brilho') { $b = [Math]::Max(1, [Math]::Min(100, [int]$campos.brilho.Text)) / 100; [void](Sh $a "cmd display set-brightness $($b.ToString([Globalization.CultureInfo]::InvariantCulture))") }
    if (& $mudou 'tela') { $erros += Definir-Config $a 'system' 'screen_off_timeout' "$([int]$campos.tela.Text * 60000)" 'Tempo para a tela apagar' }
    if (& $mudou 'voz') { $erros += Definir-Config $a 'secure' 'tts_default_rate' "$([Math]::Max(50, [Math]::Min(400, [int]$campos.voz.Text)))" 'Velocidade da voz' }
    if ($marcas.dnd.Checked -ne $marcas.dnd.Tag) { [void](Sh $a "cmd notification set_dnd $(if ($marcas.dnd.Checked) { 'priority' } else { 'off' })") }
    if ($marcas.escuro.Checked -ne $marcas.escuro.Tag) { [void](Sh $a "cmd uimode night $(if ($marcas.escuro.Checked) { 'yes' } else { 'no' })") }
    if ($marcas.anima.Checked -ne $marcas.anima.Tag) {
        $v = if ($marcas.anima.Checked) { '0' } else { '1.0' }
        foreach ($k in 'window_animation_scale', 'transition_animation_scale', 'animator_duration_scale') { $erros += Definir-Config $a 'global' $k $v "Animação $k" }
    }
    $erros = @($erros | Where-Object { $_ } | Select-Object -Unique)
    if ($erros.Count) { Avisar ($erros -join "`n") 'Warning' } else { Avisar 'Ajustes aplicados.' }
}

function Modo-Noite {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $marca = "$Base\noite.txt"
    if (Test-Path -LiteralPath $marca) {
        $v = @(Get-Content -LiteralPath $marca)
        [void](Sh $a 'cmd notification set_dnd off')
        [void](Definir-Config $a 'system' 'screen_brightness_mode' $v[0] '')
        [void](Definir-Config $a 'system' 'screen_brightness' $v[1] '')
        Remove-Item -LiteralPath $marca
        Avisar 'Modo noite desligado.'
        return
    }
    $modo = (Sh $a 'settings get system screen_brightness_mode').Trim()
    $brilho = (Sh $a 'settings get system screen_brightness').Trim()
    $e = Definir-Config $a 'system' 'screen_brightness_mode' '0' ''
    if ($e) { Avisar $e 'Warning'; return }
    Set-Content -LiteralPath $marca @($modo, $brilho)
    [void](Sh $a 'cmd notification set_dnd priority')
    [void](Sh $a 'cmd display set-brightness 0.05')
    Avisar 'Modo noite ligado: não perturbe e brilho baixo. Aperte de novo para voltar.'
}

function Emprestar-Celular {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $opcoes = @('Desligar o TalkBack', 'Bloquear anúncios', 'Volume no meio', 'Bloquear bancos e lojas', 'Bloquear galeria, mensagens e redes sociais')
    $antes = @(Ler-Lista "$Base\emprestar.json")
    if (-not $antes.Count) { $antes = @($opcoes[0..3]) }
    $n = Marcar-Itens 'O que fazer antes de emprestar' $opcoes ([bool[]]@($opcoes | ForEach-Object { $antes -contains $_ })) 'Emprestar'
    if ($null -eq $n -or -not $n.Count) { return }
    Guardar-Lista "$Base\emprestar.json" @($n | ForEach-Object { $opcoes[$_] })
    # Os bloqueios vêm antes: mostram a lista dos apps para conferir, ainda com o TalkBack ligado.
    if ($n -contains 4) {
        $padrao = if ($n -contains 3) { { param($p) (Parece-Banco-Ou-Loja $p) -or (Parece-Particular $p) } } else { { param($p) Parece-Particular $p } }
        Bloquear-Apps "$Base\visita.json" $padrao 'Quais apps bloquear?'
    }
    elseif ($n -contains 3) { Bloquear-Apps }
    # Emprestar duas vezes sem pegar de volta não pode perder o estado original.
    $v = @('0', '', '0')
    if (Test-Path -LiteralPath "$Base\filha.txt") { $v = @(Get-Content -LiteralPath "$Base\filha.txt") + @('', '', '') }
    $erros = @()
    if ($n -contains 0) {
        if (Talkback-Ligado $a) { $v[0] = '1' }
        $erros += Definir-Talkback $a $false
    }
    if ($n -contains 1) {
        $ja = (Sh $a 'settings get global private_dns_specifier') -match 'adguard' -and (Sh $a 'settings get global private_dns_mode') -match 'hostname'
        if (-not $ja) { $v[2] = '1'; $erros += Definir-Anuncios $a $true }
    }
    if ($n -contains 2) {
        $vol = Ler-Volume (Sh $a 'cmd media_session volume --stream 3 --get')
        if ($vol) {
            if (-not $v[1]) { $v[1] = "$($vol[0])" }
            [void](Sh $a "cmd media_session volume --stream 3 --set $([int]($vol[1] / 2))")
        }
    }
    Set-Content -LiteralPath "$Base\filha.txt" @($v[0], $v[1], $v[2])
    $erros = @($erros | Where-Object { $_ })
    if ($erros.Count) { Avisar ($erros -join "`n") 'Warning' } else { Avisar 'Pronto para emprestar. Depois use Pegar de volta.' }
}

function Pegar-De-Volta {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    # Sem registro do empréstimo, o seguro é religar o TalkBack.
    $v = @('1', '', '0')
    if (Test-Path -LiteralPath "$Base\filha.txt") { $v = @(Get-Content -LiteralPath "$Base\filha.txt") + @('', '', '') }
    $erros = @()
    if ($v[0] -eq '1') { $erros += Definir-Talkback $a $true }
    if ($v[2] -eq '1') { $erros += Definir-Anuncios $a $false }
    if ($v[1]) { [void](Sh $a "cmd media_session volume --stream 3 --set $($v[1])") }
    $erros = @($erros | Where-Object { $_ })
    if (-not $erros.Count) { Remove-Item -LiteralPath "$Base\filha.txt" -Force -ErrorAction SilentlyContinue }
    if (@(Ler-Lista "$Base\bloqueados.json").Count) { Liberar-Apps }
    $presos = @(Mostrar-Escondidos $a)
    if ($presos.Count) { $erros += "Não consegui mostrar: $($presos -join ', ')" }
    if ($erros.Count) { Avisar ($erros -join "`n") 'Warning' } else { Avisar 'De volta como estava.' }
}

# ---------- Permissões, notificações, segundo plano e o que mudou ----------

$TiposDePermissao = [ordered]@{
    'Câmera'                = @('CAMERA')
    'Microfone'             = @('RECORD_AUDIO')
    'Localização'           = @('ACCESS_FINE_LOCATION', 'ACCESS_COARSE_LOCATION', 'ACCESS_BACKGROUND_LOCATION')
    'Contatos'              = @('READ_CONTACTS', 'WRITE_CONTACTS')
    'SMS'                   = @('READ_SMS', 'SEND_SMS', 'RECEIVE_SMS')
    'Ligações'              = @('CALL_PHONE', 'READ_CALL_LOG', 'WRITE_CALL_LOG')
    'Fotos, vídeos e áudios' = @('READ_MEDIA_IMAGES', 'READ_MEDIA_VIDEO', 'READ_MEDIA_AUDIO', 'READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE')
}

# Saída com "@@pacote" seguido das linhas de permissão em tempo de execução. Devolve pacote -> permissão -> concedida.
function Ler-Concessoes([string]$texto) {
    $mapa = @{}
    $p = $null
    foreach ($linha in ($texto -split "`n")) {
        if ($linha -match '^@@([\w\.]+)') { $p = $Matches[1]; $mapa[$p] = @{} }
        elseif ($p -and $linha -match '^\s*([\w\.]+): granted=(true|false)') {
            # O primeiro é o usuário principal; o Segundo Espaço vem depois.
            if (-not $mapa[$p].ContainsKey($Matches[1])) { $mapa[$p][$Matches[1]] = ($Matches[2] -eq 'true') }
        }
    }
    return $mapa
}

function Concessoes([string]$a) {
    Falar 'Lendo os apps, um momento.'
    return Ler-Concessoes (Sh $a 'for p in $(pm list packages -3 --user 0); do p=${p#package:}; echo @@$p; dumpsys package $p | grep granted=.*flags=; done')
}

# Concede ou tira e anota para o Desfazer mudanças. Devolve o motivo da recusa, ou nada.
function Mudar-Permissao([string]$a, [string]$pacote, [string]$nome, [string]$permissao, [bool]$dar) {
    $verbo = if ($dar) { 'grant' } else { 'revoke' }
    $volta = if ($dar) { 'revoke' } else { 'grant' }
    $r = "$(Sh $a "pm $verbo --user 0 $pacote $permissao 2>&1")".Trim()
    if ($r -match 'Exception|Error|not allowed') { return "${nome}: $(($r -split "`n")[0])" }
    Anotar-Desfazer $a "${nome}: $verbo $(Nome-Permissao $permissao)" "pm $volta --user 0 $pacote $permissao"
}

# Lista os apps que pedem alguma das permissões. Com $calar, marcado significa sem o acesso.
function Marcar-Permissao([string]$a, [string]$titulo, [string[]]$curtas, [bool]$calar) {
    $apps = @(Apps-Mexiveis $a)
    $tudo = Concessoes $a
    $querem = @(foreach ($x in $apps) {
            if (-not $tudo.ContainsKey($x.Pacote)) { continue }
            $tem = @($curtas | ForEach-Object { "android.permission.$_" } | Where-Object { $tudo[$x.Pacote].ContainsKey($_) })
            if ($tem.Count) { [pscustomobject]@{ Pacote = $x.Pacote; Nome = $x.Nome; Permissoes = $tem; Tem = [bool]@($tem | Where-Object { $tudo[$x.Pacote][$_] }).Count } }
        })
    if (-not $querem.Count) { Avisar 'Nenhum app instalado por você pede isso, ou não consegui ler a lista.'; return }
    $marcados = [bool[]]@($querem | ForEach-Object { $_.Tem -ne $calar })
    $n = Marcar-Itens $titulo @($querem | ForEach-Object { $_.Nome }) $marcados 'Aplicar'
    if ($null -eq $n) { return }
    $mudou = 0; $motivos = @()
    for ($k = 0; $k -lt $querem.Count; $k++) {
        $marcado = $n -contains $k
        if ($marcado -eq $marcados[$k]) { continue }
        $x = $querem[$k]
        $dar = $marcado -ne $calar
        # Devolver a localização não liga o acesso em segundo plano sozinho.
        $quais = @($x.Permissoes | Where-Object { $tudo[$x.Pacote][$_] -ne $dar -and -not ($dar -and $_ -like '*BACKGROUND*') })
        $erros = @($quais | ForEach-Object { Mudar-Permissao $a $x.Pacote $x.Nome $_ $dar } | Where-Object { $_ })
        if ($erros.Count) { $motivos += $erros[0] } else { $mudou++ }
    }
    if ($motivos.Count) { Avisar "Apps alterados: $mudou. O celular não deixou estes:`n$($motivos -join "`n")" 'Warning' }
    else { Avisar "Apps alterados: $mudou. Dá para voltar atrás marcando de novo ou em Desfazer mudanças." }
}

function Permissoes-Por-Tipo {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $tipos = @($TiposDePermissao.Keys)
    $k = Escolher-Item 'Qual permissão' $tipos 'Ver os apps'
    if ($k -lt 0) { return }
    Marcar-Permissao $a "$($tipos[$k]). Marcado pode usar" $TiposDePermissao[$tipos[$k]] $false
}

function Calar-Notificacoes {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    Marcar-Permissao $a 'Marcado fica calado, sem notificar' @('POST_NOTIFICATIONS') $true
}

function Segurar-Segundo-Plano {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $apps = @(Apps-Mexiveis $a)
    if (-not $apps.Count) { Avisar 'Não consegui ler a lista de apps.' 'Warning'; return }
    $saida = Sh $a 'for p in $(pm list packages -3 --user 0); do p=${p#package:}; echo @@$p; cmd appops get $p RUN_ANY_IN_BACKGROUND; done'
    $presos = @([regex]::Matches($saida, '@@([\w\.]+)\s+RUN_ANY_IN_BACKGROUND: (?:ignore|deny)') | ForEach-Object { $_.Groups[1].Value })
    $marcados = [bool[]]@($apps | ForEach-Object { $presos -contains $_.Pacote })
    $n = Marcar-Itens 'Marcado não roda em segundo plano e pode atrasar avisos' @($apps | ForEach-Object { $_.Nome }) $marcados 'Aplicar'
    if ($null -eq $n) { return }
    $mudou = 0; $motivos = @()
    for ($k = 0; $k -lt $apps.Count; $k++) {
        $marcado = $n -contains $k
        if ($marcado -eq $marcados[$k]) { continue }
        $x = $apps[$k]
        $modo = if ($marcado) { 'ignore' } else { 'allow' }
        $volta = if ($marcado) { 'allow' } else { 'ignore' }
        $r = "$(Sh $a "cmd appops set $($x.Pacote) RUN_ANY_IN_BACKGROUND $modo 2>&1")".Trim()
        if ($r -match 'Exception|Error|not allowed') { $motivos += "$($x.Nome): $(($r -split "`n")[0])"; continue }
        Anotar-Desfazer $a "$($x.Nome): segundo plano $modo" "cmd appops set $($x.Pacote) RUN_ANY_IN_BACKGROUND $volta"
        $mudou++
    }
    if ($motivos.Count) { Avisar "Apps alterados: $mudou. O celular não deixou estes:`n$($motivos -join "`n")" 'Warning' }
    else { Avisar "Apps alterados: $mudou." }
}

# Compara duas fotos do celular e devolve uma linha por diferença.
function Comparar-Fotos($antes, $agora) {
    $velhos = @{}
    foreach ($x in @($antes.Apps)) { $velhos[$x.P] = $x }
    $novos = @{}
    foreach ($x in @($agora.Apps)) { $novos[$x.P] = $x }
    foreach ($x in @($agora.Apps | Sort-Object N)) {
        $v = $velhos[$x.P]
        if (-not $v) {
            $com = @($x.Perms | ForEach-Object { Nome-Permissao $_ }) -join ', '
            "Instalado: $($x.N)$(if ($com) { ". Já pode: $com" })"
            continue
        }
        if ("$($v.V)" -ne "$($x.V)") { "Atualizado: $($x.N)" }
        $ganhou = @($x.Perms | Where-Object { $_ -and @($v.Perms) -notcontains $_ } | ForEach-Object { Nome-Permissao $_ })
        if ($ganhou.Count) { "Permissão nova em $($x.N): $($ganhou -join ', ')" }
        $perdeu = @($v.Perms | Where-Object { $_ -and @($x.Perms) -notcontains $_ } | ForEach-Object { Nome-Permissao $_ })
        if ($perdeu.Count) { "Permissão tirada de $($x.N): $($perdeu -join ', ')" }
    }
    foreach ($x in @($antes.Apps | Sort-Object N)) { if (-not $novos.ContainsKey($x.P)) { "Removido: $($x.N)" } }
    $d = [int64]$agora.Livre - [int64]$antes.Livre
    if ([math]::Abs($d) -ge 100MB) { "Espaço livre $(if ($d -lt 0) { 'diminuiu' } else { 'aumentou' }) $(Tamanho-Legivel ([math]::Abs($d))). Agora há $(Tamanho-Legivel $agora.Livre)" }
}

function O-Que-Mudou {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $versoes = @{}
    foreach ($linha in ((Sh $a 'pm list packages -3 --user 0 --show-versioncode') -split "`n")) {
        if ($linha -match '^package:([\w\.]+) versionCode:(\d+)') { $versoes[$Matches[1]] = $Matches[2] }
    }
    $perms = Concessoes $a
    # Leitura pela metade não pode virar foto: pareceria que tudo foi removido.
    if (-not $versoes.Count -or @($versoes.Keys | Where-Object { -not $perms.ContainsKey($_) }).Count) { Avisar 'Não consegui ler o celular inteiro. A foto anterior foi mantida. Confira a conexão.' 'Warning'; return }
    $livre = [int64]0
    if ((Sh $a 'df -k /data') -match '(?m)\s(\d+)\s+(\d+)\s+(\d+)\s+\d+%') { $livre = [int64]$Matches[3] * 1024 }
    $nomes = Nomes-Dos-Apps $a @($versoes.Keys)
    $agora = [pscustomobject]@{
        Quando = (Get-Date -Format 'dd/MM, HH:mm')
        Livre  = $livre
        Apps   = @($versoes.Keys | ForEach-Object { $p = $_; [pscustomobject]@{ P = $p; N = $nomes[$p]; V = $versoes[$p]; Perms = @($perms[$p].Keys | Where-Object { $perms[$p][$_] } | Sort-Object) } })
    }
    $antes = Ler-Json "$Base\foto-do-celular.json"
    ConvertTo-Json -InputObject $agora -Depth 5 | Set-Content -LiteralPath "$Base\foto-do-celular.json" -Encoding UTF8
    if (-not $antes) { Avisar 'Primeira foto guardada. Da próxima vez eu digo o que mudou.'; return }
    $linhas = @(Comparar-Fotos $antes $agora)
    if (-not $linhas.Count) { Avisar "Nada mudou desde $($antes.Quando)."; return }
    [void](Escolher-Item "Mudanças desde $($antes.Quando): $($linhas.Count)" $linhas 'Fechar')
}

# ---------- Perfis: esconder apps ----------

# Mostra de novo o que um perfil escondeu. Devolve o que não voltou.
function Mostrar-Escondidos([string]$a) {
    $lista = @(Ler-Lista "$Base\escondidos.json")
    if (-not $lista.Count) { return }
    # Sem a lista do celular, o registro fica como está.
    $instalados = @(Pacotes-De (Sh $a 'pm list packages --user 0'))
    if (-not $instalados.Count) { return $lista }
    $sobrou = @($lista | Where-Object { $instalados -contains $_ -and (Sh $a "pm enable --user 0 $_ 2>&1") -notmatch 'new state: (enabled|default)' })
    Guardar-Lista "$Base\escondidos.json" $sobrou
    if (-not $sobrou.Count) { Remove-Item -LiteralPath "$Base\perfil-ativo.txt" -Force -ErrorAction SilentlyContinue }
    return $sobrou
}

function Ativar-Perfil($perfil) {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    if (@(Mostrar-Escondidos $a).Count) { Avisar 'Não consegui mostrar os apps do perfil anterior. Confira a conexão e use Pegar de volta.' 'Warning'; return }
    $instalados = @(Pacotes-De (Sh $a 'pm list packages --user 0'))
    if (-not $instalados.Count) { Avisar 'Não consegui ler a lista de apps.' 'Warning'; return }
    # O que já estava desligado antes fica de fora, para Pegar de volta não religar.
    $parados = @(Pacotes-De (Sh $a 'pm list packages -d --user 0'))
    Set-Content -LiteralPath "$Base\perfil-ativo.txt" $perfil.Nome -Encoding UTF8
    $escondidos = @(); $motivos = @()
    foreach ($p in @($perfil.Apps)) {
        if ($instalados -notcontains $p -or $parados -contains $p) { continue }
        # Anota antes: se a rede cair no meio, Pegar de volta ainda mostra o app.
        Guardar-Lista "$Base\escondidos.json" @($escondidos + $p)
        $r = Sh $a "pm disable-user --user 0 $p 2>&1"
        if ($r -match 'Exception|Cannot') { $motivos += "${p}: $("$r".Trim())" } else { $escondidos += $p }
    }
    Guardar-Lista "$Base\escondidos.json" $escondidos
    if ($motivos.Count) { Avisar "Escondidos: $($escondidos.Count). O celular não deixou estes:`n$($motivos -join "`n")" 'Warning' }
    else { Avisar "Perfil $($perfil.Nome) ativo. Apps escondidos: $($escondidos.Count). Use Pegar de volta para mostrar." }
}

# Devolve os pacotes marcados, ou nada se a pessoa desistir.
function Escolher-Apps-Do-Perfil([string]$nome, $atuais) {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return $null }
    $apps = @(Apps-Mexiveis $a)
    if (-not $apps.Count) { Avisar 'Não consegui ler a lista de apps.' 'Warning'; return $null }
    $marcados = [bool[]]@($apps | ForEach-Object { $atuais -contains $_.Pacote })
    $n = Marcar-Itens "Apps que o perfil $nome esconde" @($apps | ForEach-Object { $_.Nome }) $marcados 'Salvar'
    if ($null -eq $n) { return $null }
    # Mantém os que não aparecem agora, como um app desinstalado por um tempo.
    $agora = @($apps | ForEach-Object { $_.Pacote })
    $fora = @($atuais | Where-Object { $_ -and $agora -notcontains $_ })
    return , @($fora + @($n | ForEach-Object { $apps[$_].Pacote }))
}

function Perfis {
    $perfis = @(Ler-Lista "$Base\perfis.json")
    $ativo = "$(Get-Content -LiteralPath "$Base\perfil-ativo.txt" -Encoding UTF8 -ErrorAction SilentlyContinue)"
    $k = Escolher-Item 'Perfis' (@('Criar um perfil') + @($perfis | ForEach-Object { if ($_.Nome -eq $ativo) { "$($_.Nome) (ativo)" } else { $_.Nome } })) 'Abrir'
    if ($k -lt 0) { return }
    if ($k -eq 0) {
        $nome = Perguntar 'Nome do perfil'
        if (-not $nome) { return }
        if (@($perfis | Where-Object { $_.Nome -eq $nome }).Count) { Avisar 'Já existe um perfil com esse nome.' 'Warning'; return }
        $apps = Escolher-Apps-Do-Perfil $nome @()
        if ($null -eq $apps) { return }
        Guardar-Lista "$Base\perfis.json" @($perfis + [pscustomobject]@{ Nome = $nome; Apps = @($apps) })
        Avisar "Perfil $nome criado. Abra o perfil para ativar."
        return
    }
    $perfil = $perfis[$k - 1]
    $o = Escolher-Item $perfil.Nome @('Ativar: esconder os apps', 'Escolher os apps', 'Apagar o perfil') 'OK'
    if ($o -eq 0) { Ativar-Perfil $perfil }
    elseif ($o -eq 1) {
        $apps = Escolher-Apps-Do-Perfil $perfil.Nome @($perfil.Apps)
        if ($null -eq $apps) { return }
        $perfil.Apps = @($apps)
        Guardar-Lista "$Base\perfis.json" $perfis
        Avisar 'Perfil salvo. A mudança vale na próxima vez que ativar.'
    }
    elseif ($o -eq 2) {
        if (-not (Confirmar "Apagar o perfil $($perfil.Nome)?")) { return }
        Guardar-Lista "$Base\perfis.json" @($perfis | Where-Object { $_.Nome -ne $perfil.Nome })
        Avisar 'Perfil apagado.'
    }
}

function Tempo-De-Tela {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $t = Ler-TempoDeTela (Sh $a 'dumpsys usagestats')
    if (-not $t.Count) { Avisar 'O celular não informou o tempo de uso.'; return }
    $nomes = Nomes-Dos-Apps $a @($t.Keys)
    [void](Escolher-Item 'Tempo de uso de hoje, em minutos' @($t.GetEnumerator() | Sort-Object Value -Descending | ForEach-Object { "$($nomes[$_.Key]): $($_.Value) minutos" }) 'Fechar')
}

function Capturar-Tela {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $p = "$Raiz\capturas"
    [void][IO.Directory]::CreateDirectory($p)
    $f = "$p\tela-$(Get-Date -Format 'yyyy-MM-dd-HHmmss').png"
    [void](Sh $a 'screencap -p /sdcard/poco-captura.png')
    $r = Rodar @('-s', $a, 'pull', '/sdcard/poco-captura.png', $f)
    [void](Sh $a 'rm /sdcard/poco-captura.png')
    if ($r.Ok) { Avisar "Captura salva em $f." } else { Avisar (Explicar $r.Texto) 'Warning' }
}

function Abrir-Scrcpy([string]$a, [string[]]$extra) {
    $exe = Baixar-Scrcpy
    $env:ADB = $Adb
    $erros = "$Base\scrcpy-erro.txt"
    $p = Start-Process $exe (@('-s', $a) + $extra) -PassThru -NoNewWindow -RedirectStandardError $erros -RedirectStandardOutput "$Base\scrcpy-saida.txt"
    if ($p.WaitForExit(6000)) {
        $m = Get-Content $erros -Raw -ErrorAction SilentlyContinue
        if ($m -match 'ERROR') { Avisar "Não abriu.`n`n$m" 'Warning' }
    }
    return $p
}

function Gravar-Tela {
    $s = Perguntar 'Gravar a tela por quantos segundos?'
    if ($s -notmatch '^\d{1,4}$' -or [int]$s -lt 1) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $p = "$Raiz\gravacoes"
    [void][IO.Directory]::CreateDirectory($p)
    $f = "$p\tela-$(Get-Date -Format 'yyyy-MM-dd-HHmmss').mp4"
    $proc = Abrir-Scrcpy $a @('--no-window', '--no-playback', "--record=`"$f`"", "--time-limit=$s")
    [void]$proc.WaitForExit(([int]$s + 30) * 1000)
    if (Test-Path -LiteralPath $f) { Avisar "Gravação salva em $f." } else { Avisar 'A gravação não saiu.' 'Warning' }
}

function Ouvir-Microfone {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    Avisar 'O microfone do celular vai tocar no computador. Use fone, para não dar apito. Para parar, feche a janela com Alt+F4.'
    [void](Abrir-Scrcpy $a @('--no-video', '--audio-source=mic', '--window-title=Microfone'))
}

function Ver-Camera {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $frente = Confirmar 'Usar a câmera da frente? Em Não, uso a de trás.'
    [void](Abrir-Scrcpy $a @('--video-source=camera', "--camera-facing=$(if ($frente) { 'front' } else { 'back' })", '--window-title=Camera'))
}

function Gravar-Ficha([string]$a) {
    $linhas = @("Ficha do aparelho, $(Get-Date -Format 'dd/MM/yyyy HH:mm')")
    foreach ($c in @(@('Modelo', 'ro.product.model'), @('Fabricante', 'ro.product.manufacturer'), @('Número de série', 'ro.serialno'), @('Android', 'ro.build.version.release'), @('Versão do sistema', 'ro.build.display.id'), @('Correção de segurança', 'ro.build.version.security_patch'))) {
        $linhas += "$($c[0]): $((Sh $a "getprop $($c[1])").Trim())"
    }
    $linhas += 'IMEI: não sai pelo adb. No discador, digite *#06# e anote aqui.'
    $linhas += @('', 'Apps instalados:') + (Pacotes-Do-Usuario $a | Sort-Object)
    [void][IO.Directory]::CreateDirectory($Raiz)
    $f = "$Raiz\ficha-do-aparelho.txt"
    [IO.File]::WriteAllLines($f, [string[]]$linhas, (New-Object Text.UTF8Encoding $true))
    return $f
}

function Ficha {
    $a = Aparelho-Ou-Aviso
    if ($a) { Abrir-Relatorio (Gravar-Ficha $a) }
}

function Ver-Historico {
    $f = "$Raiz\saude.csv"
    if (Test-Path -LiteralPath $f) { Abrir-Relatorio $f } else { Avisar 'Ainda não há histórico. Ligue nos Ajustes.' }
}

function Desfazer {
    $arq = "$Base\desfazer.txt"
    $linhas = @(Get-Content -LiteralPath $arq -Encoding UTF8 -ErrorAction SilentlyContinue)
    if (-not $linhas.Count) { Avisar 'Nada para desfazer.'; return }
    $itens = @($linhas | ForEach-Object { $_ | ConvertFrom-Json })
    [array]::Reverse($itens)
    $i = Escolher-Item 'Qual mudança desfazer' @($itens | ForEach-Object { "$($_.quando), $($_.descricao)" }) 'Desfazer'
    if ($i -lt 0) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $r = Sh $a $itens[$i].comando
    if (Bloqueado $r) { Avisar $MsgBloqueio 'Warning'; return }
    $resto = @($linhas); $pos = $linhas.Count - 1 - $i
    $resto = @(for ($k = 0; $k -lt $linhas.Count; $k++) { if ($k -ne $pos) { $linhas[$k] } })
    Set-Content -LiteralPath $arq $resto -Encoding UTF8
    Avisar 'Desfeito.'
}

function Escolher-Celular {
    Baixar-Adb; Ligar-Servidor
    foreach ($e in (Ler-Mdns (Rodar @('mdns', 'services')).Texto 'connect')) { [void](Rodar @('connect', $e)) }
    $series = @((Rodar @('devices')).Texto -split "`n" | ForEach-Object { if ($_ -match '^(\S+)\s+device\b') { $Matches[1] } })
    if (-not $series.Count) { Avisar $SemCelular 'Warning'; return }
    $rot = @($series | ForEach-Object { "$((Sh $_ 'getprop ro.product.model').Trim()), série $((Sh $_ 'getprop ro.serialno').Trim()), $_" })
    $i = Escolher-Item 'Qual celular usar' $rot 'Usar este'
    if ($i -lt 0) { return }
    Set-Content -LiteralPath "$Base\preferido.txt" (Sh $series[$i] 'getprop ro.serialno').Trim()
    Avisar 'Escolhido. Para outro celular aparecer aqui, pareie e ligue a depuração por Wi-Fi nele.'
}

# ---------- Automático (de 15 em 15 minutos) ----------

function Notificar([string]$texto) {
    $n = New-Object Windows.Forms.NotifyIcon
    $n.Icon = [Drawing.SystemIcons]::Information
    $n.Visible = $true
    $n.ShowBalloonTip(8000, 'Poco Wifi', $texto, 'Info')
    Start-Sleep -Seconds 8
    $n.Dispose()
}

function Vigiar {
    $aj = Ler-Ajustes
    $a = Conectar 1
    if (-not $a) { return }
    $estado = Ler-Json "$Base\vigia.json"
    $novo = @{ cheio = "$($estado.cheio)"; bateria = "$($estado.bateria)"; dia = "$($estado.dia)"; apps = @($estado.apps | Where-Object { $_ }) }
    $n = Esvaziar-Fila $a
    if ($n) { Notificar "Fila de envio: $n arquivo no celular." }
    if ($aj.AlertaArmazenamento) {
        $limite = @(Get-Content -LiteralPath "$Base\limite.txt" -ErrorAction SilentlyContinue)[0]
        if (-not $limite) { $limite = 10 }
        $s = Situacao $a
        $dia = Get-Date -Format 'yyyy-MM-dd'
        if ($s.LivreBytes -and $s.LivreBytes -lt [int64]$limite * 1GB -and $estado.cheio -ne $dia) { Notificar "O celular está quase cheio: $($s.Livre) livres."; $novo.cheio = $dia }
    }
    if ($aj.CaixaAuto) { $n = Mandar-Caixa $a; if ($n) { Notificar "Caixa de entrada: $n item enviado ao celular." } }
    if ($aj.SincronizarAuto) { $n = Sincronizar $a; if ($n) { Notificar $n } }
    if ($aj.BackupAuto) {
        $f = @(Listar-Novos $a @('/sdcard/DCIM') | Where-Object { Falta-No-PC $_ })
        if ($f.Count) { Notificar "Backup: $(Puxar $a $f) fotos e vídeos copiados para o D." }
    }
    if ($aj.InstalarAuto) {
        foreach ($app in @(Listar-Apps)) {
            if (-not (Precisa-Atualizar $a $app)) { continue }
            if (-not (Baixar-E-Instalar $a $app)) { Notificar "$($app.Nome) atualizado." }
        }
    }
    if ($aj.AvisoBateria) {
        $b = Sh $a 'dumpsys battery'
        $nivel = if ($b -match '(?m)^\s*level: (\d+)') { [int]$Matches[1] } else { -1 }
        $carregando = $b -match 'powered: true'
        $s = if ($nivel -ge 0 -and $nivel -le 20 -and -not $carregando) { 'fraca' } elseif ($nivel -eq 100 -and $carregando) { 'cheia' } else { '' }
        if ($s -and $s -ne $novo.bateria) { Notificar "Bateria do celular ${s}: $nivel por cento." }
        $novo.bateria = $s
    }
    if ($aj.AlertaApps) {
        $agora = @((Sh $a 'for p in $(pm list packages -3 | cut -d: -f2); do echo $p; dumpsys package $p | grep granted=true | while read l; do echo $p ${l%%:*}; done; done') -split "`n" | ForEach-Object { $_.Trim() } | Where-Object { $_ } | Sort-Object -Unique)
        if ($novo.apps.Count -and $agora.Count) {
            $mais = @($agora | Where-Object { $novo.apps -notcontains $_ })
            if ($mais.Count) { Notificar "Novidade no celular: $(($mais | Select-Object -First 4) -join '; ')" }
        }
        if ($agora.Count) { $novo.apps = $agora }
    }
    $hoje = Get-Date -Format 'yyyy-MM-dd'
    if ($aj.HistoricoSaude -and $novo.dia -ne $hoje) {
        $s = Situacao $a
        [void][IO.Directory]::CreateDirectory($Raiz)
        if (-not (Test-Path -LiteralPath "$Raiz\saude.csv")) { Set-Content -LiteralPath "$Raiz\saude.csv" 'data;bateria;temperatura;saude;espaco livre' -Encoding UTF8 }
        Add-Content -LiteralPath "$Raiz\saude.csv" "$hoje $(Get-Date -Format 'HH:mm');$($s.Bateria);$($s.Temperatura);$($s.Saude);$($s.Livre)" -Encoding UTF8
        $novo.dia = $hoje
    }
    $novo | ConvertTo-Json | Set-Content -LiteralPath "$Base\vigia.json" -Encoding UTF8
}

# O Windows pode negar o Agendador de Tarefas a quem não é administrador. Aí a vigia roda num
# laço que começa junto com o Windows, pela chave Run do próprio usuário, que não pede permissão.
function Ligar-Vigia([bool]$ligar) {
    $chave = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Run'
    # Apagar o número faz o laço antigo parar na próxima volta.
    Remove-Item -LiteralPath "$Base\vigia-laco.txt" -Force -ErrorAction SilentlyContinue
    Remove-ItemProperty -Path $chave -Name 'PocoWifiVigia' -ErrorAction SilentlyContinue
    $temTarefa = [bool](Get-ScheduledTask -TaskName 'PocoWifiVigia' -ErrorAction SilentlyContinue)
    if (-not $ligar) {
        if ($temTarefa) { Unregister-ScheduledTask -TaskName 'PocoWifiVigia' -Confirm:$false -ErrorAction Stop }
        return
    }
    # O .vbs roda o PowerShell sem abrir janela, para não roubar o foco do leitor de tela.
    $cmd = "powershell -NoProfile -ExecutionPolicy Bypass -STA -File `"`"$Base\poco.ps1`"`" -Vigia"
    [IO.File]::WriteAllText("$Base\vigia.vbs", "CreateObject(`"WScript.Shell`").Run `"$cmd`", 0, False", [Text.Encoding]::Unicode)
    try {
        $acao = New-ScheduledTaskAction -Execute 'wscript.exe' -Argument "`"$Base\vigia.vbs`""
        $quando = New-ScheduledTaskTrigger -Once -At (Get-Date).AddMinutes(1) -RepetitionInterval (New-TimeSpan -Minutes 15)
        $conf = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -MultipleInstances IgnoreNew -ExecutionTimeLimit (New-TimeSpan -Hours 1)
        [void](Register-ScheduledTask -TaskName 'PocoWifiVigia' -Action $acao -Trigger $quando -Settings $conf -Force -ErrorAction Stop)
    }
    catch {
        # Uma tarefa antiga que não dá para trocar continua rodando: não liga a vigia duas vezes.
        if ($temTarefa) { return }
        $numero = [guid]::NewGuid().ToString('N')
        Set-Content -LiteralPath "$Base\vigia-laco.txt" $numero -Encoding ASCII
        $laco = @(
            'Set arquivos = CreateObject("Scripting.FileSystemObject")'
            'Set programa = CreateObject("WScript.Shell")'
            'numero = ""'
            'Do'
            "    If Not arquivos.FileExists(`"$Base\vigia-laco.txt`") Then Exit Do"
            "    atual = Trim(arquivos.OpenTextFile(`"$Base\vigia-laco.txt`").ReadLine)"
            '    If numero = "" Then numero = atual'
            '    If atual <> numero Then Exit Do'
            "    programa.Run `"$cmd`", 0, True"
            '    WScript.Sleep 900000'
            'Loop'
        ) -join "`r`n"
        [IO.File]::WriteAllText("$Base\vigia-laco.vbs", $laco, [Text.Encoding]::Unicode)
        Set-ItemProperty -Path $chave -Name 'PocoWifiVigia' -Value "wscript.exe `"$Base\vigia-laco.vbs`""
        Start-Process wscript.exe -ArgumentList "`"$Base\vigia-laco.vbs`""
    }
}

# Cada passo é separado, para o erro dizer onde foi.
function Aplicar-Ajustes($aj) {
    $aj | ConvertTo-Json | Set-Content -LiteralPath "$Base\ajustes.json" -Encoding UTF8
    $erros = @()
    try {
        $auto = @('BackupAuto', 'CaixaAuto', 'SincronizarAuto', 'InstalarAuto', 'AvisoBateria', 'AlertaApps', 'HistoricoSaude', 'AlertaArmazenamento' | Where-Object { $aj[$_] }).Count
        if ($aj.CaixaAuto) { [void][IO.Directory]::CreateDirectory("$Raiz\CaixaDeEntrada") }
        Ligar-Vigia ([bool]$auto)
    }
    catch { $erros += "Tarefa automática: $($_.Exception.Message)" }
    try {
        $menu = Join-Path ([Environment]::GetFolderPath('Programs')) 'Poco Wifi'
        if (Test-Path -LiteralPath $menu) { Remove-Item -LiteralPath $menu -Recurse -Force }
        if ($aj.Atalhos) {
            [void][IO.Directory]::CreateDirectory($menu)
            $chamada = "-NoProfile -ExecutionPolicy Bypass -STA -WindowStyle Hidden -File `"$Base\poco.ps1`""
            foreach ($x in @(@('TalkBack', 'T', 'talkback'), @('Achar celular', 'A', 'achar'), @('O que está aberto', 'O', 'aberto'))) {
                Criar-Atalho "$menu\$($x[0]).lnk" "$chamada -Acao $($x[2])" "Ctrl+Alt+$($x[1])"
            }
        }
    }
    catch { $erros += "Teclas do Windows: $($_.Exception.Message) Se o antivírus tem proteção de pastas, libere o PowerShell." }
    try { Registrar-Apk $aj.DuploCliqueApk }
    catch { $erros += "Duplo clique em APK: $($_.Exception.Message)" }
    if ($aj.FalarAvisos -or $aj.AvisarConexao) { try { Ligar-Avisos } catch { $erros += "Falar notificações: $($_.Exception.Message)" } }
    return $erros
}

function Tela-De-Ajustes {
    $aj = Ler-Ajustes
    $j = Nova-Janela 'Ajustes'
    $marcas = foreach ($k in $Opcoes.Keys) {
        $m = New-Object Windows.Forms.CheckBox
        $m.Text = $Opcoes[$k]; $m.Tag = $k; $m.Width = 520; $m.Height = 32; $m.Checked = $aj[$k]
        $j.Controls[0].Controls.Add($m)
        $m
    }
    $ok = Novo-Botao 'Salvar'
    $ok.DialogResult = 'OK'
    $j.AcceptButton = $ok
    $j.Controls[0].Controls.Add($ok)
    foreach ($par in @(Itens-Ajuda)) {
        $b = Novo-Botao $par[0]
        $b.Tag = $par[1]
        $b.Add_Click({ try { & $this.Tag } catch { Avisar "Deu erro: $($_.Exception.Message)" 'Error' } })
        $j.Controls[0].Controls.Add($b)
    }
    if ($j.ShowDialog() -ne 'OK') { return }
    foreach ($m in $marcas) { $aj[$m.Tag] = $m.Checked }
    if ($aj.AlertaArmazenamento) {
        $atual = @(Get-Content -LiteralPath "$Base\limite.txt" -ErrorAction SilentlyContinue)[0]
        if (-not $atual) { $atual = '10' }
        $v = [Microsoft.VisualBasic.Interaction]::InputBox('Avisar quando o espaço livre ficar abaixo de quantos gigabytes?', 'Poco Wifi', $atual).Trim()
        if ($v -match '^\d{1,3}$') { Set-Content -LiteralPath "$Base\limite.txt" $v }
    }
    $erros = @(Aplicar-Ajustes $aj)
    if ($erros.Count) { Avisar "Salvei, mas isto falhou:`n`n$($erros -join "`n")" 'Warning' }
    else { Avisar 'Ajustes salvos.' }
}

# ---------- Janelas por grupo ----------

function Voltar-Inicio {
    if (-not $script:Grupo) { return }
    $p = $script:Principal.Controls[0]
    $p.Controls.Remove($script:Grupo)
    $script:Grupo.Dispose()
    $script:Grupo = $null
    foreach ($c in $script:Inicio) { $c.Visible = $true }
    $script:Principal.Text = 'Poco Wifi'
    if ($script:Voltar) { [void]$script:Voltar.Focus() }
}

# O grupo abre dentro da janela principal; Backspace ou Escape volta.
function Abrir-Grupo([string]$titulo, $pares) {
    Voltar-Inicio
    $script:Voltar = $script:Principal.ActiveControl
    $grade = New-Object Windows.Forms.FlowLayoutPanel
    $grade.AutoSize = $true
    $grade.MaximumSize = New-Object Drawing.Size(690, 0)
    $grade.MinimumSize = New-Object Drawing.Size(690, 0)
    $pares = @($pares) + , @('Voltar ao início', { Voltar-Inicio })
    foreach ($par in $pares) {
        $b = Novo-Botao $par[0]
        $b.Width = 336
        $b.Margin = '0,0,8,8'
        $b.Tag = $par[1]
        $b.Add_Click({ Fazer $this.FindForm() $this.Tag })
        $grade.Controls.Add($b)
    }
    $p = $script:Principal.Controls[0]
    $script:Inicio = @($p.Controls | Where-Object { $_ -ne $script:Status })
    foreach ($c in $script:Inicio) { $c.Visible = $false }
    $p.Controls.Add($grade)
    $p.Controls.SetChildIndex($grade, 0)
    $script:Grupo = $grade
    $script:Principal.Text = $titulo
    [void]$grade.Controls[0].Focus()
    Falar $titulo
}

function Recado-Falado {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    if (-not ((Sh $a 'pm path br.recadofalado.app') -match 'package:')) {
        if (-not (Confirmar 'O app Recado Falado ainda não está no celular. Instalar agora?')) { return }
        $app = @(Listar-Apps | Where-Object { $_.Nome -eq 'recado-falado' })
        if (-not $app.Count) { Avisar 'O app ainda está sendo compilado. Tente daqui a alguns minutos.' 'Warning'; return }
        $e = Baixar-E-Instalar $a $app[0]
        if ($e) { Avisar $e 'Warning'; return }
    }
    $texto = (Perguntar 'O que o celular deve falar?')
    if (-not $texto) { return }
    if ($texto.Length -gt 1000) { Avisar 'Recado grande demais.' 'Warning'; return }
    $b = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($texto))
    $r = Sh $a "am start -n br.recadofalado.app/.RecadoActivity --es b64 $b"
    if ($r -match 'Error|Exception') { Avisar "Não foi: $(Explicar $r)" 'Warning' } else { Avisar 'Recado mandado.' }
}

function Grupo-Arquivos { Abrir-Grupo 'Arquivos' (Itens-Arquivos) }

function Itens-Arquivos {
    @(
        @('&Passear pelo celular', { Explorar }),
        @('Procurar &no celular', { Procurar-No-Celular }),
        @('Sincroni&zar pasta', { Sincronizar-Agora }),
        @('&Caixa de entrada', { Caixa-De-Entrada }),
        @('Mandar te&xto ou link', { Mandar-Texto }),
        @('Música: mandar um álbu&m', { Musica-Por-Pasta }),
        @('Mandar to&que ou alarme', { Mandar-Toque }),
        @('&Salvar tudo (antes de atualizar ou trocar)', { Salvar-Tudo }),
        @('De&volver tudo para o celular', { Devolver-Tudo }))
}

function Instalar-Do-Computador {
    $f = @(Escolher-Arquivos 'APK para instalar' 'Aplicativo Android|*.apk')
    if (-not $f.Count) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $linhas = foreach ($apk in $f) { $e = Instalar-Arquivo $a $apk; "$(Split-Path $apk -Leaf): $(if ($e) { $e } else { 'instalado.' })" }
    Avisar ($linhas -join "`n")
}

# Um botão só: primeiro pergunta de onde vem o app.
function Instalar-Um-App {
    $i = Escolher-Item 'Instalar de onde?' @('Do repositório', 'Um APK do computador', 'De um link', 'Uma versão guardada', 'Avançado, um APK com opções') 'Continuar'
    switch ($i) {
        0 { Instalar-Do-Repo }
        1 { Instalar-Do-Computador }
        2 { Instalar-De-Link }
        3 { Instalar-Versao-Guardada }
        4 { Instalar-Avancado }
    }
}

function Grupo-Apps { Abrir-Grupo 'Apps' (Itens-Apps) }

function Itens-Apps {
    @(
        @('&Atualizar meus apps', { Atualizar-Apps }),
        @('&Instalar um app', { Instalar-Um-App }),
        @('Apps, permissões e &faxina', { Faxina }),
        @('Permissões por &tipo', { Permissoes-Por-Tipo }),
        @('Ca&lar notificações', { Calar-Notificacoes }),
        @('Segurar em segundo pla&no', { Segurar-Segundo-Plano }),
        @('Desinstalar &mantendo os dados', { Desinstalar-Mantendo }),
        @('&Guardar APKs', { Guardar-Meus-Apks }),
        @('Apps de fá&brica', { Apps-De-Fabrica }),
        @('&Proteger apps da economia de bateria', { Proteger-Apps }),
        @('A&celerar a abertura dos apps', { Acelerar-Apps }),
        @('Ligar o &Shizuku', { Ligar-Shizuku }),
        @('Dar poder ao Macro&Droid', { Dar-Poder-Macrodroid }))
}

function Grupo-Celular { Abrir-Grupo 'Celular' (Itens-Celular) }

function Itens-Celular {
    @(
        @('Ligar ou desligar o &TalkBack', { Alternar-Talkback }),
        @('&O que está aberto agora', { Aberto-Agora }),
        @('Ver &notificações', { Ver-Notificacoes }),
        @('Código de verificação', { Codigo-De-Verificacao }),
        @('Copiar do celular para o PC', { Receber-Copiado }),
        @('Reca&do falado', { Recado-Falado }),
        @('Recado com a minha &voz', { Recado-Com-Voz }),
        @('Enviar número para o celular', { Ligar-Ou-Conversar }),
        @('Contro&lar pelo teclado', { Controlar }),
        @('&Achar o celular', { Achar-Celular }),
        @('&Música e volume', { Musica }),
        @('Criar alar&me', { Criar-Alarme }),
        @('Criar tempori&zador', { Criar-Timer }),
        @('Capturar a tela', { Capturar-Tela }),
        @('Gra&var a tela', { Gravar-Tela }),
        @('Ou&vir o microfone', { Ouvir-Microfone }),
        @('Ver a câmera', { Ver-Camera }),
        @('Ajustes rápi&dos', { Ajustes-Rapidos }),
        @('Modo n&oite', { Modo-Noite }),
        @('Taxa da t&ela', { Taxa-Da-Tela }),
        @('Bloquear ou liberar an&úncios', { Alternar-Anuncios }),
        @('&Rotinas', { Rotinas }),
        @('Segundo Espaço', { Segundo-Espaco }),
        @('Esco&lher celular', { Escolher-Celular }),
        @('Desfa&zer mudanças', { Desfazer }))
}

function Grupo-Emprestar { Abrir-Grupo 'Emprestar' (Itens-Emprestar) }

function Itens-Emprestar {
    @(
        @('&Emprestar o celular', { Emprestar-Celular }),
        @('&Pegar de volta', { Pegar-De-Volta }),
        @('Perfi&s', { Perfis }),
        @('&Hora de parar', { Hora-De-Parar }),
        @('&Tempo de tela', { Tempo-De-Tela }))
}

function Grupo-Saude { Abrir-Grupo 'Saúde e espaço' (Itens-Saude) }

function Itens-Saude {
    @(
        @('&Diagnóstico do celular', { Diagnostico }),
        @('O &que mudou no Poco', { O-Que-Mudou }),
        @('Raio &X completo do sistema', { Raio-X }),
        @('&Relatório da semana', { Relatorio-Da-Semana }),
        @('&Histórico de saúde', { Ver-Historico }),
        @('&Ficha do aparelho', { Ficha }),
        @('Quem usa a &memória', { Quem-Usa-Memoria }),
        @('Quem gastou &bateria', { Quem-Gastou }),
        @('&Calor do celular', { Temperatura-Agora }),
        @('&Liberar espaço com segurança', { Liberar-Espaco }),
        @('Ma&iores arquivos', { Maiores-Arquivos }),
        @('Limpar arquivos repeti&dos', { Limpar-Repetidos }),
        @('Limpar cac&he', { Limpar-Cache }),
        @('Mostrar o armazenamento ao assis&tente', { Relatorio-Do-Armazenamento }))
}

function Grupo-Testes { Abrir-Grupo 'Testes' (Itens-Testes) }

function Itens-Testes {
    @(
        @('&Testar um app meu', { Testar-App }),
        @('Relatório de erro &dos apps', { Relatorio-De-Erro }),
        @('&Gravar o diário de um app', { Gravar-Diario }),
        @('&Rascunho de relatório', { Rascunho-De-Relatorio }),
        @('Argus: &ver e tocar na tela', { Ver-Pelo-Argus }),
        @('Argus: &começar teste de um app', { Comecar-Teste }),
        @('Argus: &marcar um problema', { Marcar-Problema }),
        @('Argus: t&erminar o teste e trazer o relatório', { Terminar-Teste }),
        @('Argus: trazer o ú&ltimo relatório', { Ultimo-Relatorio }),
        @('Argus: desli&gar', { Desligar-Argus }))
}

# ---------- Passear pelo celular, busca, sincronia e Segundo Espaço ----------

# Saída de: stat -c '%F|%s|%n'. Pastas primeiro, em ordem de nome.
function Ler-Itens([string]$texto) {
    $itens = foreach ($linha in ($texto -split "`n")) {
        if ($linha.TrimEnd("`r") -match '^(directory|regular file|regular empty file)\|(\d+)\|(/sdcard/.+)$') {
            [pscustomobject]@{ Pasta = ($Matches[1] -eq 'directory'); Tamanho = [int64]$Matches[2]; Caminho = $Matches[3] -replace '/{2,}', '/'; Nome = ($Matches[3] -split '/')[-1] }
        }
    }
    return @($itens | Sort-Object @{ Expression = 'Pasta'; Descending = $true }, Nome)
}

# Dentro do armazenamento, mas nunca as pastas principais nem os dados dos apps.
function Pode-Mudar([string]$caminho) {
    if ($caminho -notmatch '^/sdcard/[^/]' -or ($caminho -split '/') -contains '..' -or ($caminho -split '/') -contains '.') { return $false }
    if ($caminho -match '^/sdcard/(Android(/(data|obb|media))?|DCIM(/Camera)?|Download|Pictures|Music|Movies|Documents|Recordings|Alarms|Notifications|Ringtones)/?$') { return $false }
    return $caminho -notmatch '^/sdcard/Android/(data|obb)/'
}

function Nome-Valido([string]$nome) { return [bool]($nome.Trim() -and $nome -ne '.' -and $nome -ne '..' -and $nome -notmatch '[\\/:*?"<>|]') }

function No-Celular([string]$a, [string]$comando) { return Sh $a (Comando-Codificado $comando) }

function Listar-Pasta([string]$a, [string]$pasta) {
    return @(Ler-Itens (No-Celular $a "find $(Aspas "$pasta/") -mindepth 1 -maxdepth 1 -exec stat -c '%F|%s|%n' {} + 2>/dev/null"))
}

function Existe-No-Celular([string]$a, [string]$caminho) { return (No-Celular $a "test -e $(Aspas $caminho) && echo sim").Trim() -eq 'sim' }

function Trazer-Itens([string]$a, $itens) {
    $arquivos = @()
    foreach ($i in $itens) {
        if ($i.Pasta) { $arquivos += @(Listar-Novos $a @($i.Caminho)) } else { $arquivos += $i }
    }
    $faltam = @($arquivos | Where-Object { Falta-No-PC $_ })
    if (-not $arquivos.Count) { Avisar 'Não há arquivos ali.'; return }
    if (-not $faltam.Count) { Avisar "Já está tudo em $Raiz."; return }
    $total = [int64]($faltam | Measure-Object Tamanho -Sum).Sum
    if (-not (Confirmar "Trazer $($faltam.Count) arquivo(s), $(Tamanho-Legivel $total), para ${Raiz}?")) { return }
    $ok = Puxar $a $faltam
    Avisar "Trazidos: $ok de $($faltam.Count). Estão em $Raiz, nas mesmas pastas do celular."
}

function Mandar-Para-Pasta([string]$a, [string]$pasta) {
    $f = @(Escolher-Arquivos 'Arquivos para mandar para esta pasta' 'Todos os arquivos|*.*')
    if (-not $f.Count) { return }
    $repetidos = @($f | Where-Object { Existe-No-Celular $a "$pasta/$(Split-Path $_ -Leaf)" })
    if ($repetidos.Count -and -not (Confirmar "$($repetidos.Count) arquivo(s) já existem nessa pasta. Substituir?")) { return }
    $ok = 0
    foreach ($c in $f) { if ((Rodar @('-s', $a, 'push', $c, "$pasta/")).Ok) { $ok++ } }
    Avisar "Mandados: $ok de $($f.Count)."
}

function Apagar-Itens([string]$a, $itens) {
    $pode = @($itens | Where-Object { Pode-Mudar $_.Caminho })
    if (-not $pode.Count) { Avisar 'Essa pasta é do sistema ou de um app. Não apago.' 'Warning'; return }
    $linhas = foreach ($i in $pode) {
        if ($i.Pasta) { "$($i.Nome): pasta com $((No-Celular $a "find $(Aspas $i.Caminho) -type f | wc -l").Trim()) arquivo(s)" }
        else { "$($i.Nome): $(Tamanho-Legivel $i.Tamanho)" }
    }
    $mais = if ($pode.Count -gt 10) { "`ne mais $($pode.Count - 10)" } else { '' }
    if (-not (Confirmar "Apagar do celular? Não tem volta.`n`n$(($linhas | Select-Object -First 10) -join "`n")$mais")) { return }
    foreach ($i in $pode) { [void](No-Celular $a "rm -rf -- $(Aspas $i.Caminho)") }
    $sobrou = @($pode | Where-Object { Existe-No-Celular $a $_.Caminho })
    Avisar "Apagados: $($pode.Count - $sobrou.Count) de $($pode.Count)."
    return @($pode | Where-Object { $sobrou -notcontains $_ } | ForEach-Object { $_.Caminho })
}

function Renomear-Item([string]$a, $item) {
    if (-not (Pode-Mudar $item.Caminho)) { Avisar 'Essa pasta é do sistema ou de um app. Não renomeio.' 'Warning'; return }
    $novo = Perguntar "Nome novo para $($item.Nome). Escreva com a extensão."
    if (-not $novo) { return }
    if (-not (Nome-Valido $novo)) { Avisar 'Esse nome tem caractere que não pode.' 'Warning'; return }
    $alvo = ($item.Caminho -replace '/[^/]+$', '') + "/$novo"
    if (Existe-No-Celular $a $alvo) { Avisar 'Já existe um item com esse nome.' 'Warning'; return }
    [void](No-Celular $a "mv -n -- $(Aspas $item.Caminho) $(Aspas $alvo)")
    if (-not (Existe-No-Celular $a $alvo)) { Avisar 'O celular não deixou renomear.' 'Warning'; return }
    return $alvo
}

function Criar-Pasta([string]$a, [string]$pasta) {
    $nome = Perguntar 'Nome da pasta nova'
    if (-not $nome) { return }
    if (-not (Nome-Valido $nome)) { Avisar 'Esse nome tem caractere que não pode.' 'Warning'; return }
    [void](No-Celular $a "mkdir -p -- $(Aspas "$pasta/$nome")")
}

# Lista com caixas de marcar (Espaço marca; o NVDA diz se está marcado).
function Nova-Lista([string[]]$colunas, [int[]]$larguras) {
    $l = New-Object Windows.Forms.ListView
    $l.View = 'Details'
    $l.CheckBoxes = $true
    $l.FullRowSelect = $true
    $l.HideSelection = $false
    $l.HeaderStyle = 'Nonclickable'
    $l.Width = 660
    $l.Height = 340
    for ($i = 0; $i -lt $colunas.Count; $i++) { [void]$l.Columns.Add($colunas[$i], $larguras[$i]) }
    return $l
}

function Por-Linha($lista, [string]$nome, [string]$info, [bool]$marcada) {
    $i = New-Object Windows.Forms.ListViewItem $nome
    [void]$i.SubItems.Add($info)
    $i.Checked = $marcada
    [void]$lista.Items.Add($i)
}

function Focar-Linha($lista, [int]$n) {
    if (-not $lista.Items.Count) { return }
    $n = [math]::Max(0, [math]::Min($n, $lista.Items.Count - 1))
    $lista.SelectedItems.Clear()
    $lista.Items[$n].Selected = $true
    $lista.Items[$n].Focused = $true
    $lista.Items[$n].EnsureVisible()
}

# Devolve os índices marcados, ou $null se a pessoa desistir.
function Marcar-Itens([string]$titulo, [string[]]$rotulos, [bool[]]$marcados, [string]$botao) {
    $j = Nova-Janela $titulo
    $j.Ajuda = 'Setas andam. Espaço marca ou desmarca. Tab vai para o botão. Escape desiste.'
    $lista = Nova-Lista @('Item') @(630)
    $lista.AccessibleName = $titulo
    for ($k = 0; $k -lt $rotulos.Count; $k++) { Por-Linha $lista $rotulos[$k] '' $marcados[$k] }
    $ok = Novo-Botao $botao
    $ok.DialogResult = 'OK'
    $j.AcceptButton = $ok
    $j.Controls[0].Controls.AddRange(@($lista, $ok))
    Focar-Linha $lista 0
    if ($j.ShowDialog() -ne 'OK') { return $null }
    return , @($lista.CheckedItems | ForEach-Object { $_.Index })
}

function Eh-Programa([string]$nome) { return $nome -match '\.(exe|com|scr|bat|cmd|ps1|vbs|vbe|js|jse|wsf|wsh|msi|msp|lnk|reg|hta|jar|pif|cpl|dll|chm|url)$' }

# Como no PC: traz (se ainda não veio) e abre.
function Abrir-Arquivo([string]$a, $item) {
    if ($item.Nome -match '\.apk$' -and -not (Confirmar "$($item.Nome) é um app. Instalar no celular?")) { return }
    $local = Caminho-Local $item.Caminho $Raiz
    if (Falta-No-PC $item) {
        if ($item.Tamanho -ge 1GB -and -not (Confirmar "$($item.Nome) tem $(Tamanho-Legivel $item.Tamanho). Trazer para abrir?")) { return }
        if (-not (Puxar $a @($item))) { Avisar 'Não consegui trazer o arquivo.' 'Warning'; return }
    }
    if ($item.Nome -match '\.apk$') {
        $e = Instalar-Arquivo $a $local
        if ($e) { Avisar $e 'Warning' } else { Avisar 'Instalado.' }
        return
    }
    if ((Eh-Programa $item.Nome) -and -not (Confirmar "$($item.Nome) é um programa ou script. Abrir pode executar comandos no seu PC. Abrir mesmo assim?")) { return }
    [void][Diagnostics.Process]::Start($local)
}

# Enter abre; Backspace volta; Espaço marca; Delete apaga; F2 renomeia.
# Com $achados, mostra resultados de busca em vez de uma pasta.
function Explorar([string]$pasta = '/sdcard', $achados = $null, [string]$titulo = '') {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $j = Nova-Janela 'Celular'
    $j.Ajuda = 'Enter abre a pasta ou o arquivo. Backspace volta. Espaço marca ou desmarca. Delete apaga. F2 renomeia. Tab vai para os botões. Escape fecha.'
    $lista = Nova-Lista @('Nome', 'Detalhe') @(420, 210)
    $est = @{ A = $a; Pasta = $pasta; Fixos = $achados; Titulo = $titulo; Itens = @(); Lista = $lista; Janela = $j }
    $est.Encher = {
        param($marcar)
        if ($null -ne $est.Fixos) {
            $est.Itens = @($est.Fixos)
            $onde = $est.Titulo
        }
        else {
            $est.Itens = @(Listar-Pasta $est.A $est.Pasta)
            $onde = if ($est.Pasta -eq '/sdcard') { 'Armazenamento interno' } else { $est.Pasta.Substring(8) }
        }
        $est.Janela.Text = "$onde, $($est.Itens.Count) itens"
        $est.Lista.AccessibleName = $onde
        $est.Lista.BeginUpdate()
        $est.Lista.Items.Clear()
        $n = 0
        for ($k = 0; $k -lt $est.Itens.Count; $k++) {
            $i = $est.Itens[$k]
            $info = if ($i.Pasta) { 'pasta' } else { Tamanho-Legivel $i.Tamanho }
            if ($null -ne $est.Fixos) { $info += ", em $(($i.Caminho -replace '/[^/]+$', '') -replace '^/sdcard/?', '')" }
            Por-Linha $est.Lista $i.Nome $info $false
            if ($i.Nome -eq $marcar) { $n = $k }
        }
        $est.Lista.EndUpdate()
        Focar-Linha $est.Lista $n
        if (-not $est.Itens.Count) { Falar 'Vazio' }
        [void]$est.Lista.Focus()
    }
    # Os marcados; sem marca, o selecionado.
    $est.Marcados = {
        $de = if ($est.Lista.CheckedIndices.Count) { $est.Lista.CheckedIndices } else { $est.Lista.SelectedIndices }
        return @(foreach ($k in $de) { $est.Itens[$k] })
    }
    $est.Foco = { if ($est.Lista.FocusedItem) { return $est.Itens[$est.Lista.FocusedItem.Index] } }
    $est.Subir = {
        if ($null -ne $est.Fixos -or $est.Pasta -eq '/sdcard') { return }
        $de = ($est.Pasta -split '/')[-1]
        $est.Pasta = $est.Pasta -replace '/[^/]+$', ''
        & $est.Encher $de
    }
    $est.Abrir = {
        $i = & $est.Foco
        if (-not $i) { return }
        if ($i.Pasta) { $est.Fixos = $null; $est.Pasta = $i.Caminho; & $est.Encher ''; return }
        Abrir-Arquivo $est.A $i
    }
    $est.Apagar = {
        $m = @(& $est.Marcados)
        if (-not $m.Count) { return }
        $n = [int]($est.Lista.FocusedItem.Index)
        $foram = @(Apagar-Itens $est.A $m)
        if (-not $foram.Count) { return }
        if ($null -ne $est.Fixos) { $est.Fixos = @($est.Fixos | Where-Object { $foram -notcontains $_.Caminho }) }
        & $est.Encher ''
        Focar-Linha $est.Lista $n
    }
    $est.Renomear = {
        $i = & $est.Foco
        if (-not $i) { return }
        $novo = Renomear-Item $est.A $i
        if (-not $novo) { return }
        if ($null -ne $est.Fixos) { $i.Caminho = $novo; $i.Nome = ($novo -split '/')[-1] }
        & $est.Encher (($novo -split '/')[-1])
    }
    $est.NaPasta = {
        if ($null -eq $est.Fixos) { return $true }
        Avisar 'Primeiro vá para uma pasta.'
        return $false
    }
    $j.Tag = $est
    $lista.Tag = $est
    $lista.Add_KeyDown({
            $e = $this.Tag
            $tecla = "$($_.KeyCode)"
            if ($tecla -notin 'Return', 'Back', 'Delete', 'F2') { return }
            $_.Handled = $true
            $_.SuppressKeyPress = $true
            try {
                if ($tecla -eq 'Return') { & $e.Abrir }
                elseif ($tecla -eq 'Back') { & $e.Subir }
                elseif ($tecla -eq 'Delete') { & $e.Apagar }
                else { & $e.Renomear }
            }
            catch { Avisar "Deu erro: $($_.Exception.Message)" 'Error' }
        })
    $lista.Add_MouseDoubleClick({
            try {
                # O duplo clique também marca a caixa: desfaz.
                if ($this.FocusedItem) { $this.FocusedItem.Checked = -not $this.FocusedItem.Checked }
                & $this.Tag.Abrir
            }
            catch { Avisar "Deu erro: $($_.Exception.Message)" 'Error' }
        })
    $grade = New-Object Windows.Forms.FlowLayoutPanel
    $grade.AutoSize = $true
    $grade.MaximumSize = New-Object Drawing.Size(680, 0)
    $botoes = @(
        @('&Abrir', { param($e) & $e.Abrir }),
        @('&Voltar uma pasta', { param($e) & $e.Subir }),
        @('&Trazer para o PC', { param($e) $m = @(& $e.Marcados); if ($m.Count) { Trazer-Itens $e.A $m } }),
        @('&Mandar para esta pasta', { param($e) if (& $e.NaPasta) { Mandar-Para-Pasta $e.A $e.Pasta; & $e.Encher '' } }),
        @('&Nova pasta', { param($e) if (& $e.NaPasta) { Criar-Pasta $e.A $e.Pasta; & $e.Encher '' } }),
        @('&Renomear', { param($e) & $e.Renomear }),
        @('A&pagar', { param($e) & $e.Apagar }))
    $botoes += , @('Pasta &favorita', { param($e) Ir-Para-Favorita $e })
    $botoes += , @('Trazer &compactado', { param($e) $i = & $e.Foco; if ($i -and $i.Pasta) { Trazer-Compactado $e.A $i } else { Avisar 'Escolha uma pasta.' } })
    if ($null -ne $achados) {
        $botoes += , @('&Ir para a pasta do item', { param($e) $i = & $e.Foco; if ($i) { $e.Fixos = $null; $e.Pasta = $i.Caminho -replace '/[^/]+$', ''; & $e.Encher $i.Nome } })
    }
    foreach ($par in $botoes) {
        $b = Novo-Botao $par[0]
        $b.Width = 322
        $b.Margin = '0,0,8,8'
        $b.Tag = $par[1]
        $b.Add_Click({ try { & $this.Tag $this.FindForm().Tag } catch { Avisar "Deu erro: $($_.Exception.Message)" 'Error' } })
        $grade.Controls.Add($b)
    }
    $j.Controls[0].Controls.AddRange(@($lista, $grade))
    & $est.Encher ''
    $j.Add_Shown({ [void]$this.Tag.Lista.Focus() })
    [void]$j.ShowDialog()
}

$PastasProntas = @(
    @('Câmera', '/sdcard/DCIM/Camera'),
    @('Downloads', '/sdcard/Download'),
    @('WhatsApp, mídia', '/sdcard/Android/media/com.whatsapp/WhatsApp/Media'),
    @('Documentos', '/sdcard/Documents'))

function Ir-Para-Favorita($e) {
    $minhas = @(Ler-Lista "$Base\pastas.json")
    $nomes = @(@($PastasProntas | ForEach-Object { $_[0] }) + @($minhas | ForEach-Object { $_.Substring(8) }) + 'Guardar a pasta atual como favorita')
    $i = Escolher-Item 'Pasta favorita' $nomes 'Ir'
    if ($i -lt 0) { return }
    if ($i -eq $nomes.Count - 1) {
        if ($null -ne $e.Fixos -or $e.Pasta -eq '/sdcard') { Avisar 'Entre numa pasta primeiro.'; return }
        Guardar-Lista "$Base\pastas.json" @($minhas + $e.Pasta | Select-Object -Unique)
        Avisar 'Guardada nas favoritas.'
        return
    }
    $e.Fixos = $null
    $e.Pasta = if ($i -lt $PastasProntas.Count) { $PastasProntas[$i][1] } else { $minhas[$i - $PastasProntas.Count] }
    & $e.Encher ''
}

# A pasta vira um arquivo só no celular, vem de uma vez e é aberta no D.
function Trazer-Compactado([string]$a, $item) {
    $tar = "$env:SystemRoot\System32\tar.exe"
    if (-not (Test-Path $tar)) { Avisar 'Este Windows não tem o programa tar. Use Trazer para o PC.' 'Warning'; return }
    if (-not (Confirmar "Juntar a pasta $($item.Nome) e trazer para ${Raiz}? Usa espaço livre no celular enquanto isso.")) { return }
    $junto = '/data/local/tmp/poco.tar'
    $local = "$Base\poco.tar"
    $ondeFica = Split-Path (Caminho-Local $item.Caminho $Raiz)
    Titulo 'Juntando no celular'
    [void](No-Celular $a "cd $(Aspas ($item.Caminho -replace '/[^/]+$', '')) && tar -cf $junto -- $(Aspas $item.Nome)")
    Titulo 'Trazendo'
    $r = Rodar @('-s', $a, 'pull', $junto, $local)
    [void](No-Celular $a "rm -f $junto")
    Titulo 'Poco Wifi'
    if (-not $r.Ok) { Avisar "Não consegui trazer. $(Explicar $r.Texto)" 'Warning'; return }
    [void][IO.Directory]::CreateDirectory($ondeFica)
    & $tar -xf $local --options 'hdrcharset=UTF-8' -C $ondeFica
    $ok = ($LASTEXITCODE -eq 0)
    Remove-Item -LiteralPath $local -Force
    if ($ok) { Avisar "Pasta trazida para $ondeFica." } else { Avisar "A pasta veio, mas alguns nomes o Windows não aceitou. Confira em $ondeFica." 'Warning' }
}

function Procurar-No-Celular {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $termo = Perguntar 'Parte do nome do arquivo ou da pasta'
    if (-not $termo) { return }
    $padrao = '*' + ($termo -replace '([\\*?\[\]])', '\$1') + '*'
    $achados = @(Ler-Itens (No-Celular $a "find /sdcard/ -mindepth 1 -iname $(Aspas $padrao) ! -path '*/.*' -exec stat -c '%F|%s|%n' {} + 2>/dev/null"))
    if (-not $achados.Count) { Avisar 'Não achei nada com esse nome.'; return }
    Explorar '/sdcard' @($achados | Select-Object -First 500) 'Resultados'
}

function Maiores-Arquivos {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $todos = @(Ler-Itens (No-Celular $a "find /sdcard/ -type f -size +20M -exec stat -c '%F|%s|%n' {} + 2>/dev/null"))
    if (-not $todos.Count) { Avisar 'Nenhum arquivo acima de 20 MB.'; return }
    $maiores = @($todos | Sort-Object Tamanho -Descending | Select-Object -First 100)
    Copiar-Relatorio ((@('Maiores arquivos') + @($maiores | ForEach-Object { "$(Tamanho-Legivel $_.Tamanho): $($_.Caminho)" })) -join "`r`n")
    Explorar '/sdcard' $maiores 'Maiores arquivos'
}

# Entradas: tabelas nome -> assinatura. Estado: o que havia na última vez, "pc#celular".
function Plano-Sincronia($pc, $cel, $estado) {
    foreach ($n in @(@($pc.Keys) + @($cel.Keys) | Sort-Object -Unique)) {
        $acao = $null
        if (-not $cel.ContainsKey($n)) { $acao = 'mandar' }
        elseif (-not $pc.ContainsKey($n)) { $acao = 'trazer' }
        else {
            $tp = ($pc[$n] -split ':')[0]; $tc = ($cel[$n] -split ':')[0]
            if ($estado.ContainsKey($n)) {
                $antes = $estado[$n] -split '#'
                $mudouPc = $pc[$n] -ne $antes[0]; $mudouCel = $cel[$n] -ne $antes[1]
                if ($mudouPc -and $mudouCel) { $acao = 'conflito' } elseif ($mudouPc) { $acao = 'mandar' } elseif ($mudouCel) { $acao = 'trazer' }
            }
            elseif ($tp -ne $tc) { $acao = 'conflito' }
        }
        if ($acao) { [pscustomobject]@{ Nome = $n; Acao = $acao } }
    }
}

$SincroniaCel = '/sdcard/Sincronizar'

function Assinaturas-PC([string]$raiz) {
    $t = @{}
    foreach ($f in @(Get-ChildItem -LiteralPath $raiz -Recurse -File)) {
        $n = $f.FullName.Substring($raiz.Length + 1) -replace '\\', '/'
        if ($n -match '(^|/)\.') { continue }
        $t[$n] = "$($f.Length):$($f.LastWriteTimeUtc.Ticks)"
    }
    return $t
}

function Assinaturas-Celular([string]$a) {
    $t = @{}
    $saida = No-Celular $a "mkdir -p $SincroniaCel; find $SincroniaCel/ -type f ! -path '*/.*' -exec stat -c '%s|%Y|%n' {} + 2>/dev/null; echo FIM"
    # Sem a lista completa, sincronizar podia sobrescrever o que mudou no celular.
    if ($saida -notmatch '(?m)^FIM\s*$') { throw 'Não consegui ler a pasta no celular. Tente de novo.' }
    foreach ($linha in ($saida -split "`n")) {
        if ($linha.TrimEnd("`r") -match "^(\d+)\|(\d+)\|$SincroniaCel/+(.+)`$") { $t[$Matches[3]] = "$($Matches[1]):$($Matches[2])" }
    }
    return $t
}

# Devolve o resumo do que fez. Nada é apagado em nenhum dos lados.
function Sincronizar([string]$a) {
    $pasta = "$Raiz\Sincronizar"
    [void][IO.Directory]::CreateDirectory($pasta)
    $anterior = Ler-Json "$Base\sincronia.json"
    $estado = @{}
    if ($anterior) { foreach ($p in $anterior.PSObject.Properties) { $estado[$p.Name] = $p.Value } }
    $cel = Assinaturas-Celular $a
    # Nome que o Windows não aceita ficaria indo e voltando: fica de fora.
    $ruins = @($cel.Keys | Where-Object { @($_ -split '/' | Where-Object { -not (Nome-Valido $_) -or $_ -match '[ .]$' }).Count })
    foreach ($n in $ruins) { $cel.Remove($n) }
    $pc = Assinaturas-PC $pasta
    foreach ($n in $ruins) { $pc.Remove($n) }
    $conta = @{ mandar = 0; trazer = 0; conflito = 0; falha = 0 }
    foreach ($p in @(Plano-Sincronia $pc $cel $estado)) {
        $local = Join-Path $pasta ($p.Nome -replace '/', [IO.Path]::DirectorySeparatorChar)
        $remoto = "$SincroniaCel/$($p.Nome)"
        Titulo "Sincronizando: $($p.Nome)"
        try {
            [void][IO.Directory]::CreateDirectory((Split-Path $local))
            $ok = $true
            if ($p.Acao -eq 'trazer') { $ok = (Rodar @('-s', $a, 'pull', $remoto, $local)).Ok }
            if ($p.Acao -eq 'conflito') {
                $semExt = "$([IO.Path]::GetFileNameWithoutExtension($local)) (do celular $(Get-Date -Format 'dd-MM HH-mm'))"
                $k = 1
                do {
                    $copia = Join-Path (Split-Path $local) "$semExt$(if ($k -gt 1) { " $k" })$([IO.Path]::GetExtension($local))"
                    $k++
                } while (Test-Path -LiteralPath $copia)
                $ok = (Rodar @('-s', $a, 'pull', $remoto, $copia)).Ok
            }
            if ($ok -and $p.Acao -ne 'trazer') { $ok = (Rodar @('-s', $a, 'push', $local, $remoto)).Ok }
            if ($ok) { $conta[$p.Acao]++ } else { $conta.falha++ }
        }
        catch { $conta.falha++ }
    }
    Titulo 'Poco Wifi'
    $pc = Assinaturas-PC $pasta
    $cel = Assinaturas-Celular $a
    $novo = @{}
    foreach ($n in $pc.Keys) { if ($cel.ContainsKey($n) -and ($pc[$n] -split ':')[0] -eq ($cel[$n] -split ':')[0]) { $novo[$n] = "$($pc[$n])#$($cel[$n])" } }
    ConvertTo-Json -InputObject $novo | Set-Content -LiteralPath "$Base\sincronia.json" -Encoding UTF8
    if (-not ($conta.mandar + $conta.trazer + $conta.conflito + $conta.falha + $ruins.Count)) { return $null }
    $t = "Sincronia: $($conta.mandar) para o celular, $($conta.trazer) para o PC."
    if ($conta.conflito) { $t += " $($conta.conflito) mudaram dos dois lados: ficou o do PC, e o do celular foi guardado com outro nome." }
    if ($conta.falha) { $t += " $($conta.falha) falharam." }
    if ($ruins.Count) { $t += " $($ruins.Count) têm nome que o Windows não aceita e ficaram de fora." }
    return $t
}

function Sincronizar-Agora {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $t = Sincronizar $a
    if (-not $t) { $t = 'Já estava tudo igual.' }
    Avisar "$t`n`nNo PC: $Raiz\Sincronizar. No celular: pasta Sincronizar. Apagar de um lado não apaga do outro."
}

# Saída de: pm list users
function Ler-Usuarios([string]$texto) {
    foreach ($m in [regex]::Matches($texto, 'UserInfo\{(\d+):([^:}]*):[0-9a-fA-F]+\}([^\r\n]*)')) {
        [pscustomobject]@{ Id = [int]$m.Groups[1].Value; Nome = $m.Groups[2].Value; Ligado = $m.Groups[3].Value -match 'running' }
    }
}

function Primeira-Linha([string]$t) { return ("$t".Trim() -split "`r?`n")[0] }

# Só lê: descobre o que o celular deixa fazer no outro espaço, sem mudar nada.
function Segundo-Espaco {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $bruto = Sh $a 'pm list users'
    $outros = @(Ler-Usuarios $bruto | Where-Object { $_.Id -ne 0 })
    if (-not $outros.Count) { Avisar "O celular não mostrou outro usuário. Resposta:`n$($bruto.Trim())"; return }
    $linhas = @("Segundo Espaço, $(Get-Date -Format 'dd/MM/yyyy HH:mm')", "Usuário em uso agora: $((Sh $a 'am get-current-user').Trim())")
    foreach ($u in $outros) {
        $linhas += '', "Usuário $($u.Id): $($u.Nome). $(if ($u.Ligado) { 'Ligado.' } else { 'Desligado: entre nele uma vez e teste de novo.' })"
        $apps = Sh $a "pm list packages -3 --user $($u.Id) 2>&1"
        $n = @($apps -split "`n" | Where-Object { $_ -match '^package:' }).Count
        $linhas += $(if ($n) { "Apps: dá para listar, $n instalados por você." } else { "Apps: não deu. $(Primeira-Linha $apps)" })
        foreach ($x in @(@('Fotos', 'images'), @('Vídeos', 'video'), @('Músicas', 'audio'))) {
            $r = Sh $a "content query --user $($u.Id) --uri content://media/external/$($x[1])/media --projection _id 2>&1"
            $n = @($r -split "`n" | Where-Object { $_ -match '^Row:' }).Count
            $linhas += $(if ($n) { "$($x[0]): o celular deixa listar, $n." } elseif ($r -match 'No result found') { "$($x[0]): deixa consultar, mas veio vazio." } else { "$($x[0]): não deu. $(Primeira-Linha $r)" })
        }
        $r = Sh $a "ls /storage/emulated/$($u.Id) 2>&1"
        $linhas += $(if ($r -match 'denied|No such') { "Pastas diretas: não deu. $(Primeira-Linha $r)" } else { 'Pastas diretas: abriram.' })
    }
    [void][IO.Directory]::CreateDirectory($Raiz)
    $arq = "$Raiz\segundo-espaco.txt"
    Set-Content -LiteralPath $arq ($linhas -join "`r`n") -Encoding UTF8
    Abrir-Relatorio $arq
}

# ---------- Instalação avançada ----------

$OpcoesDeInstalar = [ordered]@{
    todas  = 'Dar todas as permissões: o app já entra com câmera, microfone e o resto liberados.'
    antigo = 'App antigo: instala mesmo que o Android recuse por ser feito para versão velha.'
    voltar = 'Voltar versão: põe uma versão mais velha por cima. Em geral só funciona com apps de teste.'
    teste  = 'App de teste: aceita APK marcado pelo desenvolvedor como só para teste.'
    loja   = 'Dizer que veio da Play Store: alguns apps só abrem assim.'
    partes = 'Partes do mesmo app: os vários APKs escolhidos formam um app só.'
}

function Opcoes-Instalar($marcas, $usuario = $null) {
    $r = @('-r')
    if ($marcas.todas) { $r += '-g' }
    if ($marcas.antigo) { $r += '--bypass-low-target-sdk-block' }
    if ($marcas.voltar) { $r += '-d' }
    if ($marcas.teste) { $r += '-t' }
    if ($marcas.loja) { $r += '-i', 'com.android.vending' }
    if ($null -ne $usuario) { $r += '--user', "$usuario" }
    return $r
}

function Instalar-Avancado {
    $f = @(Escolher-Arquivos 'APKs para instalar' 'Aplicativo Android|*.apk')
    if (-not $f.Count) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $usuarios = @(Ler-Usuarios (Sh $a 'pm list users'))
    $j = Nova-Janela 'Instalação avançada'
    $caixas = foreach ($k in $OpcoesDeInstalar.Keys) {
        $c = New-Object Windows.Forms.CheckBox
        $c.Text = $OpcoesDeInstalar[$k]; $c.Tag = $k; $c.Width = 640; $c.Height = 52
        $j.Controls[0].Controls.Add($c)
        $c
    }
    $quem = New-Object Windows.Forms.ComboBox
    $quem.DropDownStyle = 'DropDownList'
    $quem.Width = 640
    $quem.AccessibleName = 'Instalar para qual usuário'
    [void]$quem.Items.Add('Todos os usuários do celular')
    foreach ($u in $usuarios) { [void]$quem.Items.Add("Só $($u.Nome) (usuário $($u.Id))") }
    $quem.SelectedIndex = 0
    $ok = Novo-Botao 'Instalar'
    $ok.DialogResult = 'OK'
    $j.AcceptButton = $ok
    $j.Controls[0].Controls.AddRange(@($quem, $ok))
    if ($j.ShowDialog() -ne 'OK') { return }
    $marcas = @{}
    foreach ($c in $caixas) { $marcas[$c.Tag] = $c.Checked }
    $usuario = if ($quem.SelectedIndex -gt 0) { $usuarios[$quem.SelectedIndex - 1].Id } else { $null }
    $extras = Opcoes-Instalar $marcas $usuario
    if ($marcas.partes -and $f.Count -gt 1) {
        $r = Rodar (@('-s', $a, 'install-multiple') + $extras + $f)
        if ($r.Texto -match 'Success') { Avisar 'Instalado.' } else { Avisar (Explicar $r.Texto) 'Warning' }
        return
    }
    $erros = @()
    foreach ($apk in $f) {
        $r = Rodar (@('-s', $a, 'install') + $extras + @($apk))
        if ($r.Texto -notmatch 'Success') { $erros += "$(Split-Path $apk -Leaf): $(Explicar $r.Texto)" }
    }
    if ($erros.Count) { Avisar "Instalados: $($f.Count - $erros.Count) de $($f.Count).`n`n$($erros -join "`n")" 'Warning' } else { Avisar "Instalados: $($f.Count)." }
}

# Escolhe um app instalado por você, fora os que mantêm o celular utilizável.
function Apps-Mexiveis([string]$a) {
    $protegidos = Ler-Protegidos (Sh $a 'settings get secure enabled_accessibility_services; settings get secure tts_default_synth; settings get secure default_input_method; cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME')
    $pacotes = @(Pacotes-Do-Usuario $a | Where-Object { $protegidos -notcontains $_ })
    $nomes = Nomes-Dos-Apps $a $pacotes
    return @($pacotes | ForEach-Object { [pscustomobject]@{ Pacote = $_; Nome = $nomes[$_] } } | Sort-Object Nome)
}

function Desinstalar-Mantendo {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $apps = @(Apps-Mexiveis $a)
    if (-not $apps.Count) { Avisar 'Não consegui ler a lista de apps.' 'Warning'; return }
    $n = Escolher-Item 'Desinstalar mantendo os dados' @($apps | ForEach-Object { $_.Nome }) 'Desinstalar'
    if ($n -lt 0) { return }
    if (-not (Confirmar "Desinstalar $($apps[$n].Nome) e deixar os dados guardados no celular?`n`nOs dados voltam quando instalar de novo o mesmo app, da mesma origem.")) { return }
    $r = Sh $a "pm uninstall -k --user 0 $($apps[$n].Pacote)"
    if ($r -match 'Success') { Avisar 'Desinstalado. Os dados ficaram.' } else { Avisar (Explicar $r) 'Warning' }
}

# ---------- Bancos e lojas ----------

function Parece-Banco-Ou-Loja([string]$pacote) {
    return $pacote -match 'itau|santander|com\.nu\.|bradesco|bancointer|\.caixa|mercadopago|picpay|paypal|walletnfcrel|shopee|amazon\.mShop|mercadolibre|luizalabs|ifood|ubercab|taxis99'
}

function Ler-Lista([string]$arquivo) {
    $l = Ler-Json $arquivo
    return @($l | ForEach-Object { $_ } | Where-Object { $_ })
}

function Guardar-Lista([string]$arquivo, $itens) { ConvertTo-Json -InputObject @($itens) -Depth 5 | Set-Content -LiteralPath $arquivo -Encoding UTF8 }

function Parece-Particular([string]$pacote) { return $pacote -match 'gallery|apps\.photos|whatsapp|telegram|messaging|\.mms|\.orca|instagram|\.gm$' }

function Bloquear-Apps([string]$arquivo = "$Base\escolhidos.json", [scriptblock]$padrao = { param($p) Parece-Banco-Ou-Loja $p }, [string]$titulo = 'Quais apps bloquear?') {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $apps = @(Apps-Mexiveis $a)
    # Galeria e mensagens de fábrica não aparecem entre os apps instalados por você.
    $nativos = @{ 'com.miui.gallery' = 'Galeria do celular'; 'com.google.android.apps.photos' = 'Google Fotos'; 'com.google.android.apps.messaging' = 'Mensagens do Google' }
    $tem = @(Pacotes-De (Sh $a 'pm list packages --user 0'))
    foreach ($p in $nativos.Keys) { if ($tem -contains $p -and @($apps | ForEach-Object { $_.Pacote }) -notcontains $p) { $apps += [pscustomobject]@{ Pacote = $p; Nome = $nativos[$p] } } }
    if (-not $apps.Count) { Avisar 'Não consegui ler a lista de apps.' 'Warning'; return }
    $escolha = @(Ler-Lista $arquivo)
    $marcados = [bool[]]@($apps | ForEach-Object { if ($escolha.Count) { $escolha -contains $_.Pacote } else { [bool](& $padrao $_.Pacote) } })
    $n = Marcar-Itens $titulo @($apps | ForEach-Object { $_.Nome }) $marcados 'Bloquear os marcados'
    if ($null -eq $n -or -not $n.Count) { return }
    $quais = @($n | ForEach-Object { $apps[$_].Pacote })
    Guardar-Lista $arquivo $quais
    $foram = @()
    foreach ($p in $quais) { if ((Sh $a "pm suspend --user 0 $p 2>&1") -match 'suspended state: true') { $foram += $p } }
    Guardar-Lista "$Base\bloqueados.json" @(@(Ler-Lista "$Base\bloqueados.json") + $foram | Select-Object -Unique)
    if ($foram.Count -lt $quais.Count) { Avisar "Bloqueados: $($foram.Count) de $($quais.Count). O celular não deixou os outros." 'Warning' }
    else { Avisar "Bloqueados: $($foram.Count) apps. Use Pegar de volta para liberar." }
}

function Liberar-Apps {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $lista = @(Ler-Lista "$Base\bloqueados.json")
    if (-not $lista.Count) { Avisar 'Não há app bloqueado por este programa.'; return }
    $sobrou = @($lista | Where-Object { (Sh $a "pm unsuspend --user 0 $_ 2>&1") -notmatch 'suspended state: false' })
    Guardar-Lista "$Base\bloqueados.json" $sobrou
    if ($sobrou.Count) { Avisar "Não consegui liberar: $($sobrou -join ', ')" 'Warning' } else { Avisar "Liberados: $($lista.Count) apps." }
}

# ---------- Bateria ----------

# Seção "Estimated power use (mAh)" de: dumpsys batterystats --charged
function Ler-Gasto([string]$texto) {
    $i = $texto.IndexOf('Estimated power use')
    if ($i -lt 0) { return }
    $todos = foreach ($linha in ($texto.Substring($i) -split "`n")) {
        if ($linha -match '^\s*(?i:uid) (u0a(\d+)|\d+):\s*([\d\.]+)') {
            $uid = if ($Matches[2]) { 10000 + [int]$Matches[2] } else { [int]$Matches[1] }
            [pscustomobject]@{ Uid = $uid; Mah = [double]::Parse($Matches[3], [Globalization.CultureInfo]::InvariantCulture) }
        }
    }
    return @($todos | Sort-Object Mah -Descending)
}

function Quem-Gastou {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $gasto = @(Ler-Gasto (Sh $a 'dumpsys batterystats --charged'))
    $uids = @{}
    foreach ($linha in ((Sh $a 'pm list packages -U') -split "`n")) {
        if ($linha -match '^package:([\w\.]+) uid:(\d+)' -and -not $uids.ContainsKey([int]$Matches[2])) { $uids[[int]$Matches[2]] = $Matches[1] }
    }
    $top = @($gasto | Where-Object { $uids.ContainsKey($_.Uid) -and $_.Mah -gt 0 } | Select-Object -First 15)
    if (-not $top.Count) { Avisar 'O celular ainda não mediu nada desde a última carga.'; return }
    $nomes = Nomes-Dos-Apps $a @($top | ForEach-Object { $uids[$_.Uid] })
    $n = 0
    [void](Escolher-Item 'Quem mais gastou desde a última carga' @($top | ForEach-Object { $n++; "$n. $($nomes[$uids[$_.Uid]]): $([math]::Round($_.Mah)) mAh" }) 'Fechar')
}

# ---------- Apps de fábrica ----------

# Só o que está aqui pode ser desligado: nada disto faz falta para o celular funcionar.
$DeFabrica = [ordered]@{
    'com.miui.msa.global'                = 'Anúncios da Xiaomi'
    'com.miui.analytics'                 = 'Coleta de estatísticas da Xiaomi'
    'com.miui.android.fashiongallery'    = 'Carrossel de papel de parede com propaganda'
    'com.miui.fashiongallery'            = 'Carrossel de papel de parede'
    'com.facebook.appmanager'            = 'Instalador escondido do Facebook'
    'com.facebook.services'              = 'Serviços escondidos do Facebook'
    'com.facebook.system'                = 'Sistema do Facebook'
    'com.amazon.appmanager'              = 'Gerenciador de apps da Amazon'
    'com.xiaomi.mipicks'                 = 'Loja GetApps da Xiaomi'
    'com.xiaomi.glgm'                    = 'Central de jogos da Xiaomi'
    'com.mi.globalbrowser'               = 'Navegador da Xiaomi'
    'com.miui.videoplayer'               = 'Player de vídeo da Xiaomi'
    'com.miui.player'                    = 'Player de música da Xiaomi'
    'com.miui.yellowpage'                = 'Páginas amarelas da Xiaomi'
    'com.mi.global.shop'                 = 'Loja Xiaomi'
    'com.mi.global.pocobbs'              = 'Comunidade POCO'
}

function Pacotes-De([string]$texto) { return @($texto -split "`n" | ForEach-Object { if ($_ -match '^package:([\w\.]+)') { $Matches[1] } }) }

function Apps-De-Fabrica {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    # -u inclui os que foram tirados deste usuário; sistema são os que dá para devolver depois.
    $tem = @(Pacotes-De (Sh $a 'pm list packages -u --user 0'))
    $instalados = @(Pacotes-De (Sh $a 'pm list packages --user 0'))
    $sistema = @(Pacotes-De (Sh $a 'pm list packages -u -s --user 0'))
    $fora = @(Pacotes-De (Sh $a 'pm list packages -d --user 0')) + @($tem | Where-Object { $instalados -notcontains $_ })
    $lista = @($DeFabrica.Keys | Where-Object { $tem -contains $_ })
    if (-not $lista.Count) { Avisar 'Nenhum dos apps de fábrica conhecidos está no celular.'; return }
    $n = Marcar-Itens 'Marcado fica desligado' @($lista | ForEach-Object { $DeFabrica[$_] }) ([bool[]]@($lista | ForEach-Object { $fora -contains $_ })) 'Aplicar'
    if ($null -eq $n) { return }
    $desligados = 0; $religados = 0; $falhas = @(); $motivos = @()
    for ($k = 0; $k -lt $lista.Count; $k++) {
        $p = $lista[$k]
        $quer = $n -contains $k
        if ($quer -eq ($fora -contains $p)) { continue }
        if ($quer) {
            $r1 = Sh $a "pm disable-user --user 0 $p 2>&1"
            $r2 = ''
            $foi = $r1 -match 'new state: disabled'
            # O HyperOS não deixa desligar os apps da Xiaomi: tira só deste usuário, o que se desfaz aqui mesmo.
            # Só app de sistema, porque o APK continua no celular.
            if (-not $foi -and $sistema -contains $p) { $r2 = Sh $a "pm uninstall -k --user 0 $p 2>&1"; $foi = $r2 -match 'Success' }
            if ($foi) { $desligados++ } else { $falhas += $DeFabrica[$p]; $motivos += "$p. Desligar: $("$r1".Trim()) Remover: $("$r2".Trim())" }
        }
        else {
            if ($instalados -notcontains $p) { [void](Sh $a "cmd package install-existing --user 0 $p 2>&1") }
            $r1 = Sh $a "pm enable --user 0 $p 2>&1"
            if ($r1 -match 'new state: (enabled|default)') { $religados++ } else { $falhas += $DeFabrica[$p]; $motivos += "$p. Religar: $("$r1".Trim())" }
        }
    }
    $t = "Desligados: $desligados. Religados: $religados."
    if ($falhas.Count) { $t += "`nO celular não deixou: $($falhas -join ', ')" }
    # Copia sempre, com o estado de cada app: serve também quando parece que nada aconteceu.
    $depois = @(Pacotes-De (Sh $a 'pm list packages --user 0'))
    $parados = @(Pacotes-De (Sh $a 'pm list packages -d --user 0'))
    $estado = for ($k = 0; $k -lt $lista.Count; $k++) {
        $p = $lista[$k]
        $agora = if ($depois -notcontains $p) { 'fora do usuário' } elseif ($parados -contains $p) { 'desligado' } else { 'ligado' }
        "$p. Marcado: $(if ($n -contains $k) { 'sim' } else { 'não' }). Agora: $agora."
    }
    [Windows.Forms.Clipboard]::SetText((@('Apps de fábrica, versão 2', $t) + $estado + $motivos) -join "`r`n")
    Avisar "$t`nRelatório copiado: cole na conversa com o assistente." $(if ($falhas.Count) { 'Warning' } else { 'Information' })
}

# ---------- Avisos do celular no PC ----------

function Avisos-Novos($lista, [hashtable]$vistos) {
    foreach ($n in $lista) {
        $chave = "$($n.Pacote)|$($n.Titulo)|$($n.Texto)"
        if (-not $vistos.ContainsKey($chave)) { $vistos[$chave] = $true; $n }
    }
}

function Ligar-Avisos {
    Start-Process powershell -WindowStyle Hidden -ArgumentList "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$Base\poco.ps1`" -Acao avisos"
}

function Precisa-Vigiar {
    $aj = Ler-Ajustes
    return [bool]($aj.FalarAvisos -or $aj.AvisarConexao -or @(Ler-Lista "$Base\fila.json").Count)
}

function Vigiar-Avisos {
    $unico = New-Object Threading.Mutex($false, 'PocoWifiAvisos')
    if (-not $unico.WaitOne(0)) { return }
    $vistos = @{}
    $primeira = $true
    $estava = $false
    while (Precisa-Vigiar) {
        try {
            $aj = Ler-Ajustes
            $a = Conectar 1
            if ($a) {
                if (-not $estava -and $aj.AvisarConexao) { Falar "Celular conectado. Bateria $((Situacao $a).Bateria)." }
                $n = Esvaziar-Fila $a
                if ($n) { Falar "Fila de envio: $n arquivo no celular." }
                if ($aj.FalarAvisos) {
                    $novos = @(Avisos-Novos (Ler-Notificacoes (Sh $a 'dumpsys notification --noredact')) $vistos)
                    if (-not $primeira -and $novos.Count) {
                        $nomes = Nomes-Dos-Apps $a @($novos | ForEach-Object { $_.Pacote } | Select-Object -Unique)
                        foreach ($x in @($novos | Select-Object -First 3)) { Falar "$($nomes[$x.Pacote]). $($x.Titulo). $($x.Texto)" }
                    }
                    $primeira = $false
                }
            }
            $estava = [bool]$a
        }
        catch { }
        Start-Sleep -Seconds 8
    }
}

# ---------- O próprio programa ----------

$Atualizacao = "https://raw.githubusercontent.com/$Repo/claude/friendly-tesla-cr3340/poco-wifi/instalar-poco-wifi.cmd"

# Devolve o programa de dentro do instalador, ou $null se veio quebrado.
function Extrair-Programa([string]$instalador) {
    $i = $instalador.IndexOf('#:' + 'PS')
    if ($i -lt 0) { return $null }
    $codigo = $instalador.Substring($i)
    $erros = $null
    [void][Management.Automation.Language.Parser]::ParseInput($codigo, [ref]$null, [ref]$erros)
    if (@($erros).Count) { return $null }
    return $codigo
}

function Atualizar-Programa {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $web = New-Object Net.WebClient
    $web.Encoding = [Text.Encoding]::UTF8
    $novo = Extrair-Programa ($web.DownloadString($Atualizacao))
    if (-not $novo) { Avisar 'O arquivo baixado veio incompleto. Nada foi mudado.' 'Warning'; return }
    $atual = [IO.File]::ReadAllText("$Base\poco.ps1", [Text.Encoding]::UTF8)
    if ($atual.TrimStart([char]0xFEFF) -ceq $novo) { Avisar 'Já está na versão mais nova.'; return }
    [IO.File]::WriteAllText("$Base\poco.ps1", $novo, (New-Object Text.UTF8Encoding $true))
    Falar 'Atualizado. Abrindo de novo.'
    Start-Process powershell -ArgumentList "-NoProfile -ExecutionPolicy Bypass -STA -WindowStyle Hidden -File `"$Base\poco.ps1`""
    $script:Principal.Close()
}

# Duplo clique num .apk manda instalar no celular (só nesta conta do Windows).
function Registrar-Apk([bool]$ligar) {
    $ext = 'HKCU:\Software\Classes\.apk'
    $tipo = 'HKCU:\Software\Classes\PocoWifi.apk'
    if ($ligar) {
        [void](New-Item "$tipo\shell\open\command" -Force)
        Set-ItemProperty "$tipo\shell\open\command" '(default)' "powershell -NoProfile -ExecutionPolicy Bypass -STA -WindowStyle Hidden -File `"$Base\poco.ps1`" -Acao apk `"%1`""
        if (-not (Test-Path $ext)) { [void](New-Item $ext -Force) }
        Set-ItemProperty $ext '(default)' 'PocoWifi.apk'
    }
    elseif (Test-Path $tipo) {
        Remove-Item $tipo -Recurse -Force
        if ((Get-ItemProperty $ext -ErrorAction SilentlyContinue).'(default)' -eq 'PocoWifi.apk') { Set-ItemProperty $ext '(default)' '' }
    }
}

function Instalar-No-Celular([string[]]$apks) {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    foreach ($apk in $apks) {
        $nome = Split-Path $apk -Leaf
        if (-not (Confirmar "Instalar $nome no celular?")) { continue }
        $e = Instalar-Arquivo $a $apk
        if ($e) { Avisar "${nome}: $e" 'Warning' } else { Avisar "$nome instalado no celular." }
    }
}

# ---------- Contatos, códigos e cópias ----------

function Numero-Copiado([string]$texto) {
    if ($texto.Trim() -notmatch '^\+?[\d \-\(\)\.]{8,20}$') { return '' }
    $n = $texto -replace '\D', ''
    if ($texto.Trim().StartsWith('+55')) { $n = $n.Substring(2) }
    return $n
}

function Ler-Codigo($notificacoes) {
    foreach ($n in $notificacoes) {
        $t = "$($n.Titulo) $($n.Texto)"
        if ($t -notmatch '(?i)c[oó]d|code|verifica|senha|token|\bpin\b') { continue }
        if ($t -match '(?<![\d.,/:])(\d{3}[- ]\d{3}|\d{4,8})(?![\d/:]|[.,]\d)') { [pscustomobject]@{ Pacote = $n.Pacote; Codigo = ($Matches[1] -replace '\D', '') } }
    }
}

function Codigo-De-Verificacao {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $c = @(Ler-Codigo (Ler-Notificacoes (Sh $a 'dumpsys notification --noredact')))
    if (-not $c.Count) { Avisar 'Não achei código nas notificações que estão no celular.'; return }
    $nomes = Nomes-Dos-Apps $a @($c | ForEach-Object { $_.Pacote } | Select-Object -Unique)
    $i = 0
    if ($c.Count -gt 1) {
        $i = Escolher-Item 'Qual código copiar' @($c | ForEach-Object { "$($nomes[$_.Pacote]): $($_.Codigo)" }) 'Copiar'
        if ($i -lt 0) { return }
    }
    [Windows.Forms.Clipboard]::SetText($c[$i].Codigo)
    Avisar "Código de $($nomes[$c[$i].Pacote]) copiado: $($c[$i].Codigo.ToCharArray() -join ' ')"
}

# O scrcpy, sem imagem nem som, passa para o PC tudo o que for copiado no celular.
function Receber-Copiado {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $exe = Baixar-Scrcpy
    Avisar "Vai abrir uma janela pequena. Enquanto ela estiver aberta, o que você copiar no celular cola no computador.`n`nPara ditar: fale num bloco de notas do celular, copie e cole aqui. Feche com Alt+F4."
    $env:ADB = $Adb
    Start-Process $exe @('-s', $a, '--no-video', '--no-audio', '--window-title=Copiar-do-celular')
}

# ---------- Fila de envio ----------

function Guardar-Na-Fila([string[]]$caminhos) {
    Guardar-Lista "$Base\fila.json" @(@(Ler-Lista "$Base\fila.json") + $caminhos | Select-Object -Unique)
}

function Esvaziar-Fila([string]$a) {
    $fila = @(Ler-Lista "$Base\fila.json")
    if (-not $fila.Count) { return 0 }
    $sobrou = @()
    $foram = 0
    foreach ($c in $fila) {
        if (-not (Test-Path -LiteralPath $c)) { continue }
        if ((Rodar @('-s', $a, 'push', $c, $Destino)).Ok) { $foram++ } else { $sobrou += $c }
    }
    Guardar-Lista "$Base\fila.json" $sobrou
    return $foram
}

# ---------- Música, áudio e APK de link ----------

function Musica-Por-Pasta {
    $d = New-Object Windows.Forms.FolderBrowserDialog
    $d.Description = 'Pasta do álbum para mandar ao celular'
    if ($d.ShowDialog() -ne 'OK') { return }
    $pasta = $d.SelectedPath.TrimEnd('\')
    $itens = @(Get-ChildItem -LiteralPath $pasta -Recurse -File | Where-Object { $_.Name -match '\.(mp3|m4a|flac|ogg|opus|wav|aac|wma|jpg|jpeg|png)$' })
    if (-not @($itens | Where-Object { $_.Name -notmatch '\.(jpg|jpeg|png)$' }).Count) { Avisar 'Não há música nessa pasta.'; return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $album = Split-Path $pasta -Leaf
    $ok = 0; $n = 0
    foreach ($f in $itens) {
        $n++
        Titulo "Mandando $n de $($itens.Count)"
        Bipar-Progresso ($n / $itens.Count)
        $resto = $f.FullName.Substring($pasta.Length + 1).Replace('\', '/')
        $alvo = "/sdcard/Music/$album/$resto"
        [void](No-Celular $a "mkdir -p -- $(Aspas ($alvo -replace '/[^/]+$', ''))")
        if ((Rodar @('-s', $a, 'push', $f.FullName, $alvo)).Ok) { $ok++ }
    }
    Titulo 'Poco Wifi'
    Avisar "Álbum ${album}: $ok de $($itens.Count) arquivos no celular, na pasta Music."
}

function Gravar-Voz {
    if (-not ('PocoWifi.Mci' -as [type])) {
        Add-Type -Namespace PocoWifi -Name Mci -MemberDefinition '[DllImport("winmm.dll", CharSet = CharSet.Unicode)] public static extern int mciSendString(string comando, System.Text.StringBuilder volta, int tamanho, System.IntPtr janela);'
    }
    function Mci([string]$c) { return [PocoWifi.Mci]::mciSendString($c, $null, 0, [IntPtr]::Zero) }
    Avisar "Depois do OK a gravação começa. Espere o leitor calar, fale, e aperte OK de novo para parar.`n`nÉ usado o microfone do computador."
    if ((Mci 'open new type waveaudio alias voz') -ne 0) { Avisar 'Não achei microfone.' 'Warning'; return $null }
    $arquivo = "$Raiz\recados\recado-$(Get-Date -Format 'yyyyMMdd-HHmmss').wav"
    try {
        [void](Mci 'set voz bitspersample 16 channels 1 samplespersec 44100 alignment 2 bytespersec 88200')
        if ((Mci 'record voz') -ne 0) { Avisar 'Não consegui gravar.' 'Warning'; return $null }
        [void][Windows.Forms.MessageBox]::Show('Gravando. OK para parar.', 'Poco Wifi', 'OK', 'None')
        [void](Mci 'stop voz')
        [void][IO.Directory]::CreateDirectory("$Raiz\recados")
        [void](Mci "save voz `"$arquivo`"")
    }
    finally { [void](Mci 'close voz') }
    return $arquivo
}

function Recado-Com-Voz {
    $i = Escolher-Item 'Áudio para tocar no celular' @('Gravar agora com o microfone', 'Escolher um áudio do computador') 'Continuar'
    if ($i -lt 0) { return }
    $f = if ($i -eq 0) { Gravar-Voz } else { @(Escolher-Arquivos 'Áudio para tocar no celular' 'Áudio|*.mp3;*.ogg;*.wav;*.m4a')[0] }
    if (-not $f -or -not (Test-Path -LiteralPath $f)) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $nome = "poco-recado-$(Get-Date -Format 'HHmmss')$([IO.Path]::GetExtension($f))"
    [void](No-Celular $a 'mkdir -p /sdcard/Music/PocoWifi')
    if (-not (Rodar @('-s', $a, 'push', $f, "/sdcard/Music/PocoWifi/$nome")).Ok) { Avisar 'Não consegui mandar o áudio.' 'Warning'; return }
    Start-Sleep -Seconds 2
    $q = No-Celular $a "content query --uri content://media/external/audio/media --projection _id --where $(Aspas "_display_name='$nome'")"
    if ($q -notmatch '_id=(\d+)') { Avisar "O áudio está no celular, em Music/PocoWifi, mas não consegui tocar sozinho." 'Warning'; return }
    $id = $Matches[1]
    [void](Sh $a 'cmd media_session volume --stream 3 --set 12')
    $tipo = @{ '.wav' = 'audio/wav'; '.mp3' = 'audio/mpeg'; '.ogg' = 'audio/ogg'; '.m4a' = 'audio/mp4' }[[IO.Path]::GetExtension($f).ToLower()]
    [void](Sh $a "am start -a android.intent.action.VIEW -d content://media/external/audio/media/$id -t $tipo --grant-read-uri-permission")
    Avisar 'Mandado. O celular deve abrir o áudio no tocador.'
}

function Instalar-De-Link {
    $copiado = [Windows.Forms.Clipboard]::GetText().Trim()
    if ($copiado -notmatch '^https://\S+$') { $copiado = '' }
    $url = [Microsoft.VisualBasic.Interaction]::InputBox('Endereço do APK. Tem que começar com https.', 'Poco Wifi', $copiado).Trim()
    if (-not $url) { return }
    if ($url -notmatch '^https://\S+$') { Avisar 'O endereço precisa começar com https.' 'Warning'; return }
    $pasta = "$Raiz\apks-de-link"
    [void][IO.Directory]::CreateDirectory($pasta)
    $apk = "$pasta\baixado-$(Get-Date -Format 'yyyyMMdd-HHmmss').apk"
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    Titulo 'Baixando o APK'
    Invoke-WebRequest $url -OutFile $apk -UseBasicParsing
    Titulo 'Poco Wifi'
    $b = New-Object byte[] 2
    $s = [IO.File]::OpenRead($apk)
    try { [void]$s.Read($b, 0, 2) } finally { $s.Close() }
    if ($b[0] -ne 0x50 -or $b[1] -ne 0x4B) { Remove-Item -LiteralPath $apk; Avisar 'O endereço não entregou um APK. Talvez seja a página de download, não o arquivo.' 'Warning'; return }
    if (-not (Confirmar "Baixado, $(Tamanho-Legivel (Get-Item -LiteralPath $apk).Length). Instalar só se você confia nesse endereço. Instalar no celular?")) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $e = Instalar-Arquivo $a $apk
    if ($e) { Avisar $e 'Warning' } else { Avisar 'Instalado.' }
}

# ---------- Repetidos e relatório da semana ----------

# Recebe arquivos com Tamanho e Caminho, e a tabela caminho -> md5. Devolve os grupos iguais.
function Agrupar-Repetidos($arquivos, [hashtable]$hashes) {
    $mapa = @{}
    foreach ($f in $arquivos) {
        if (-not $hashes.ContainsKey($f.Caminho)) { continue }
        $k = "$($f.Tamanho)|$($hashes[$f.Caminho])"
        if (-not $mapa.ContainsKey($k)) { $mapa[$k] = @() }
        $mapa[$k] += $f
    }
    foreach ($g in $mapa.Values) {
        if ($g.Count -gt 1) { , @($g | Sort-Object @{ Expression = { $_.Caminho.Length } }, Caminho) }
    }
}

function Limpar-Repetidos {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    Falar 'Procurando. Pode demorar.'
    $todos = @(Listar-Novos $a @('/sdcard/DCIM', '/sdcard/Pictures', '/sdcard/Download', '/sdcard/Documents', '/sdcard/Music', '/sdcard/Movies', '/sdcard/Android/media') '-size +100k')
    $suspeitos = @($todos | Group-Object Tamanho | Where-Object { $_.Count -gt 1 } | ForEach-Object { $_.Group })
    if (-not $suspeitos.Count) { Avisar 'Não achei arquivos repetidos.'; return }
    $hashes = @{}
    for ($i = 0; $i -lt $suspeitos.Count; $i += 30) {
        Titulo "Comparando $i de $($suspeitos.Count)"
        $lote = $suspeitos[$i..([math]::Min($i + 29, $suspeitos.Count - 1))]
        $saida = No-Celular $a ("md5sum -- " + (($lote | ForEach-Object { Aspas $_.Caminho }) -join ' ') + ' 2>/dev/null')
        foreach ($l in ($saida -split "`n")) { if ($l.TrimEnd("`r") -match '^([0-9a-f]{32})  (.+)$') { $hashes[$Matches[2]] = $Matches[1] } }
    }
    Titulo 'Poco Wifi'
    $grupos = @(Agrupar-Repetidos $suspeitos $hashes)
    if (-not $grupos.Count) { Avisar 'Não achei arquivos repetidos.'; return }
    $copias = @(); $rotulos = @()
    foreach ($g in $grupos) {
        for ($k = 1; $k -lt $g.Count; $k++) {
            $copias += [pscustomobject]@{ Pasta = $false; Tamanho = $g[$k].Tamanho; Caminho = $g[$k].Caminho; Nome = ($g[$k].Caminho -split '/')[-1] }
            $rotulos += "$($g[$k].Caminho.Substring(8)), $(Tamanho-Legivel $g[$k].Tamanho). Igual a $($g[0].Caminho.Substring(8))"
        }
    }
    $n = Marcar-Itens "Repetidos: $($copias.Count). Marque o que apagar" $rotulos ([bool[]]@($copias | ForEach-Object { $false })) 'Apagar os marcados'
    if ($null -eq $n -or -not $n.Count) { return }
    [void](Apagar-Itens $a @($n | ForEach-Object { $copias[$_] }))
}

function Texto-Da-Semana($agora, $antes) {
    $l = @("Espaço livre: $(Tamanho-Legivel $agora.Livre). Bateria: $($agora.Bateria).")
    if (-not $antes) { return ($l + 'Este é o primeiro relatório: a comparação começa no próximo.') -join "`n" }
    $d = [int64]$agora.Livre - [int64]$antes.Livre
    $l += "Desde $($antes.Data): espaço livre $(if ($d -ge 0) { 'subiu' } else { 'caiu' }) $(Tamanho-Legivel ([math]::Abs($d)))."
    $novos = @($agora.Apps | Where-Object { @($antes.Apps) -notcontains $_ })
    $l += if ($novos.Count) { "Apps novos: $($novos -join ', ')." } else { 'Nenhum app novo.' }
    foreach ($k in $agora.Pastas.Keys) {
        $velho = [int64]$antes.Pastas.$k
        $mais = [int64]$agora.Pastas[$k] - $velho
        if ($velho -and $mais -gt 100MB) { $l += "$k cresceu $(Tamanho-Legivel $mais)." }
    }
    return $l -join "`n"
}

function Relatorio-Da-Semana {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $s = Situacao $a
    $agora = @{ Data = (Get-Date -Format 'dd/MM'); Dia = (Get-Date -Format 'yyyy-MM-dd'); Livre = $s.LivreBytes; Bateria = $s.Bateria; Apps = @(Pacotes-Do-Usuario $a); Pastas = @{} }
    foreach ($l in ((Sh $a 'cd /sdcard && du -sk DCIM Pictures Download Music Movies Documents Android/media 2>/dev/null') -split "`n")) {
        if ($l -match '^(\d+)\s+(.+?)\s*$') { $agora.Pastas[$Matches[2]] = [int64]$Matches[1] * 1024 }
    }
    $antes = Ler-Json "$Base\semana.json"
    $texto = Texto-Da-Semana $agora $antes
    Copiar-Relatorio $texto
    Avisar $texto
    # A base da comparação só muda depois de seis dias.
    if (-not $antes -or ((Get-Date) - [datetime]$antes.Dia).TotalDays -ge 6) { $agora | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath "$Base\semana.json" -Encoding UTF8 }
}

# ---------- Rotinas ----------

$Passos = [ordered]@{
    backup  = 'Copiar fotos e vídeos novos para o D'
    brilho  = 'Brilho no mínimo'
    mudo    = 'Volume de mídia zerado'
    dnd     = 'Ligar não perturbe'
    semdnd  = 'Desligar não perturbe'
    escuro  = 'Modo escuro'
    claro   = 'Modo claro'
    alarme  = 'Criar um alarme'
}

function Comandos-Do-Passo([string]$passo, [string]$alarme) {
    switch ($passo) {
        'brilho' { 'settings put system screen_brightness_mode 0'; 'cmd display set-brightness 0.05' }
        'mudo' { 'cmd media_session volume --stream 3 --set 0' }
        'dnd' { 'cmd notification set_dnd priority' }
        'semdnd' { 'cmd notification set_dnd off' }
        'escuro' { 'cmd uimode night yes' }
        'claro' { 'cmd uimode night no' }
        'alarme' { if ($alarme -match '^(\d{1,2})[:h](\d\d)$') { "am start -a android.intent.action.SET_ALARM --ei android.intent.extra.alarm.HOUR $([int]$Matches[1]) --ei android.intent.extra.alarm.MINUTES $([int]$Matches[2]) --ez android.intent.extra.alarm.SKIP_UI true" } }
    }
}

function Rodar-Rotina($r) {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $falhas = @()
    foreach ($p in $r.Passos) {
        if ($p -eq 'backup') { [void](Puxar $a @(Listar-Novos $a @('/sdcard/DCIM') | Where-Object { Falta-No-PC $_ })); continue }
        foreach ($c in @(Comandos-Do-Passo $p $r.Alarme)) { if (Bloqueado (Sh $a $c)) { $falhas += $Passos[$p] } }
    }
    if ($falhas.Count) { Avisar "Rotina $($r.Nome) feita, menos: $(($falhas | Select-Object -Unique) -join ', ')." 'Warning' } else { Avisar "Rotina $($r.Nome) feita." }
}

function Rotinas {
    $lista = @(Ler-Lista "$Base\rotinas.json")
    $i = Escolher-Item 'Rotinas' @(@($lista | ForEach-Object { "Rodar: $($_.Nome)" }) + 'Criar rotina nova' + 'Apagar uma rotina') 'Escolher'
    if ($i -lt 0) { return }
    if ($i -lt $lista.Count) { Rodar-Rotina $lista[$i]; return }
    if ($i -eq $lista.Count) {
        $nome = Perguntar 'Nome da rotina, por exemplo: noite'
        if (-not $nome) { return }
        $ids = @($Passos.Keys)
        $n = Marcar-Itens "O que a rotina $nome faz" @($Passos.Values) ([bool[]]@($ids | ForEach-Object { $false })) 'Guardar'
        if ($null -eq $n -or -not $n.Count) { return }
        $feitos = @($n | ForEach-Object { $ids[$_] })
        $hora = ''
        if ($feitos -contains 'alarme') {
            $hora = Perguntar 'Hora do alarme, por exemplo 7:30'
            if ($hora -notmatch '^([01]?\d|2[0-3])[:h][0-5]\d$') { Avisar 'Hora inválida. A rotina não foi guardada.' 'Warning'; return }
        }
        Guardar-Lista "$Base\rotinas.json" @(@($lista | Where-Object { $_.Nome -ne $nome }) + [pscustomobject]@{ Nome = $nome; Passos = $feitos; Alarme = $hora })
        Avisar "Rotina $nome guardada."
        return
    }
    if (-not $lista.Count) { return }
    $k = Escolher-Item 'Qual rotina apagar' @($lista | ForEach-Object { $_.Nome }) 'Apagar'
    if ($k -lt 0) { return }
    Guardar-Lista "$Base\rotinas.json" @($lista | Where-Object { $_.Nome -ne $lista[$k].Nome })
    Avisar 'Rotina apagada.'
}

# ---------- Cópia da configuração ----------

$DaConfiguracao = 'ajustes.json', 'contatos.json', 'rotinas.json', 'favoritos.json', 'emprestar.json', 'perfis.json', 'pastas.json', 'escolhidos.json', 'visita.json', 'bloqueados.json', 'preferido.txt', 'limite.txt', 'semana.json', 'sincronia.json'

function Guardar-Configuracao {
    $itens = @($DaConfiguracao | ForEach-Object { "$Base\$_" } | Where-Object { Test-Path -LiteralPath $_ })
    if (-not $itens.Count) { Avisar 'Ainda não há nada configurado.'; return }
    [void][IO.Directory]::CreateDirectory($Raiz)
    $zip = "$Raiz\configuracao-poco-wifi.zip"
    Compress-Archive -LiteralPath $itens -DestinationPath $zip -Force
    Avisar "Guardado em $zip. Se o PC for formatado, só o disco C, o arquivo continua no D. Vale copiar para outro lugar também."
}

function Restaurar-Configuracao {
    $f = @(Escolher-Arquivos 'Cópia da configuração' 'Cópia do Poco Wifi|*.zip')
    if (-not $f.Count) { return }
    if (-not (Confirmar 'Substituir os ajustes e listas atuais pelos dessa cópia?')) { return }
    $temp = "$Base\restaurar"
    if (Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp -Recurse -Force }
    Expand-Archive -LiteralPath $f[0] -DestinationPath $temp -Force
    $n = 0
    foreach ($nome in $DaConfiguracao) { if (Test-Path -LiteralPath "$temp\$nome") { Copy-Item -LiteralPath "$temp\$nome" "$Base\$nome" -Force; $n++ } }
    Remove-Item -LiteralPath $temp -Recurse -Force
    if ($n) { [void](Aplicar-Ajustes (Ler-Ajustes)) }
    Avisar "Restaurados: $n. Feche e abra o programa."
}

# ---------- Argus: os olhos no celular ----------

$ArgusPacote = 'br.argus.app'
$ArgusServico = 'br.argus.app/br.argus.app.OlhoService'

function Uri-Argus([string]$comando, [string]$p = '') {
    $uri = "content://br.argus.app.pc/$comando"
    if ($p) { $uri += '?p=' + [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($p)).Replace('+', '-').Replace('/', '_').TrimEnd('=') }
    return $uri
}

# Primeira linha OK ou "ERRO motivo"; a última é FIM.
function Ler-Argus([string]$texto) {
    $l = @($texto -split "`n" | ForEach-Object { $_.TrimEnd("`r") } | Where-Object { $_ })
    if (-not $l.Count -or ($l[-1] -ne 'FIM')) { return [pscustomobject]@{ Ok = $false; Erro = 'o Argus não respondeu. Ele está instalado e atualizado?'; Linhas = @() } }
    if ($l[0] -ne 'OK') { return [pscustomobject]@{ Ok = $false; Erro = ($l[0] -replace '^ERRO\s*', ''); Linhas = @() } }
    $meio = if ($l.Count -gt 2) { @($l[1..($l.Count - 2)]) } else { @() }
    return [pscustomobject]@{ Ok = $true; Erro = ''; Linhas = $meio }
}

function Argus([string]$a, [string]$comando, [string]$p = '') {
    $r = Ler-Argus (Sh $a "content read --uri '$(Uri-Argus $comando $p)'")
    if (-not $r.Ok) { Avisar "Argus: $($r.Erro)" 'Warning' }
    return $r
}

function Ler-Tela($linhas) {
    foreach ($l in $linhas) {
        $c = $l -split "`t"
        if ($c.Count -ge 4 -and $c[0] -match '^\d+$') {
            $rotulo = if ($c[2]) { $c[2] } else { 'sem rótulo' }
            [pscustomobject]@{ N = $c[0]; Texto = "$rotulo, $($c[1])$(if ($c[3] -eq 'sim') { ', clicável' })" }
        }
    }
}

# Deixa o Argus instalado e ligado na acessibilidade. Devolve o aparelho, ou nada.
function Preparar-Argus {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    if (-not ((Sh $a "pm path $ArgusPacote") -match 'package:')) {
        if (-not (Confirmar 'O Argus ainda não está no celular. Instalar agora?')) { return }
        $app = @(Listar-Apps | Where-Object { $_.Nome -eq 'argus' })
        if (-not $app.Count) { Avisar 'O Argus ainda não foi compilado.' 'Warning'; return }
        $e = Baixar-E-Instalar $a $app[0]
        if ($e) { Avisar $e 'Warning'; return }
    }
    $atual = (Sh $a 'settings get secure enabled_accessibility_services').Trim()
    if ($atual -notlike "*$ArgusPacote/*") {
        if (-not (Confirmar 'Ligar o Argus na acessibilidade? Ligado, ele lê a tela dos apps e toca nela.')) { return }
        $lista = @($atual -split ':' | Where-Object { $_ -and $_ -ne 'null' }) + $ArgusServico
        $e = Definir-Config $a 'secure' 'enabled_accessibility_services' ($lista -join ':') 'Ligou o Argus'
        if ($e) { Avisar $e 'Warning'; return }
        [void](Sh $a 'settings put secure accessibility_enabled 1')
        Start-Sleep -Seconds 1
    }
    # A notificação do teste traz Marcar problema e Terminar.
    [void](Sh $a "pm grant $ArgusPacote android.permission.POST_NOTIFICATIONS")
    return $a
}

function Desligar-Argus {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $atual = (Sh $a 'settings get secure enabled_accessibility_services').Trim()
    $lista = @($atual -split ':' | Where-Object { $_ -and $_ -ne 'null' -and $_ -notlike "$ArgusPacote/*" }) -join ':'
    if (-not $lista) { $e = Sh $a 'settings delete secure enabled_accessibility_services' }
    else { $e = Definir-Config $a 'secure' 'enabled_accessibility_services' $lista '' }
    Avisar 'Argus desligado.'
}

function Ver-Pelo-Argus {
    $a = Preparar-Argus
    if (-not $a) { return }
    $j = Nova-Janela 'Tela do celular'
    $j.Ajuda = 'Enter toca no item. Backspace volta no celular. F5 lê a tela de novo. Tab vai para os botões. Escape fecha.'
    $lista = New-Object Windows.Forms.ListBox
    $lista.AccessibleName = 'Tela do celular'
    $lista.Width = 660
    $lista.Height = 340
    $lista.HorizontalScrollbar = $true
    $est = @{ A = $a; Lista = $lista; Itens = @(); Janela = $j }
    $est.Ler = {
        $n = $est.Lista.SelectedIndex
        $r = Argus $est.A 'tela'
        if (-not $r.Ok) { return }
        $est.Itens = @(Ler-Tela $r.Linhas)
        $app = @($r.Linhas | Where-Object { $_ -like 'app=*' })[0]
        $est.Janela.Text = "Tela do celular: $($app -replace '^app=', ''), $($est.Itens.Count) itens"
        $est.Lista.Items.Clear()
        foreach ($i in $est.Itens) { [void]$est.Lista.Items.Add($i.Texto) }
        if ($est.Itens.Count) { $est.Lista.SelectedIndex = [math]::Max(0, [math]::Min($n, $est.Itens.Count - 1)) } else { Falar 'Tela sem itens' }
        [void]$est.Lista.Focus()
    }
    $est.Fazer = {
        param($comando, $p)
        if (-not (Argus $est.A $comando $p).Ok) { return }
        Start-Sleep -Milliseconds 900
        & $est.Ler
    }
    $est.Item = {
        param($comando)
        $i = $est.Lista.SelectedIndex
        if ($i -ge 0) { & $est.Fazer $comando $est.Itens[$i].N }
    }
    $j.Tag = $est
    $lista.Tag = $est
    $lista.Add_KeyDown({
            $e = $this.Tag
            $tecla = "$($_.KeyCode)"
            if ($tecla -notin 'Return', 'Back', 'F5') { return }
            $_.Handled = $true
            $_.SuppressKeyPress = $true
            try {
                if ($tecla -eq 'Return') { & $e.Item 'tocar' }
                elseif ($tecla -eq 'Back') { & $e.Fazer 'voltar' '' }
                else { & $e.Ler }
            }
            catch { Avisar "Deu erro: $($_.Exception.Message)" 'Error' }
        })
    $grade = New-Object Windows.Forms.FlowLayoutPanel
    $grade.AutoSize = $true
    $grade.MaximumSize = New-Object Drawing.Size(680, 0)
    foreach ($par in @(
            @('&Tocar', { param($e) & $e.Item 'tocar' }),
            @('Se&gurar', { param($e) & $e.Item 'segurar' }),
            @('&Escrever', { param($e) $t = Perguntar 'Texto para o campo do celular que está com o cursor'; if ($t) { & $e.Fazer 'escrever' $t } }),
            @('&Voltar no celular', { param($e) & $e.Fazer 'voltar' '' }),
            @('Tela &inicial', { param($e) & $e.Fazer 'inicio' '' }),
            @('Apps a&bertos', { param($e) & $e.Fazer 'recentes' '' }),
            @('&Notificações', { param($e) & $e.Fazer 'notificacoes' '' }),
            @('Rolar para &frente', { param($e) & $e.Fazer 'rolar' 'frente' }),
            @('Rolar para t&rás', { param($e) & $e.Fazer 'rolar' 'tras' }),
            @('&Ler de novo', { param($e) & $e.Ler }))) {
        $b = Novo-Botao $par[0]
        $b.Width = 322
        $b.Margin = '0,0,8,8'
        $b.Tag = $par[1]
        $b.Add_Click({ try { & $this.Tag $this.FindForm().Tag } catch { Avisar "Deu erro: $($_.Exception.Message)" 'Error' } })
        $grade.Controls.Add($b)
    }
    $j.Controls[0].Controls.AddRange(@($lista, $grade))
    & $est.Ler
    $j.Add_Shown({ [void]$this.Tag.Lista.Focus() })
    [void]$j.ShowDialog()
}

function Comecar-Teste {
    $a = Preparar-Argus
    if (-not $a) { return }
    $pacotes = @(Pacotes-Do-Usuario $a | Where-Object { $_ -ne $ArgusPacote -and -not (Parece-Banco-Ou-Loja $_) })
    $nomes = Nomes-Dos-Apps $a $pacotes
    $pacotes = @($pacotes | Sort-Object { $nomes[$_] })
    $i = Escolher-Item 'Qual app testar' @($pacotes | ForEach-Object { $nomes[$_] }) 'Começar o teste'
    if ($i -lt 0) { return }
    $r = Argus $a 'comecar' $pacotes[$i]
    if (-not $r.Ok) { return }
    $aviso = @($r.Linhas | Where-Object { $_ -like 'aviso=*' })[0]
    Avisar "Teste começado. Use o app no celular. No fim, aperte Terminar o teste. $($aviso -replace '^aviso=', '')".Trim()
}

function Marcar-Problema {
    $a = Preparar-Argus
    if (-not $a) { return }
    $nota = Perguntar 'O que deu errado? Pode deixar vazio.'
    if ((Argus $a 'marcar' $nota).Ok) { Avisar 'Problema marcado, com captura da tela.' }
}

# Junta os travamentos que o adb vê, copia o texto e abre a pasta.
function Trazer-Relatorio([string]$a, [string]$remota) {
    $nome = ($remota.TrimEnd('/') -split '/')[-1]
    if (-not (Nome-Valido $nome)) { Avisar 'O Argus devolveu uma pasta estranha.' 'Warning'; return }
    $ondeFica = "$Raiz\argus"
    [void][IO.Directory]::CreateDirectory($ondeFica)
    $r = Rodar @('-s', $a, 'pull', "/sdcard/Download/Argus/$nome", "$ondeFica\$nome")
    $arquivo = "$ondeFica\$nome\relatorio.txt"
    if (-not (Test-Path -LiteralPath $arquivo)) { Avisar "Não consegui trazer o relatório. $(Explicar $r.Texto)" 'Warning'; return }
    $log = (Rodar @('-s', $a, 'logcat', '-b', 'crash', '-d', '-t', '300')).Texto
    if (Resumo-Erro $log) { Add-Content -LiteralPath $arquivo "`nTravamentos registrados pelo Android`n$(Filtrar-Log $log)" -Encoding UTF8 }
    [Windows.Forms.Clipboard]::SetText([IO.File]::ReadAllText($arquivo, [Text.Encoding]::UTF8))
    Avisar "Relatório copiado. Está em $ondeFica\$nome, com as capturas de tela."
    Start-Process explorer.exe "$ondeFica\$nome"
}

function Terminar-Teste {
    $a = Preparar-Argus
    if (-not $a) { return }
    $r = Argus $a 'terminar'
    $pasta = @($r.Linhas | Where-Object { $_ -like 'pasta=*' })[0]
    if ($pasta) { Start-Sleep -Seconds 2; Trazer-Relatorio $a ($pasta -replace '^pasta=', '') }
}

function Ultimo-Relatorio {
    $a = Preparar-Argus
    if (-not $a) { return }
    $r = Argus $a 'ultimo'
    if (-not $r.Ok) { return }
    $pasta = @($r.Linhas | Where-Object { $_ -like 'pasta=*' })[0]
    if ($pasta) { Trazer-Relatorio $a ($pasta -replace '^pasta=', '') } else { Avisar 'Ainda não há relatório.' }
}

# ---------- Técnico ----------

# Saída de: dumpsys meminfo. Soma os processos do mesmo app; valores em KB.
function Ler-Memoria([string]$texto) {
    $apps = @{}
    $dentro = $false
    foreach ($l in ($texto -split "`n")) {
        if ($l -match '^Total PSS by process') { $dentro = $true; continue }
        if (-not $dentro) { continue }
        if ($l -notmatch '^\s+([\d,\.]+)K: (\S+) \(pid') { if ($l -match '^\S') { break }; continue }
        $kb = [int64]($Matches[1] -replace '\D', '')
        $nome = ($Matches[2] -split ':')[0]
        $apps[$nome] = [int64]$apps[$nome] + $kb
    }
    foreach ($e in ($apps.GetEnumerator() | Sort-Object Value -Descending)) { [pscustomobject]@{ Pacote = $e.Key; KB = $e.Value } }
}

function Quem-Usa-Memoria {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    Falar 'Medindo.'
    $texto = Sh $a 'dumpsys meminfo'
    $top = @(Ler-Memoria $texto | Select-Object -First 20)
    if (-not $top.Count) { Avisar 'O celular não informou o uso de memória.' 'Warning'; return }
    $nomes = Nomes-Dos-Apps $a @($top | ForEach-Object { $_.Pacote } | Where-Object { $_ -match '\.' })
    $titulo = 'Memória por app'
    if ($texto -match 'Free RAM:\s+([\d,\.]+)K') { $titulo += ". Livre: $(Tamanho-Legivel (1024 * [int64]($Matches[1] -replace '\D', '')))" }
    $linhas = @($top | ForEach-Object { "$(if ($nomes[$_.Pacote]) { $nomes[$_.Pacote] } else { "$($_.Pacote), do sistema" }): $(Tamanho-Legivel ($_.KB * 1024))" })
    # Para colar na conversa com o assistente: os maiores, o total e quais estão só guardados em cache.
    $detalhe = if ($texto -match '(?ms)^Total PSS by OOM adjustment:.*?(?=^Total PSS by category)') { $Matches[0] } else { '' }
    $resumo = @(($texto -split "`n") | Where-Object { $_ -match '^\s*(Total|Free|Used|Lost) RAM|^\s*ZRAM' } | ForEach-Object { $_.Trim() })
    $relatorio = @("Memória RAM do celular em $(Get-Date -Format 'dd/MM/yyyy HH:mm')") + $resumo + @('', 'Vinte que mais usam:') + $linhas + @('', ($detalhe -replace "`r", '' -replace "`n", "`r`n"))
    [void](Escolher-Item $titulo $linhas 'Fechar' ($relatorio -join "`r`n"))
}

# O Shizuku atual se inicia pela biblioteca dentro do app; o antigo, por um script.
function Ligar-Shizuku {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $caminho = @((Sh $a 'pm path moe.shizuku.privileged.api') -split "`n" | ForEach-Object { if ($_ -match '^package:(.+)/base\.apk') { $Matches[1] } })[0]
    if (-not $caminho) { Avisar 'O Shizuku não está instalado no celular.' 'Warning'; return }
    $lib = "$caminho/lib/arm64/libshizuku.so"
    $r = No-Celular $a "if [ -f $(Aspas $lib) ]; then $(Aspas $lib); else sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh; fi 2>&1"
    Start-Sleep -Seconds 2
    if ((Sh $a 'pidof shizuku_server').Trim() -match '^\d+') { Avisar 'Shizuku ligado.' } else { Avisar "O Shizuku não ligou.`n`n$r" 'Warning' }
}

function Dar-Poder-Macrodroid {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    if (-not ((Sh $a 'pm path com.arlosoft.macrodroid') -match 'package:')) { Avisar 'O MacroDroid não está instalado.' 'Warning'; return }
    if (-not (Confirmar 'Deixar o MacroDroid mudar ajustes protegidos do sistema? Só faça se você confia nas macros que estão nele.')) { return }
    $r = Sh $a 'pm grant com.arlosoft.macrodroid android.permission.WRITE_SECURE_SETTINGS 2>&1'
    if (Bloqueado $r) { Avisar $MsgBloqueio 'Warning' } elseif ($r.Trim()) { Avisar (Explicar $r) 'Warning' } else { Avisar 'Permissão dada. Feche e abra o MacroDroid.' }
}

function Acelerar-Apps {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    if (-not (Confirmar 'Recompilar os apps para abrirem mais rápido? Leva vários minutos, o celular esquenta e gasta bateria. Melhor com ele carregando.')) { return }
    $saida = "$Base\compilar.txt"
    $p = Start-Process $Adb "-s $a shell cmd package compile -m speed-profile -a" -WindowStyle Hidden -PassThru -RedirectStandardOutput $saida
    $n = 0
    while (-not $p.HasExited) {
        [Windows.Forms.Application]::DoEvents()
        Start-Sleep -Milliseconds 200
        if (++$n % 50 -eq 0) { Tocar @(440) 60; Titulo "Recompilando, $([int]($n / 5)) segundos" }
    }
    Titulo 'Poco Wifi'
    $r = "$(Get-Content -LiteralPath $saida -Raw -ErrorAction SilentlyContinue)"
    if ($r -match 'Success') { Avisar 'Apps recompilados.' } else { Avisar "Terminou sem confirmar.`n`n$r" 'Warning' }
}

# Saída de: dumpsys deviceidle whitelist. Só os que a pessoa (ou um app) pôs.
function Ler-Isentos([string]$texto) {
    return @($texto -split "`n" | ForEach-Object { if ($_ -match '^user,([\w\.]+),') { $Matches[1] } })
}

function Proteger-Apps {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $tem = @(Pacotes-Do-Usuario $a)
    if ((Sh $a 'pm path com.google.android.marvin.talkback') -match 'package:' -and $tem -notcontains 'com.google.android.marvin.talkback') { $tem += 'com.google.android.marvin.talkback' }
    if (-not $tem.Count) { Avisar 'Não consegui ler a lista de apps.' 'Warning'; return }
    $nomes = Nomes-Dos-Apps $a $tem
    $tem = @($tem | Sort-Object { $nomes[$_] })
    $antes = @(Ler-Isentos (Sh $a 'dumpsys deviceidle whitelist'))
    $n = Marcar-Itens 'Marcado não é morto para poupar bateria' @($tem | ForEach-Object { $nomes[$_] }) ([bool[]]@($tem | ForEach-Object { $antes -contains $_ })) 'Aplicar'
    if ($null -eq $n) { return }
    $mudou = 0
    for ($k = 0; $k -lt $tem.Count; $k++) {
        $quer = $n -contains $k
        if ($quer -eq ($antes -contains $tem[$k])) { continue }
        $sinal = if ($quer) { '+' } else { '-' }
        [void](Sh $a "dumpsys deviceidle whitelist $sinal$($tem[$k])")
        $mudou++
    }
    $depois = @(Ler-Isentos (Sh $a 'dumpsys deviceidle whitelist'))
    $erradas = @(for ($k = 0; $k -lt $tem.Count; $k++) { if (($n -contains $k) -ne ($depois -contains $tem[$k])) { $nomes[$tem[$k]] } })
    if ($erradas.Count) { Avisar "O celular não aceitou: $($erradas -join ', ')" 'Warning' } else { Avisar "Proteção ajustada em $mudou apps." }
}

function Gravar-Diario {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $pacotes = @(Pacotes-Do-Usuario $a)
    $nomes = Nomes-Dos-Apps $a $pacotes
    $pacotes = @($pacotes | Sort-Object { $nomes[$_] })
    $i = Escolher-Item 'Diário de qual app' @($pacotes | ForEach-Object { $nomes[$_] }) 'Começar a gravar'
    if ($i -lt 0) { return }
    $pacote = $pacotes[$i]
    if ((Sh $a "cmd package list packages -U $pacote") -notmatch "package:$([regex]::Escape($pacote)) uid:(\d+)") { Avisar 'Não achei o número desse app no celular.' 'Warning'; return }
    $uid = $Matches[1]
    $pasta = "$Raiz\diarios"
    [void][IO.Directory]::CreateDirectory($pasta)
    $arquivo = "$pasta\$pacote-$(Get-Date -Format 'yyyy-MM-dd-HHmmss').txt"
    $p = Start-Process $Adb "-s $a logcat --uid=$uid -v time -T 1" -WindowStyle Hidden -PassThru -RedirectStandardOutput $arquivo
    try { [void][Windows.Forms.MessageBox]::Show("Gravando o diário de $($nomes[$pacote]). Use o app no celular. Aperte OK para parar.", 'Poco Wifi', 'OK', 'None') }
    finally { if (-not $p.HasExited) { $p.Kill(); [void]$p.WaitForExit(5000) } }
    $linhas = @(Get-Content -LiteralPath $arquivo -Encoding UTF8 -Tail 500)
    if (-not $linhas.Count) { Avisar 'O app não escreveu nada no diário nesse tempo.'; return }
    [Windows.Forms.Clipboard]::SetText($linhas -join "`r`n")
    Avisar "Diário salvo em $arquivo. As últimas $($linhas.Count) linhas estão copiadas."
}

function Taxa-Da-Tela {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $n = Escolher-Item 'Taxa de atualização da tela' @('60 Hz, poupa bateria', '120 Hz, mais fluida') 'Aplicar'
    if ($n -lt 0) { return }
    $v = @('60', '120')[$n]
    foreach ($k in 'user_refresh_rate', 'peak_refresh_rate', 'min_refresh_rate') {
        $e = Definir-Config $a 'system' $k $v "Taxa da tela ($k)"
        if ($e) { Avisar $e 'Warning'; return }
    }
    Avisar "Pedi $v Hz. O HyperOS pode ignorar em alguns apps. Para voltar, use Desfazer mudanças."
}

# Saída de: dumpsys thermalservice
function Ler-Calor([string]$texto) {
    $estado = if ($texto -match 'Thermal Status:\s*(\d)') { [int]$Matches[1] } else { -1 }
    $pele = $null
    $m = [regex]::Matches($texto, 'Temperature\{mValue=([\d\.]+), mType=3,')
    if ($m.Count) { $pele = [double]::Parse($m[$m.Count - 1].Groups[1].Value, [Globalization.CultureInfo]::InvariantCulture) }
    return [pscustomobject]@{ Estado = $estado; Pele = $pele }
}

function Temperatura-Agora {
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $c = Ler-Calor (Sh $a 'dumpsys thermalservice')
    $nomes = 'sem redução de desempenho', 'redução leve', 'redução moderada', 'redução forte', 'redução crítica', 'emergência', 'vai desligar'
    $t = if ($c.Estado -ge 0 -and $c.Estado -lt 7) { "Calor: $($nomes[$c.Estado])." } else { 'O celular não informou o estado térmico.' }
    if ($null -ne $c.Pele) { $t += " Superfície: $([math]::Round($c.Pele, 1)) graus." }
    $t += " Bateria: $((Situacao $a).Temperatura)."
    Avisar $t
}

# ---------- Caderno de ideias ----------

# A chave só abre issues, fica cifrada para esta conta do Windows e nunca vai ao repositório.
$ArquivoChave = "$Base\chave-github.txt"
$RamoCaderno = 'claude/friendly-tesla-cr3340'

function Ler-Chave {
    if (-not (Test-Path -LiteralPath $ArquivoChave)) { return '' }
    try {
        $s = Get-Content -LiteralPath $ArquivoChave -TotalCount 1 | ConvertTo-SecureString
        return (New-Object Net.NetworkCredential('', $s)).Password
    }
    catch { return '' }
}

function Chamar-GitHub([string]$caminho, $corpo = $null) {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $h = @{ 'User-Agent' = 'poco-wifi'; Accept = 'application/vnd.github+json' }
    $chave = Ler-Chave
    if ($chave) { $h.Authorization = "Bearer $chave" }
    $uri = "https://api.github.com/repos/$Repo/$caminho"
    if ($null -eq $corpo) { return Invoke-RestMethod $uri -Headers $h }
    $bytes = [Text.Encoding]::UTF8.GetBytes(($corpo | ConvertTo-Json))
    return Invoke-RestMethod $uri -Method Post -Headers $h -Body $bytes -ContentType 'application/json; charset=utf-8'
}

function Configurar-Chave {
    Avisar "Vai abrir o GitHub para você criar a chave. Lá:`n1. Em Repository access, marque Only select repositories e escolha jogos.`n2. Em Permissions, adicione Issues com Read and write. Nada mais.`n3. Gere, copie e volte aqui." 'Warning'
    Start-Process 'https://github.com/settings/personal-access-tokens/new'
    $j = Nova-Janela 'Colar a chave'
    $campo = New-Object Windows.Forms.TextBox
    $campo.Width = 420
    $campo.UseSystemPasswordChar = $true
    $campo.AccessibleName = 'Cole a chave aqui'
    $ok = Novo-Botao 'Guardar a chave'
    $ok.DialogResult = 'OK'
    $j.AcceptButton = $ok
    $j.Controls[0].Controls.AddRange(@($campo, $ok))
    $j.ActiveControl = $campo
    if ($j.ShowDialog() -ne 'OK') { return }
    $v = $campo.Text.Trim()
    if ($v -notmatch '^(github_pat_|ghp_)\w+$') { Avisar 'Isso não parece uma chave do GitHub. Nada foi guardado.' 'Warning'; return }
    ConvertTo-SecureString $v -AsPlainText -Force | ConvertFrom-SecureString | Set-Content -LiteralPath $ArquivoChave
    Avisar 'Chave guardada neste computador.'
    Enviar-Pendentes
}

# Sem chave ou sem internet, a ideia espera no D e vai depois.
function Publicar-Issue([string]$titulo, [string]$texto) {
    if (Ler-Chave) {
        try { [void](Chamar-GitHub 'issues' @{ title = $titulo; body = $texto }); return $true }
        catch { }
    }
    $fila = @(Ler-Lista "$Base\ideias-pendentes.json") + [pscustomobject]@{ Titulo = $titulo; Texto = $texto }
    Guardar-Lista "$Base\ideias-pendentes.json" $fila
    return $false
}

function Enviar-Pendentes {
    $fila = @(Ler-Lista "$Base\ideias-pendentes.json")
    if (-not $fila.Count -or -not (Ler-Chave)) { return }
    $sobrou = @()
    foreach ($i in $fila) {
        try { [void](Chamar-GitHub 'issues' @{ title = $i.Titulo; body = $i.Texto }) }
        catch { $sobrou += $i }
    }
    Guardar-Lista "$Base\ideias-pendentes.json" $sobrou
    if ($sobrou.Count -lt $fila.Count) { Falar "$($fila.Count - $sobrou.Count) ideias que esperavam foram enviadas." }
}

# As ideias por fazer do CADERNO.md.
function Ler-Caderno([string]$texto) {
    $parte = ''; $app = ''; $ideia = $null
    foreach ($l in (($texto -split "`n") + '## fim')) {
        $l = $l.TrimEnd("`r")
        if ($l -match '^## (.+)') { if ($ideia) { $ideia; $ideia = $null }; $parte = $Matches[1]; continue }
        if ($parte -ne 'Para fazer') { continue }
        if ($l -match '^### (.+)') { if ($ideia) { $ideia; $ideia = $null }; $app = $Matches[1]; continue }
        if ($l -match '^- \*\*(.+?)\*\*') { if ($ideia) { $ideia }; $ideia = [pscustomobject]@{ App = $app; Titulo = $Matches[1]; Detalhe = '' }; continue }
        if ($ideia -and $l -match '^\s+- (.+)') { $ideia.Detalhe = "$($ideia.Detalhe) $($Matches[1])".Trim() }
    }
}

# Caderno da branch mais o que ainda está em issue. Só valem issues abertas pela dona ou dono do repositório.
function Todas-Ideias {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $web = New-Object Net.WebClient
    $web.Encoding = [Text.Encoding]::UTF8
    $ideias = @(Ler-Caderno ($web.DownloadString("https://raw.githubusercontent.com/$Repo/$RamoCaderno/CADERNO.md")))
    $dono = ($Repo -split '/')[0]
    try {
        foreach ($i in @(Chamar-GitHub 'issues?state=open&per_page=100' | ForEach-Object { $_ })) {
            if ($i.user.login -eq $dono -and -not $i.pull_request) { $ideias += [pscustomobject]@{ App = 'Ainda não passadas para o caderno'; Titulo = $i.title; Detalhe = "$($i.body)" } }
        }
    }
    catch { }
    return $ideias
}

function Mostrar-Ideias($ideias, [string]$titulo) {
    $lista = @($ideias)
    if (-not $lista.Count) { Avisar 'Nenhuma ideia aqui.'; return }
    $i = Escolher-Item "${titulo}: $($lista.Count). Enter lê inteira" @($lista | ForEach-Object { "$($_.Titulo), em $($_.App)" }) 'Ler'
    if ($i -ge 0) {
        $texto = "$($lista[$i].Titulo).`n`n$($lista[$i].Detalhe)"
        Copiar-Relatorio $texto
        Avisar $texto 'Warning'
    }
}

function Escolher-Ideia([string]$titulo) {
    $lista = @(Todas-Ideias)
    if (-not $lista.Count) { Avisar 'Nenhuma ideia.'; return }
    $i = Escolher-Item $titulo @($lista | ForEach-Object { "$($_.Titulo), em $($_.App)" }) 'Escolher'
    if ($i -ge 0) { return $lista[$i] }
}

function Nova-Ideia {
    $j = Nova-Janela 'Nova ideia'
    $r1 = New-Object Windows.Forms.Label
    $r1.Text = 'Para qual app'; $r1.AutoSize = $true
    $app = New-Object Windows.Forms.TextBox
    $app.Width = 420; $app.Text = 'Poco Wifi'; $app.AccessibleName = $r1.Text
    $r2 = New-Object Windows.Forms.Label
    $r2.Text = 'A ideia. Para falar em vez de digitar, aperte Windows e H.'; $r2.AutoSize = $true
    $t = New-Object Windows.Forms.TextBox
    $t.Width = 420; $t.Height = 120; $t.Multiline = $true; $t.AccessibleName = $r2.Text
    $pri = New-Object Windows.Forms.CheckBox
    $pri.Text = 'Prioridade: fazer primeiro'; $pri.Width = 420; $pri.Height = 30
    $ok = Novo-Botao 'Guardar a ideia'
    $ok.DialogResult = 'OK'
    $j.Controls[0].Controls.AddRange(@($r1, $app, $r2, $t, $pri, $ok))
    $j.ActiveControl = $t
    if ($j.ShowDialog() -ne 'OK' -or -not $t.Text.Trim()) { return }
    $primeira = ($t.Text.Trim() -split "`n")[0].Trim()
    if ($primeira.Length -gt 80) { $primeira = $primeira.Substring(0, 80) }
    $tipo = if ($pri.Checked) { 'Ideia prioritária' } else { 'Ideia' }
    if (Publicar-Issue "$tipo ($($app.Text.Trim())): $primeira" $t.Text.Trim()) { Avisar 'Ideia enviada.' }
    else { Avisar 'Guardada no computador. Vai quando houver chave e internet.' }
}

function Ouvir-Caderno {
    $ideias = @(Todas-Ideias)
    $apps = @($ideias | ForEach-Object { $_.App } | Select-Object -Unique)
    if (-not $apps.Count) { Avisar 'O caderno está vazio.'; return }
    $i = Escolher-Item 'Ideias de qual app' $apps 'Abrir'
    if ($i -ge 0) { Mostrar-Ideias @($ideias | Where-Object { $_.App -eq $apps[$i] }) $apps[$i] }
}

function Buscar-No-Caderno {
    $termo = Perguntar 'Palavra para procurar no caderno'
    if (-not $termo) { return }
    $p = Sem-Acento $termo
    Mostrar-Ideias @(Todas-Ideias | Where-Object { (Sem-Acento "$($_.Titulo) $($_.Detalhe) $($_.App)").Contains($p) }) 'Achadas'
}

function Contar-Ideias {
    $g = @(Todas-Ideias | Group-Object App | Sort-Object Count -Descending)
    $total = [int]($g | Measure-Object Count -Sum).Sum
    Avisar (@("Faltam $total ideias.") + @($g | ForEach-Object { "$($_.Name): $($_.Count)." }) -join "`n")
}

function Priorizar-Ideia {
    $i = Escolher-Ideia 'Qual ideia vai na frente'
    if (-not $i) { return }
    if (Publicar-Issue "Prioridade: $($i.Titulo) ($($i.App))" 'Fazer primeiro.') { Avisar 'Marcada como prioridade.' } else { Avisar 'Guardada. Vai quando houver chave e internet.' }
}

function Sortear-Ideia {
    $l = @(Todas-Ideias)
    if (-not $l.Count) { Avisar 'O caderno está vazio.'; return }
    $i = $l[(Get-Random -Maximum $l.Count)]
    Avisar "Sorteada, em $($i.App): $($i.Titulo).`n`n$($i.Detalhe)" 'Warning'
}

function Lembretes-De-Hoje($lembretes, [string]$hoje) {
    return @($lembretes | Where-Object { $_.Dia -le $hoje })
}

# Fala os vencidos e os tira da lista.
function Falar-Lembretes {
    $todos = @(Ler-Lista "$Base\lembretes.json")
    $vencidos = @(Lembretes-De-Hoje $todos (Get-Date -Format 'yyyy-MM-dd'))
    if (-not $vencidos.Count) { return }
    Guardar-Lista "$Base\lembretes.json" @($todos | Where-Object { $vencidos -notcontains $_ })
    Avisar ("Lembrete de ideia:`n" + (($vencidos | ForEach-Object { $_.Titulo }) -join "`n")) 'Warning'
}

function Lembrar-Ideia {
    $i = Escolher-Ideia 'Lembrar de qual ideia'
    if (-not $i) { return }
    $d = Perguntar 'Em que dia? Escreva dia e mês, por exemplo 5/1.'
    if ($d -notmatch '^(\d{1,2})/(\d{1,2})$') { if ($d) { Avisar 'Escreva assim: 5/1.' }; return }
    try { $data = Get-Date -Year (Get-Date).Year -Month ([int]$Matches[2]) -Day ([int]$Matches[1]) } catch { Avisar 'Essa data não existe.'; return }
    if ($data.Date -lt (Get-Date).Date) { $data = $data.AddYears(1) }
    Guardar-Lista "$Base\lembretes.json" @(@(Ler-Lista "$Base\lembretes.json") + [pscustomobject]@{ Dia = $data.ToString('yyyy-MM-dd'); Titulo = "$($i.Titulo), em $($i.App)" })
    Avisar "Vou lembrar em $($data.ToString('dd/MM')), quando o programa for aberto."
}

function Texto-Do-Relatorio([string]$app, [string]$versao, [string]$houve, [string]$passos, [string]$data) {
    $l = @("App: $app", "Versão: $(if ($versao) { $versao } else { 'não informada' })", "Data: $data", "O que aconteceu: $houve")
    if ($passos) { $l += "Como repetir: $passos" }
    return $l -join "`n"
}

function Rascunho-De-Relatorio {
    $app = Perguntar 'Qual app deu problema?'
    if (-not $app) { return }
    $versao = Perguntar 'Versão. Pode deixar vazio.'
    $houve = Perguntar 'O que aconteceu? Para falar, aperte Windows e H.'
    if (-not $houve) { return }
    $repetir = Perguntar 'Como repetir? Pode deixar vazio.'
    $t = Texto-Do-Relatorio $app $versao $houve $repetir (Get-Date -Format 'dd/MM/yyyy HH:mm')
    [Windows.Forms.Clipboard]::SetText($t)
    if ((Confirmar "Copiado.`n`n$t`n`nEnviar também como issue? Ela fica visível para quem abrir o repositório.") -and (Publicar-Issue "Erro ($app): $houve" $t)) { Avisar 'Relatório enviado.' }
    else { Avisar 'Relatório copiado.' }
}

function Historico-Do-Que-Mudou {
    $linhas = foreach ($c in @(Chamar-GitHub "commits?sha=$RamoCaderno&per_page=60" | ForEach-Object { $_ })) {
        $m = (($c.commit.message -split "`n")[0]) -replace '\s*\[skip ci\]', ''
        if ($m -match '^(caderno|Merge)') { continue }
        "$(([datetime]$c.commit.author.date).ToLocalTime().ToString('dd/MM')): $m"
    }
    if (-not @($linhas).Count) { Avisar 'Não achei mudanças.'; return }
    [void](Escolher-Item 'O que mudou' @($linhas) 'Fechar')
}

function Itens-Caderno {
    @(
        @('&Nova ideia', { Nova-Ideia }),
        @('&Ouvir o caderno', { Ouvir-Caderno }),
        @('&Buscar no caderno', { Buscar-No-Caderno }),
        @('&Quantas ideias faltam', { Contar-Ideias }),
        @('&Marcar prioridade', { Priorizar-Ideia }),
        @('&Lembrar de uma ideia', { Lembrar-Ideia }),
        @('&Histórico do que mudou', { Historico-Do-Que-Mudou }),
        @('&Sortear uma ideia', { Sortear-Ideia }),
        @('Configurar a &chave do GitHub', { Configurar-Chave }))
}

function Grupo-Caderno { Abrir-Grupo 'Ideias' (Itens-Caderno); Enviar-Pendentes }

# ---------- Manual, busca de comando e favoritos ----------

$Manual = @{
    'Nova ideia' = 'Anota uma ideia. Ela vira uma issue no GitHub.'
    'Ouvir o caderno' = 'Lê as ideias por app.'
    'Configurar a chave do GitHub' = 'Guarda neste computador uma chave que só abre issues.'
    'Rascunho de relatório' = 'Pergunta o que houve e copia um relatório organizado.'
    'Quem usa a memória' = 'Lista os apps que mais ocupam a RAM agora.'
    'Ligar o Shizuku' = 'Sobe o Shizuku pelo PC depois que o celular reinicia.'
    'Dar poder ao MacroDroid' = 'Permite ao MacroDroid mudar ajustes protegidos.'
    'Acelerar a abertura dos apps' = 'Recompila os apps. Demora.'
    'Proteger apps da economia de bateria' = 'Os marcados não são mortos em segundo plano para poupar bateria.'
    'Gravar o diário de um app' = 'Guarda o que o Android registra sobre um app enquanto você testa.'
    'Taxa da tela' = 'Escolhe 60 ou 120 hertz.'
    'Calor do celular' = 'Temperatura e se o desempenho está sendo reduzido.'
    'Passear pelo celular' = 'Abre o armazenamento como um explorador. Dá para abrir, marcar, trazer, mandar, renomear e apagar.'
    'Procurar no celular' = 'Procura arquivo ou pasta por parte do nome.'
    'Maiores arquivos' = 'Lista os arquivos que mais ocupam espaço.'
    'Limpar arquivos repetidos' = 'Acha cópias iguais e mostra cada uma ao lado do original. Nada vem marcado.'
    'Sincronizar pasta' = 'Deixa a pasta Sincronizar do PC e do celular iguais. Não apaga.'
    'Mandar texto ou link' = 'Abre no celular o que você copiou no PC.'
    'Caixa de entrada' = 'Pasta do PC: o que cair nela vai para o celular.'
    'Música: mandar um álbum' = 'Escolhe uma pasta de música no PC e manda inteira para o celular.'
    'Liberar espaço com segurança' = 'Passa fotos velhas para o D, confere cada uma e só então pergunta se apaga.'
    'Mandar toque ou alarme' = 'Manda um áudio para usar como toque.'
    'Salvar tudo (antes de atualizar ou trocar)' = 'Copia arquivos e APKs para o D.'
    'Devolver tudo para o celular' = 'Manda de volta o que foi salvo.'
    'Atualizar meus apps' = 'Atualiza no celular os apps do repositório.'
    'Desinstalar mantendo os dados' = 'Tira o app e guarda os dados dele no celular.'
    'Instalar um app' = 'Do repositório, do computador, de um link, de uma versão guardada ou com opções.'
    'Emprestar o celular' = 'Marque o que fazer: TalkBack, anúncios, volume e bloqueio de apps. Pegar de volta desfaz.'
    'Pegar de volta' = 'Desfaz o empréstimo, libera os apps bloqueados e mostra os escondidos.'
    'Perfis' = 'Crie um perfil com nome e escolha os apps que ele esconde do celular.'
    'Raio X completo do sistema' = 'Junta tudo o que o celular informa num arquivo para o assistente analisar.'
    'Permissões por tipo' = 'Escolha câmera, microfone, localização ou outra e veja quais apps podem usar.'
    'Calar notificações' = 'Marque os apps que não podem mais notificar.'
    'Segurar em segundo plano' = 'Marque os apps que não podem rodar escondidos.'
    'O que mudou no Poco' = 'Apps, permissões e espaço desde a última vez.'
    'Apps de fábrica' = 'Desliga os apps que vieram no celular e que dá para dispensar.'
    'Código de verificação' = 'Pega o código que chegou numa notificação e copia no PC.'
    'Copiar do celular para o PC' = 'O que for copiado no celular vem para o PC. Serve para ditar.'
    'Enviar número para o celular' = 'Abre um número no WhatsApp ou no discador. Guarda contatos favoritos.'
    'Rotinas' = 'Várias ações num botão só, montadas por você.'
    'Relatório da semana' = 'Espaço, bateria, apps novos e o que cresceu.'
    'Recado falado' = 'O celular fala o texto que você digitar.'
    'Recado com a minha voz' = 'Toca no celular um áudio gravado por você.'
    'Argus: ver e tocar na tela' = 'Mostra no PC o que há na tela do celular e toca no que você escolher.'
    'Argus: começar teste de um app' = 'O Argus anota as telas e os problemas de acessibilidade enquanto você usa o app.'
    'Guardar a configuração' = 'Salva ajustes, contatos, rotinas e listas num arquivo no D.'
}

function Sem-E([string]$t) { return $t.Replace('&', '') }

function Itens-Ajuda {
    @(
        @('&Guardar a configuração', { Guardar-Configuracao }),
        @('&Restaurar a configuração', { Restaurar-Configuracao }),
        @('Escolher &favoritos da tela inicial', { Escolher-Favoritos }))
}

# Todos os comandos dos grupos, sem repetir.
function Todos-Comandos {
    $vistos = @{}
    foreach ($grupo in @(@('Arquivos', (Itens-Arquivos)), @('Apps', (Itens-Apps)), @('Celular', (Itens-Celular)), @('Emprestar', (Itens-Emprestar)), @('Saúde e espaço', (Itens-Saude)), @('Testes', (Itens-Testes)), @('Ideias', (Itens-Caderno)), @('Ajustes', (Itens-Ajuda)))) {
        foreach ($par in $grupo[1]) {
            $nome = Sem-E $par[0]
            if ($vistos.ContainsKey($nome)) { continue }
            $vistos[$nome] = $true
            [pscustomobject]@{ Nome = $nome; Grupo = $grupo[0]; Acao = $par[1] }
        }
    }
}

function Sem-Acento([string]$t) { return ($t.Normalize('FormD') -replace '\p{Mn}', '').ToLower() }

function Achar-Comandos($todos, [string]$termo) {
    $palavras = @((Sem-Acento $termo) -split '\s+' | Where-Object { $_ })
    foreach ($c in $todos) {
        $onde = Sem-Acento "$($c.Nome) $($c.Grupo) $($Manual[$c.Nome])"
        if (@($palavras | Where-Object { -not $onde.Contains($_) }).Count -eq 0) { $c }
    }
}

function Procurar-Comando {
    $termo = Perguntar 'O que você quer fazer? Exemplo: bateria, apagar, música.'
    if (-not $termo) { return }
    $achados = @(Achar-Comandos (Todos-Comandos) $termo)
    if (-not $achados.Count) { Avisar 'Não achei comando com essa palavra.'; return }
    $i = Escolher-Item "Comandos: $($achados.Count)" @($achados | ForEach-Object { "$($_.Nome), em $($_.Grupo). $($Manual[$_.Nome])" }) 'Abrir'
    if ($i -ge 0) { & $achados[$i].Acao }
}

function Escolher-Favoritos {
    $todos = @(Todos-Comandos)
    $atuais = @(Ler-Lista "$Base\favoritos.json")
    $n = Marcar-Itens 'Marcados aparecem na tela inicial' @($todos | ForEach-Object { "$($_.Nome), em $($_.Grupo)" }) ([bool[]]@($todos | ForEach-Object { $atuais -contains $_.Nome })) 'Guardar'
    if ($null -eq $n) { return }
    Guardar-Lista "$Base\favoritos.json" @($n | ForEach-Object { $todos[$_].Nome })
    Montar-Favoritos
    Avisar 'Favoritos guardados.'
}

function Montar-Favoritos {
    if (-not $script:Principal) { return }
    $p = $script:Principal.Controls[0]
    foreach ($b in @($script:Favoritos)) { if ($b) { $p.Controls.Remove($b); $b.Dispose() } }
    $script:Favoritos = @()
    $nomes = @(Ler-Lista "$Base\favoritos.json")
    if (-not $nomes.Count) { return }
    $n = 0
    foreach ($c in @(Todos-Comandos | Where-Object { $nomes -contains $_.Nome })) {
        $b = Novo-Botao $c.Nome
        $b.Tag = $c.Acao
        $b.Add_Click({ Fazer $this.FindForm() $this.Tag })
        $p.Controls.Add($b)
        $p.Controls.SetChildIndex($b, $n)
        if ($script:Grupo) { $b.Visible = $false; $script:Inicio += $b }
        $script:Favoritos += $b
        $n++
    }
}

function Cores {
    if ([Windows.Forms.SystemInformation]::HighContrast) { return $null }
    $claro = (Get-ItemProperty 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Themes\Personalize' -ErrorAction SilentlyContinue).AppsUseLightTheme
    if ($claro -eq 0) { return @{ Fundo = '#14171F'; Botao = '#2B5CE6'; Letra = '#FFFFFF'; Texto = '#F1F3F8' } }
    return @{ Fundo = '#F4F6FB'; Botao = '#1E4BC7'; Letra = '#FFFFFF'; Texto = '#14171F' }
}

function Novo-Botao([string]$texto) {
    $b = New-Object Windows.Forms.Button
    $b.Text = $texto
    $b.Width = 420
    $b.Height = 40
    $b.Margin = '0,0,0,6'
    $c = Cores
    if ($c) {
        $b.FlatStyle = 'Flat'
        $b.FlatAppearance.BorderSize = 0
        $b.BackColor = [Drawing.ColorTranslator]::FromHtml($c.Botao)
        $b.ForeColor = [Drawing.ColorTranslator]::FromHtml($c.Letra)
    }
    return $b
}

function Nova-Janela([string]$titulo) {
    $j = New-Object Windows.Forms.Form
    $j.Text = $titulo
    $j.StartPosition = 'CenterScreen'
    $j.FormBorderStyle = 'FixedDialog'
    $j.MaximizeBox = $false
    $j.AutoSize = $true
    $j.AutoSizeMode = 'GrowAndShrink'
    $j.Font = New-Object Drawing.Font('Segoe UI', 12)
    $j.KeyPreview = $true
    $j | Add-Member -NotePropertyName Ajuda -NotePropertyValue 'Tab passa pelos botões. Alt com a letra sublinhada escolhe. Escape fecha.'
    $j.Add_KeyDown({
            if ($_.KeyCode -eq 'F1') {
                $c = $this.ActiveControl
                while ($c -is [Windows.Forms.ContainerControl] -or $c -is [Windows.Forms.Panel]) { $c = @($c.Controls | Where-Object { $_.ContainsFocus })[0] }
                $sobre = if ($c -is [Windows.Forms.Button]) { $Manual[(Sem-E $c.Text)] }
                Falar $(if ($sobre) { $sobre } else { $this.Ajuda })
                return
            }
            $noInicio = $script:Grupo -and $this -eq $script:Principal
            if ($noInicio -and ($_.KeyCode -eq 'Escape' -or $_.KeyCode -eq 'Back')) { $_.SuppressKeyPress = $true; Voltar-Inicio }
            elseif ($_.KeyCode -eq 'Escape') { $this.Close() }
        })
    $c = Cores
    if ($c) {
        $j.BackColor = [Drawing.ColorTranslator]::FromHtml($c.Fundo)
        $j.ForeColor = [Drawing.ColorTranslator]::FromHtml($c.Texto)
    }
    $p = New-Object Windows.Forms.FlowLayoutPanel
    $p.FlowDirection = 'TopDown'
    $p.WrapContents = $false
    $p.AutoSize = $true
    $p.Padding = '20,20,20,10'
    $j.Controls.Add($p)
    return $j
}

# Todo botão passa por aqui: som de começo, ignora cliques repetidos e explica o erro.
function Fazer($janela, [scriptblock]$acao) {
    if ($script:Ocupado) { return }
    $script:Ocupado = $true
    Tocar @(520) 60
    try { & $acao }
    catch { Avisar "Deu erro: $($_.Exception.Message)" 'Error' }
    finally {
        # Gasta os cliques dados durante o trabalho antes de liberar.
        try { [Windows.Forms.Application]::DoEvents() } catch { }
        $script:Ocupado = $false
    }
}

function Criar-Atalho([string]$onde, [string]$argumentos, [string]$tecla = '') {
    $s = (New-Object -ComObject WScript.Shell).CreateShortcut($onde)
    $s.TargetPath = Join-Path $env:SystemRoot 'System32\WindowsPowerShell\v1.0\powershell.exe'
    $s.Arguments = $argumentos
    $s.WorkingDirectory = $Base
    $s.WindowStyle = 7
    if ($tecla) { $s.Hotkey = $tecla }
    $s.Save()
}

if ($env:POCO_TESTE) { return }

Add-Type -AssemblyName System.Windows.Forms, System.Drawing, Microsoft.VisualBasic
[Windows.Forms.Application]::EnableVisualStyles()

try {
    if ($Instalar) {
        $chamada = "-NoProfile -ExecutionPolicy Bypass -STA -WindowStyle Hidden -File `"$PSCommandPath`""
        Criar-Atalho (Join-Path ([Environment]::GetFolderPath('Desktop')) 'Poco Wifi.lnk') $chamada
        Criar-Atalho (Join-Path ([Environment]::GetFolderPath('SendTo')) 'Poco Wifi.lnk') $chamada
        Baixar-Adb
        # Versão antiga ficava no disco C: encerra o adb de lá e apaga.
        $velha = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'PocoWifi'
        if (Test-Path $velha) {
            Ligar-Servidor
            [void](Rodar @('kill-server'))
            Remove-Item $velha -Recurse -Force -ErrorAction SilentlyContinue
        }
        Avisar "Instalado no disco D.`n`nAtalho Poco Wifi na área de trabalho. Para mandar um arquivo: selecione, abra o menu de contexto, Enviar para, Poco Wifi.`n`nNa primeira vez, use o botão Parear."
    }
    if ($Vigia) { Vigiar; return }
    if ($Acao -eq 'talkback') { Alternar-Talkback; return }
    if ($Acao -eq 'achar') { Achar-Celular; return }
    if ($Acao -eq 'aberto') { Aberto-Agora; return }
    if ($Acao -eq 'avisos') { Vigiar-Avisos; return }
    if ($Acao -eq 'apk') { Instalar-No-Celular $Arquivos; return }
    if ($Arquivos) { Enviar $Arquivos; return }

    $j = Nova-Janela 'Poco Wifi'
    $script:Principal = $j
    foreach ($par in @(
            @('&Arquivos', { Grupo-Arquivos }),
            @('A&pps', { Grupo-Apps }),
            @('&Celular', { Grupo-Celular }),
            @('&Emprestar', { Grupo-Emprestar }),
            @('&Saúde e espaço', { Grupo-Saude }),
            @('&Testes', { Grupo-Testes }),
            @('&Ideias', { Grupo-Caderno }),
            @('Procurar um c&omando', { Procurar-Comando }),
            @('A&justes', { Tela-De-Ajustes }),
            @('Parea&r o celular', { Parear }),
            @('Atualizar o progra&ma', { Atualizar-Programa }))) {
        $b = Novo-Botao $par[0]
        $b.Tag = $par[1]
        $b.Add_Click({ Fazer $this.FindForm() $this.Tag })
        $j.Controls[0].Controls.Add($b)
    }
    # O último resultado fica escrito aqui, para quem enxerga.
    $script:Status = New-Object Windows.Forms.Label
    $script:Status.AutoSize = $true
    $script:Status.MaximumSize = New-Object Drawing.Size(690, 0)
    $j.Controls[0].Controls.Add($script:Status)
    $j.Ajuda = 'Setas ou Tab passam pelos botões. Alt com a letra sublinhada escolhe. Backspace ou Escape voltam ao início. F1 explica o botão onde você está.'
    Montar-Favoritos
    $j.Add_Shown({ try { Falar-Lembretes } catch { } })
    if (Precisa-Vigiar) { Ligar-Avisos }
    if ((Ler-Ajustes).ResumoAoAbrir) {
        $j.Add_Shown({ try {
                $a = Conectar 2
                if (-not $a) { return }
                $s = Situacao $a
                $app = Ler-App-Aberto (Sh $a 'dumpsys activity activities | grep ResumedActivity')
                $nome = if ($app) { Nome-Do-App $a $app } else { 'desconhecido' }
                Avisar "Bateria $($s.Bateria), espaço livre $($s.Livre), aberto: $nome."
            } catch { } })
    }
    [void]$j.ShowDialog()
}
catch {
    # No automático não abre janela: o motivo vai para um arquivo.
    if ($Vigia) { Add-Content "$Base\vigia-erros.txt" "$(Get-Date): $($_.Exception.Message)"; exit 1 }
    [void][Windows.Forms.MessageBox]::Show("Deu erro: $($_.Exception.Message)", 'Poco Wifi', 'OK', 'Error')
    exit 1
}

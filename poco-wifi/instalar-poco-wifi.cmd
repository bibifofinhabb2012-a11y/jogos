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
    return '{0:N0} MB' -f ($bytes / 1MB)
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
    return Escolher-Aparelho (Rodar @('devices')).Texto
}

function Conectar {
    Baixar-Adb
    Ligar-Servidor
    $a = Achar-Aparelho
    if ($a) { return $a }
    for ($i = 0; $i -lt 6; $i++) {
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

# ---------- Janelas e avisos ----------

function Avisar([string]$texto, [string]$icone = 'Information') {
    [void][Windows.Forms.MessageBox]::Show($texto, 'Poco Wifi', 'OK', $icone)
}

function Perguntar([string]$texto) {
    return [Microsoft.VisualBasic.Interaction]::InputBox($texto, 'Poco Wifi', '').Trim()
}

function Enviar([string[]]$caminhos) {
    $a = Conectar
    if (-not $a) { Avisar $SemCelular 'Warning'; return }
    $foram = 0
    $falhas = @()
    foreach ($c in $caminhos) {
        $nome = Split-Path $c -Leaf
        if (-not (Test-Path -LiteralPath $c)) { $falhas += "${nome}: o arquivo não existe."; continue }
        $r = Rodar @('-s', $a, 'push', $c, $Destino)
        if ($r.Ok) { $foram++ } else { $falhas += "${nome}: $(Explicar $r.Texto)" }
    }
    $t = "Enviados: $foram de $($caminhos.Count). Estão na pasta Download do celular."
    if ($falhas.Count) { Avisar ($t + "`n`n" + ($falhas -join "`n")) 'Warning' } else { Avisar $t }
}

function Instalar-Arquivo([string]$aparelho, [string]$apk) {
    $r = Rodar @('-s', $aparelho, 'install', '-r', $apk)
    if ($r.Ok -and $r.Texto -match 'Success') { return $null }
    return (Explicar $r.Texto)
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

function Atualizar-Apps {
    $a = Conectar
    if (-not $a) { Avisar $SemCelular 'Warning'; return }
    $linhas = @()
    $falhou = $false
    $apps = @(Listar-Apps)
    if (-not $apps.Count) { Avisar 'Não consegui ler a lista de apps no GitHub.' 'Warning'; return }
    foreach ($app in $apps) {
        [Windows.Forms.Application]::DoEvents()
        if (-not $app.Pacote) { continue }
        if ($app.Release) {
            $d = (Rodar @('-s', $a, 'shell', "dumpsys package $($app.Pacote) | grep versionName")).Texto
            if ($d -notmatch 'versionName=(\d+(\.\d+)+)' -or [version]$Matches[1] -ge [version]$app.Info.versionName) { continue }
        }
        else {
            $atual = Versao-No-Celular $a $app.Pacote
            if ($null -eq $atual -or $atual -ge [int64]$app.Info.versionCode) { continue }
        }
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
    return [Windows.Forms.MessageBox]::Show($texto, 'Poco Wifi', 'YesNo', 'Question', 'Button2') -eq 'Yes'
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

function Trazer {
    $j = Nova-Janela 'O que trazer?'
    $caixas = foreach ($p in $Pastas) {
        $c = New-Object Windows.Forms.CheckBox
        $c.Text = $p[0]
        $c.Tag = $p[1]
        $c.Width = 420
        $c.Height = 32
        $c.Checked = $p[1][0] -match 'DCIM|Download'
        $c
    }
    $ok = Novo-Botao 'Procurar arquivos novos'
    $ok.DialogResult = 'OK'
    $j.AcceptButton = $ok
    $j.Controls[0].Controls.AddRange(@($caixas) + $ok)
    if ($j.ShowDialog() -ne 'OK') { return }
    $remotas = @($caixas | Where-Object { $_.Checked } | ForEach-Object { $_.Tag })
    if (-not $remotas.Count) { return }
    $a = Aparelho-Ou-Aviso
    if (-not $a) { return }
    $onde = ($remotas | ForEach-Object { Aspas $_ }) -join ' '
    $lista = (Rodar @('-s', $a, 'shell', "find $onde -type f ! -path '*/.*' -exec stat -c '%s|%n' {} + 2>/dev/null")).Texto
    $raiz = 'D:\Poco'
    $novos = @(Ler-Arquivos $lista | Where-Object {
            $local = Caminho-Local $_.Caminho $raiz
            -not (Test-Path -LiteralPath $local) -or (Get-Item -LiteralPath $local -Force).Length -ne $_.Tamanho
        })
    if (-not $novos.Count) { Avisar "Nada novo para trazer. Os arquivos ficam em $raiz."; return }
    $total = [int64]($novos | Measure-Object Tamanho -Sum).Sum
    if (-not (Confirmar "Arquivos novos: $($novos.Count), $(Tamanho-Legivel $total). Trazer para $raiz?")) { return }
    $foram = 0
    $falhas = @()
    $n = 0
    foreach ($f in $novos) {
        $n++
        Titulo "Trazendo $n de $($novos.Count)"
        $local = Caminho-Local $f.Caminho $raiz
        try {
            [void][IO.Directory]::CreateDirectory((Split-Path $local))
            $r = Rodar @('-s', $a, 'pull', '-a', $f.Caminho, $local)
            if ($r.Ok) { $foram++ } else { $falhas += "$($f.Caminho): $(Explicar $r.Texto)" }
        }
        catch { $falhas += "$($f.Caminho): $($_.Exception.Message)" }
    }
    Titulo 'Poco Wifi'
    $t = "Trazidos: $foram de $($novos.Count). Estão em $raiz."
    if ($falhas.Count) { $t += "`n`nFalharam $($falhas.Count). Primeiros:`n" + (($falhas | Select-Object -First 5) -join "`n") }
    Avisar $t
    if ($foram) { Start-Process explorer.exe $raiz }
}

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
    Avisar (@(
            $x.Nome,
            "Pacote: $($x.Pacote)",
            "Versão: $(& $campo 'versionName')",
            "Instalado em: $(& $campo 'firstInstallTime')",
            "Atualizado em: $(& $campo 'lastUpdateTime')",
            "Instalado por: $(& $campo 'installerPackageName')",
            "App: $(& $parte 'App Sizes'). Dados: $(& $parte 'App Data Sizes'). Cache: $(& $parte 'Cache Sizes').",
            "Permissões concedidas: $lista."
        ) -join "`n")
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
    Start-Process notepad.exe "`"$arquivo`""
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
    $j.Add_KeyDown({ if ($_.KeyCode -eq 'Escape') { $this.Close() } })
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

# Todo botão passa por aqui: som de começo, trava a janela e explica o erro.
function Fazer($janela, [scriptblock]$acao) {
    $janela.Enabled = $false
    [Media.SystemSounds]::Asterisk.Play()
    try { & $acao }
    catch { Avisar "Deu erro: $($_.Exception.Message)" 'Error' }
    finally { $janela.Enabled = $true; $janela.Activate() }
}

function Criar-Atalho([string]$onde, [string]$argumentos) {
    $s = (New-Object -ComObject WScript.Shell).CreateShortcut($onde)
    $s.TargetPath = Join-Path $env:SystemRoot 'System32\WindowsPowerShell\v1.0\powershell.exe'
    $s.Arguments = $argumentos
    $s.WorkingDirectory = $Base
    $s.WindowStyle = 7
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
    if ($Arquivos) { Enviar $Arquivos; return }

    $j = Nova-Janela 'Poco Wifi'
    $script:Principal = $j
    $botoes = @(
        @('&Enviar arquivos para o celular', { $f = @(Escolher-Arquivos 'Arquivos para enviar' 'Todos os arquivos|*.*'); if ($f.Count) { Enviar $f } }),
        @('&Atualizar meus apps', { Atualizar-Apps }),
        @('&Instalar um app do repositório', { Instalar-Do-Repo }),
        @('Instalar um APK do &computador', {
                $f = @(Escolher-Arquivos 'APK para instalar' 'Aplicativo Android|*.apk')
                if (-not $f.Count) { return }
                $a = Conectar
                if (-not $a) { Avisar $SemCelular 'Warning'; return }
                $linhas = foreach ($apk in $f) { $e = Instalar-Arquivo $a $apk; "$(Split-Path $apk -Leaf): $(if ($e) { $e } else { 'instalado.' })" }
                Avisar ($linhas -join "`n")
            }),
        @('&Trazer arquivos novos do celular', { Trazer }),
        @('Mandar te&xto ou link', { Mandar-Texto }),
        @('Contro&lar o celular pelo teclado', { Controlar }),
        @('Relatório de erro &dos apps', { Relatorio-De-Erro }),
        @('Apps, permissões e &faxina', { Faxina }),
        @('Diagnóstico do celula&r', { Diagnostico }),
        @('Limpar cac&he', { Limpar-Cache }),
        @('&O que está aberto agora', { Aberto-Agora }),
        @('&Parear o celular', { Parear })
    )
    foreach ($par in $botoes) {
        $b = Novo-Botao $par[0]
        $b.Tag = $par[1]
        $b.Add_Click({ Fazer $this.FindForm() $this.Tag })
        $j.Controls[0].Controls.Add($b)
    }
    [void]$j.ShowDialog()
}
catch {
    [void][Windows.Forms.MessageBox]::Show("Deu erro: $($_.Exception.Message)", 'Poco Wifi', 'OK', 'Error')
    exit 1
}
